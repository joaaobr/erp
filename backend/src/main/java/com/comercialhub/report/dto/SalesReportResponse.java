package com.comercialhub.report.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

public record SalesReportResponse(
        Instant from,
        Instant to,
        BigDecimal grossSubtotal,
        BigDecimal totalDiscount,
        BigDecimal revenue,
        long salesCount,
        BigDecimal averageTicket,
        long cancelledCount,
        BigDecimal cancelledTotal,
        List<ProductSalesSummary> byProduct,
        List<CustomerSalesSummary> byCustomer,
        List<PaymentMethodSummary> byPaymentMethod,
        List<DailySalesPoint> dailyRevenue
) {
}
