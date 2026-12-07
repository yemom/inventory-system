package com.inventory.backend.tenant;

import com.inventory.backend.security.CustomUserDetails;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;

/** Validates optional X-Branch-Id against the authenticated user's tenant and branch grant. */
@RequiredArgsConstructor
public class BranchFilter extends OncePerRequestFilter {
    private final JdbcTemplate jdbcTemplate;

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        BranchContext.clear();
        try {
            Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
            if (authentication == null || !authentication.isAuthenticated()
                    || !(authentication.getPrincipal() instanceof CustomUserDetails details)) {
                chain.doFilter(request, response);
                return;
            }

            boolean superAdmin = authentication.getAuthorities().stream()
                    .anyMatch(authority -> "ROLE_SUPER_ADMIN".equals(authority.getAuthority()));
            String assignedBranchId = details.getUser().getBranchEntity() == null
                    ? null : details.getUser().getBranchEntity().getId();
            String requestedBranchId = request.getHeader("X-Branch-Id");
            String selectedBranchId = requestedBranchId == null || requestedBranchId.isBlank()
                    ? assignedBranchId : requestedBranchId.trim();

            if (selectedBranchId == null) {
                // Existing users with ambiguous legacy free-text branches remain
                // tenant-scoped until an administrator maps them to a branch.
                chain.doFilter(request, response);
                return;
            }

            String validBranchId = jdbcTemplate.query(
                    "select id from branches where id = ? and tenant_id = ? and active = true",
                    resultSet -> resultSet.next() ? resultSet.getString(1) : null,
                    selectedBranchId, details.getTenantId());
            if (validBranchId == null) {
                boolean posContextOwnBranch = (requestedBranchId == null || requestedBranchId.isBlank())
                        && "/api/v1/sales/pos-context".equals(request.getRequestURI());
                if (posContextOwnBranch) {
                    chain.doFilter(request, response);
                    return;
                }
                forbidden(response, "Branch is unavailable in this organization.");
                return;
            }

            if (!superAdmin && assignedBranchId != null && !assignedBranchId.equals(validBranchId)) {
                forbidden(response, "You are not assigned to the selected branch.");
                return;
            }
            if (!superAdmin && assignedBranchId == null && requestedBranchId != null) {
                forbidden(response, "A branch assignment is required to select a branch.");
                return;
            }

            BranchContext.setCurrentBranchId(validBranchId);
            chain.doFilter(request, response);
        } finally {
            BranchContext.clear();
        }
    }

    private static void forbidden(HttpServletResponse response, String message) throws IOException {
        response.setStatus(HttpServletResponse.SC_FORBIDDEN);
        response.setCharacterEncoding("UTF-8");
        response.setContentType("application/json");
        response.getWriter().write("{\"success\":false,\"message\":\"" + message + "\"}");
    }
}
