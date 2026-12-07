package com.inventory.backend.service;

import com.inventory.backend.dto.*;
import com.inventory.backend.model.*;
import com.inventory.backend.repository.*;
import com.inventory.backend.security.CustomUserDetails;
import com.inventory.backend.tenant.BranchContext;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.security.core.context.SecurityContextHolder;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

@Service
@RequiredArgsConstructor
@Transactional
public class CrmService {
    private final CrmLeadRepository leadRepository;
    private final CrmOpportunityRepository opportunityRepository;
    private final CrmQuotationRepository quotationRepository;
    private final CrmCommissionRepository commissionRepository;
    private final CustomerRepository customerRepository;
    private final ProductRepository productRepository;
    private final UserRepository userRepository;
    private final SaleOrderRepository saleOrderRepository;
    private final BranchRepository branchRepository;
    private final SaleOrderService saleOrderService;
    private final POSContextService posContextService;
    private final AuditLogService auditLogService;

    @Transactional(readOnly = true)
    public List<CrmDTO.Lead> leads() {
        return inBranch(leadRepository.findAllByOrderByCreatedAtDesc(),
                leadRepository.findByBranch_IdOrderByCreatedAtDesc(BranchContext.getCurrentBranchId()))
                .stream().map(this::leadDto).toList();
    }

    public CrmDTO.Lead createLead(CrmDTO.LeadRequest request) {
        if (request == null || request.contactName() == null || request.contactName().isBlank()) {
            throw new IllegalArgumentException("A lead contact name is required.");
        }
        CrmLead lead = new CrmLead();
        lead.setLeadNumber("LEAD-" + UUID.randomUUID());
        lead.setContactName(request.contactName().trim());
        lead.setCompanyName(blankToNull(request.companyName()));
        lead.setEmail(blankToNull(request.email()));
        lead.setPhone(blankToNull(request.phone()));
        lead.setSource(blankToNull(request.source()));
        lead.setExpectedValue(nonNegative(request.expectedValue(), "Expected value"));
        lead.setAssignedTo(request.assignedToId() == null ? currentUser()
                : userRepository.findById(request.assignedToId())
                        .orElseThrow(() -> new IllegalArgumentException("Lead owner was not found.")));
        lead.setCustomer(request.customerId() == null ? null : requireCustomer(request.customerId()));
        lead.setBranch(selectedBranch());
        lead.setNotes(blankToNull(request.notes()));
        CrmLead saved = leadRepository.save(lead);
        audit("CRM_LEAD_CREATED", "CRM_LEAD", saved.getId(), saved.getLeadNumber());
        return leadDto(saved);
    }

    public CrmDTO.Opportunity convertLead(Long leadId, CrmDTO.OpportunityRequest request) {
        CrmLead lead = leadRepository.findById(leadId)
                .orElseThrow(() -> new IllegalArgumentException("Lead not found: id=" + leadId));
        requireSelectedBranch(lead.getBranch());
        if ("CONVERTED".equals(lead.getStatus())) {
            return opportunityRepository.findFirstByLead_IdOrderByCreatedAtDesc(lead.getId())
                    .map(this::opportunityDto)
                    .orElseThrow(() -> new IllegalStateException("Converted lead has no linked opportunity."));
        }
        if ("DISQUALIFIED".equals(lead.getStatus())) {
            throw new IllegalArgumentException("This lead cannot be converted in its current state.");
        }
        if (request == null) {
            throw new IllegalArgumentException("Opportunity details are required.");
        }
        Customer customer = lead.getCustomer();
        if (customer == null) {
            customer = customerRepository.save(Customer.builder()
                    .customerNumber("CUST-CRM-" + lead.getId())
                    .name(lead.getCompanyName() == null ? lead.getContactName() : lead.getCompanyName())
                    .phone(lead.getPhone())
                    .email(lead.getEmail())
                    .customerType(CustomerType.BUSINESS)
                    .creditLimit(BigDecimal.ZERO)
                    .build());
        }
        CrmDTO.OpportunityRequest withLead = new CrmDTO.OpportunityRequest(
                blankToNull(request.title()) == null
                        ? "Opportunity — " + lead.getContactName() : request.title(),
                lead.getId(), customer.getId(),
                request.ownerId() == null
                        ? (lead.getAssignedTo() == null ? currentUserId() : lead.getAssignedTo().getId())
                        : request.ownerId(),
                request.stage(), request.amount() == null ? lead.getExpectedValue() : request.amount(),
                request.probability(), request.commissionRate(), request.expectedCloseDate(), request.notes());
        CrmDTO.Opportunity opportunity = createOpportunity(withLead);
        lead.setCustomer(customer);
        lead.setStatus("CONVERTED");
        leadRepository.save(lead);
        return opportunity;
    }

