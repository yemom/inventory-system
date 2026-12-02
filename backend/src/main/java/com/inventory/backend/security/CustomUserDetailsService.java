package com.inventory.backend.security;

import com.inventory.backend.model.User;
import com.inventory.backend.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import com.inventory.backend.tenant.TenantContext;

@Service
@RequiredArgsConstructor
public class CustomUserDetailsService implements UserDetailsService {

    private final UserRepository userRepository;
    private final JdbcTemplate jdbcTemplate;
    private final PlatformTransactionManager transactionManager;

    /**
     * Spring Security calls this with the value the user typed in the "username" field.
     * We treat it as email first, then fall back to username, so the login form works
     * with either an email address or a short username.
     *
     * <p>The transaction ensures that the LAZY {@code grantedPermissions} and
     * {@code revokedPermissions} collections are initialized within the same
     * Hibernate session before the session closes, so that
     * {@link CustomUserDetails#getAuthorities()} (which calls
     * {@code user.getEffectivePermissions()}) can access them safely even after
     * the session has ended.
     */
    @Override
    public UserDetails loadUserByUsername(String identifier) throws UsernameNotFoundException {
        String tenantId = jdbcTemplate.query(
                "select tenant_id from users where lower(email) = lower(?) or lower(username) = lower(?) order by id limit 1",
                rs -> rs.next() ? rs.getString(1) : null, identifier, identifier);
        if (tenantId == null || tenantId.isBlank()) {
            throw new UsernameNotFoundException("No user found for identifier: " + identifier);
        }
        String priorTenant = TenantContext.getCurrentTenantId();
        return TenantContext.callAs(tenantId, () -> {
            TransactionTemplate transaction = new TransactionTemplate(transactionManager);
            if (!tenantId.equals(priorTenant)) {
                transaction.setPropagationBehavior(org.springframework.transaction.TransactionDefinition.PROPAGATION_REQUIRES_NEW);
            }
            transaction.setReadOnly(true);
            return transaction.execute(status -> {
                User user = userRepository.findByEmail(identifier)
                        .or(() -> userRepository.findByUsername(identifier))
                        .orElseThrow(() -> new UsernameNotFoundException(
                                "No user found for identifier: " + identifier));
                user.getGrantedPermissions().size();
                user.getRevokedPermissions().size();
                return new CustomUserDetails(user);
            });
        });
    }
}
