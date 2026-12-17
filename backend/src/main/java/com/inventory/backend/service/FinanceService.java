package com.inventory.backend.service;

import com.inventory.backend.model.*;
import com.inventory.backend.repository.*;
import com.inventory.backend.tenant.BranchContext;
import com.inventory.backend.tenant.TenantContext;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

/**
 * Recording money in and money out.
 *
 * <p>The previous {@code PaymentController} took a {@code Payment} entity straight
 * from the request body and saved it. That made four things wrong at once:
 *
 * <ul>
 *   <li>A caller could set {@code status} to COMPLETED on a payment that never
 *       happened, and it would count as cash.</li>
 *   <li>Nothing tied a payment to the invoice it settled, so receivables and
 *       payables could not be computed and the frontend reconstructed them by
 *       guessing from sale status labels.</li>
 *   <li>{@code createdBy} was free text, so "who received this" was whatever the
 *       caller typed.</li>
 *   <li>An expense defaulted to PENDING but the controller wrote APPROVED only
 *       when the field was absent, so a client could create an expense that
 *       counted as an operating cost while the database said it was not
 *       approved.</li>
 * </ul>
 *
 * <p>Each of those is now decided by the service, from validated state.
 */
@Service
@RequiredArgsConstructor
public class FinanceService {

    private final PaymentRepository paymentRepository;
    private final ExpenseRepository expenseRepository;
    private final SaleOrderRepository saleOrderRepository;
    private final PurchaseOrderRepository purchaseOrderRepository;
    private final CustomerRepository customerRepository;
    private final SupplierRepository supplierRepository;
    private final UserRepository userRepository;
    private final BranchRepository branchRepository;
    private final AuditLogService auditLogService;
    private final ApprovalService approvalService;
    private final ObjectProvider<AccountingService> accountingServiceProvider;

    // ── Payments ──────────────────────────────────────────────────────────────

