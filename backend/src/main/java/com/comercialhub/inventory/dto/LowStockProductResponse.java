package com.comercialhub.inventory.dto;

import com.comercialhub.product.Product;

import java.util.UUID;

public record LowStockProductResponse(
        UUID id,
        String name,
        String sku,
        int quantity,
        int minimumStock
) {

    public static LowStockProductResponse from(Product product) {
        return new LowStockProductResponse(
                product.getId(), product.getName(), product.getSku(), product.getQuantity(), product.getMinimumStock());
    }
}
