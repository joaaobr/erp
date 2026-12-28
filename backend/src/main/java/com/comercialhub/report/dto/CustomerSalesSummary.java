package com.comercialhub.report.dto;

import java.math.BigDecimal;
import java.util.UUID;

public record CustomerSalesSummary(
        UUID customerId,
        String name,
        long salesCount,
        BigDecimal total
) {
}
