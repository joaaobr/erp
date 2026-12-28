package com.comercialhub.security.jwt;

import com.comercialhub.membership.MembershipService;
import com.comercialhub.membership.TenantMembership;
import com.comercialhub.security.context.UserPrincipal;
import com.comercialhub.security.http.ApiErrorWriter;
import io.jsonwebtoken.JwtException;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.authentication.WebAuthenticationDetailsSource;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.Optional;

public class JwtAuthenticationFilter extends OncePerRequestFilter {

    private static final String BEARER_PREFIX = "Bearer ";

    private final JwtService jwtService;
    private final MembershipService membershipService;
    private final ApiErrorWriter apiErrorWriter;

    public JwtAuthenticationFilter(JwtService jwtService,
                                   MembershipService membershipService,
                                   ApiErrorWriter apiErrorWriter) {
        this.jwtService = jwtService;
        this.membershipService = membershipService;
        this.apiErrorWriter = apiErrorWriter;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
                                    FilterChain filterChain) throws ServletException, IOException {
        String header = request.getHeader(HttpHeaders.AUTHORIZATION);
        if (header != null
                && header.regionMatches(true, 0, BEARER_PREFIX, 0, BEARER_PREFIX.length())
                && SecurityContextHolder.getContext().getAuthentication() == null) {
            String token = header.substring(BEARER_PREFIX.length()).trim();
            if (!token.isEmpty()) {
                try {
                    ParsedToken parsed = jwtService.parse(token);

                    if (parsed.type() == TokenType.ACCESS) {
                        Optional<TenantMembership> tenantOpt =
                                membershipService.findValidTenantMembership(parsed.userId(), parsed.companyId());
                        if (tenantOpt.isEmpty()
                                || !tenantOpt.get().membershipId().equals(parsed.membershipId())) {
                            SecurityContextHolder.clearContext();
                            apiErrorWriter.write(request, response, HttpStatus.FORBIDDEN, "TENANT_ACCESS_DENIED",
                                    "Acesso à empresa negado ou vínculo inativo.");
                            return;
                        }
                        TenantMembership tenant = tenantOpt.get();
                        UserPrincipal principal = new UserPrincipal(
                                tenant.userId(),
                                tenant.companyId(),
                                tenant.membershipId(),
                                tenant.role(),
                                tenant.userEmail(),
                                tenant.userName()
                        );
                        UsernamePasswordAuthenticationToken authentication =
                                UsernamePasswordAuthenticationToken.authenticated(principal, null,
                                        principal.getAuthorities());
                        authentication.setDetails(new WebAuthenticationDetailsSource().buildDetails(request));
                        SecurityContextHolder.getContext().setAuthentication(authentication);
                    }
                } catch (JwtException | IllegalArgumentException ex) {

                    SecurityContextHolder.clearContext();
                }
            }
        }
        filterChain.doFilter(request, response);
    }
}
