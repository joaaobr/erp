package com.comercialhub.inventory.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.UUID;

public record InventoryAdjustmentRequest(
        @NotNull(message = "O produto é obrigatório")
        UUID productId,

        @NotNull(message = "O saldo contado é obrigatório")
        @Min(value = 0, message = "O saldo contado não pode ser negativo")
        @Max(value = 1000000000, message = "O saldo contado excede o limite permitido")
        Integer countedQuantity,

        @Size(max = 255, message = "O motivo deve ter no máximo 255 caracteres")
        String reason
) {
}
