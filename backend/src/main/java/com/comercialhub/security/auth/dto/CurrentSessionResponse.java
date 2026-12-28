package com.comercialhub.security.auth.dto;

import com.comercialhub.company.dto.CompanyResponse;
import com.comercialhub.membership.MembershipRole;
import com.comercialhub.user.dto.UserResponse;

import java.util.List;

public record CurrentSessionResponse(
        UserResponse user,
        CompanyResponse activeCompany,
        MembershipRole role,
        List<CompanyAccessResponse> companies
) {
}
