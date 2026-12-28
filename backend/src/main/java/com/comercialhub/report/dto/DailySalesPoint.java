package com.comercialhub.report.dto;

import java.math.BigDecimal;
import java.time.LocalDate;

public record DailySalesPoint(
        LocalDate date,
        long salesCount,
        BigDecimal revenue
) {
}
