package com.comercialhub.sale.dto;

import com.comercialhub.sale.PaymentMethod;
import com.comercialhub.sale.SaleStatus;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record SaleSummaryResponse(
        UUID id,
        Instant soldAt,
        UUID customerId,
        String customerName,
        SaleStatus status,
        BigDecimal subtotal,
        BigDecimal discount,
        BigDecimal total,
        PaymentMethod paymentMethod,
        long itemCount,
        Instant cancelledAt,
        String cancellationReason
) {
}
