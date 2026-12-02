package com.inventory.backend.service;

import com.inventory.backend.dto.*;
import com.inventory.backend.model.*;
import com.inventory.backend.repository.*;
import com.inventory.backend.security.RoleGrantPolicy;
import com.inventory.backend.security.RolePermissionCatalog;
import jakarta.persistence.EntityNotFoundException;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.*;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import com.inventory.backend.tenant.TenantContext;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.util.StringUtils;
import java.time.LocalDateTime;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Transactional
public class UserService {
    private final UserRepository userRepo;
    private final RoleRepository roleRepo;
    private final BranchRepository branchRepo;
    private final PermissionRepository permissionRepo;
    private final PasswordEncoder passwordEncoder;
    private final AuditLogService auditLogService;
    private final RoleGrantPolicy roleGrantPolicy;
    private final JdbcTemplate jdbcTemplate;

    public Page<UserDTO> listUsers(String search, Pageable pageable) {
        return listStaff(search, null, null, null, null, null, pageable);
    }

    public Page<UserDTO> listStaff(String search, String role, String department, String branch,
                                   String warehouse, String status, Pageable pageable) {
        return userRepo.findStaff(
                clean(search),
                clean(role),
                clean(department),
                clean(branch),
                clean(warehouse),
                parseStatus(status),
                pageable
        ).map(this::toDTO);
    }

    public StaffStatsDTO getStaffStats() {
        return StaffStatsDTO.builder()
                .totalStaff(userRepo.countByIsDeletedFalse())
                .activeStaff(userRepo.countByIsDeletedFalseAndStatus(UserStatus.ACTIVE))
                .inactiveStaff(userRepo.countByIsDeletedFalseAndStatus(UserStatus.INACTIVE))
                .managers(userRepo.countByIsDeletedFalseAndRoleName("MANAGER"))
                .supervisors(userRepo.countByIsDeletedFalseAndRoleName("SUPERVISOR"))
                .cashiers(userRepo.countByIsDeletedFalseAndRoleName("CASHIER"))
                .inventoryStaff(
                        userRepo.countByIsDeletedFalseAndRoleName("INVENTORY_STAFF")
                                + userRepo.countByIsDeletedFalseAndRoleName("STOREKEEPER"))
                .build();
    }

    public UserDTO getUser(Long id) {
        return toDTO(findById(id));
    }

    /**
     * The roles the calling user may hand out, for populating the staff form.
     *
     * <p>Derived from {@link RolePermissionCatalog} so the UI can never offer a
     * role the API would refuse. It is a convenience, not a control: the service
     * layer re-checks on every write.
     */
    public List<String> assignableRoles(User actor) {
        return List.copyOf(RolePermissionCatalog.assignableRoles(actorRoleName(actor)));
    }

    /**
     * Public self-registration. Always creates a {@code CASHIER} and nothing else.
 *
     * <p>Deliberately separate from {@link #createUser}: there is no caller, so
     * the role-grant policy cannot be consulted, and the only safe answer is to
     * refuse to accept a role from an anonymous request at all. The role is fixed
 * *here* rather than read from the request body, so this endpoint can never be
     * used to obtain a Manager, Super Admin or any other elevated role.
     *
     * <p>No audit entry is written either — there is no actor to attribute it to.
     * The row itself records the origin, and {@code passwordResetRequired} is set
     * so a human completes the account before it is useful.
     */
    public UserDTO registerSelfServiceUser(CreateUserRequest req) {
        req.setRoleName(RolePermissionCatalog.CASHIER);
        return createUser(req, null, false);
    }

    /**
     * Every mutating method takes the acting {@code User}.
     *
     * <p>There used to be convenience overloads without it ({@code createUser(req)},
     * {@code updateUser(id, req)}, {@code activateUser(id)},
     * {@code changeRole(id, role)}). They are gone on purpose: an overload that
     * drops the caller cannot apply the role-grant policy or write an audit entry,
     * so leaving them in place would mean the anti-escalation rule could be
     * bypassed by calling a different method.
     */
    public UserDTO createUser(CreateUserRequest req, User actor) {
        return createUser(req, actor, true);
    }

