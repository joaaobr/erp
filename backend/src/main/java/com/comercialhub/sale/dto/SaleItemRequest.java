package com.comercialhub.sale.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;
import java.util.UUID;

public record SaleItemRequest(
        @NotNull(message = "O produto é obrigatório")
        UUID productId,

        @NotNull(message = "A quantidade é obrigatória")
        @Min(value = 1, message = "A quantidade deve ser no mínimo 1")
        @Max(value = 1000000, message = "A quantidade máxima por item é 1.000.000")
        Integer quantity,

        @DecimalMin(value = "0.00", message = "O preço unitário não pode ser negativo")
        @Digits(integer = 13, fraction = 2, message = "O preço unitário deve ter no máximo 13 dígitos inteiros e 2 decimais")
        BigDecimal unitPrice
) {
}
