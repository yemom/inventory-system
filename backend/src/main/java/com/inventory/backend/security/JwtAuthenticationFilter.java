package com.inventory.backend.security;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import lombok.RequiredArgsConstructor;

import org.springframework.lang.NonNull;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.web.authentication.WebAuthenticationDetailsSource;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;

@Component
@RequiredArgsConstructor
public class JwtAuthenticationFilter extends OncePerRequestFilter {

    private final JwtUtil jwtUtil;
    private final CustomUserDetailsService userDetailsService;

    @Override
    protected void doFilterInternal(
            @NonNull HttpServletRequest request,
            @NonNull HttpServletResponse response,
            @NonNull FilterChain filterChain) throws ServletException, IOException {

        // Allow CORS preflight requests
        if ("OPTIONS".equalsIgnoreCase(request.getMethod())) {
            filterChain.doFilter(request, response);
            return;
        }

        // Get Authorization header
        final String authHeader = request.getHeader("Authorization");

        // Continue if there is no JWT
        if (authHeader == null || !authHeader.startsWith("Bearer ")) {
            filterChain.doFilter(request, response);
            return;
        }

        // Extract JWT from "Bearer <token>"
        final String jwt = authHeader.substring(7);

        try {
            // Get username/email from JWT
            final String userEmail = jwtUtil.extractUsername(jwt);
            final String tenantId = jwtUtil.extractTenantId(jwt);
            com.inventory.backend.tenant.TenantContext.setCurrentTenantId(tenantId);

            // Authenticate user if not already authenticated
            if (userEmail != null &&
                    SecurityContextHolder.getContext().getAuthentication() == null) {

                UserDetails userDetails = userDetailsService.loadUserByUsername(userEmail);
                boolean accountActive = userDetails.isEnabled()
                        && userDetails.isAccountNonLocked()
                        && userDetails.isAccountNonExpired()
                        && userDetails.isCredentialsNonExpired()
                        && !(userDetails instanceof CustomUserDetails cud
                                && cud.getUser() != null
                                && Boolean.TRUE.equals(cud.getUser().getIsDeleted()));

                // Validate JWT and ensure the user account is still active/enabled
                if (accountActive && jwtUtil.validateToken(jwt, userDetails)) {

                    UsernamePasswordAuthenticationToken authentication = new UsernamePasswordAuthenticationToken(
                            userDetails,
                            null,
                            userDetails.getAuthorities());

                    authentication.setDetails(
                            new WebAuthenticationDetailsSource()
                                    .buildDetails(request));

                    // Store authenticated user in Spring Security
                    SecurityContextHolder
                            .getContext()
                            .setAuthentication(authentication);
                } else if (!accountActive) {
                    SecurityContextHolder.clearContext();
                    com.inventory.backend.tenant.TenantContext.clear();
                }
            }

        } catch (Exception e) {
            // Invalid JWT - clear partial context and continue without authentication
            SecurityContextHolder.clearContext();
            com.inventory.backend.tenant.TenantContext.clear();
        }

        // Continue to the next filter
        filterChain.doFilter(request, response);
    }
}
