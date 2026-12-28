package com.comercialhub.inventory.dto;

import com.comercialhub.inventory.InventoryMovement;
import com.comercialhub.inventory.InventoryMovementType;

import java.time.Instant;
import java.util.UUID;

public record InventoryMovementResponse(
        UUID id,
        UUID productId,
        String productName,
        String productSku,
        InventoryMovementType type,
        int quantity,
        int balanceBefore,
        int balanceAfter,
        String reason,
        UUID saleId,
        UUID actorUserId,
        String actorName,
        Instant createdAt
) {

    public static InventoryMovementResponse from(InventoryMovement movement, String productName, String productSku,
                                                String actorName) {
        return new InventoryMovementResponse(
                movement.getId(),
                movement.getProductId(),
                productName,
                productSku,
                movement.getType(),
                movement.getQuantity(),
                movement.getBalanceBefore(),
                movement.getBalanceAfter(),
                movement.getReason(),
                movement.getSaleId(),
                movement.getActorUserId(),
                actorName,
                movement.getCreatedAt()
        );
    }
}
