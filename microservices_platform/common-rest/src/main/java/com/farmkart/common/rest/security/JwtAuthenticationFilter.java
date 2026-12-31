package com.farmkart.common.rest.security;

import com.farmkart.starter.common.security.FkApiRoleRegistry;
import com.farmkart.starter.common.security.FkCurrentUser;
import com.farmkart.starter.common.security.FkJwtClaims;
import com.farmkart.starter.common.security.FkJwtTokenService;
import com.farmkart.starter.common.security.FkTokenRevocationService;
import org.springframework.beans.factory.ObjectProvider;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpHeaders;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.authentication.WebAuthenticationDetailsSource;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;

@Component
public class JwtAuthenticationFilter extends OncePerRequestFilter {

    private final FkJwtTokenService jwtTokenService;

    private final FkTokenRevocationService revocationService;

    public JwtAuthenticationFilter(FkJwtTokenService jwtTokenService,
                                   ObjectProvider<FkTokenRevocationService> revocationProvider) {
        this.jwtTokenService = jwtTokenService;
        this.revocationService = revocationProvider.getIfAvailable(() -> FkTokenRevocationService.NOOP);
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
                                    FilterChain filterChain) throws ServletException, IOException {
        try {
            String header = request.getHeader(HttpHeaders.AUTHORIZATION);
            if (header != null && header.startsWith("Bearer ")) {
                String token = header.substring(7);
                try {
                    FkJwtClaims claims = jwtTokenService.parse(token);
                    if (revocationService.isRevoked(claims)) {
                        SecurityContextHolder.clearContext();
                        filterChain.doFilter(request, response);
                        return;
                    }
                    FkUserPrincipal principal = new FkUserPrincipal(claims.userId(), claims.role());
                    UsernamePasswordAuthenticationToken authentication =
                            new UsernamePasswordAuthenticationToken(principal, null, principal.getAuthorities());
                    authentication.setDetails(new WebAuthenticationDetailsSource().buildDetails(request));
                    SecurityContextHolder.getContext().setAuthentication(authentication);
                    // Audit attribution for FkAuditEntity rows written during this request.
                    FkCurrentUser.set(claims.userId(), null, null);
                } catch (Exception ignored) {
                    SecurityContextHolder.clearContext();
                }
            }
            filterChain.doFilter(request, response);
        } finally {
            FkCurrentUser.clear();
        }
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        String path = FkApiRoleRegistry.normalizePath(request.getRequestURI());
        return path.startsWith("/actuator")
                || path.contains("/swagger-ui")
                || path.contains("/api-docs")
                || path.endsWith("/swagger-ui.html");
    }
}
