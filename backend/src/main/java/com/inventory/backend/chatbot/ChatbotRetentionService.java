package com.inventory.backend.chatbot;

import com.inventory.backend.model.ChatConversation;
import com.inventory.backend.model.ChatCustomerSession;
import com.inventory.backend.model.Organization;
import com.inventory.backend.repository.ChatConversationRepository;
import com.inventory.backend.repository.ChatCustomerSessionRepository;
import com.inventory.backend.repository.ChatMessageRepository;
import com.inventory.backend.repository.OrganizationRepository;
import com.inventory.backend.service.AuditLogService;
import com.inventory.backend.tenant.TenantContext;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.LocalDateTime;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * Enforces the conversation retention policy.
 *
 * <p>A retention period that is only a column is a promise the
 * application makes and does not keep: the data is still there,
 * readable by the next query. So this service deletes it.
 *
 * <h2>What is deleted, and when</h2>
 *
 * <ul>
 *   <li>Customer conversations past {@code app.chatbot.customer-retention-days}
 *       — the default is 30 days, because a shopper asking about an
 *       order is not asking to be remembered.</li>
 *   <li>Staff conversations past {@code app.chatbot.staff-retention-days}
 *       — the default is 90 days, long enough to review a dispute.</li>
 *   <li>Expired customer session tokens, every run. A token that no
 *       longer works is data with no purpose.</li>
 * </ul>
 *
 * <h2>Messages go with their conversation</h2>
 *
 * <p>A conversation is deleted only after its messages are, and in the
 * same transaction. A crash between the two would leave orphaned rows
 * that a later join could surface, so the order is: messages first,
 * then the conversation that owned them.
 *
 * <h2>Why nightly, and why not faster</h2>
 *
 * <p>Deletion runs on a schedule rather than on every request because
 * retention is a policy, not a filter — checking it per request would
 * make every chat slower to pay for a guarantee that only matters
 * once a day. The policy is still stated per conversation in
 * {@code expiresAt}, so the schedule is an enforcement detail.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ChatbotRetentionService {

    private final ChatConversationRepository conversationRepository;
    private final ChatMessageRepository messageRepository;
    private final ChatCustomerSessionRepository customerSessionRepository;
    private final AuditLogService auditLogService;
    private final OrganizationRepository organizationRepository;
    private final PlatformTransactionManager transactionManager;

    /**
     * Deletes conversations past their retention date and any expired
     * customer sessions across every organization tenant.
     *
     * <p>Runs nightly at 02:40 — after the business day's data is
     * written, before the next one starts, and not on the hour in case
     * some other job is also scheduled there.
     */
    @Scheduled(cron = "0 40 2 * * *")
    public void purgeExpired() {
        LocalDateTime now = LocalDateTime.now();
        Set<String> tenants = new LinkedHashSet<>();
        tenants.add("default");
        for (Organization org : organizationRepository.findAll()) {
            if (org.getTenantId() != null && !org.getTenantId().isBlank()) {
                tenants.add(org.getTenantId());
            }
        }

        final int[] totals = new int[2];
        TransactionTemplate tx = new TransactionTemplate(transactionManager);
        tx.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRED);

        for (String tenantId : tenants) {
            TenantContext.runAs(tenantId, () -> tx.executeWithoutResult(status -> {
                List<ChatConversation> overdue = conversationRepository.findByExpiresAtBefore(now);
                for (ChatConversation conversation : overdue) {
                    // Messages before the conversation: the conversation is what
                    // gives them a reason to exist, and a failure partway through
                    // must not leave them readable by id.
                    messageRepository.deleteByConversationId(conversation.getId());
                    conversationRepository.deleteByIdAndTenantId(
                            conversation.getId(), TenantContext.getCurrentTenantId());
                    auditLogService.log(null, "chatbot-retention",
                            "CHAT_CONVERSATION_PURGED", "CHAT_CONVERSATION",
                            String.valueOf(conversation.getId()),
                            "actorType=" + conversation.getActorType()
                                    + ", expiredAt=" + conversation.getExpiresAt());
                }

                List<ChatCustomerSession> expired =
                        customerSessionRepository.findByExpiresAtBefore(now);
                customerSessionRepository.deleteAll(expired);
                totals[0] += overdue.size();
                totals[1] += expired.size();
            }));
        }

        if (totals[0] > 0 || totals[1] > 0) {
            log.info("Retention purge removed {} conversation(s) and {} expired session(s) across {} tenant(s)",
                    totals[0], totals[1], tenants.size());
        }
    }
}
