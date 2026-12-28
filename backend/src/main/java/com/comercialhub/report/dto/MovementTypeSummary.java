package com.comercialhub.report.dto;

import com.comercialhub.inventory.InventoryMovementType;

public record MovementTypeSummary(
        InventoryMovementType type,
        long movementCount,
        long netQuantity
) {
}
