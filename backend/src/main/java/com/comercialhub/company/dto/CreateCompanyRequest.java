package com.comercialhub.company.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record CreateCompanyRequest(
        @NotBlank(message = "O nome da empresa é obrigatório")
        @Size(min = 2, max = 150, message = "O nome da empresa deve ter entre 2 e 150 caracteres")
        String name
) {
}
