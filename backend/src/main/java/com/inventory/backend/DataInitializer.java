package com.inventory.backend;

import com.inventory.backend.model.Category;
import com.inventory.backend.model.Permission;
import com.inventory.backend.model.Role;
import com.inventory.backend.model.User;
import com.inventory.backend.model.UserStatus;
import com.inventory.backend.model.Warehouse;
import com.inventory.backend.model.Organization;
import com.inventory.backend.model.Branch;
import com.inventory.backend.security.RolePermissionCatalog;
import com.inventory.backend.repository.CategoryRepository;
import com.inventory.backend.repository.PermissionRepository;
import com.inventory.backend.repository.RoleRepository;
import com.inventory.backend.repository.UserRepository;
import com.inventory.backend.repository.WarehouseRepository;
import com.inventory.backend.repository.OrganizationRepository;
import com.inventory.backend.repository.BranchRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.CommandLineRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

import java.util.LinkedHashSet;
import java.util.Set;
import java.util.stream.Collectors;

@Component
@RequiredArgsConstructor
@Slf4j
public class DataInitializer implements CommandLineRunner {

    private final RoleRepository roleRepository;
    private final UserRepository userRepository;
    private final PermissionRepository permissionRepository;
    private final WarehouseRepository warehouseRepository;
    private final OrganizationRepository organizationRepository;
    private final BranchRepository branchRepository;
    private final CategoryRepository categoryRepository;
    private final PasswordEncoder passwordEncoder;

    // No inline defaults for the password: it is a credential, and a fallback
    // baked into source is a published credential. application.properties maps
    // SUPER_ADMIN_PASSWORD, and StartupConfigValidator refuses to boot when the
    // result is missing or still a known placeholder.
    @Value("${app.super-admin.username:${SUPER_ADMIN_USERNAME:superadmin}}")
    private String superAdminUsername;

    @Value("${app.super-admin.email:${SUPER_ADMIN_EMAIL:admin@stockflow.local}}")
    private String superAdminEmail;

    @Value("${app.super-admin.password}")
    private String superAdminPassword;

    @Value("${app.super-admin.first-name:${SUPER_ADMIN_FIRST_NAME:Super}}")
    private String superAdminFirstName;

    @Value("${app.super-admin.refresh-password:false}")
    private boolean refreshAdminPassword;

    @Value("${app.super-admin.last-name:${SUPER_ADMIN_LAST_NAME:Admin}}")
    private String superAdminLastName;

