package com.comercialhub.product.dto;

import com.comercialhub.product.Product;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record ProductResponse(
        UUID id,
        UUID companyId,
        String name,
        String sku,
        String description,
        BigDecimal purchasePrice,
        BigDecimal salePrice,
        int quantity,
        int minimumStock,
        boolean active,
        Instant createdAt,
        Instant updatedAt
) {

    public static ProductResponse from(Product product) {
        return new ProductResponse(
                product.getId(),
                product.getCompanyId(),
                product.getName(),
                product.getSku(),
                product.getDescription(),
                product.getPurchasePrice(),
                product.getSalePrice(),
                product.getQuantity(),
                product.getMinimumStock(),
                product.isActive(),
                product.getCreatedAt(),
                product.getUpdatedAt()
        );
    }
}
