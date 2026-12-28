package com.comercialhub.membership;

import java.util.UUID;

public record TenantMembership(
        UUID membershipId,
        UUID companyId,
        UUID userId,
        MembershipRole role,
        String userName,
        String userEmail
) {
}