    public CrmDTO.Lead updateLeadStatus(Long id, String status) {
        CrmLead lead = leadRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("Lead not found: id=" + id));
        requireSelectedBranch(lead.getBranch());
        String normalized = status == null ? "" : status.trim().toUpperCase(Locale.ROOT);
        if (!List.of("NEW", "QUALIFIED", "DISQUALIFIED").contains(normalized)) {
            throw new IllegalArgumentException("Lead status must be NEW, QUALIFIED, or DISQUALIFIED.");
        }
        if ("CONVERTED".equals(lead.getStatus())) {
            throw new IllegalArgumentException("A converted lead cannot be moved back to the lead pipeline.");
        }
        lead.setStatus(normalized);
        CrmLead saved = leadRepository.save(lead);
        audit("CRM_LEAD_STATUS_CHANGED", "CRM_LEAD", saved.getId(), normalized);
        return leadDto(saved);
    }

    @Transactional(readOnly = true)
    public List<CrmDTO.Opportunity> opportunities() {
        return inBranch(opportunityRepository.findAllByOrderByCreatedAtDesc(),
                opportunityRepository.findByBranch_IdOrderByCreatedAtDesc(BranchContext.getCurrentBranchId()))
                .stream().map(this::opportunityDto).toList();
    }

    public CrmDTO.Opportunity createOpportunity(CrmDTO.OpportunityRequest request) {
        if (request == null || request.title() == null || request.title().isBlank()) {
            throw new IllegalArgumentException("An opportunity title is required.");
        }
        CrmOpportunity opportunity = new CrmOpportunity();
        opportunity.setOpportunityNumber("OPP-" + UUID.randomUUID());
        opportunity.setTitle(request.title().trim());
        opportunity.setLead(request.leadId() == null ? null : requireLead(request.leadId()));
        opportunity.setCustomer(request.customerId() == null ? null : requireCustomer(request.customerId()));
        opportunity.setOwner(request.ownerId() == null ? currentUser()
                : userRepository.findById(request.ownerId())
                        .orElseThrow(() -> new IllegalArgumentException("Opportunity owner was not found.")));
        opportunity.setBranch(selectedBranch());
        opportunity.setStage(normalizeStage(request.stage()));
        opportunity.setAmount(nonNegative(request.amount(), "Opportunity amount"));
        opportunity.setProbability(percent(request.probability(), "Opportunity probability"));
        opportunity.setCommissionRate(percent(request.commissionRate(), "Commission rate"));
        opportunity.setExpectedCloseDate(request.expectedCloseDate());
        opportunity.setNotes(blankToNull(request.notes()));
        CrmOpportunity saved = opportunityRepository.save(opportunity);
        audit("CRM_OPPORTUNITY_CREATED", "CRM_OPPORTUNITY", saved.getId(), saved.getOpportunityNumber());
        return opportunityDto(saved);
    }

    public CrmDTO.Opportunity updateOpportunity(Long id, CrmDTO.OpportunityRequest request) {
        CrmOpportunity opportunity = opportunityRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("Opportunity not found: id=" + id));
        requireSelectedBranch(opportunity.getBranch());
        if (request == null) throw new IllegalArgumentException("Opportunity updates are required.");
        if (request.title() != null && !request.title().isBlank()) opportunity.setTitle(request.title().trim());
        if (request.stage() != null) opportunity.setStage(normalizeStage(request.stage()));
        if (request.amount() != null) opportunity.setAmount(nonNegative(request.amount(), "Opportunity amount"));
        if (request.probability() != null)
            opportunity.setProbability(percent(request.probability(), "Opportunity probability"));
        if (request.commissionRate() != null)
            opportunity.setCommissionRate(percent(request.commissionRate(), "Commission rate"));
        if (request.expectedCloseDate() != null) opportunity.setExpectedCloseDate(request.expectedCloseDate());
        if (request.notes() != null) opportunity.setNotes(blankToNull(request.notes()));
        CrmOpportunity saved = opportunityRepository.save(opportunity);
        audit("CRM_OPPORTUNITY_UPDATED", "CRM_OPPORTUNITY", saved.getId(), saved.getStage());
        return opportunityDto(saved);
    }

    @Transactional(readOnly = true)
    public List<CrmDTO.Quotation> quotations() {
        return inBranch(quotationRepository.findAllByOrderByCreatedAtDesc(),
                quotationRepository.findByBranch_IdOrderByCreatedAtDesc(BranchContext.getCurrentBranchId()))
                .stream().map(this::quotationDto).toList();
    }

    public CrmDTO.Quotation createQuotation(CrmDTO.QuotationRequest request) {
        if (request == null || request.opportunityId() == null || request.items() == null
                || request.items().isEmpty()) {
            throw new IllegalArgumentException("An opportunity and at least one quotation line are required.");
        }
        CrmOpportunity opportunity = requireOpportunity(request.opportunityId());
        requireSelectedBranch(opportunity.getBranch());
        if (request.validUntil() != null && request.validUntil().isBefore(LocalDate.now())) {
            throw new IllegalArgumentException("A quotation validity date cannot be in the past.");
        }
        if ("LOST".equals(opportunity.getStage())) {
            throw new IllegalArgumentException("A lost opportunity cannot be quoted.");
        }
        Customer customer = request.customerId() == null
                ? opportunity.getCustomer() : requireCustomer(request.customerId());
        if (customer == null) throw new IllegalArgumentException("Link a customer before creating a quotation.");
        if (opportunity.getCustomer() != null && !opportunity.getCustomer().getId().equals(customer.getId())) {
            throw new IllegalArgumentException("Quotation customer must match the opportunity customer.");
        }
        CrmQuotation quotation = new CrmQuotation();
        quotation.setQuoteNumber("QUO-" + UUID.randomUUID());
        quotation.setOpportunity(opportunity);
        quotation.setCustomer(customer);
        quotation.setBranch(selectedBranch());
        quotation.setCreatedBy(currentUser());
        quotation.setValidUntil(request.validUntil());
        BigDecimal subtotal = BigDecimal.ZERO;
        for (CrmDTO.QuoteLineRequest line : request.items()) {
            if (line == null || line.productId() == null || line.quantity() == null
                    || line.quantity() <= 0 || line.unitPrice() == null
                    || line.unitPrice().signum() <= 0) {
                throw new IllegalArgumentException("Each quotation line needs a product, positive quantity, and positive unit price.");
            }
            Product product = productRepository.findById(line.productId())
                    .orElseThrow(() -> new IllegalArgumentException("Quotation product was not found."));
            if (!product.isActive()) throw new IllegalArgumentException("Inactive products cannot be quoted.");
            CrmQuotationItem item = new CrmQuotationItem();
            item.setQuotation(quotation);
            item.setProduct(product);
            item.setQuantity(line.quantity());
            item.setUnitPrice(line.unitPrice().setScale(2, RoundingMode.HALF_UP));
            item.setLineTotal(item.getUnitPrice().multiply(BigDecimal.valueOf(item.getQuantity())));
            quotation.getItems().add(item);
            subtotal = subtotal.add(item.getLineTotal());
        }
        BigDecimal discount = nonNegative(request.discount(), "Quotation discount");
        if (discount.compareTo(subtotal) > 0) {
            throw new IllegalArgumentException("Quotation discount cannot exceed the line subtotal.");
        }
        BigDecimal taxable = subtotal.subtract(discount);
        POSContextService.POSContext context = posContextService.resolve();
        BigDecimal tax = context.taxEnabled()
                ? taxable.multiply(context.taxRate()).setScale(2, RoundingMode.HALF_UP)
                : BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
        if (request.tax() != null && request.tax().compareTo(tax) != 0) {
            throw new IllegalArgumentException("The quotation tax amount changed. Refresh the quote and retry.");
        }
        quotation.setSubtotal(subtotal.setScale(2, RoundingMode.HALF_UP));
        quotation.setDiscount(discount.setScale(2, RoundingMode.HALF_UP));
        quotation.setTax(tax);
        quotation.setTotal(taxable.add(tax).setScale(2, RoundingMode.HALF_UP));
        CrmQuotation saved = quotationRepository.save(quotation);
        audit("CRM_QUOTATION_CREATED", "CRM_QUOTATION", saved.getId(), saved.getQuoteNumber());
        return quotationDto(saved);
    }

    public CrmDTO.Quotation updateQuotationStatus(Long id, String status) {
        CrmQuotation quotation = requireQuotation(id);
        requireSelectedBranch(quotation.getBranch());
        String normalized = status == null ? "" : status.trim().toUpperCase(Locale.ROOT);
        if (!List.of("SENT", "ACCEPTED", "REJECTED").contains(normalized)
                || "CONVERTED".equals(quotation.getStatus())) {
            throw new IllegalArgumentException("Quotation status must be SENT, ACCEPTED, or REJECTED before conversion.");
        }
        if ("ACCEPTED".equals(normalized) && quotation.getValidUntil() != null
                && quotation.getValidUntil().isBefore(LocalDate.now())) {
            throw new IllegalArgumentException("An expired quotation cannot be accepted.");
        }
        quotation.setStatus(normalized);
        CrmQuotation saved = quotationRepository.save(quotation);
        audit("CRM_QUOTATION_STATUS_CHANGED", "CRM_QUOTATION", saved.getId(), normalized);
        return quotationDto(saved);
    }

    public CrmDTO.Quotation convertQuotation(Long id) {
        CrmQuotation quotation = requireQuotation(id);
        requireSelectedBranch(quotation.getBranch());
        if ("CONVERTED".equals(quotation.getStatus()) && quotation.getSaleOrder() != null) {
            return quotationDto(quotation);
        }
        if (!"ACCEPTED".equals(quotation.getStatus())) {
            throw new IllegalArgumentException("Only an accepted quotation can be converted to a sale.");
        }
        if (quotation.getValidUntil() != null && quotation.getValidUntil().isBefore(LocalDate.now())) {
            throw new IllegalArgumentException("An expired quotation cannot be converted.");
        }

        CreateSaleOrderRequest saleRequest = new CreateSaleOrderRequest();
        saleRequest.setCustomerId(quotation.getCustomer().getId());
        saleRequest.setCustomerName(quotation.getCustomer().getName());
        saleRequest.setDiscount(quotation.getDiscount());
        saleRequest.setTax(quotation.getTax());
        saleRequest.setPaymentStatus("UNPAID");
        saleRequest.setPaymentMethod("BANK_TRANSFER");
        saleRequest.setIdempotencyKey("CRM-QUOTE-" + quotation.getId());
        saleRequest.setItems(quotation.getItems().stream().map(item -> {
            CreateSaleOrderItem line = new CreateSaleOrderItem();
            line.setProductId(item.getProduct().getId());
            line.setQuantity(item.getQuantity());
            line.setUnitPrice(item.getUnitPrice());
            return line;
        }).toList());
        SaleOrderDTO saleResult = saleOrderService.createSale(saleRequest);
        SaleOrder sale = saleOrderRepository.findById(saleResult.getId())
                .orElseThrow(() -> new IllegalStateException("Converted sale could not be loaded."));
        quotation.setSaleOrder(sale);
        quotation.setStatus("CONVERTED");
        CrmQuotation saved = quotationRepository.save(quotation);

        CrmOpportunity opportunity = quotation.getOpportunity();
        opportunity.setStage("WON");
        opportunityRepository.save(opportunity);
        if (opportunity.getOwner() != null && !commissionRepository.existsBySaleOrder_Id(sale.getId())) {
            CrmCommission commission = new CrmCommission();
            commission.setOpportunity(opportunity);
            commission.setSaleOrder(sale);
            commission.setOwner(opportunity.getOwner());
            commission.setBranch(sale.getBranch());
            commission.setRate(opportunity.getCommissionRate());
            BigDecimal saleBase = sale.getTotalAmount().subtract(
                    sale.getDiscount() == null ? BigDecimal.ZERO : sale.getDiscount()).max(BigDecimal.ZERO);
            commission.setSaleAmount(saleBase);
            commission.setCommissionAmount(saleBase.multiply(opportunity.getCommissionRate())
                    .divide(new BigDecimal("100"), 2, RoundingMode.HALF_UP));
            commissionRepository.save(commission);
        }
        audit("CRM_QUOTATION_CONVERTED", "CRM_QUOTATION", saved.getId(), sale.getOrderNumber());
        return quotationDto(saved);
    }

    @Transactional(readOnly = true)
    public List<CrmDTO.Commission> commissions() {
        return inBranch(commissionRepository.findAllByOrderByCreatedAtDesc(),
                commissionRepository.findByBranch_IdOrderByCreatedAtDesc(BranchContext.getCurrentBranchId()))
                .stream().map(this::commissionDto).toList();
    }

    public CrmDTO.Commission recordCommissionPayout(Long id, String payoutReference) {
        if (payoutReference == null || payoutReference.isBlank()) {
            throw new IllegalArgumentException("A payout reference is required to record a manual commission payout.");
        }
        CrmCommission commission = commissionRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("Commission not found: id=" + id));
        requireSelectedBranch(commission.getBranch());
        if ("PAID".equals(commission.getStatus())
                && payoutReference.trim().equals(commission.getPayoutReference())) {
            return commissionDto(commission);
        }
        if (!"EARNED".equals(commission.getStatus())) {
            throw new IllegalArgumentException("Only an earned commission can be marked paid.");
        }
        commission.setStatus("PAID");
        commission.setPayoutReference(payoutReference.trim());
        commission.setPaidAt(LocalDateTime.now());
        CrmCommission saved = commissionRepository.save(commission);
        audit("CRM_COMMISSION_PAID", "CRM_COMMISSION", saved.getId(), saved.getPayoutReference());
        return commissionDto(saved);
    }

    private CrmDTO.Lead leadDto(CrmLead lead) {
        return new CrmDTO.Lead(lead.getId(), lead.getLeadNumber(), lead.getContactName(),
                lead.getCompanyName(), lead.getEmail(), lead.getPhone(), lead.getSource(),
                lead.getStatus(), lead.getExpectedValue(),
                lead.getAssignedTo() == null ? null : lead.getAssignedTo().getId(),
                lead.getAssignedTo() == null ? null : lead.getAssignedTo().getFullName(),
                lead.getCustomer() == null ? null : lead.getCustomer().getId(),
                lead.getCustomer() == null ? null : lead.getCustomer().getName(),
                lead.getNotes(), lead.getCreatedAt());
    }

    private CrmDTO.Opportunity opportunityDto(CrmOpportunity opportunity) {
        return new CrmDTO.Opportunity(opportunity.getId(), opportunity.getOpportunityNumber(),
                opportunity.getTitle(), opportunity.getLead() == null ? null : opportunity.getLead().getId(),
                opportunity.getCustomer() == null ? null : opportunity.getCustomer().getId(),
                opportunity.getCustomer() == null ? null : opportunity.getCustomer().getName(),
                opportunity.getOwner() == null ? null : opportunity.getOwner().getId(),
                opportunity.getOwner() == null ? null : opportunity.getOwner().getFullName(),
                opportunity.getStage(), opportunity.getAmount(), opportunity.getProbability(),
                opportunity.getCommissionRate(), opportunity.getExpectedCloseDate(),
                opportunity.getNotes(), opportunity.getCreatedAt());
    }

    private CrmDTO.Quotation quotationDto(CrmQuotation quotation) {
        return new CrmDTO.Quotation(quotation.getId(), quotation.getQuoteNumber(),
                quotation.getOpportunity().getId(), quotation.getOpportunity().getTitle(),
                quotation.getCustomer().getId(), quotation.getCustomer().getName(),
                quotation.getStatus(), quotation.getValidUntil(), quotation.getSubtotal(),
                quotation.getDiscount(), quotation.getTax(), quotation.getTotal(),
                quotation.getSaleOrder() == null ? null : quotation.getSaleOrder().getId(),
                quotation.getSaleOrder() == null ? null : quotation.getSaleOrder().getOrderNumber(),
                quotation.getItems().stream().map(item -> new CrmDTO.QuotationItem(
                        item.getId(), item.getProduct().getId(), item.getProduct().getName(),
                        item.getProduct().getSku(), item.getQuantity(), item.getUnitPrice(),
                        item.getLineTotal())).toList(), quotation.getCreatedAt());
    }

    private CrmDTO.Commission commissionDto(CrmCommission commission) {
        return new CrmDTO.Commission(commission.getId(),
                commission.getOpportunity().getId(), commission.getOpportunity().getTitle(),
                commission.getSaleOrder().getId(), commission.getSaleOrder().getOrderNumber(),
                commission.getOwner().getId(), commission.getOwner().getFullName(),
                commission.getRate(), commission.getSaleAmount(),
                commission.getCommissionAmount(), commission.getStatus(),
                commission.getPayoutReference(), commission.getPaidAt(), commission.getCreatedAt());
    }

    private CrmLead requireLead(Long id) {
        CrmLead lead = leadRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("Lead not found: id=" + id));
        requireSelectedBranch(lead.getBranch());
        return lead;
    }

    private CrmOpportunity requireOpportunity(Long id) {
        CrmOpportunity opportunity = opportunityRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("Opportunity not found: id=" + id));
        requireSelectedBranch(opportunity.getBranch());
        return opportunity;
    }

    private CrmQuotation requireQuotation(Long id) {
        return quotationRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("Quotation not found: id=" + id));
    }

    private Customer requireCustomer(Long id) {
        return customerRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("Customer not found: id=" + id));
    }

    private Branch selectedBranch() {
        String id = BranchContext.getCurrentBranchId();
        return id == null ? null : branchRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("Selected branch was not found."));
    }

    private void requireSelectedBranch(Branch branch) {
        String id = BranchContext.getCurrentBranchId();
        if (id != null && (branch == null || !id.equals(branch.getId()))) {
            throw new IllegalArgumentException("Record is not available in the selected branch.");
        }
    }

    private static <T> List<T> inBranch(List<T> all, List<T> selected) {
        return BranchContext.getCurrentBranchId() == null ? all : selected;
    }

    private User currentUser() {
        var authentication = SecurityContextHolder.getContext().getAuthentication();
        return authentication != null && authentication.getPrincipal() instanceof CustomUserDetails details
                ? details.getUser() : null;
    }

    private Long currentUserId() {
        User user = currentUser();
        return user == null ? null : user.getId();
    }

    private void audit(String action, String entity, Long id, String detail) {
        User actor = currentUser();
        auditLogService.log(actor == null ? null : actor.getId(),
                actor == null ? "system" : actor.getUsername(),
                action, entity, String.valueOf(id), detail);
    }

    private static BigDecimal nonNegative(BigDecimal value, String name) {
        BigDecimal amount = value == null ? BigDecimal.ZERO : value;
        if (amount.signum() < 0) throw new IllegalArgumentException(name + " cannot be negative.");
        return amount.setScale(2, RoundingMode.HALF_UP);
    }

    private static BigDecimal percent(BigDecimal value, String name) {
        BigDecimal amount = value == null ? BigDecimal.ZERO : value;
        if (amount.signum() < 0 || amount.compareTo(new BigDecimal("100")) > 0) {
            throw new IllegalArgumentException(name + " must be between 0 and 100.");
        }
        return amount.setScale(2, RoundingMode.HALF_UP);
    }

    private static String normalizeStage(String value) {
        String stage = value == null || value.isBlank()
                ? "QUALIFICATION" : value.trim().toUpperCase(Locale.ROOT);
        if (!List.of("QUALIFICATION", "PROPOSAL", "NEGOTIATION", "WON", "LOST").contains(stage)) {
            throw new IllegalArgumentException("Opportunity stage is invalid.");
        }
        return stage;
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}
