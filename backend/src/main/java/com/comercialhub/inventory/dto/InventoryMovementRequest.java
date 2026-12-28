package com.comercialhub.inventory.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.UUID;

public record InventoryMovementRequest(
        @NotNull(message = "O produto é obrigatório")
        UUID productId,

        @NotNull(message = "A quantidade é obrigatória")
        @Min(value = 1, message = "A quantidade deve ser no mínimo 1")
        @Max(value = 1000000, message = "A quantidade máxima por movimentação é 1.000.000")
        Integer quantity,

        @Size(max = 255, message = "O motivo deve ter no máximo 255 caracteres")
        String reason
) {
}
