package com.comercialhub.report;

import com.comercialhub.customer.Customer;
import com.comercialhub.customer.CustomerRepository;
import com.comercialhub.inventory.InventoryMovementRepository;
import com.comercialhub.inventory.InventoryMovementType;
import com.comercialhub.product.Product;
import com.comercialhub.product.ProductRepository;
import com.comercialhub.report.AnalyticsSupport.Period;
import com.comercialhub.report.dto.CustomerSalesSummary;
import com.comercialhub.report.dto.DailySalesPoint;
import com.comercialhub.report.dto.InventoryPositionItem;
import com.comercialhub.report.dto.InventoryReportResponse;
import com.comercialhub.report.dto.MovementTypeSummary;
import com.comercialhub.report.dto.PaymentMethodSummary;
import com.comercialhub.report.dto.ProductSalesSummary;
import com.comercialhub.report.dto.SalesReportResponse;
import com.comercialhub.sale.PaymentMethod;
import com.comercialhub.sale.SaleItemRepository;
import com.comercialhub.sale.SaleRepository;
import com.comercialhub.sale.SaleStatus;
import com.comercialhub.security.context.TenantContext;
import com.comercialhub.security.context.TenantProvider;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

import static com.comercialhub.report.AnalyticsSupport.money;
import static com.comercialhub.report.AnalyticsSupport.number;
import static com.comercialhub.report.AnalyticsSupport.zeroMoney;

@Service
public class ReportService {

    private final SaleRepository saleRepository;
    private final SaleItemRepository saleItemRepository;
    private final ProductRepository productRepository;
    private final CustomerRepository customerRepository;
    private final InventoryMovementRepository movementRepository;
    private final TenantProvider tenantProvider;

    public ReportService(SaleRepository saleRepository,
                         SaleItemRepository saleItemRepository,
                         ProductRepository productRepository,
                         CustomerRepository customerRepository,
                         InventoryMovementRepository movementRepository,
                         TenantProvider tenantProvider) {
        this.saleRepository = saleRepository;
        this.saleItemRepository = saleItemRepository;
        this.productRepository = productRepository;
        this.customerRepository = customerRepository;
        this.movementRepository = movementRepository;
        this.tenantProvider = tenantProvider;
    }

    @Transactional(readOnly = true)
    public SalesReportResponse salesReport(Instant from, Instant to) {
        TenantContext tenant = tenantProvider.currentTenant();
        UUID companyId = tenant.companyId();
        Period period = AnalyticsSupport.resolvePeriod(from, to);

        List<Object[]> totalsRows = saleRepository.financialTotals(
                companyId, SaleStatus.COMPLETED, period.from(), period.to());
        Object[] totals = totalsRows.isEmpty() ? new Object[4] : totalsRows.get(0);
        BigDecimal grossSubtotal = money(totals[0]);
        BigDecimal totalDiscount = money(totals[1]);
        BigDecimal revenue = money(totals[2]);
        long salesCount = number(totals[3]);

        List<Object[]> cancelledRows = saleRepository.countAndTotalByStatus(
                companyId, SaleStatus.CANCELLED, period.from(), period.to());
        Object[] cancelled = cancelledRows.isEmpty() ? new Object[2] : cancelledRows.get(0);
        long cancelledCount = number(cancelled[0]);
        BigDecimal cancelledTotal = money(cancelled[1]);

        List<ProductSalesSummary> byProduct = productSales(companyId, period, Pageable.unpaged());
        List<CustomerSalesSummary> byCustomer = customerSales(companyId, period);
        List<PaymentMethodSummary> byPayment = paymentSummary(companyId, period);
        List<DailySalesPoint> dailyRevenue = AnalyticsSupport.buildDailySeries(
                period.from(), period.to(),
                saleRepository.findSalesPoints(companyId, SaleStatus.COMPLETED, period.from(), period.to()));

        return new SalesReportResponse(
                period.from(),
                period.to(),
                grossSubtotal,
                totalDiscount,
                revenue,
                salesCount,
                AnalyticsSupport.averageTicket(revenue, salesCount),
                cancelledCount,
                cancelledTotal,
                byProduct,
                byCustomer,
                byPayment,
                dailyRevenue
        );
    }

