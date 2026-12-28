package com.comercialhub.report.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

public record InventoryReportResponse(
        Instant from,
        Instant to,
        int totalProducts,
        long totalUnits,
        BigDecimal stockCostValue,
        BigDecimal stockSaleValue,
        long lowStockCount,
        List<InventoryPositionItem> position,
        List<MovementTypeSummary> movementsByType
) {
}