    private UserDTO createUser(CreateUserRequest req, User actor, boolean enforceRolePolicy) {
        String username = StringUtils.hasText(req.getUsername()) ? req.getUsername().trim() : req.getEmail().trim();
        if (userRepo.existsByUsername(username))
            throw new IllegalArgumentException("Username already exists");
        if (userRepo.existsByEmail(req.getEmail()))
            throw new IllegalArgumentException("Email address is already registered.");
        if (StringUtils.hasText(req.getEmployeeId()) && userRepo.existsByEmployeeId(req.getEmployeeId()))
            throw new IllegalArgumentException("Employee ID already exists.");
        String requestedRole = normalizeRole(req.getRoleName());
        if (enforceRolePolicy) {
            // Hiding MANAGER from a Manager's dropdown is not a control: the request
            // body is attacker-controlled, so the rule is enforced here. Denied as
            // access-denied so the API answers 403, consistent with a missing authority.
            roleGrantPolicy.requireAssignable(actorRoleName(actor), requestedRole);
        }
        Role role = roleRepo.findByName(requestedRole)
                .orElseThrow(() -> new IllegalArgumentException("Role not found: " + req.getRoleName()));
        Branch assignedBranch = resolveBranchEntity(req.getBranchId());
        String branchLabel = assignedBranch != null ? assignedBranch.getName() : req.getBranch();
        User user = User.builder()
                .tenantId(TenantContext.getCurrentTenantId())
                .username(username)
                .firstName(req.getFirstName())
                .lastName(req.getLastName())
                .email(req.getEmail())
                .phone(req.getPhone())
                .gender(req.getGender())
                .dateOfBirth(req.getDateOfBirth())
                .address(req.getAddress())
                .profilePhotoUrl(req.getProfilePhotoUrl())
                .employeeId(req.getEmployeeId())
                .jobTitle(req.getJobTitle())
                .department(req.getDepartment())
                .branchEntity(assignedBranch)
                .branch(branchLabel)
                .warehouse(req.getWarehouse())
                .dateJoined(req.getDateJoined())
                .passwordHash(passwordEncoder.encode(req.getPassword()))
                .passwordResetRequired(true)
                .role(role)
                .status(parseStatus(req.getStatus()) == null ? UserStatus.ACTIVE : parseStatus(req.getStatus()))
                .build();
        User saved = userRepo.save(user);
        log(actor, "STAFF_CREATED", saved, "Created staff member " + saved.getEmployeeId());
        return toDTO(saved);
    }