    /**
     * Records money received from a customer against a sale.
     *
     * <p>Refuses to record more than the invoice is worth. An overpayment is a
     * real thing — a part payment followed by a return leaves a credit — but
     * typing a larger number is a data-entry slip, and silently accepting it
     * makes the outstanding balance go negative and quietly hide a mistake.
     *
     * <p>Partial payments are first-class: the sale's amount paid is updated and
     * its status recomputed, so "sold but not yet paid" is a state the system
     * knows about rather than a label.
     */
    @Transactional
    public Payment recordSalePayment(Long saleOrderId, BigDecimal amount, String method,
                                     String externalReference, String notes) {
        if (amount == null || amount.signum() <= 0) {
            throw new IllegalArgumentException("A payment must be for a positive amount.");
        }
        SaleOrder sale = saleOrderRepository.findByIdForUpdate(saleOrderId)
                .orElseThrow(() -> new IllegalArgumentException("Sale not found: id=" + saleOrderId));
        String selectedBranchId = BranchContext.getCurrentBranchId();
        if (selectedBranchId != null && (sale.getBranch() == null || !selectedBranchId.equals(sale.getBranch().getId()))) {
            throw new IllegalArgumentException("Sale not found: id=" + saleOrderId);
        }

        BigDecimal already = paymentRepository.sumCompletedForSale(saleOrderId);
        BigDecimal invoiceTotal = nz(sale.getFinalAmount());
        BigDecimal outstanding = invoiceTotal.subtract(already);
        if (amount.compareTo(outstanding) > 0) {
            throw new IllegalArgumentException(String.format(
                    "That payment is %s but only %s is outstanding on %s.",
                    amount.toPlainString(), outstanding.toPlainString(), sale.getOrderNumber()));
        }

        User actor = currentUser();
        Payment payment = null;
        if (externalReference != null && !externalReference.isBlank()) {
            payment = paymentRepository
                    .findFirstBySaleOrderIdAndExternalReference(saleOrderId, externalReference)
                    .filter(p -> Payment.STATUS_PENDING.equals(p.getStatus()))
                    .orElse(null);
            if (payment == null && PAYMENT_METHOD_CHAPA.equalsIgnoreCase(method)) {
                payment = paymentRepository
                        .findFirstBySaleOrderIdAndPaymentMethodAndStatusAndExternalReferenceIsNullOrderByIdAsc(
                                saleOrderId, PAYMENT_METHOD_CHAPA, Payment.STATUS_PENDING)
                        .filter(p -> p.getAmount() != null && p.getAmount().compareTo(amount) == 0)
                        .orElse(null);
            }
        }
        if (payment != null) {
            payment.setStatus(Payment.STATUS_COMPLETED);
            payment.setPaymentMethod(method == null ? payment.getPaymentMethod() : method.toUpperCase());
            payment.setTransactionDate(LocalDateTime.now());
            payment.setExternalReference(externalReference);
            payment.setNotes(notes);
            if (payment.getCreatedByUser() == null && actor != null) {
                payment.setCreatedBy(actor.getUsername());
                payment.setCreatedByUser(actor);
            }
        } else {
            payment = Payment.builder()
                    .reference(nextPaymentReference())
                    .orderReference(sale.getOrderNumber())
                    .direction(Payment.DIRECTION_IN)
                    .type(Payment.DIRECTION_IN)
                    .partyType(Payment.PARTY_CUSTOMER)
                    .customer(sale.getCustomer())
                    .saleOrder(sale)
                    .branch(sale.getBranch() != null ? sale.getBranch() : currentBranch())
                    .amount(amount)
                    .paymentMethod(method == null ? "CASH" : method.toUpperCase())
                    .status(Payment.STATUS_COMPLETED)
                    .transactionDate(LocalDateTime.now())
                    .externalReference(externalReference)
                    .notes(notes)
                    .createdBy(actor == null ? "system" : actor.getUsername())
                    .createdByUser(actor)
                    .build();
        }
        Payment saved = paymentRepository.save(payment);

        // Amount paid is recomputed from the authoritative completed payment
        // ledger, not a running counter, so it cannot drift.
        BigDecimal paidNow = paymentRepository.sumCompletedForSale(saleOrderId);
        sale.setAmountPaid(paidNow);
        boolean fullyPaid = paidNow.compareTo(invoiceTotal) >= 0;
        sale.setPaymentStatus(fullyPaid ? "PAID" : "PARTIAL");
        if (fullyPaid && "PENDING".equalsIgnoreCase(sale.getStatus())) {
            sale.setStatus("PAID");
        }
        saleOrderRepository.save(sale);

        if (sale.getCustomer() != null && !Boolean.TRUE.equals(sale.getWalkIn())
                && !"CHAPA".equalsIgnoreCase(sale.getPaymentMethod())) {
            Customer cust = sale.getCustomer();
            cust.setOutstandingBalance(nz(cust.getOutstandingBalance()).subtract(amount).max(BigDecimal.ZERO));
            customerRepository.save(cust);
        }

        AccountingService acc = accountingServiceProvider != null ? accountingServiceProvider.getIfAvailable() : null;
        if (acc != null) {
            if ("CHAPA".equalsIgnoreCase(sale.getPaymentMethod()) && "PAID".equalsIgnoreCase(sale.getStatus())) {
                acc.postSaleJournal(sale, actor);
            }
            acc.postPaymentJournal(saved, actor);
        }

        auditLogService.log(actor == null ? null : actor.getId(),
                actor == null ? "system" : actor.getUsername(),
                "PAYMENT_RECEIVED", "PAYMENT", String.valueOf(saved.getId()),
                String.format("%s against %s (%s)", amount.toPlainString(),
                        sale.getOrderNumber(), saved.getPaymentMethod()));
        return saved;
    }

    /** Payment method recorded for verified Chapa gateway settlements. */
    public static final String PAYMENT_METHOD_CHAPA = "CHAPA";

