package com.inventory.backend.service;

import com.inventory.backend.dto.AccountingDTO.*;
import com.inventory.backend.model.*;
import com.inventory.backend.repository.*;
import com.inventory.backend.tenant.BranchContext;
import jakarta.persistence.EntityNotFoundException;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.*;

@Service
@RequiredArgsConstructor
public class ArApCreditNoteService {

    private static final BigDecimal ZERO = BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);

    private final SaleOrderRepository saleOrderRepository;
    private final PurchaseOrderRepository purchaseOrderRepository;
    private final PaymentRepository paymentRepository;
    private final CustomerRepository customerRepository;
    private final SupplierRepository supplierRepository;
    private final CreditNoteRepository creditNoteRepository;
    private final UserRepository userRepository;
    private final AccountingService accountingService;
    private final AuditLogService auditLogService;

    @Transactional(readOnly = true)
    public AgingReport getArAging(LocalDate asOfDate) {
        LocalDate cutoff = asOfDate != null ? asOfDate : LocalDate.now();
        String branchId = BranchContext.getCurrentBranchId();

        Map<String, List<SaleOrder>> byCustomer = new LinkedHashMap<>();
        Map<String, Long> customerIds = new LinkedHashMap<>();

        for (SaleOrder so : saleOrderRepository.findAll()) {
            if ("CANCELLED".equalsIgnoreCase(so.getStatus()) || "REFUNDED".equalsIgnoreCase(so.getPaymentStatus())) continue;
            if (branchId != null && (so.getBranch() == null || !branchId.equals(so.getBranch().getId()))) continue;
            BigDecimal outstanding = nz(so.getFinalAmount() != null ? so.getFinalAmount() : so.getTotalAmount())
                    .subtract(nz(so.getAmountPaid()));
            if (outstanding.signum() <= 0) continue;
            String key = so.getCustomer() != null ? so.getCustomer().getName()
                    : (so.getCustomerName() != null ? so.getCustomerName() : "Walk-in");
            byCustomer.computeIfAbsent(key, k -> new ArrayList<>()).add(so);
            if (so.getCustomer() != null) customerIds.put(key, so.getCustomer().getId());
        }

        List<AgingBucketRow> rows = new ArrayList<>();
        BigDecimal t0 = ZERO, t31 = ZERO, t61 = ZERO, t90 = ZERO, grand = ZERO;
        for (var entry : byCustomer.entrySet()) {
            BigDecimal b0 = ZERO, b31 = ZERO, b61 = ZERO, b90 = ZERO;
            for (SaleOrder so : entry.getValue()) {
                BigDecimal outstanding = nz(so.getFinalAmount() != null ? so.getFinalAmount() : so.getTotalAmount())
                        .subtract(nz(so.getAmountPaid()));
                LocalDate docDate = so.getTransactionDate() != null ? so.getTransactionDate().toLocalDate()
                        : (so.getCreatedAt() != null ? so.getCreatedAt().toLocalDate() : cutoff);
                long days = Math.max(0, ChronoUnit.DAYS.between(docDate, cutoff));
                if (days <= 30) b0 = b0.add(outstanding);
                else if (days <= 60) b31 = b31.add(outstanding);
                else if (days <= 90) b61 = b61.add(outstanding);
                else b90 = b90.add(outstanding);
            }
            BigDecimal total = b0.add(b31).add(b61).add(b90);
            t0 = t0.add(b0); t31 = t31.add(b31); t61 = t61.add(b61); t90 = t90.add(b90); grand = grand.add(total);
            rows.add(new AgingBucketRow(customerIds.get(entry.getKey()), entry.getKey(),
                    entry.getValue().size(), b0, b31, b61, b90, total));
        }
        return new AgingReport("ACCOUNTS_RECEIVABLE", cutoff, t0, t31, t61, t90, grand, rows);
    }

    @Transactional(readOnly = true)
    public AgingReport getApAging(LocalDate asOfDate) {
        LocalDate cutoff = asOfDate != null ? asOfDate : LocalDate.now();
        String branchId = BranchContext.getCurrentBranchId();

        Map<String, List<PurchaseOrder>> bySupplier = new LinkedHashMap<>();
        Map<String, Long> supplierIds = new LinkedHashMap<>();

        for (PurchaseOrder po : purchaseOrderRepository.findAll()) {
            if (!PurchaseOrder.STATUS_RECEIVED.equalsIgnoreCase(po.getStatus())
                    && !PurchaseOrder.STATUS_PARTIALLY_RECEIVED.equalsIgnoreCase(po.getStatus())) continue;
            if (branchId != null && (po.getBranch() == null || !branchId.equals(po.getBranch().getId()))) continue;
            BigDecimal outstanding = nz(po.getBalanceDue());
            if (outstanding.signum() <= 0) continue;
            String key = po.getSupplier() != null ? po.getSupplier().getCompanyName()
                    : (po.getSupplierName() != null ? po.getSupplierName() : "Supplier");
            bySupplier.computeIfAbsent(key, k -> new ArrayList<>()).add(po);
            if (po.getSupplier() != null) supplierIds.put(key, po.getSupplier().getId());
        }

        List<AgingBucketRow> rows = new ArrayList<>();
        BigDecimal t0 = ZERO, t31 = ZERO, t61 = ZERO, t90 = ZERO, grand = ZERO;
        for (var entry : bySupplier.entrySet()) {
            BigDecimal b0 = ZERO, b31 = ZERO, b61 = ZERO, b90 = ZERO;
            for (PurchaseOrder po : entry.getValue()) {
                BigDecimal outstanding = nz(po.getBalanceDue());
                LocalDate baseDate = po.getDueDate() != null ? po.getDueDate()
                        : (po.getTransactionDate() != null ? po.getTransactionDate().toLocalDate() : cutoff);
                long days = Math.max(0, ChronoUnit.DAYS.between(baseDate, cutoff));
                if (days <= 30) b0 = b0.add(outstanding);
                else if (days <= 60) b31 = b31.add(outstanding);
                else if (days <= 90) b61 = b61.add(outstanding);
                else b90 = b90.add(outstanding);
            }
            BigDecimal total = b0.add(b31).add(b61).add(b90);
            t0 = t0.add(b0); t31 = t31.add(b31); t61 = t61.add(b61); t90 = t90.add(b90); grand = grand.add(total);
            rows.add(new AgingBucketRow(supplierIds.get(entry.getKey()), entry.getKey(),
                    entry.getValue().size(), b0, b31, b61, b90, total));
        }
        return new AgingReport("ACCOUNTS_PAYABLE", cutoff, t0, t31, t61, t90, grand, rows);
    }

    @Transactional(readOnly = true)
    public PartnerStatementReport getCustomerStatement(Long customerId) {
        Customer customer = customerRepository.findById(customerId)
                .orElseThrow(() -> new EntityNotFoundException("Customer not found: " + customerId));
        String branchId = BranchContext.getCurrentBranchId();
        List<StatementLine> raw = new ArrayList<>();

        for (SaleOrder so : saleOrderRepository.findAll()) {
            if (so.getCustomer() == null || !customerId.equals(so.getCustomer().getId())) continue;
            if ("CANCELLED".equalsIgnoreCase(so.getStatus())) continue;
            if (branchId != null && (so.getBranch() == null || !branchId.equals(so.getBranch().getId()))) continue;
            LocalDate d = so.getTransactionDate() != null ? so.getTransactionDate().toLocalDate() : LocalDate.now();
            BigDecimal amt = nz(so.getFinalAmount() != null ? so.getFinalAmount() : so.getTotalAmount());
            raw.add(new StatementLine(d, "INVOICE", so.getOrderNumber(), "Sale Invoice", amt, ZERO, ZERO));
        }
        for (Payment p : paymentRepository.findAll()) {
            if (p.getCustomer() == null || !customerId.equals(p.getCustomer().getId())) continue;
            if (!Payment.STATUS_COMPLETED.equals(p.getStatus())) continue;
            if (branchId != null && (p.getBranch() == null || !branchId.equals(p.getBranch().getId()))) continue;
            LocalDate d = p.getTransactionDate() != null ? p.getTransactionDate().toLocalDate() : LocalDate.now();
            BigDecimal amt = nz(p.getAmount());
            if (Payment.DIRECTION_OUT.equalsIgnoreCase(p.getEffectiveDirection())) {
                raw.add(new StatementLine(d, "REFUND", p.getReference(), "Customer Refund", amt, ZERO, ZERO));
            } else {
                raw.add(new StatementLine(d, "PAYMENT", p.getReference(), "Customer Payment (" + p.getPaymentMethod() + ")", ZERO, amt, ZERO));
            }
        }
        for (CreditNote cn : creditNoteRepository.findByCustomerIdOrderByCreatedAtDescIdDesc(customerId)) {
            if ("VOID".equalsIgnoreCase(cn.getStatus())) continue;
            raw.add(new StatementLine(cn.getCreatedAt().toLocalDate(), "CREDIT_NOTE",
                    cn.getCreditNoteNumber(), cn.getReason() != null ? cn.getReason() : "Credit Note",
                    ZERO, nz(cn.getAmount()), ZERO));
        }

        return finalizeStatement("CUSTOMER", customer.getId(), customer.getName(), raw);
    }

    @Transactional(readOnly = true)
    public PartnerStatementReport getSupplierStatement(Long supplierId) {
        Supplier supplier = supplierRepository.findById(supplierId)
                .orElseThrow(() -> new EntityNotFoundException("Supplier not found: " + supplierId));
        String branchId = BranchContext.getCurrentBranchId();
        List<StatementLine> raw = new ArrayList<>();

        for (PurchaseOrder po : purchaseOrderRepository.findAll()) {
            if (po.getSupplier() == null || !supplierId.equals(po.getSupplier().getId())) continue;
            if (!PurchaseOrder.STATUS_RECEIVED.equalsIgnoreCase(po.getStatus())
                    && !PurchaseOrder.STATUS_PARTIALLY_RECEIVED.equalsIgnoreCase(po.getStatus())) continue;
            if (branchId != null && (po.getBranch() == null || !branchId.equals(po.getBranch().getId()))) continue;
            LocalDate d = po.getTransactionDate() != null ? po.getTransactionDate().toLocalDate() : LocalDate.now();
            raw.add(new StatementLine(d, "BILL", po.getOrderNumber(), "Purchase Receipt", ZERO, nz(po.getTotalAmount()), ZERO));
        }
        for (Payment p : paymentRepository.findAll()) {
            if (p.getSupplier() == null || !supplierId.equals(p.getSupplier().getId())) continue;
            if (!Payment.STATUS_COMPLETED.equals(p.getStatus())) continue;
            if (branchId != null && (p.getBranch() == null || !branchId.equals(p.getBranch().getId()))) continue;
            LocalDate d = p.getTransactionDate() != null ? p.getTransactionDate().toLocalDate() : LocalDate.now();
            raw.add(new StatementLine(d, "PAYMENT", p.getReference(), "Supplier Payment (" + p.getPaymentMethod() + ")", nz(p.getAmount()), ZERO, ZERO));
        }
        for (CreditNote cn : creditNoteRepository.findBySupplierIdOrderByCreatedAtDescIdDesc(supplierId)) {
            if ("VOID".equalsIgnoreCase(cn.getStatus())) continue;
            raw.add(new StatementLine(cn.getCreatedAt().toLocalDate(), "CREDIT_NOTE",
                    cn.getCreditNoteNumber(), cn.getReason() != null ? cn.getReason() : "Supplier Credit Note",
                    nz(cn.getAmount()), ZERO, ZERO));
        }
        return finalizeStatement("SUPPLIER", supplier.getId(), supplier.getCompanyName(), raw);
    }

    private PartnerStatementReport finalizeStatement(String type, Long id, String name, List<StatementLine> raw) {
        raw.sort(Comparator.comparing(StatementLine::date));
        BigDecimal running = ZERO;
        BigDecimal charges = ZERO;
        BigDecimal credits = ZERO;
        List<StatementLine> computed = new ArrayList<>();
        for (StatementLine s : raw) {
            if ("CUSTOMER".equals(type)) {
                running = running.add(s.debit()).subtract(s.credit());
                charges = charges.add(s.debit());
                credits = credits.add(s.credit());
            } else {
                running = running.add(s.credit()).subtract(s.debit());
                charges = charges.add(s.credit());
                credits = credits.add(s.debit());
            }
            computed.add(new StatementLine(s.date(), s.documentType(), s.reference(), s.description(),
                    s.debit(), s.credit(), running));
        }
        return new PartnerStatementReport(type, id, name, ZERO, charges, credits, running, computed);
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> listCreditNotes() {
        String branchId = BranchContext.getCurrentBranchId();
        return creditNoteRepository.findAllByOrderByCreatedAtDescIdDesc().stream()
                .filter(cn -> branchId == null || cn.getBranch() == null || branchId.equals(cn.getBranch().getId()))
                .map(this::toCreditNoteMap)
                .toList();
    }

    @Transactional
    public Map<String, Object> issueCreditNote(String noteType, Long customerId, Long supplierId,
                                               Long saleOrderId, Long purchaseOrderId,
                                               BigDecimal amount, String reason) {
        if (amount == null || amount.signum() <= 0) {
            throw new IllegalArgumentException("Credit note amount must be positive.");
        }
        BigDecimal amt = amount.setScale(2, RoundingMode.HALF_UP);
        String type = noteType == null ? "CUSTOMER" : noteType.trim().toUpperCase(Locale.ROOT);
        User actor = currentUser();
        String number = "CN-" + System.currentTimeMillis();

        Customer customer = customerId != null ? customerRepository.findById(customerId)
                .orElseThrow(() -> new EntityNotFoundException("Customer not found: " + customerId)) : null;
        Supplier supplier = supplierId != null ? supplierRepository.findById(supplierId)
                .orElseThrow(() -> new EntityNotFoundException("Supplier not found: " + supplierId)) : null;
        SaleOrder so = saleOrderId != null ? saleOrderRepository.findById(saleOrderId)
                .orElseThrow(() -> new EntityNotFoundException("Sale order not found: " + saleOrderId)) : null;
        PurchaseOrder po = purchaseOrderId != null ? purchaseOrderRepository.findById(purchaseOrderId)
                .orElseThrow(() -> new EntityNotFoundException("Purchase order not found: " + purchaseOrderId)) : null;

        Branch branch = so != null ? so.getBranch() : (po != null ? po.getBranch() : null);

        List<CreateJournalLineRequest> lines;
        if ("CUSTOMER".equals(type)) {
            if (customer == null && so != null) customer = so.getCustomer();
            if (customer == null) throw new IllegalArgumentException("customerId or saleOrderId is required for a customer credit note.");
            lines = List.of(
                    new CreateJournalLineRequest(null, "4020", amt, ZERO, "Credit note " + number),
                    new CreateJournalLineRequest(null, "1100", ZERO, amt, "AR reduction for " + customer.getName())
            );
            BigDecimal current = customer.getOutstandingBalance() != null ? customer.getOutstandingBalance() : ZERO;
            customer.setOutstandingBalance(current.subtract(amt).max(ZERO));
            customerRepository.save(customer);
        } else if ("SUPPLIER".equals(type)) {
            if (supplier == null && po != null) supplier = po.getSupplier();
            if (supplier == null) throw new IllegalArgumentException("supplierId or purchaseOrderId is required for a supplier credit note.");
            lines = List.of(
                    new CreateJournalLineRequest(null, "2010", amt, ZERO, "AP reduction for " + supplier.getCompanyName()),
                    new CreateJournalLineRequest(null, "5010", ZERO, amt, "Supplier credit note " + number)
            );
            BigDecimal current = supplier.getOutstandingBalance() != null ? supplier.getOutstandingBalance() : ZERO;
            supplier.setOutstandingBalance(current.subtract(amt).max(ZERO));
            supplierRepository.save(supplier);
        } else {
            throw new IllegalArgumentException("noteType must be CUSTOMER or SUPPLIER.");
        }

        JournalEntry je = accountingService.postGenericBalancedJournal(
                "JE-CN", LocalDate.now(), number,
                "Credit Note (" + type + "): " + (reason != null ? reason : number),
                "CREDIT_NOTE", number, branch, actor, lines, "CREDIT_NOTE_ISSUED");

        CreditNote saved = creditNoteRepository.save(CreditNote.builder()
                .branch(branch)
                .creditNoteNumber(number)
                .noteType(type)
                .customer(customer)
                .supplier(supplier)
                .saleOrder(so)
                .purchaseOrder(po)
                .amount(amt)
                .appliedAmount(ZERO)
                .status("ISSUED")
                .reason(reason)
                .journalEntry(je)
                .createdBy(actor)
                .build());

        if (so != null && "CUSTOMER".equals(type)) {
            applyCreditNote(saved.getId(), so.getId());
            saved = creditNoteRepository.findById(saved.getId()).orElse(saved);
        } else if (po != null && "SUPPLIER".equals(type)) {
            applyCreditNote(saved.getId(), po.getId());
            saved = creditNoteRepository.findById(saved.getId()).orElse(saved);
        }

        auditLogService.log(actor != null ? actor.getId() : null, actor != null ? actor.getUsername() : "system",
                "CREDIT_NOTE_ISSUED", "CREDIT_NOTE", String.valueOf(saved.getId()),
                number + " " + type + " " + amt);
        return toCreditNoteMap(saved);
    }

    @Transactional
    public Map<String, Object> applyCreditNote(Long creditNoteId, Long targetOrderId) {
        CreditNote cn = creditNoteRepository.findById(creditNoteId)
                .orElseThrow(() -> new EntityNotFoundException("Credit note not found: " + creditNoteId));
        BigDecimal remaining = cn.getAmount().subtract(nz(cn.getAppliedAmount()));
        if (remaining.signum() <= 0 || !"ISSUED".equals(cn.getStatus())) {
            throw new IllegalStateException("Credit note has no remaining unapplied balance.");
        }
        if ("CUSTOMER".equals(cn.getNoteType())) {
            SaleOrder so = saleOrderRepository.findByIdForUpdate(targetOrderId)
                    .orElseThrow(() -> new EntityNotFoundException("Sale order not found: " + targetOrderId));
            BigDecimal total = nz(so.getFinalAmount() != null ? so.getFinalAmount() : so.getTotalAmount());
            BigDecimal unpaid = total.subtract(nz(so.getAmountPaid())).max(ZERO);
            BigDecimal toApply = remaining.min(unpaid);
            if (toApply.signum() <= 0) {
                throw new IllegalArgumentException("Target sale order has zero outstanding balance.");
            }
            so.setAmountPaid(nz(so.getAmountPaid()).add(toApply));
            so.setPaymentStatus(so.getAmountPaid().compareTo(total) >= 0 ? "PAID" : "PARTIAL");
            saleOrderRepository.save(so);
            cn.setAppliedAmount(nz(cn.getAppliedAmount()).add(toApply));
            if (cn.getAppliedAmount().compareTo(cn.getAmount()) >= 0) cn.setStatus("APPLIED");
            creditNoteRepository.save(cn);
        } else {
            PurchaseOrder po = purchaseOrderRepository.findById(targetOrderId)
                    .orElseThrow(() -> new EntityNotFoundException("Purchase order not found: " + targetOrderId));
            BigDecimal unpaid = nz(po.getBalanceDue());
            BigDecimal toApply = remaining.min(unpaid);
            if (toApply.signum() <= 0) {
                throw new IllegalArgumentException("Target purchase order has zero outstanding balance.");
            }
            po.setAmountPaid(nz(po.getAmountPaid()).add(toApply));
            po.setPaymentStatus(po.getAmountPaid().compareTo(nz(po.getTotalAmount())) >= 0 ? "PAID" : "PARTIAL");
            purchaseOrderRepository.save(po);
            cn.setAppliedAmount(nz(cn.getAppliedAmount()).add(toApply));
            if (cn.getAppliedAmount().compareTo(cn.getAmount()) >= 0) cn.setStatus("APPLIED");
            creditNoteRepository.save(cn);
        }
        return toCreditNoteMap(cn);
    }

    private User currentUser() {
        var auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || auth.getName() == null) return null;
        return userRepository.findByEmail(auth.getName())
                .or(() -> userRepository.findByUsername(auth.getName()))
                .orElse(null);
    }

    private Map<String, Object> toCreditNoteMap(CreditNote c) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", c.getId());
        m.put("creditNoteNumber", c.getCreditNoteNumber());
        m.put("noteType", c.getNoteType());
        m.put("customerId", c.getCustomer() != null ? c.getCustomer().getId() : null);
        m.put("customerName", c.getCustomer() != null ? c.getCustomer().getName() : null);
        m.put("supplierId", c.getSupplier() != null ? c.getSupplier().getId() : null);
        m.put("supplierName", c.getSupplier() != null ? c.getSupplier().getCompanyName() : null);
        m.put("amount", c.getAmount());
        m.put("appliedAmount", c.getAppliedAmount());
        m.put("remainingAmount", c.getAmount().subtract(nz(c.getAppliedAmount())));
        m.put("status", c.getStatus());
        m.put("reason", c.getReason());
        m.put("journalEntryId", c.getJournalEntry() != null ? c.getJournalEntry().getId() : null);
        m.put("createdAt", c.getCreatedAt());
        return m;
    }

    private static BigDecimal nz(BigDecimal v) {
        return v == null ? ZERO : v.setScale(2, RoundingMode.HALF_UP);
    }
}
