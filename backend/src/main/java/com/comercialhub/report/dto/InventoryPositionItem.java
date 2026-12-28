package com.comercialhub.report.dto;

import java.math.BigDecimal;
import java.util.UUID;

public record InventoryPositionItem(
        UUID productId,
        String name,
        String sku,
        boolean active,
        int quantity,
        int minimumStock,
        BigDecimal purchasePrice,
        BigDecimal salePrice,
        BigDecimal costValue,
        BigDecimal saleValue,
        boolean lowStock
) {
}