    /**
     * Records a verified Chapa payment whose stock reservation expired and could
     * not be re-reserved (stock unavailable). Records the incoming money without
     * marking the unfulfilled sale as PAID/completed so finance can refund or
     * resolve manually without creating negative inventory.
     */
    @Transactional
    public Payment recordPaymentForReconciliation(Long saleOrderId, BigDecimal amount, String externalReference,
                                                  String notes, User actor) {
        if (amount == null || amount.signum() <= 0) {
            throw new IllegalArgumentException("A payment must be for a positive amount.");
        }
        SaleOrder sale = saleOrderRepository.findByIdForUpdate(saleOrderId)
                .orElseThrow(() -> new IllegalArgumentException("Sale not found: id=" + saleOrderId));

        Payment payment = null;
        if (externalReference != null && !externalReference.isBlank()) {
            payment = paymentRepository
                    .findFirstBySaleOrderIdAndExternalReference(saleOrderId, externalReference)
                    .orElse(null);
        }
        if (payment != null) {
            payment.setStatus(Payment.STATUS_COMPLETED);
            payment.setPaymentMethod(PAYMENT_METHOD_CHAPA);
            payment.setTransactionDate(LocalDateTime.now());
            payment.setExternalReference(externalReference);
            payment.setNotes(notes);
        } else {
            payment = Payment.builder()
                    .reference(nextPaymentReference())
                    .orderReference(sale.getOrderNumber())
                    .direction(Payment.DIRECTION_IN)
                    .type(Payment.DIRECTION_IN)
                    .partyType(Payment.PARTY_CUSTOMER)
                    .customer(sale.getCustomer())
                    .saleOrder(sale)
                    .branch(sale.getBranch() != null ? sale.getBranch() : currentBranch())
                    .amount(amount)
                    .paymentMethod(PAYMENT_METHOD_CHAPA)
                    .status(Payment.STATUS_COMPLETED)
                    .transactionDate(LocalDateTime.now())
                    .externalReference(externalReference)
                    .notes(notes)
                    .createdBy(actor == null ? "system" : actor.getUsername())
                    .createdByUser(actor)
                    .build();
        }
        Payment saved = paymentRepository.save(payment);
        BigDecimal paidNow = paymentRepository.sumCompletedForSale(saleOrderId);
        sale.setAmountPaid(paidNow);
        saleOrderRepository.save(sale);

        AccountingService acc = accountingServiceProvider != null ? accountingServiceProvider.getIfAvailable() : null;
        if (acc != null) {
            acc.postPaymentJournal(saved, actor);
        }
        return saved;
    }

