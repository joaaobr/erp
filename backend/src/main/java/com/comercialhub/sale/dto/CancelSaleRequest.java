package com.comercialhub.sale.dto;

import jakarta.validation.constraints.Size;

public record CancelSaleRequest(
        @Size(max = 255, message = "O motivo deve ter no máximo 255 caracteres")
        String reason
) {
}
