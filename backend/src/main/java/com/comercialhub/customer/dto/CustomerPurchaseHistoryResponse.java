package com.comercialhub.customer.dto;

import com.comercialhub.sale.PaymentMethod;
import com.comercialhub.sale.SaleStatus;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record CustomerPurchaseHistoryResponse(
        UUID customerId,
        String customerName,
        long purchaseCount,
        BigDecimal totalSpent,
        Instant lastPurchaseAt,
        List<CustomerPurchaseResponse> purchases
) {

    public record CustomerPurchaseResponse(
            UUID saleId,
            Instant soldAt,
            BigDecimal total,
            SaleStatus status,
            PaymentMethod paymentMethod
    ) {
    }
}
