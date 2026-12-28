package com.comercialhub.company.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Size;

public record UpdateCompanyRequest(
        @Size(min = 2, max = 150, message = "O nome da empresa deve ter entre 2 e 150 caracteres")
        String name,

        @Size(max = 180, message = "A razão social deve ter no máximo 180 caracteres")
        String legalName,

        @Size(max = 20, message = "O documento deve ter no máximo 20 caracteres")
        String document,

        @Email(message = "E-mail inválido")
        @Size(max = 180, message = "O e-mail deve ter no máximo 180 caracteres")
        String email,

        @Size(max = 30, message = "O telefone deve ter no máximo 30 caracteres")
        String phone
) {
}
