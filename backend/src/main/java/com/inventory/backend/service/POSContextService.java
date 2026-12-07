package com.inventory.backend.service;

import com.inventory.backend.dto.POSContextDTO;
import com.inventory.backend.exception.BusinessRuleViolationException;
import com.inventory.backend.model.Branch;
import com.inventory.backend.model.Organization;
import com.inventory.backend.model.User;
import com.inventory.backend.model.UserStatus;
import com.inventory.backend.model.Warehouse;
import com.inventory.backend.repository.BranchRepository;
import com.inventory.backend.repository.OrganizationRepository;
import com.inventory.backend.repository.TaxRuleRepository;
import com.inventory.backend.repository.UserRepository;
import com.inventory.backend.repository.WarehouseRepository;
import com.inventory.backend.security.CustomUserDetails;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.AuthenticationCredentialsNotFoundException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Backend-owned POS context resolution.
 *
 * <p>The browser never chooses its own organization, branch, warehouse or
 * cashier. Everything security-sensitive is re-derived here from the validated
 * {@link org.springframework.security.core.context.SecurityContext}. A branch
 * or warehouse id supplied by the caller is only ever <em>checked</em> against
 * this resolution, never trusted.
 */
@Service
@RequiredArgsConstructor
public class POSContextService {

    public static final String SALE_CREATE = "SALE_CREATE";
    public static final String SALE_UPDATE = "SALE_UPDATE";
    public static final String SALES_REPORT_VIEW = "SALES_REPORT_VIEW";
    public static final String REPORT_VIEW = "REPORT_VIEW";
    public static final String WAREHOUSE_MANAGE = "WAREHOUSE_MANAGE";
    public static final String BRANCH_MANAGE = "BRANCH_MANAGE";
    public static final String PRICE_CHANGE_APPROVE = "PRICE_CHANGE_APPROVE";

    public static final String WALK_IN_CUSTOMER_NUMBER = "WALK-IN";
    public static final String WALK_IN_CUSTOMER_NAME = "Walk-in Customer";

    private static final String VAT_STANDARD_CODE = "VAT_STANDARD";
    private static final BigDecimal DEFAULT_VAT_RATE = new BigDecimal("0.15");
    private static final List<String> PAYMENT_METHODS = List.of("CASH", "BANK", "CHAPA");

    private final OrganizationRepository organizationRepository;
    private final BranchRepository branchRepository;
    private final WarehouseRepository warehouseRepository;
    private final TaxRuleRepository taxRuleRepository;
    private final UserRepository userRepository;

    /** Maximum order/line discount a cashier may apply without price-change approval. */
    @Value("${app.pos.max-discount-percent:15}")
    private BigDecimal maxDiscountPercent;

    public BigDecimal maxDiscountPercent() {
        return maxDiscountPercent != null ? maxDiscountPercent : new BigDecimal("15");
    }

    /** Resolved POS context for the current authenticated cashier. */
    public record POSContext(
            User user,
            Organization organization,
            Branch branch,
            Warehouse warehouse,
            List<String> permissions,
            BigDecimal taxRate,
            boolean taxEnabled,
            String currency,
            boolean canSell,
            boolean canDiscount,
            List<String> paymentMethods
    ) {
    }

    /**
     * Resolve and validate the current authenticated selling context.
     *
     * @throws AuthenticationCredentialsNotFoundException when no authenticated user
     * @throws AccessDeniedException when the user cannot sell / is inactive / wrong org
     * @throws BusinessRuleViolationException when no active branch or no valid default warehouse
     */
    @Transactional(readOnly = true)
    public POSContext resolve() {
        User user = requireCurrentUser();

        if (user.getStatus() != UserStatus.ACTIVE || Boolean.TRUE.equals(user.getIsDeleted())) {
            throw new AccessDeniedException("Your account is not active. Contact an administrator.");
        }

        String tenantId = user.getTenantId();
        if (tenantId == null || tenantId.isBlank()) {
            throw new AccessDeniedException("Your account is not assigned to an organization.");
        }

        Organization organization = organizationRepository.findById(tenantId)
                .orElseThrow(() -> new BusinessRuleViolationException("ORGANIZATION_NOT_FOUND",
                        "Your organization could not be found. Contact an administrator."));
        if (!organization.isActive()) {
            throw new AccessDeniedException("Your organization is inactive. Contact an administrator.");
        }

        List<String> permissions = currentAuthorities();
        boolean canSell = permissions.contains(SALE_CREATE)
                || (user.getRole() != null && "SUPER_ADMIN".equals(user.getRole().getName()));
        if (!canSell) {
            throw new AccessDeniedException("You do not have permission to sell (SALE_CREATE).");
        }

        Branch branch = resolveBranch(user, tenantId);
        Warehouse warehouse = resolveDefaultSellingWarehouse(branch, tenantId);

        BigDecimal taxRate = resolveTaxRate(tenantId);
        String currency = organization.getCurrency() != null && !organization.getCurrency().isBlank()
                ? organization.getCurrency() : "ETB";

        boolean canDiscount = permissions.contains(PRICE_CHANGE_APPROVE)
                || permissions.contains(SALE_UPDATE)
                || canSell; // POS cashiers may apply authorized discounts; backend re-validates limits.

        return new POSContext(user, organization, branch, warehouse, permissions,
                taxRate, taxRate != null && taxRate.signum() != 0, currency,
                canSell, canDiscount, PAYMENT_METHODS);
    }

