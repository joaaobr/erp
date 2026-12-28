package com.comercialhub.dashboard.dto;

import com.comercialhub.inventory.dto.LowStockProductResponse;
import com.comercialhub.report.dto.DailySalesPoint;
import com.comercialhub.report.dto.PaymentMethodSummary;
import com.comercialhub.report.dto.ProductSalesSummary;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

public record DashboardResponse(
        Instant from,
        Instant to,
        BigDecimal revenue,
        long salesCount,
        BigDecimal averageTicket,
        BigDecimal totalDiscount,
        long cancelledSalesCount,
        BigDecimal stockCostValue,
        BigDecimal stockSaleValue,
        long activeProductsCount,
        long lowStockCount,
        List<DailySalesPoint> dailyRevenue,
        List<PaymentMethodSummary> paymentMethods,
        List<ProductSalesSummary> topProducts,
        List<LowStockProductResponse> lowStockProducts
) {
}