    public UserDTO updateUser(Long id, UpdateUserRequest req, User actor) {
        User user = findById(id);
        String previousRole = user.getRole() != null ? user.getRole().getName() : null;
        // Same policy as creation: a role change is only allowed when the caller
        // could have created the account with that role. This is what stops a
        // Manager promoting an existing Cashier to Manager.
        roleGrantPolicy.requireManageableTarget(actorRoleName(actor), previousRole);
        if (req.getRoleName() != null) {
            roleGrantPolicy.requireChangeAllowed(actorRoleName(actor), previousRole, normalizeRole(req.getRoleName()));
        }
        if (req.getEmail() != null && userRepo.existsByEmailAndIdNot(req.getEmail(), id))
            throw new IllegalArgumentException("Email address is already registered.");
        if (req.getEmployeeId() != null && userRepo.existsByEmployeeIdAndIdNot(req.getEmployeeId(), id))
            throw new IllegalArgumentException("Employee ID already exists.");
        if (req.getFirstName() != null) user.setFirstName(req.getFirstName());
        if (req.getLastName() != null) user.setLastName(req.getLastName());
        if (req.getEmail() != null) user.setEmail(req.getEmail());
        if (req.getPhone() != null) user.setPhone(req.getPhone());
        if (req.getGender() != null) user.setGender(req.getGender());
        if (req.getDateOfBirth() != null) user.setDateOfBirth(req.getDateOfBirth());
        if (req.getAddress() != null) user.setAddress(req.getAddress());
        if (req.getProfilePhotoUrl() != null) user.setProfilePhotoUrl(req.getProfilePhotoUrl());
        if (req.getEmployeeId() != null) user.setEmployeeId(req.getEmployeeId());
        if (req.getJobTitle() != null) user.setJobTitle(req.getJobTitle());
        if (req.getDepartment() != null) user.setDepartment(req.getDepartment());
        String previousBranch = user.getBranchEntity() != null ? user.getBranchEntity().getId() : user.getBranch();
        if (req.getBranchId() != null) {
            Branch assignedBranch = resolveBranchEntity(req.getBranchId());
            user.setBranchEntity(assignedBranch);
            user.setBranch(assignedBranch != null ? assignedBranch.getName() : req.getBranch());
        } else if (req.getBranch() != null) {
            user.setBranch(req.getBranch());
        }
        if (req.getWarehouse() != null) user.setWarehouse(req.getWarehouse());
        if (req.getDateJoined() != null) user.setDateJoined(req.getDateJoined());
        if (req.getStatus() != null) user.setStatus(requireStatus(req.getStatus()));
        if (req.getRoleName() != null) {
            String normalized = normalizeRole(req.getRoleName());
            Role role = roleRepo.findByName(normalized)
                    .orElseThrow(() -> new IllegalArgumentException("Role not found"));
            if (!normalized.equals(previousRole)) {
                if (user.getGrantedPermissions() != null) user.getGrantedPermissions().clear();
                if (user.getRevokedPermissions() != null) user.getRevokedPermissions().clear();
            }
            user.setRole(role);
        }
        User saved = userRepo.save(user);
        String newRole = saved.getRole() != null ? saved.getRole().getName() : null;
        String newBranch = saved.getBranchEntity() != null ? saved.getBranchEntity().getId() : saved.getBranch();
        String action = previousRole != null && !previousRole.equals(newRole)
                ? "STAFF_ROLE_UPDATED"
                : (!java.util.Objects.equals(previousBranch, newBranch) ? "STAFF_BRANCH_UPDATED" : "STAFF_UPDATED");
        auditLogService.logChange(actor != null ? actor.getId() : null,
                actor != null ? actor.getUsername() : "system",
                action, "USER", String.valueOf(saved.getId()),
                "role=" + previousRole + ", branch=" + previousBranch,
                "role=" + newRole + ", branch=" + newBranch, "SUCCESS");
        return toDTO(saved);
    }

    public void changeStatus(Long id, UserStatus status, User actor) {
        User u = findById(id);
        roleGrantPolicy.requireManageableTarget(actorRoleName(actor), roleName(u));
        u.setStatus(status);
        userRepo.save(u);
        log(actor, status == UserStatus.ACTIVE ? "STAFF_ACTIVATED" : "STAFF_DEACTIVATED",
                u, "Changed staff status to " + status.name());
    }

    public void softDeleteUser(Long id, User actor) {
        User u = findById(id);
        if (actor != null && actor.getId().equals(u.getId())) {
            throw new IllegalArgumentException("You cannot remove your own account.");
        }
        roleGrantPolicy.requireManageableTarget(actorRoleName(actor), roleName(u));
        u.setIsDeleted(true);
        u.setDeletedAt(LocalDateTime.now());
        u.setDeletedBy(actor != null ? actor.getId() : null);
        u.setStatus(UserStatus.INACTIVE);
        userRepo.save(u);
        log(actor, "STAFF_REMOVED", u, "Soft removed staff member " + u.getEmployeeId());
    }

    public void resetPassword(Long id, String temporaryPassword, User actor) {
        if (!StringUtils.hasText(temporaryPassword) || temporaryPassword.length() < 8) {
            throw new IllegalArgumentException("Temporary password must be at least 8 characters.");
        }
        User u = findById(id);
        roleGrantPolicy.requireManageableTarget(actorRoleName(actor), roleName(u));
        u.setPasswordHash(passwordEncoder.encode(temporaryPassword));
        u.setPasswordResetRequired(true);
        userRepo.save(u);
        log(actor, "STAFF_PASSWORD_RESET", u, "Reset temporary password for " + u.getEmployeeId());
    }