    /** Backend-owned branch resolution. Never trusts a branch id from the caller. */
    @Transactional(readOnly = true)
    public Branch resolveBranch(User user, String tenantId) {
        Branch branch = null;
        String contextBranchId = com.inventory.backend.tenant.BranchContext.getCurrentBranchId();
        if (contextBranchId != null) {
            branch = findBranch(tenantId, contextBranchId);
        }
        if (branch == null) {
            branch = user.getBranchEntity();
        }
        if (branch == null) {
            // Fall back to a branch matching the legacy free-text branch name, without guessing.
            String legacy = trimToNull(user.getBranch());
            if (legacy != null) {
                branch = findBranchByName(tenantId, legacy);
            }
        }
        if (branch == null) {
            throw new BusinessRuleViolationException("NO_ASSIGNED_BRANCH",
                    "No active selling branch is assigned to your account. "
                            + "An administrator must assign you to a branch before you can sell.");
        }
        // Re-load fresh from the database; never trust anything on the request.
        Branch fresh = findBranch(tenantId, branch.getId());
        if (fresh == null) {
            throw new BusinessRuleViolationException("NO_ASSIGNED_BRANCH",
                    "Your assigned branch could not be found. Contact an administrator.");
        }
        if (!tenantId.equals(fresh.getTenantId())) {
            throw new AccessDeniedException("Your assigned branch belongs to a different organization.");
        }
        if (!fresh.isActive()) {
            throw new BusinessRuleViolationException("BRANCH_DISABLED",
                    "Your assigned branch is not active. Contact an administrator.");
        }
        if (!fresh.isSellingEnabled()) {
            throw new BusinessRuleViolationException("BRANCH_NOT_SELLING",
                    "Your assigned branch is not permitted to ring sales. Contact an administrator.");
        }
        return fresh;
    }

    /** Backend-owned default selling warehouse resolution for a resolved branch. */
    @Transactional(readOnly = true)
    public Warehouse resolveDefaultSellingWarehouse(Branch branch, String tenantId) {
        Warehouse warehouse = branch.getDefaultSellingWarehouse();
        Long warehouseId = warehouse != null ? warehouse.getId() : null;

        Warehouse resolved;
        if (warehouseId == null) {
            throw new BusinessRuleViolationException("NO_DEFAULT_SELLING_WAREHOUSE",
                    "Branch '" + branch.getName() + "' has no configured default selling warehouse. "
                            + "An authorized administrator must configure one before sales can be recorded.");
        }
        resolved = warehouseRepository.findById(warehouseId)
                .orElseThrow(() -> new BusinessRuleViolationException("NO_DEFAULT_SELLING_WAREHOUSE",
                        "The configured default selling warehouse for branch '" + branch.getName()
                                + "' no longer exists. An authorized administrator must configure a valid one."));

        if (!branch.getId().equals(resolved.getBranch() != null ? resolved.getBranch().getId() : null)) {
            throw new BusinessRuleViolationException("WAREHOUSE_BRANCH_MISMATCH",
                    "The default selling warehouse does not belong to your branch. Contact an administrator.");
        }
        if (!tenantId.equals(resolved.getTenantId())) {
            throw new AccessDeniedException("The default selling warehouse belongs to a different organization.");
        }
        if (!resolved.isActive()) {
            throw new BusinessRuleViolationException("WAREHOUSE_DISABLED",
                    "The default selling warehouse '" + resolved.getName() + "' is not active. Contact an administrator.");
        }
        if (resolved.isDeleted()) {
            throw new BusinessRuleViolationException("WAREHOUSE_DISABLED",
                    "The default selling warehouse '" + resolved.getName() + "' has been removed. Contact an administrator.");
        }
        if (!resolved.isSellingEnabled()) {
            throw new BusinessRuleViolationException("WAREHOUSE_NOT_SELLING",
                    "The default selling warehouse '" + resolved.getName() + "' is not permitted for sales. Contact an administrator.");
        }
        return resolved;
    }