    /**
     * Records money paid to a supplier against a purchase order.
     *
     * <p>Same over-payment guard as {@link #recordSalePayment}, and the order's
     * payment status is recomputed so "received but not fully paid" is a state
     * the payables report can trust.
     */
    @Transactional
    public Payment recordSupplierPayment(Long purchaseOrderId, BigDecimal amount, String method,
                                         String externalReference, String notes) {
        if (amount == null || amount.signum() <= 0) {
            throw new IllegalArgumentException("A payment must be for a positive amount.");
        }
        PurchaseOrder order = purchaseOrderRepository.findById(purchaseOrderId)
                .orElseThrow(() -> new IllegalArgumentException(
                        "Purchase not found: id=" + purchaseOrderId));
        String selectedBranchId = BranchContext.getCurrentBranchId();
        Branch poBranch = order.getBranch() != null ? order.getBranch()
                : (order.getWarehouse() != null ? order.getWarehouse().getBranch() : null);
        if (selectedBranchId != null && (poBranch == null || !selectedBranchId.equals(poBranch.getId()))) {
            throw new IllegalArgumentException("Purchase not found: id=" + purchaseOrderId);
        }

        BigDecimal already = paymentRepository.sumCompletedForPurchase(purchaseOrderId);
        BigDecimal orderTotal = nz(order.getTotalAmount());
        BigDecimal outstanding = orderTotal.subtract(already);
        if (amount.compareTo(outstanding) > 0) {
            throw new IllegalArgumentException(String.format(
                    "That payment is %s but only %s is outstanding on %s.",
                    amount.toPlainString(), outstanding.toPlainString(), order.getOrderNumber()));
        }

        User actor = currentUser();
        Payment payment = Payment.builder()
                .reference(nextPaymentReference())
                .orderReference(order.getOrderNumber())
                .direction(Payment.DIRECTION_OUT)
                .type(Payment.DIRECTION_OUT)
                .partyType(Payment.PARTY_SUPPLIER)
                .supplier(order.getSupplier())
                .purchaseOrder(order)
                .branch(poBranch != null ? poBranch : currentBranch())
                .amount(amount)
                .paymentMethod(method == null ? "BANK_TRANSFER" : method.toUpperCase())
                .status(Payment.STATUS_COMPLETED)
                .transactionDate(LocalDateTime.now())
                .externalReference(externalReference)
                .notes(notes)
                .createdBy(actor == null ? "system" : actor.getUsername())
                .createdByUser(actor)
                .build();
        Payment saved = paymentRepository.save(payment);

        BigDecimal paidNow = already.add(amount);
        order.setAmountPaid(paidNow);
        order.setPaymentStatus(paidNow.compareTo(orderTotal) >= 0 ? "PAID" : "PARTIAL");
        purchaseOrderRepository.save(order);

        if (order.getSupplier() != null) {
            Supplier sup = order.getSupplier();
            sup.setOutstandingBalance(nz(sup.getOutstandingBalance()).subtract(amount).max(BigDecimal.ZERO));
            supplierRepository.save(sup);
        }

        AccountingService acc = accountingServiceProvider != null ? accountingServiceProvider.getIfAvailable() : null;
        if (acc != null) {
            acc.postPaymentJournal(saved, actor);
        }

        auditLogService.log(actor == null ? null : actor.getId(),
                actor == null ? "system" : actor.getUsername(),
                "PAYMENT_MADE", "PAYMENT", String.valueOf(saved.getId()),
                String.format("%s against %s (%s)", amount.toPlainString(),
                        order.getOrderNumber(), saved.getPaymentMethod()));
        return saved;
    }

    /**
     * Records a refund paid back to a customer.
     *
     * <p>An outflow with a customer as the counterparty — not a negative sale.
     * Counting it as negative revenue would double-count it: the sales-return
     * document already reduces net sales, and the cash movement is a separate
     * fact about the bank account.
     */
    @Transactional
    public Payment recordRefund(Long saleOrderId, BigDecimal amount, String method, String notes) {
        if (amount == null || amount.signum() <= 0) {
            throw new IllegalArgumentException("A refund must be for a positive amount.");
        }
        SaleOrder sale = saleOrderId == null ? null : saleOrderRepository.findById(saleOrderId).orElse(null);
        String selectedBranchId = BranchContext.getCurrentBranchId();
        if (saleOrderId != null && sale == null) {
            throw new IllegalArgumentException("Sale not found: id=" + saleOrderId);
        }
        if (sale != null && selectedBranchId != null
                && (sale.getBranch() == null || !selectedBranchId.equals(sale.getBranch().getId()))) {
            throw new IllegalArgumentException("Sale not found: id=" + saleOrderId);
        }
        User actor = currentUser();

        Payment payment = Payment.builder()
                .reference("REF-" + System.currentTimeMillis())
                .orderReference(sale != null ? sale.getOrderNumber() : null)
                .direction(Payment.DIRECTION_OUT)
                .type(Payment.DIRECTION_OUT)
                .partyType(Payment.PARTY_CUSTOMER)
                .customer(sale != null ? sale.getCustomer() : null)
                .saleOrder(sale)
                .branch(sale != null && sale.getBranch() != null ? sale.getBranch() : currentBranch())
                .amount(amount)
                .paymentMethod(method == null ? "CASH" : method.toUpperCase())
                .status(Payment.STATUS_COMPLETED)
                .transactionDate(LocalDateTime.now())
                .notes(notes)
                .createdBy(actor == null ? "system" : actor.getUsername())
                .createdByUser(actor)
                .build();
        Payment saved = paymentRepository.save(payment);
        AccountingService acc = accountingServiceProvider != null ? accountingServiceProvider.getIfAvailable() : null;
        if (acc != null) {
            acc.postPaymentJournal(saved, actor);
        }

        auditLogService.log(actor == null ? null : actor.getId(),
                actor == null ? "system" : actor.getUsername(),
                "REFUND_PAID", "PAYMENT", String.valueOf(saved.getId()),
                amount.toPlainString() + " refunded to customer");
        return saved;
    }