    @Override
    public void run(String... args) {
        log.info("=== DataInitializer: seeding permissions, roles and users ===");

        // 1. Create Permissions
        //    The catalogue is the single source of truth for what exists, so a
        //    permission cannot be enforced by an endpoint without a matching row.
        Set<Permission> allPermissions = RolePermissionCatalog.ALL_PERMISSIONS.stream()
                .map(this::ensurePermission)
                .collect(Collectors.toSet());

        // 2. Create Roles
        //    The role -> permission matrix lives in RolePermissionCatalog, which is
        //    asserted by RolePermissionCatalogTest. It used to be spelled out here,
        //    which is how SUPERVISOR and INVENTORY_STAFF drifted into holding
        //    PRODUCT_UPDATE / PRODUCT_DEACTIVATE and CASHIER into holding
        //    SALES_REPORT_VIEW - permissions no endpoint should ever have given them.
        Role adminRole = ensureRole(RolePermissionCatalog.SUPER_ADMIN, allPermissions);
        // ensureRole persists as a side effect, so the remaining roles are called
        // for that reason alone; only the super admin entity is needed below.
        ensureRole(RolePermissionCatalog.MANAGER, allPermissions);
        ensureRole(RolePermissionCatalog.SUPERVISOR, allPermissions);
        ensureRole(RolePermissionCatalog.INVENTORY_STAFF, allPermissions);
        ensureRole(RolePermissionCatalog.CASHIER, allPermissions);
        ensureRole(RolePermissionCatalog.ACCOUNTANT, allPermissions);

        // Legacy row: STOREKEEPER predates the rename to INVENTORY_STAFF. It gets
        // the same permissions so existing accounts keep working, but it is not in
        // the assignable set, so no new account is ever created with it.
        ensureRole(RolePermissionCatalog.STOREKEEPER, allPermissions);

        Organization defaultOrganization = organizationRepository.findById("default").orElseGet(() -> {
            Organization organization = new Organization();
            organization.setTenantId("default");
            organization.setName("Default Organization");
            organization.setSlug("default");
            return organizationRepository.save(organization);
        });
        Branch defaultBranch = branchRepository.findById("default-main").orElseGet(() -> {
            Branch branch = new Branch();
            branch.setId("default-main");
            branch.setTenantId("default");
            branch.setOrganization(defaultOrganization);
            branch.setCode("MAIN");
            branch.setName("Main Branch");
            return branchRepository.save(branch);
        });

        // 2b. At least one warehouse.
        //
        // Sales and purchases now name the warehouse the goods come from or go
        // to, so a business with no warehouse cannot transact at all. Seeding one
        // is bootstrap data, not business data: it is the location a single-site
        // business already occupies, and every later movement is attributed to
        // it until a second is added deliberately.
        if (warehouseRepository.count() == 0) {
            Warehouse main = new Warehouse();
            main.setName("Main Warehouse");
            main.setLocation("Head office");
            main.setActive(true);
            main.setBranch(defaultBranch);
            warehouseRepository.save(main);
            log.info("  Created the default warehouse 'Main Warehouse'. "
                    + "Stock movements will be attributed to it until another is added.");
        }
        for (Warehouse warehouse : warehouseRepository.findAll()) {
            if (warehouse.getBranch() == null) {
                warehouse.setBranch(defaultBranch);
                warehouseRepository.save(warehouse);
            }
        }

        // Configure a default selling warehouse for the default branch when one is unambiguous.
        if (defaultBranch.getDefaultSellingWarehouse() == null) {
            java.util.List<Warehouse> branchWarehouses = warehouseRepository.findByBranch_IdAndActiveTrueOrderByIdAsc(defaultBranch.getId());
            branchWarehouses = branchWarehouses.stream().filter(w -> !w.isDeleted() && w.isSellingEnabled()).toList();
            if (branchWarehouses.size() == 1) {
                defaultBranch.setDefaultSellingWarehouse(branchWarehouses.get(0));
                branchRepository.save(defaultBranch);
                log.info("  Set default selling warehouse '{}' for branch '{}'.", branchWarehouses.get(0).getName(), defaultBranch.getName());
            }
        }

        // 2c. A default category, so a product can be created on a fresh install
        // without first having to invent a taxonomy.
        if (categoryRepository.count() == 0) {
            Category general = new Category();
            general.setName("General");
            general.setDescription("Products not yet assigned to a more specific category");
            categoryRepository.save(general);
            log.info("  Created the default category 'General'.");
        }

        // 3. Create or update initial Super Admin
        java.util.Optional<User> existingAdmin = userRepository.findByUsername(superAdminUsername);
        if (existingAdmin.isPresent()) {
            User u = existingAdmin.get();

            // NOTE: the password is NOT modified automatically for an existing
            // administrator. Rotating the bootstrap credential is a deliberate
            // act (set app.super-admin.refresh-password=true explicitly).
            if (refreshAdminPassword) {
                u.setPasswordHash(passwordEncoder.encode(superAdminPassword));
                log.info("  Refreshed Super Admin password for '{}' ({}).", superAdminUsername, u.getEmail());
            }
            u.setStatus(UserStatus.ACTIVE);
            if (u.getBranchEntity() == null) { u.setBranchEntity(defaultBranch); }
            if (u.getTenantId() == null || u.getTenantId().isBlank()) { u.setTenantId(defaultOrganization.getTenantId()); }

            // The email is NOT overwritten once set. It used to be, which meant
            // any process starting the app without SUPER_ADMIN_EMAIL silently
            // repointed the administrator's login — two instances with different
            // values would fight over it, and a stray local run against a shared
            // database could lock the real owner out. Moving the address is a
            // deliberate act, so it is done in the UI, and a mismatch is reported
            // instead of being applied.
            if (u.getEmail() == null || u.getEmail().isBlank()) {
                u.setEmail(superAdminEmail);
                log.info("  Super Admin '{}' had no email; set it to the configured SUPER_ADMIN_EMAIL.", superAdminUsername);
            } else if (!u.getEmail().equalsIgnoreCase(superAdminEmail)) {
                log.warn("  Super Admin '{}' already exists with email {}; the configured SUPER_ADMIN_EMAIL ({}) "
                                + "was NOT applied. Change the address in the UI if you intend to move it.",
                        superAdminUsername, u.getEmail(), superAdminEmail);
            }

            userRepository.save(u);
            log.info("  Refreshed Super Admin password for '{}' ({}).", superAdminUsername, u.getEmail());
        } else if (!userRepository.existsByEmail(superAdminEmail)) {
            User u = User.builder()
                    .firstName(superAdminFirstName)
                    .lastName(superAdminLastName)
                    .username(superAdminUsername)
                    .email(superAdminEmail)
                    .passwordHash(passwordEncoder.encode(superAdminPassword))
                    .role(adminRole)
                    .status(UserStatus.ACTIVE)
                    .branchEntity(defaultBranch)
                    .tenantId(defaultOrganization.getTenantId())
                    .build();
            userRepository.save(u);
            log.info("  Created initial Super Admin: {} ({})", superAdminUsername, superAdminEmail);
        }

        log.info("=== DataInitializer: done ===");
    }

    private Permission ensurePermission(String name) {
        return permissionRepository.findByName(name).orElseGet(() -> {
            Permission p = Permission.builder().name(name).build();
            return permissionRepository.save(p);
        });
    }

    /**
     * Creates or re-points a role at the permissions the catalogue says it has.
     *
     * <p>Permissions are <b>replaced</b>, not merged, so a permission removed from
     * the matrix is also removed from the database on the next boot. That is the
     * behaviour that makes the fix for the drifted roles take effect on an
     * existing deployment instead of only on a fresh one.
     */
    private Role ensureRole(String name, Set<Permission> allPermissions) {
        Set<Permission> permissions = allPermissions.stream()
                .filter(p -> RolePermissionCatalog.permissionsFor(name).contains(p.getName()))
                .collect(Collectors.toCollection(LinkedHashSet::new));

        return roleRepository.findByName(name).map(r -> {
            if (!r.getPermissions().equals(permissions)) {
                r.setPermissions(permissions);
                r.setDescription(RolePermissionCatalog.descriptionFor(name));
                log.info("  Updated role {} permissions ({} granted)", name, permissions.size());
            }
            return roleRepository.save(r);
        }).orElseGet(() -> {
            Role r = Role.builder()
                    .name(name)
                    .description(RolePermissionCatalog.descriptionFor(name))
                    .permissions(permissions)
                    .build();
            log.info("  Created role: {} ({} permissions)", name, permissions.size());
            return roleRepository.save(r);
        });
    }
}