    /** The current authenticated user, or fail. */
    public User requireCurrentUser() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !authentication.isAuthenticated()
                || authentication.getPrincipal() == null
                || "anonymousUser".equals(authentication.getPrincipal())) {
            throw new AuthenticationCredentialsNotFoundException("Authentication is required.");
        }
        if (authentication.getPrincipal() instanceof CustomUserDetails details) {
            User user = details.getUser();
            if (user != null && user.getId() != null) {
                return userRepository.findById(user.getId()).orElse(user);
            }
        }
        throw new AuthenticationCredentialsNotFoundException("Authenticated user could not be resolved.");
    }

    /** POS context DTO for the authenticated cashier. */
    @Transactional(readOnly = true)
    public POSContextDTO resolveDTO() {
        POSContext ctx = resolve();
        User user = ctx.user();
        Branch branch = ctx.branch();
        Warehouse warehouse = ctx.warehouse();
        Organization org = ctx.organization();

        String displayName = displayName(user);
        boolean canSell = ctx.canSell();

        return new POSContextDTO(
                new POSContextDTO.NamedRef(org.getTenantId(), org.getName()),
                new POSContextDTO.NamedRef(branch.getId(), branch.getName()),
                new POSContextDTO.NamedRef(String.valueOf(warehouse.getId()), warehouse.getName()),
                new POSContextDTO.CashierDTO(user.getId(), user.getUsername(), displayName, user.getEmail()),
                new ArrayList<>(ctx.permissions()),
                canSell,
                ctx.canDiscount(),
                ctx.currency(),
                ctx.taxRate(),
                ctx.taxEnabled(),
                new ArrayList<>(ctx.paymentMethods()),
                WALK_IN_CUSTOMER_NAME,
                new POSContextDTO.PosConfig(true, true, maxDiscountPercent())
        );
    }

    // ------------------------------------------------------------------

    private BigDecimal resolveTaxRate(String tenantId) {
        try {
            return taxRuleRepository.findEffective(VAT_STANDARD_CODE, LocalDate.now()).stream()
                    .filter(r -> r.isActive())
                    .findFirst()
                    .map(r -> r.getRate())
                    .orElse(DEFAULT_VAT_RATE);
        } catch (Exception ex) {
            return DEFAULT_VAT_RATE;
        }
    }

    private List<String> currentAuthorities() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        List<String> out = new ArrayList<>();
        if (authentication != null && authentication.getAuthorities() != null) {
            for (GrantedAuthority granted : authentication.getAuthorities()) {
                if (granted != null && granted.getAuthority() != null) {
                    out.add(granted.getAuthority());
                }
            }
        }
        out.sort(Comparator.naturalOrder());
        return out;
    }

    private Branch findBranch(String tenantId, String branchId) {
        return branchRepository.findById(branchId)
                .filter(b -> tenantId.equals(b.getTenantId()))
                .orElse(null);
    }

    private Branch findBranchByName(String tenantId, String name) {
        String needle = name.trim().toLowerCase(java.util.Locale.ROOT);
        for (Branch b : branchRepository.findByTenantIdOrderByNameAscCodeAsc(tenantId)) {
            if (tenantId.equals(b.getTenantId())
                    && (needle.equalsIgnoreCase(b.getName()) || needle.equalsIgnoreCase(b.getCode()))) {
                return b;
            }
        }
        return null;
    }

    private static String trimToNull(String value) {
        if (value == null || value.trim().isEmpty()) return null;
        return value.trim();
    }

    private static String displayName(User user) {
        String first = user.getFirstName() == null ? "" : user.getFirstName().trim();
        String last = user.getLastName() == null ? "" : user.getLastName().trim();
        String full = (first + " " + last).trim();
        if (!full.isEmpty() && !full.equals("null")) return full;
        return user.getUsername();
    }
}