    public List<String> listAllPermissions() {
        return RolePermissionCatalog.ALL_PERMISSIONS.stream().sorted().toList();
    }

    public UserDTO updatePermissions(Long id, List<String> requestedPermissions, User actor) {
        User u = findById(id);
        roleGrantPolicy.requireManageableTarget(actorRoleName(actor), roleName(u));
        if (requestedPermissions == null) {
            throw new IllegalArgumentException("Permissions list is required.");
        }

        Set<String> normalizedRequested = requestedPermissions.stream()
                .filter(StringUtils::hasText)
                .map(p -> p.trim().toUpperCase(Locale.ROOT))
                .collect(Collectors.toSet());

        for (String permName : normalizedRequested) {
            if (!RolePermissionCatalog.ALL_PERMISSIONS.contains(permName)) {
                throw new IllegalArgumentException("Unknown permission: " + permName);
            }
        }

        boolean actorIsSuperAdmin = RolePermissionCatalog.SUPER_ADMIN.equals(actorRoleName(actor));
        if (!actorIsSuperAdmin) {
            Set<String> actorPerms = actor != null
                    ? actor.getEffectivePermissions().stream().map(Permission::getName).collect(Collectors.toSet())
                    : Set.of();
            Set<String> currentTargetPerms = u.getEffectivePermissions().stream()
                    .map(Permission::getName)
                    .collect(Collectors.toSet());
            for (String permName : normalizedRequested) {
                if (!currentTargetPerms.contains(permName) && !actorPerms.contains(permName)) {
                    throw new AccessDeniedException("You cannot grant permission you do not hold: " + permName);
                }
            }
        }

        Set<String> rolePermNames = u.getRole() != null && u.getRole().getPermissions() != null
                ? u.getRole().getPermissions().stream().map(Permission::getName).collect(Collectors.toSet())
                : Set.of();

        Set<Permission> newGranted = new HashSet<>();
        for (String permName : normalizedRequested) {
            if (!rolePermNames.contains(permName)) {
                newGranted.add(resolvePermission(permName));
            }
        }

        Set<Permission> newRevoked = new HashSet<>();
        for (String rolePermName : rolePermNames) {
            if (!normalizedRequested.contains(rolePermName)) {
                newRevoked.add(resolvePermission(rolePermName));
            }
        }

        u.setGrantedPermissions(newGranted);
        u.setRevokedPermissions(newRevoked);
        User saved = userRepo.save(u);
        log(actor, "STAFF_PERMISSIONS_UPDATED", saved,
                "Updated access permissions for " + saved.getEmployeeId()
                        + " (+ " + newGranted.size() + " granted, - " + newRevoked.size() + " revoked)");
        return toDTO(saved);
    }

    public UserDTO addPermission(Long id, String permissionName, User actor) {
        if (!StringUtils.hasText(permissionName)) {
            throw new IllegalArgumentException("Permission name is required.");
        }
        User u = findById(id);
        Set<String> current = u.getEffectivePermissions().stream()
                .map(Permission::getName)
                .collect(Collectors.toSet());
        current.add(permissionName.trim().toUpperCase(Locale.ROOT));
        return updatePermissions(id, List.copyOf(current), actor);
    }

    public UserDTO removePermission(Long id, String permissionName, User actor) {
        if (!StringUtils.hasText(permissionName)) {
            throw new IllegalArgumentException("Permission name is required.");
        }
        User u = findById(id);
        String normalized = permissionName.trim().toUpperCase(Locale.ROOT);
        Set<String> current = u.getEffectivePermissions().stream()
                .map(Permission::getName)
                .collect(Collectors.toSet());
        current.remove(normalized);
        return updatePermissions(id, List.copyOf(current), actor);
    }

