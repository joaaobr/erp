package com.comercialhub.report.dto;

import com.comercialhub.sale.PaymentMethod;

import java.math.BigDecimal;

public record PaymentMethodSummary(
        PaymentMethod paymentMethod,
        long salesCount,
        BigDecimal total
) {
}
