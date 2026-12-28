package com.comercialhub.report.dto;

import java.math.BigDecimal;
import java.util.UUID;

public record ProductSalesSummary(
        UUID productId,
        String name,
        String sku,
        long quantitySold,
        BigDecimal revenue
) {
}
