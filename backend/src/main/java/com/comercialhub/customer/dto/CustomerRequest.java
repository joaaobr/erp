package com.comercialhub.customer.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record CustomerRequest(
        @NotBlank(message = "O nome do cliente é obrigatório")
        @Size(max = 150, message = "O nome do cliente deve ter no máximo 150 caracteres")
        String name,

        @Size(max = 20, message = "O documento deve ter no máximo 20 caracteres")
        String document,

        @Size(max = 30, message = "O telefone deve ter no máximo 30 caracteres")
        String phone,

        @Email(message = "E-mail inválido")
        @Size(max = 180, message = "O e-mail deve ter no máximo 180 caracteres")
        String email,

        @Size(max = 200, message = "O endereço deve ter no máximo 200 caracteres")
        String addressLine,

        @Size(max = 100, message = "A cidade deve ter no máximo 100 caracteres")
        String city,

        @Size(max = 2, message = "A UF deve ter 2 letras")
        String state,

        @Size(max = 10, message = "O CEP deve ter no máximo 10 caracteres")
        String zipCode,

        Boolean active
) {
}