    @Transactional(readOnly = true)
    public InventoryReportResponse inventoryReport(Instant from, Instant to) {
        TenantContext tenant = tenantProvider.currentTenant();
        UUID companyId = tenant.companyId();
        Period period = AnalyticsSupport.resolvePeriod(from, to);

        List<Product> products = productRepository.findAllByCompanyIdOrderByNameAsc(companyId);
        List<InventoryPositionItem> position = new ArrayList<>();
        BigDecimal stockCostValue = zeroMoney();
        BigDecimal stockSaleValue = zeroMoney();
        long totalUnits = 0;
        long lowStockCount = 0;

        for (Product product : products) {
            BigDecimal quantity = BigDecimal.valueOf(product.getQuantity());
            BigDecimal costValue = product.getPurchasePrice().multiply(quantity).setScale(2, RoundingMode.HALF_UP);
            BigDecimal saleValue = product.getSalePrice().multiply(quantity).setScale(2, RoundingMode.HALF_UP);
            boolean lowStock = product.isActive() && product.getQuantity() <= product.getMinimumStock();
            if (lowStock) {
                lowStockCount++;
            }
            totalUnits += product.getQuantity();
            stockCostValue = stockCostValue.add(costValue);
            stockSaleValue = stockSaleValue.add(saleValue);
            position.add(new InventoryPositionItem(
                    product.getId(),
                    product.getName(),
                    product.getSku(),
                    product.isActive(),
                    product.getQuantity(),
                    product.getMinimumStock(),
                    product.getPurchasePrice(),
                    product.getSalePrice(),
                    costValue,
                    saleValue,
                    lowStock
            ));
        }

        List<MovementTypeSummary> movementsByType = movementRepository
                .summarizeByType(companyId, period.from(), period.to())
                .stream()
                .map(row -> new MovementTypeSummary(
                        (InventoryMovementType) row[0],
                        number(row[1]),
                        number(row[2])))
                .toList();

        return new InventoryReportResponse(
                period.from(),
                period.to(),
                products.size(),
                totalUnits,
                stockCostValue.setScale(2, RoundingMode.HALF_UP),
                stockSaleValue.setScale(2, RoundingMode.HALF_UP),
                lowStockCount,
                position,
                movementsByType
        );
    }

    private List<ProductSalesSummary> productSales(UUID companyId, Period period, Pageable pageable) {
        List<Object[]> rows = saleItemRepository.salesByProduct(
                companyId, SaleStatus.COMPLETED, period.from(), period.to(), pageable);
        if (rows.isEmpty()) {
            return List.of();
        }
        Set<UUID> productIds = rows.stream().map(row -> (UUID) row[0]).collect(Collectors.toSet());
        Map<UUID, Product> products = productRepository.findAllByCompanyIdAndIdIn(companyId, productIds)
                .stream()
                .collect(Collectors.toMap(Product::getId, Function.identity()));

        return rows.stream()
                .map(row -> {
                    UUID productId = (UUID) row[0];
                    Product product = products.get(productId);
                    return new ProductSalesSummary(
                            productId,
                            product == null ? "Produto removido" : product.getName(),
                            product == null ? "-" : product.getSku(),
                            number(row[1]),
                            money(row[2]));
                })
                .toList();
    }

    private List<CustomerSalesSummary> customerSales(UUID companyId, Period period) {
        List<Object[]> rows = saleRepository.totalsByCustomer(
                companyId, SaleStatus.COMPLETED, period.from(), period.to());
        if (rows.isEmpty()) {
            return List.of();
        }
        Set<UUID> customerIds = rows.stream()
                .map(row -> (UUID) row[0])
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());
        Map<UUID, String> names = customerIds.isEmpty()
                ? Map.of()
                : customerRepository.findAllByCompanyIdAndIdIn(companyId, customerIds).stream()
                .collect(Collectors.toMap(Customer::getId, Customer::getName));

        return rows.stream()
                .map(row -> {
                    UUID customerId = (UUID) row[0];
                    String name = customerId == null ? "Consumidor final" : names.getOrDefault(customerId, "Cliente removido");
                    return new CustomerSalesSummary(customerId, name, number(row[1]), money(row[2]));
                })
                .toList();
    }

    private List<PaymentMethodSummary> paymentSummary(UUID companyId, Period period) {
        return saleRepository.totalsByPaymentMethod(companyId, SaleStatus.COMPLETED, period.from(), period.to())
                .stream()
                .map(row -> new PaymentMethodSummary(
                        (PaymentMethod) row[0],
                        number(row[1]),
                        money(row[2])))
                .toList();
    }
}
