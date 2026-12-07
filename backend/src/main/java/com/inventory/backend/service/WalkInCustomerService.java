package com.inventory.backend.service;

import com.inventory.backend.model.Customer;
import com.inventory.backend.model.CustomerStatus;
import com.inventory.backend.model.CustomerType;
import com.inventory.backend.repository.CustomerRepository;
import com.inventory.backend.tenant.TenantContext;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.util.Optional;

/**
 * The single, explicitly defined walk-in customer for anonymous POS sales.
 *
 * <p>POS removes customer selection. A sale with no named customer is still a
 * real sale that must link to a customer where the domain model requires one,
 * so we attach exactly one {@code WALK_IN} customer per organization. We never
 * create a duplicate walk-in customer per transaction, and we never touch the
 * customer management module's own records.
 */
@Service
@RequiredArgsConstructor
public class WalkInCustomerService {

    public static final String WALK_IN_NUMBER = POSContextService.WALK_IN_CUSTOMER_NUMBER;
    public static final String WALK_IN_NAME = POSContextService.WALK_IN_CUSTOMER_NAME;

    private final CustomerRepository customerRepository;
    private final PlatformTransactionManager transactionManager;

    /** Returns (creating once if necessary) the organization's walk-in customer. */
    @Transactional
    public Customer getOrCreate(String tenantId) {
        String effectiveTenant = (tenantId == null || tenantId.isBlank()) ? "default" : tenantId;

        Optional<Customer> existing = customerRepository.findByCustomerNumber(WALK_IN_NUMBER);
        if (existing.isPresent()) {
            return existing.get();
        }

        // Create inside an independent transaction so a concurrent race on the
        // very first walk-in sale never marks the caller's sale transaction
        // rollback-only.
        try {
            TransactionTemplate insertTx = new TransactionTemplate(transactionManager);
            insertTx.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
            Customer created = insertTx.execute(status -> TenantContext.callAs(effectiveTenant, () -> {
                Optional<Customer> inside = customerRepository.findByCustomerNumber(WALK_IN_NUMBER);
                if (inside.isPresent()) {
                    return inside.get();
                }
                Customer walkIn = new Customer();
                walkIn.setCustomerNumber(WALK_IN_NUMBER);
                walkIn.setName(WALK_IN_NAME);
                walkIn.setCustomerType(CustomerType.WALK_IN);
                walkIn.setStatus(CustomerStatus.ACTIVE);
                walkIn.setCreditLimit(BigDecimal.ZERO);
                walkIn.setOutstandingBalance(BigDecimal.ZERO);
                walkIn.setTenantId(effectiveTenant);
                return customerRepository.saveAndFlush(walkIn);
            }));
            if (created != null) {
                return created;
            }
        } catch (DataIntegrityViolationException race) {
            // Another transaction inserted the WALK-IN customer simultaneously.
        }

        return customerRepository.findByCustomerNumber(WALK_IN_NUMBER)
                .orElseThrow(() -> new IllegalStateException("Walk-in customer could not be resolved."));
    }
}
