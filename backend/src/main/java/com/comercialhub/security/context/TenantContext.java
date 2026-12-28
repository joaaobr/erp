package com.comercialhub.security.context;

import com.comercialhub.membership.MembershipRole;

import java.util.UUID;

public record TenantContext(
        UUID userId,
        UUID companyId,
        UUID membershipId,
        MembershipRole role
) {
}
