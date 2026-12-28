package com.comercialhub.dashboard;

import com.comercialhub.dashboard.dto.DashboardResponse;
import com.comercialhub.inventory.dto.LowStockProductResponse;
import com.comercialhub.product.Product;
import com.comercialhub.product.ProductRepository;
import com.comercialhub.report.AnalyticsSupport;
import com.comercialhub.report.AnalyticsSupport.Period;
import com.comercialhub.report.dto.PaymentMethodSummary;
import com.comercialhub.report.dto.ProductSalesSummary;
import com.comercialhub.sale.PaymentMethod;
import com.comercialhub.sale.SaleItemRepository;
import com.comercialhub.sale.SaleRepository;
import com.comercialhub.sale.SaleStatus;
import com.comercialhub.security.context.TenantContext;
import com.comercialhub.security.context.TenantProvider;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

import static com.comercialhub.report.AnalyticsSupport.money;
import static com.comercialhub.report.AnalyticsSupport.number;

@Service
public class DashboardService {

    private final SaleRepository saleRepository;
    private final SaleItemRepository saleItemRepository;
    private final ProductRepository productRepository;
    private final TenantProvider tenantProvider;

    public DashboardService(SaleRepository saleRepository,
                            SaleItemRepository saleItemRepository,
                            ProductRepository productRepository,
                            TenantProvider tenantProvider) {
        this.saleRepository = saleRepository;
        this.saleItemRepository = saleItemRepository;
        this.productRepository = productRepository;
        this.tenantProvider = tenantProvider;
    }

    @Transactional(readOnly = true)
    public DashboardResponse dashboard(Instant from, Instant to) {
        TenantContext tenant = tenantProvider.currentTenant();
        UUID companyId = tenant.companyId();
        Period period = AnalyticsSupport.resolvePeriod(from, to);

        List<Object[]> totalsRows = saleRepository.financialTotals(
                companyId, SaleStatus.COMPLETED, period.from(), period.to());
        Object[] totals = totalsRows.isEmpty() ? new Object[4] : totalsRows.get(0);
        BigDecimal revenue = money(totals[2]);
        BigDecimal totalDiscount = money(totals[1]);
        long salesCount = number(totals[3]);

        List<Object[]> cancelledRows = saleRepository.countAndTotalByStatus(
                companyId, SaleStatus.CANCELLED, period.from(), period.to());
        Object[] cancelled = cancelledRows.isEmpty() ? new Object[2] : cancelledRows.get(0);
        long cancelledCount = number(cancelled[0]);

        List<Product> products = productRepository.findAllByCompanyIdOrderByNameAsc(companyId);
        Map<UUID, Product> productsById = products.stream()
                .collect(Collectors.toMap(Product::getId, Function.identity()));

        BigDecimal stockCostValue = BigDecimal.ZERO.setScale(2);
        BigDecimal stockSaleValue = BigDecimal.ZERO.setScale(2);
        long activeProducts = 0;
        for (Product product : products) {
            if (!product.isActive()) {
                continue;
            }
            activeProducts++;
            BigDecimal quantity = BigDecimal.valueOf(product.getQuantity());
            stockCostValue = stockCostValue.add(product.getPurchasePrice().multiply(quantity));
            stockSaleValue = stockSaleValue.add(product.getSalePrice().multiply(quantity));
        }
        stockCostValue = stockCostValue.setScale(2, RoundingMode.HALF_UP);
        stockSaleValue = stockSaleValue.setScale(2, RoundingMode.HALF_UP);

        List<LowStockProductResponse> lowStock = products.stream()
                .filter(product -> product.isActive() && product.getQuantity() <= product.getMinimumStock())
                .sorted(Comparator.comparingInt(Product::getQuantity)
                        .thenComparing(Product::getName, String.CASE_INSENSITIVE_ORDER))
                .map(LowStockProductResponse::from)
                .toList();

        List<Object[]> topRows = saleItemRepository.salesByProduct(
                companyId, SaleStatus.COMPLETED, period.from(), period.to(), PageRequest.of(0, 5));
        List<ProductSalesSummary> topProducts = topRows.stream()
                .map(row -> {
                    UUID productId = (UUID) row[0];
                    Product product = productsById.get(productId);
                    return new ProductSalesSummary(
                            productId,
                            product == null ? "Produto removido" : product.getName(),
                            product == null ? "-" : product.getSku(),
                            number(row[1]),
                            money(row[2]));
                })
                .toList();

        List<PaymentMethodSummary> paymentMethods = saleRepository
                .totalsByPaymentMethod(companyId, SaleStatus.COMPLETED, period.from(), period.to())
                .stream()
                .map(row -> new PaymentMethodSummary((PaymentMethod) row[0], number(row[1]), money(row[2])))
                .toList();

        return new DashboardResponse(
                period.from(),
                period.to(),
                revenue,
                salesCount,
                AnalyticsSupport.averageTicket(revenue, salesCount),
                totalDiscount,
                cancelledCount,
                stockCostValue,
                stockSaleValue,
                activeProducts,
                lowStock.size(),
                AnalyticsSupport.buildDailySeries(period.from(), period.to(),
                        saleRepository.findSalesPoints(companyId, SaleStatus.COMPLETED, period.from(), period.to())),
                paymentMethods,
                topProducts,
                lowStock
        );
    }
}
