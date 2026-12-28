package com.comercialhub.membership;

import java.util.UUID;

public record CompanyAccess(
        UUID companyId,
        String companyName,
        MembershipRole role
) {
}
