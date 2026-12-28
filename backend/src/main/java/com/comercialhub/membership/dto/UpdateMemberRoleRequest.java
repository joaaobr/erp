package com.comercialhub.membership.dto;

import com.comercialhub.membership.MembershipRole;
import jakarta.validation.constraints.NotNull;

public record UpdateMemberRoleRequest(
        @NotNull(message = "O perfil é obrigatório")
        MembershipRole role
) {
}
