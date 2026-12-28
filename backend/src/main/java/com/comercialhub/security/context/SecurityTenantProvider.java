package com.comercialhub.security.context;

import com.comercialhub.common.exception.TenantAccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;

@Component
public class SecurityTenantProvider implements TenantProvider {

    @Override
    public TenantContext currentTenant() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !authentication.isAuthenticated()
                || !(authentication.getPrincipal() instanceof UserPrincipal principal)) {
            throw new TenantAccessDeniedException("Contexto de empresa ausente ou inválido");
        }
        return new TenantContext(principal.userId(), principal.companyId(), principal.membershipId(), principal.role());
    }
}