    public UserDTO resetPermissions(Long id, User actor) {
        User u = findById(id);
        roleGrantPolicy.requireManageableTarget(actorRoleName(actor), roleName(u));
        if (u.getGrantedPermissions() != null) u.getGrantedPermissions().clear();
        if (u.getRevokedPermissions() != null) u.getRevokedPermissions().clear();
        User saved = userRepo.save(u);
        log(actor, "STAFF_PERMISSIONS_RESET", saved, "Reset access permissions to role defaults for " + saved.getEmployeeId());
        return toDTO(saved);
    }

    private Permission resolvePermission(String permName) {
        return permissionRepo.findByName(permName)
                .orElseGet(() -> permissionRepo.save(Permission.builder().name(permName).build()));
    }

    public void updateLastLogin(User user) {
        LocalDateTime lastLogin = LocalDateTime.now();
        jdbcTemplate.update("update users set last_login_at = ? where id = ? and tenant_id = ?",
                lastLogin, user.getId(), user.getTenantId());
        user.setLastLoginAt(lastLogin);
    }

    private Branch resolveBranchEntity(String branchId) {
        if (!StringUtils.hasText(branchId)) return null;
        String tenantId = TenantContext.getCurrentTenantId();
        return branchRepo.findByIdAndTenantId(branchId.trim(), tenantId)
                .orElseThrow(() -> new EntityNotFoundException("Branch not found: " + branchId));
    }

    private User findById(Long id) {
        return userRepo.findById(id)
                .orElseThrow(() -> new EntityNotFoundException("User not found: " + id));
    }

    private UserDTO toDTO(User u) {
        Set<Permission> permissions = u.getEffectivePermissions();
        return UserDTO.builder()
                .id(u.getId()).username(u.getUsername())
                .firstName(u.getFirstName()).lastName(u.getLastName())
                .fullName(u.getFullName()).email(u.getEmail()).phone(u.getPhone())
                .gender(u.getGender()).dateOfBirth(u.getDateOfBirth()).address(u.getAddress())
                .profilePhotoUrl(u.getProfilePhotoUrl()).employeeId(u.getEmployeeId())
                .jobTitle(u.getJobTitle()).department(u.getDepartment())
                .branchId(u.getBranchEntity() != null ? u.getBranchEntity().getId() : null)
                .branch(u.getBranchEntity() != null ? u.getBranchEntity().getName() : u.getBranch())
                .warehouse(u.getWarehouse()).dateJoined(u.getDateJoined())
                .role(u.getRole() != null ? u.getRole().getName() : "UNASSIGNED")
                .permissions(permissions.stream().map(Permission::getName).sorted().collect(Collectors.toList()))
                .status(u.getStatus().name())
                .passwordResetRequired(u.getPasswordResetRequired()).isDeleted(u.getIsDeleted())
                .lastLoginAt(u.getLastLoginAt()).createdAt(u.getCreatedAt()).updatedAt(u.getUpdatedAt())
                .build();
    }

    private UserStatus parseStatus(String status) {
        if (!StringUtils.hasText(status)) return null;
        return requireStatus(status);
    }

    private UserStatus requireStatus(String status) {
        try {
            return UserStatus.valueOf(status.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            throw new IllegalArgumentException("Invalid status: " + status);
        }
    }

    private String normalizeRole(String roleName) {
        if (!StringUtils.hasText(roleName)) {
            throw new IllegalArgumentException("Role is required.");
        }
        return roleName.trim().toUpperCase(Locale.ROOT).replace(' ', '_');
    }

    private String clean(String value) {
        return StringUtils.hasText(value) ? value.trim() : null;
    }

    /**
     * The acting user's role, or {@code null} when there is no authenticated
     * caller. {@code RoleGrantPolicy} denies on a null role, so a code path that
     * forgets to pass the actor fails closed rather than defaulting to allowed.
     */
    private String actorRoleName(User actor) {
        return actor == null ? null : roleName(actor);
    }

    private String roleName(User user) {
        return user.getRole() != null ? user.getRole().getName() : null;
    }

    private void log(User actor, String action, User target, String details) {
        if (actor == null) return;
        auditLogService.log(actor.getId(), actor.getUsername(), action, "USER", String.valueOf(target.getId()), details);
    }
}