    @Transactional(readOnly = true)
    public Page<Payment> listPayments(LocalDateTime from, LocalDateTime to, String direction,
                                      String partyType, String status, Pageable pageable) {
        return paymentRepository.search(from, to, direction, partyType, status,
                BranchContext.getCurrentBranchId(), pageable);
    }

    // ── Expenses ──────────────────────────────────────────────────────────────

    /**
     * Records an operating cost.
     *
     * <p>Always PENDING on creation. An expense is somebody's claim that the
     * business spent money; it becomes an operating cost when a manager accepts
     * it. The previous code defaulted the entity to PENDING but the controller
     * wrote APPROVED when the caller omitted the field, so the status the caller
     * sent was what mattered — a client could record an approved expense without
     * anybody approving it.
     */
    @Transactional
    public Expense recordExpense(BigDecimal amount, String category, String description,
                                 LocalDateTime transactionDate, String notes) {
        if (amount == null || amount.signum() <= 0) {
            throw new IllegalArgumentException("An expense must be for a positive amount.");
        }
        User actor = currentUser();
        Branch branch = currentBranch();
        Expense expense = Expense.builder()
                .reference("EXP-" + System.currentTimeMillis())
                .category(category == null || category.isBlank() ? "OTHER" : category.toUpperCase())
                .amount(amount)
                .description(description)
                .notes(notes)
                // PENDING always. Approval is a separate, attributed decision.
                .status(Expense.STATUS_PENDING)
                .transactionDate(transactionDate == null ? LocalDateTime.now() : transactionDate)
                .createdBy(actor == null ? "system" : actor.getUsername())
                .createdByUser(actor)
                .branch(branch)
                .build();
        Expense saved = expenseRepository.save(expense);
        approvalService.recordSubmission("EXPENSE", String.valueOf(saved.getId()),
                saved.getReference(), saved.getAmount(), branch, actor, description);

        auditLogService.log(actor == null ? null : actor.getId(),
                actor == null ? "system" : actor.getUsername(),
                "EXPENSE_RECORDED", "EXPENSE", String.valueOf(saved.getId()),
                amount.toPlainString() + " — " + saved.getCategory());
        return saved;
    }

    /**
     * Accepts an expense so it counts as an operating cost.
     *
     * <p>Requires {@code EXPENSE_APPROVE} and records who approved it. This is
     * the control that keeps a cashier from quietly writing down the profit.
     */
    @Transactional
    public Expense approveExpense(Long id, String note) {
        Expense expense = findExpenseInSelectedBranch(id)
                .orElseThrow(() -> new IllegalArgumentException("Expense not found: id=" + id));
        if (Expense.STATUS_APPROVED.equals(expense.getStatus())) {
            throw new IllegalArgumentException("This expense has already been approved.");
        }
        if (Expense.STATUS_REJECTED.equals(expense.getStatus())) {
            throw new IllegalArgumentException("This expense has been rejected and cannot be approved.");
        }
        User actor = currentUser();
        approvalService.enforceMakerChecker(expense.getCreatedByUser(), actor, "EXPENSE");
        expense.setStatus(Expense.STATUS_APPROVED);
        expense.setApprovedBy(actor);
        expense.setApprovedAt(LocalDateTime.now());
        if (note != null && !note.isBlank()) {
            expense.setNotes(expense.getNotes() == null ? note : expense.getNotes() + " | " + note);
        }
        Expense saved = expenseRepository.save(expense);
        approvalService.recordDecision("EXPENSE", String.valueOf(saved.getId()), true, actor, note);
        AccountingService acc = accountingServiceProvider != null ? accountingServiceProvider.getIfAvailable() : null;
        if (acc != null) {
            acc.postExpenseJournal(saved, actor);
        }

        auditLogService.log(actor == null ? null : actor.getId(),
                actor == null ? "system" : actor.getUsername(),
                "EXPENSE_APPROVED", "EXPENSE", String.valueOf(saved.getId()),
                expense.getAmount().toPlainString() + " — " + expense.getCategory());
        return saved;
    }

