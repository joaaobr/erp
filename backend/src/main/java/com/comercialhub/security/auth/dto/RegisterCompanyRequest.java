package com.comercialhub.security.auth.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record RegisterCompanyRequest(
        @NotBlank(message = "O nome da empresa é obrigatório")
        @Size(min = 2, max = 150, message = "O nome da empresa deve ter entre 2 e 150 caracteres")
        String companyName,

        @NotBlank(message = "O nome do usuário é obrigatório")
        @Size(min = 2, max = 150, message = "O nome do usuário deve ter entre 2 e 150 caracteres")
        String userName,

        @NotBlank(message = "O e-mail é obrigatório")
        @Email(message = "E-mail inválido")
        @Size(max = 180, message = "O e-mail deve ter no máximo 180 caracteres")
        String email,

        @NotBlank(message = "A senha é obrigatória")
        @Size(min = 8, max = 72, message = "A senha deve ter entre 8 e 72 caracteres")
        @Pattern(regexp = "^(?=.*[A-Za-z])(?=.*\\d).+$",
                message = "A senha deve conter ao menos uma letra e um número")
        String password
) {
}
