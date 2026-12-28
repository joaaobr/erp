package com.comercialhub.security.auth.dto;

import com.comercialhub.membership.MembershipRole;

import java.util.UUID;

public record CompanyAccessResponse(
        UUID companyId,
        String companyName,
        MembershipRole role
) {
}