    /** Refuses an expense. It never becomes an operating cost. */
    @Transactional
    public Expense rejectExpense(Long id, String note) {
        Expense expense = findExpenseInSelectedBranch(id)
                .orElseThrow(() -> new IllegalArgumentException("Expense not found: id=" + id));
        User actor = currentUser();
        approvalService.enforceMakerChecker(expense.getCreatedByUser(), actor, "EXPENSE");
        expense.setStatus(Expense.STATUS_REJECTED);
        expense.setApprovedBy(actor);
        expense.setApprovedAt(LocalDateTime.now());
        if (note != null && !note.isBlank()) {
            expense.setNotes(expense.getNotes() == null ? note : expense.getNotes() + " | " + note);
        }
        Expense saved = expenseRepository.save(expense);
        approvalService.recordDecision("EXPENSE", String.valueOf(saved.getId()), false, actor, note);

        auditLogService.log(actor == null ? null : actor.getId(),
                actor == null ? "system" : actor.getUsername(),
                "EXPENSE_REJECTED", "EXPENSE", String.valueOf(saved.getId()),
                expense.getAmount().toPlainString() + " — " + expense.getCategory());
        return saved;
    }

    @Transactional(readOnly = true)
    public Page<Expense> listExpenses(LocalDateTime from, LocalDateTime to, String status,
                                      String category, Pageable pageable) {
        return expenseRepository.search(from, to, status, category, BranchContext.getCurrentBranchId(), pageable);
    }

    @Transactional(readOnly = true)
    public Page<Expense> pendingExpenses(Pageable pageable) {
        return expenseRepository.findPendingInBranch(Expense.STATUS_PENDING, BranchContext.getCurrentBranchId(), pageable);
    }

    /**
     * Deletes an expense.
     *
     * <p>Refused once approved. Deleting an approved cost would leave a period
     * that was reported on no longer reproducible from the records — the whole
     * point of reporting from saved transactions. Reject it instead: that keeps
     * the row and the reason.
     */
    @Transactional
    public void deleteExpense(Long id) {
        Expense expense = findExpenseInSelectedBranch(id)
                .orElseThrow(() -> new IllegalArgumentException("Expense not found: id=" + id));
        if (Expense.STATUS_APPROVED.equals(expense.getStatus())) {
            throw new IllegalArgumentException(
                    "An approved expense cannot be deleted; reject it instead so the record survives.");
        }
        expenseRepository.delete(expense);
    }

    private java.util.Optional<Expense> findExpenseInSelectedBranch(Long id) {
        String branchId = BranchContext.getCurrentBranchId();
        return branchId == null ? expenseRepository.findById(id)
                : expenseRepository.findByIdAndBranch_Id(id, branchId);
    }

    private Branch currentBranch() {
        String branchId = BranchContext.getCurrentBranchId();
        if (branchId == null) {
            User actor = currentUser();
            return actor != null ? actor.getBranchEntity() : null;
        }
        return branchRepository.findByIdAndTenantId(branchId, TenantContext.getCurrentTenantId()).orElse(null);
    }

    private String nextPaymentReference() {
        return "PAY-" + java.util.UUID.randomUUID();
    }

    private User currentUser() {
        var authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || authentication.getName() == null) {
            return null;
        }
        String principal = authentication.getName();
        return userRepository.findByEmail(principal)
                .or(() -> userRepository.findByUsername(principal))
                .orElse(null);
    }

    private static BigDecimal nz(BigDecimal value) {
        return value == null ? BigDecimal.ZERO : value;
    }
}