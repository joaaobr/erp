package com.comercialhub.security.auth.dto;

import jakarta.validation.constraints.NotNull;

import java.util.UUID;

public record CompanySelectionRequest(
        @NotNull(message = "O identificador da empresa é obrigatório")
        UUID companyId
) {
}
