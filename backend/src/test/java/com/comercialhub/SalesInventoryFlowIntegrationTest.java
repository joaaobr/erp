package com.comercialhub;

import com.comercialhub.common.api.PageResponse;
import com.comercialhub.customer.dto.CustomerPurchaseHistoryResponse;
import com.comercialhub.customer.dto.CustomerRequest;
import com.comercialhub.customer.dto.CustomerResponse;
import com.comercialhub.dashboard.dto.DashboardResponse;
import com.comercialhub.inventory.InventoryMovementType;
import com.comercialhub.inventory.dto.InventoryAdjustmentRequest;
import com.comercialhub.inventory.dto.InventoryMovementRequest;
import com.comercialhub.inventory.dto.InventoryMovementResponse;
import com.comercialhub.inventory.dto.LowStockProductResponse;
import com.comercialhub.product.dto.CreateProductRequest;
import com.comercialhub.product.dto.ProductResponse;
import com.comercialhub.report.dto.InventoryReportResponse;
import com.comercialhub.report.dto.SalesReportResponse;
import com.comercialhub.sale.PaymentMethod;
import com.comercialhub.sale.SaleStatus;
import com.comercialhub.sale.dto.CancelSaleRequest;
import com.comercialhub.sale.dto.CreateSaleRequest;
import com.comercialhub.sale.dto.SaleDetailResponse;
import com.comercialhub.sale.dto.SaleItemRequest;
import com.comercialhub.security.auth.dto.AuthResponse;
import com.comercialhub.support.AbstractIntegrationTest;
import com.fasterxml.jackson.core.type.TypeReference;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MvcResult;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class SalesInventoryFlowIntegrationTest extends AbstractIntegrationTest {

    private static final String PASSWORD = "SenhaForte123";

    private String ownerToken;
    private UUID companyId;
    private ProductResponse cafe;
    private ProductResponse arroz;
    private ProductResponse feijao;
    private CustomerResponse customer;
    private String dayFrom;
    private String dayTo;

    @BeforeEach
    void setUpCompany() throws Exception {
        AuthResponse owner = registerOwner("Empresa Vendas " + shortId(), "Owner Vendas",
                uniqueEmail("vendas.owner"), PASSWORD);
        ownerToken = owner.accessToken();
        companyId = owner.activeCompany().id();

        cafe = createProduct("Café Torrado 500g", "caf-001", "18.50", "32.90", 10, 3);
        arroz = createProduct("Arroz Integral 1kg", "arr-001", "12.00", "19.90", 5, 2);
        feijao = createProduct("Feijão Carioca 1kg", "fei-001", "7.50", "11.90", 1, 3);

        customer = createCustomer(ownerToken, "Cliente Teste", "529.982.247-25", "CLIENTE@EXEMPLO.COM");
    }

    @Test
    void inventoryManualMovementsHistoryAlertsAndCustomerCrud() throws Exception {
        InventoryMovementResponse entry = move("/entries", new InventoryMovementRequest(cafe.id(), 5, "Compra fornecedor"));
        assertThat(entry.type()).isEqualTo(InventoryMovementType.ENTRY);
        assertThat(entry.quantity()).isEqualTo(5);
        assertThat(entry.balanceBefore()).isEqualTo(10);
        assertThat(entry.balanceAfter()).isEqualTo(15);
        assertThat(entry.productName()).isEqualTo("Café Torrado 500g");
        assertThat(entry.actorName()).isEqualTo("Owner Vendas");

        InventoryMovementResponse exit = move("/exits", new InventoryMovementRequest(cafe.id(), 3, "Venda balcão"));
        assertThat(exit.quantity()).isEqualTo(-3);
        assertThat(exit.balanceAfter()).isEqualTo(12);

        InventoryMovementResponse loss = move("/losses", new InventoryMovementRequest(cafe.id(), 2, "Avaria"));
        assertThat(loss.type()).isEqualTo(InventoryMovementType.LOSS);
        assertThat(loss.quantity()).isEqualTo(-2);
        assertThat(loss.balanceAfter()).isEqualTo(10);

        InventoryMovementResponse adjustment = adjust(new InventoryAdjustmentRequest(cafe.id(), 7, "Contagem física"));
        assertThat(adjustment.type()).isEqualTo(InventoryMovementType.ADJUSTMENT);
        assertThat(adjustment.quantity()).isEqualTo(-3);
        assertThat(adjustment.balanceBefore()).isEqualTo(10);
        assertThat(adjustment.balanceAfter()).isEqualTo(7);

        mockMvc.perform(post("/api/v1/inventory/adjustments")
                        .header(HttpHeaders.AUTHORIZATION, bearer(ownerToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(new InventoryAdjustmentRequest(cafe.id(), 7, null))))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("CONFLICT"));

        mockMvc.perform(post("/api/v1/inventory/exits")
                        .header(HttpHeaders.AUTHORIZATION, bearer(ownerToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(new InventoryMovementRequest(cafe.id(), 100, "Saída impossível"))))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("Estoque insuficiente para Café Torrado 500g (saldo atual: 7)"));

        mockMvc.perform(get("/api/v1/products/{id}", cafe.id())
                        .header(HttpHeaders.AUTHORIZATION, bearer(ownerToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.quantity").value(7));

        mockMvc.perform(get("/api/v1/inventory/alerts")
                        .header(HttpHeaders.AUTHORIZATION, bearer(ownerToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].id").value(feijao.id().toString()))
                .andExpect(jsonPath("$[0].quantity").value(1))
                .andExpect(jsonPath("$[0].minimumStock").value(3));

        MvcResult historyResult = mockMvc.perform(get("/api/v1/inventory/movements")
                        .header(HttpHeaders.AUTHORIZATION, bearer(ownerToken))
                        .param("productId", cafe.id().toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(4))
                .andExpect(jsonPath("$.content[0].type").value("ADJUSTMENT"))
                .andReturn();
        PageResponse<InventoryMovementResponse> history = readBody(historyResult,
                new TypeReference<PageResponse<InventoryMovementResponse>>() {
                });
        assertThat(history.content()).hasSize(4);

        mockMvc.perform(get("/api/v1/inventory/movements")
                        .header(HttpHeaders.AUTHORIZATION, bearer(ownerToken))
                        .param("productId", cafe.id().toString())
                        .param("type", "ADJUSTMENT"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].quantity").value(-3));

        mockMvc.perform(get("/api/v1/inventory/movements")
                        .header(HttpHeaders.AUTHORIZATION, bearer(ownerToken))
                        .param("productId", arroz.id().toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(0));

        mockMvc.perform(get("/api/v1/inventory/movements")
                        .header(HttpHeaders.AUTHORIZATION, bearer(ownerToken))
                        .param("productId", cafe.id().toString())
                        .param("page", "0").param("size", "2"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content", hasSize(2)))
                .andExpect(jsonPath("$.totalPages").value(2))
                .andExpect(jsonPath("$.first").value(true))
                .andExpect(jsonPath("$.last").value(false));

        mockMvc.perform(get("/api/v1/inventory/movements")
                        .header(HttpHeaders.AUTHORIZATION, bearer(ownerToken))
                        .param("from", Instant.now().toString())
                        .param("to", Instant.now().minus(1, ChronoUnit.DAYS).toString()))
                .andExpect(status().isBadRequest());

        assertThat(customer.document()).isEqualTo("52998224725");
        assertThat(customer.email()).isEqualTo("cliente@exemplo.com");
        assertThat(customer.state()).isEqualTo("SP");
        assertThat(customer.zipCode()).isEqualTo("01310100");
        assertThat(customer.phone()).isEqualTo("(11) 98888-7777");

        mockMvc.perform(post("/api/v1/customers")
                        .header(HttpHeaders.AUTHORIZATION, bearer(ownerToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(new CustomerRequest("Outro Cliente", "529.982.247-25", null, null, null, null, null, null, null))))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("Já existe um cliente com este CPF/CNPJ nesta empresa"));

        mockMvc.perform(post("/api/v1/customers")
                        .header(HttpHeaders.AUTHORIZATION, bearer(ownerToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(new CustomerRequest("Documento Inválido", "111.111.111-11", null, null, null, null, null, null, null))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("CPF/CNPJ inválido"));

        MvcResult updated = mockMvc.perform(put("/api/v1/customers/{id}", customer.id())
                        .header(HttpHeaders.AUTHORIZATION, bearer(ownerToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(new CustomerRequest("Cliente Teste Atualizado", "52998224725", "(11) 97777-6666",
                                "cliente@exemplo.com", "Av. B, 200", "Campinas", "sp", "13010-000", null))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Cliente Teste Atualizado"))
                .andExpect(jsonPath("$.city").value("Campinas"))
                .andExpect(jsonPath("$.state").value("SP"))
                .andReturn();
        customer = readBody(updated, CustomerResponse.class);

        MvcResult searchResult = mockMvc.perform(get("/api/v1/customers")
                        .header(HttpHeaders.AUTHORIZATION, bearer(ownerToken))
                        .param("search", "529982"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].id").value(customer.id().toString()))
                .andReturn();
        assertThat(searchResult.getResponse().getContentAsString()).contains("Cliente Teste Atualizado");

        mockMvc.perform(delete("/api/v1/customers/{id}", customer.id())
                        .header(HttpHeaders.AUTHORIZATION, bearer(ownerToken)))
                .andExpect(status().isNoContent());
        mockMvc.perform(get("/api/v1/customers/{id}", customer.id())
                        .header(HttpHeaders.AUTHORIZATION, bearer(ownerToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.active").value(false));
    }

    @Test
    void salesLifecycleDashboardsAndReports() throws Exception {
        resolveUtcDayPeriod();
        move("/entries", new InventoryMovementRequest(cafe.id(), 5, "Compra fornecedor"));
        move("/exits", new InventoryMovementRequest(cafe.id(), 3, "Venda balcão"));
        move("/losses", new InventoryMovementRequest(cafe.id(), 2, "Avaria"));
        adjust(new InventoryAdjustmentRequest(cafe.id(), 7, "Contagem física"));

        CreateSaleRequest saleRequest = new CreateSaleRequest(
                customer.id(),
                List.of(new SaleItemRequest(cafe.id(), 2, null), new SaleItemRequest(arroz.id(), 1, new BigDecimal("18.00"))),
                new BigDecimal("5.00"),
                PaymentMethod.PIX);

        MvcResult saleResult = mockMvc.perform(post("/api/v1/sales")
                        .header(HttpHeaders.AUTHORIZATION, bearer(ownerToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(saleRequest)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("COMPLETED"))
                .andExpect(jsonPath("$.customerName").value("Cliente Teste"))
                .andExpect(jsonPath("$.subtotal").value(83.80))
                .andExpect(jsonPath("$.discount").value(5.00))
                .andExpect(jsonPath("$.total").value(78.80))
                .andExpect(jsonPath("$.paymentMethod").value("PIX"))
                .andExpect(jsonPath("$.itemCount").value(2))
                .andExpect(jsonPath("$.items", hasSize(2)))
                .andReturn();
        SaleDetailResponse sale1 = readBody(saleResult, SaleDetailResponse.class);
        assertThat(sale1.subtotal()).isEqualByComparingTo("83.80");
        assertThat(sale1.total()).isEqualByComparingTo("78.80");
        assertThat(sale1.items()).extracting(item -> item.lineTotal().stripTrailingZeros())
                .containsExactlyInAnyOrder(new BigDecimal("65.80").stripTrailingZeros(),
                        new BigDecimal("18.00").stripTrailingZeros());

        assertStock(cafe.id(), 5);
        assertStock(arroz.id(), 4);

        MvcResult saleMovements = mockMvc.perform(get("/api/v1/inventory/movements")
                        .header(HttpHeaders.AUTHORIZATION, bearer(ownerToken))
                        .param("productId", cafe.id().toString())
                        .param("type", "SALE"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].quantity").value(-2))
                .andExpect(jsonPath("$.content[0].balanceBefore").value(7))
                .andExpect(jsonPath("$.content[0].balanceAfter").value(5))
                .andExpect(jsonPath("$.content[0].saleId").value(sale1.id().toString()))
                .andReturn();
        assertThat(saleMovements.getResponse().getContentAsString()).contains("Venda ");

        mockMvc.perform(post("/api/v1/sales")
                        .header(HttpHeaders.AUTHORIZATION, bearer(ownerToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(new CreateSaleRequest(null,
                                List.of(new SaleItemRequest(arroz.id(), 2, null)), BigDecimal.ZERO, PaymentMethod.CASH))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.customerName").doesNotExist())
                .andExpect(jsonPath("$.total").value(39.80));
        assertStock(arroz.id(), 2);

        MvcResult sale3Result = mockMvc.perform(post("/api/v1/sales")
                        .header(HttpHeaders.AUTHORIZATION, bearer(ownerToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(new CreateSaleRequest(customer.id(),
                                List.of(new SaleItemRequest(cafe.id(), 1, null)), null, PaymentMethod.PIX))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.total").value(32.90))
                .andReturn();
        SaleDetailResponse sale3 = readBody(sale3Result, SaleDetailResponse.class);
        assertStock(cafe.id(), 4);

        MvcResult cancelledResult = mockMvc.perform(post("/api/v1/sales/{id}/cancel", sale3.id())
                        .header(HttpHeaders.AUTHORIZATION, bearer(ownerToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(new CancelSaleRequest("Cliente desistiu"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CANCELLED"))
                .andExpect(jsonPath("$.cancellationReason").value("Cliente desistiu"))
                .andReturn();
        assertThat(readBody(cancelledResult, SaleDetailResponse.class).cancelledAt()).isNotNull();
        assertStock(cafe.id(), 5);

        mockMvc.perform(post("/api/v1/sales/{id}/cancel", sale3.id())
                        .header(HttpHeaders.AUTHORIZATION, bearer(ownerToken)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("Esta venda já foi cancelada"));

        mockMvc.perform(get("/api/v1/inventory/movements")
                        .header(HttpHeaders.AUTHORIZATION, bearer(ownerToken))
                        .param("productId", cafe.id().toString())
                        .param("type", "SALE_CANCELLATION"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].quantity").value(1))
                .andExpect(jsonPath("$.content[0].saleId").value(sale3.id().toString()));

        mockMvc.perform(post("/api/v1/sales")
                        .header(HttpHeaders.AUTHORIZATION, bearer(ownerToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(new CreateSaleRequest(null,
                                List.of(new SaleItemRequest(cafe.id(), 999, null)), null, PaymentMethod.CASH))))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("Estoque insuficiente para Café Torrado 500g (disponível: 5, solicitado: 999)"));
        assertStock(cafe.id(), 5);

        mockMvc.perform(post("/api/v1/sales")
                        .header(HttpHeaders.AUTHORIZATION, bearer(ownerToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(new CreateSaleRequest(null,
                                List.of(new SaleItemRequest(cafe.id(), 1, null), new SaleItemRequest(cafe.id(), 1, null)),
                                null, PaymentMethod.CASH))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Produto informado mais de uma vez na venda"));

        mockMvc.perform(post("/api/v1/sales")
                        .header(HttpHeaders.AUTHORIZATION, bearer(ownerToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(new CreateSaleRequest(null,
                                List.of(new SaleItemRequest(cafe.id(), 1, null)), new BigDecimal("999.00"), PaymentMethod.CASH))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("O desconto não pode ser maior que o subtotal da venda"));

        mockMvc.perform(post("/api/v1/sales")
                        .header(HttpHeaders.AUTHORIZATION, bearer(ownerToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"items\":[],\"paymentMethod\":\"PIX\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));

        mockMvc.perform(post("/api/v1/sales")
                        .header(HttpHeaders.AUTHORIZATION, bearer(ownerToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"items\":[{\"productId\":\"" + cafe.id() + "\",\"quantity\":1}],\"paymentMethod\":\"BOLETO\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("MALFORMED_REQUEST"));

        MvcResult historyResult = mockMvc.perform(get("/api/v1/customers/{id}/purchases", customer.id())
                        .header(HttpHeaders.AUTHORIZATION, bearer(ownerToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.customerName").value("Cliente Teste"))
                .andExpect(jsonPath("$.purchaseCount").value(1))
                .andExpect(jsonPath("$.totalSpent").value(78.80))
                .andExpect(jsonPath("$.lastPurchaseAt").exists())
                .andExpect(jsonPath("$.purchases", hasSize(2)))
                .andReturn();
        CustomerPurchaseHistoryResponse history = readBody(historyResult, CustomerPurchaseHistoryResponse.class);
        assertThat(history.purchases()).extracting(p -> p.status())
                .containsExactlyInAnyOrder(SaleStatus.COMPLETED, SaleStatus.CANCELLED);

        mockMvc.perform(get("/api/v1/sales")
                        .header(HttpHeaders.AUTHORIZATION, bearer(ownerToken))
                        .param("status", "COMPLETED")
                        .param("customerId", customer.id().toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].total").value(78.80))
                .andExpect(jsonPath("$.content[0].itemCount").value(2))
                .andExpect(jsonPath("$.content[0].customerName").value("Cliente Teste"));

        mockMvc.perform(get("/api/v1/sales")
                        .header(HttpHeaders.AUTHORIZATION, bearer(ownerToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(3));

        mockMvc.perform(get("/api/v1/sales")
                        .header(HttpHeaders.AUTHORIZATION, bearer(ownerToken))
                        .param("status", "CANCELLED"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].id").value(sale3.id().toString()));

        mockMvc.perform(get("/api/v1/sales/{id}", sale1.id())
                        .header(HttpHeaders.AUTHORIZATION, bearer(ownerToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items", hasSize(2)))
                .andExpect(jsonPath("$.status").value("COMPLETED"));

        MvcResult dashboardResult = mockMvc.perform(get("/api/v1/dashboard")
                        .header(HttpHeaders.AUTHORIZATION, bearer(ownerToken))
                        .param("from", dayFrom).param("to", dayTo))
                .andExpect(status().isOk())
                .andReturn();
        DashboardResponse dashboard = readBody(dashboardResult, DashboardResponse.class);
        assertThat(dashboard.revenue()).isEqualByComparingTo("118.60");
        assertThat(dashboard.salesCount()).isEqualTo(2);
        assertThat(dashboard.averageTicket()).isEqualByComparingTo("59.30");
        assertThat(dashboard.totalDiscount()).isEqualByComparingTo("5.00");
        assertThat(dashboard.cancelledSalesCount()).isEqualTo(1);
        assertThat(dashboard.stockCostValue()).isEqualByComparingTo("124.00");
        assertThat(dashboard.stockSaleValue()).isEqualByComparingTo("216.20");
        assertThat(dashboard.activeProductsCount()).isEqualTo(3);
        assertThat(dashboard.lowStockCount()).isEqualTo(2);
        assertThat(dashboard.lowStockProducts()).extracting(LowStockProductResponse::id)
                .containsExactly(feijao.id(), arroz.id());
        assertThat(dashboard.topProducts()).hasSize(2);
        assertThat(dashboard.topProducts().get(0).productId()).isEqualTo(arroz.id());
        assertThat(dashboard.topProducts().get(0).quantitySold()).isEqualTo(3);
        assertThat(dashboard.topProducts().get(0).revenue()).isEqualByComparingTo("57.80");
        assertThat(dashboard.topProducts().get(1).productId()).isEqualTo(cafe.id());
        assertThat(dashboard.topProducts().get(1).quantitySold()).isEqualTo(2);
        assertThat(dashboard.topProducts().get(1).revenue()).isEqualByComparingTo("65.80");
        assertThat(dashboard.paymentMethods()).hasSize(2);
        assertThat(dashboard.paymentMethods().get(0).paymentMethod()).isEqualTo(PaymentMethod.PIX);
        assertThat(dashboard.paymentMethods().get(0).total()).isEqualByComparingTo("78.80");
        assertThat(dashboard.paymentMethods().get(1).paymentMethod()).isEqualTo(PaymentMethod.CASH);
        assertThat(dashboard.paymentMethods().get(1).total()).isEqualByComparingTo("39.80");
        assertThat(dashboard.dailyRevenue()).hasSize(1);
        assertThat(dashboard.dailyRevenue().get(0).revenue()).isEqualByComparingTo("118.60");
        assertThat(dashboard.dailyRevenue().get(0).salesCount()).isEqualTo(2);

        MvcResult salesReportResult = mockMvc.perform(get("/api/v1/reports/sales")
                        .header(HttpHeaders.AUTHORIZATION, bearer(ownerToken))
                        .param("from", dayFrom).param("to", dayTo))
                .andExpect(status().isOk())
                .andReturn();
        SalesReportResponse salesReport = readBody(salesReportResult, SalesReportResponse.class);
        assertThat(salesReport.grossSubtotal()).isEqualByComparingTo("123.60");
        assertThat(salesReport.totalDiscount()).isEqualByComparingTo("5.00");
        assertThat(salesReport.revenue()).isEqualByComparingTo("118.60");
        assertThat(salesReport.salesCount()).isEqualTo(2);
        assertThat(salesReport.averageTicket()).isEqualByComparingTo("59.30");
        assertThat(salesReport.cancelledCount()).isEqualTo(1);
        assertThat(salesReport.cancelledTotal()).isEqualByComparingTo("32.90");
        assertThat(salesReport.byProduct()).hasSize(2);
        assertThat(salesReport.byProduct().get(0).name()).isEqualTo("Arroz Integral 1kg");
        assertThat(salesReport.byProduct().get(0).quantitySold()).isEqualTo(3);
        assertThat(salesReport.byCustomer()).hasSize(2);
        assertThat(salesReport.byCustomer().get(0).name()).isEqualTo("Cliente Teste");
        assertThat(salesReport.byCustomer().get(0).total()).isEqualByComparingTo("78.80");
        assertThat(salesReport.byCustomer().get(1).name()).isEqualTo("Consumidor final");
        assertThat(salesReport.byCustomer().get(1).total()).isEqualByComparingTo("39.80");
        assertThat(salesReport.byPaymentMethod()).hasSize(2);
        assertThat(salesReport.dailyRevenue()).hasSize(1);

        MvcResult inventoryReportResult = mockMvc.perform(get("/api/v1/reports/inventory")
                        .header(HttpHeaders.AUTHORIZATION, bearer(ownerToken))
                        .param("from", dayFrom).param("to", dayTo))
                .andExpect(status().isOk())
                .andReturn();
        InventoryReportResponse inventoryReport = readBody(inventoryReportResult, InventoryReportResponse.class);
        assertThat(inventoryReport.totalProducts()).isEqualTo(3);
        assertThat(inventoryReport.totalUnits()).isEqualTo(8);
        assertThat(inventoryReport.stockCostValue()).isEqualByComparingTo("124.00");
        assertThat(inventoryReport.stockSaleValue()).isEqualByComparingTo("216.20");
        assertThat(inventoryReport.lowStockCount()).isEqualTo(2);
        assertThat(inventoryReport.position()).hasSize(3);
        assertThat(inventoryReport.position().stream()
                .filter(item -> item.productId().equals(arroz.id())).findFirst().orElseThrow().lowStock()).isTrue();
        assertThat(inventoryReport.position().stream()
                .filter(item -> item.productId().equals(cafe.id())).findFirst().orElseThrow().lowStock()).isFalse();

        Map<InventoryMovementType, long[]> movementTotals = new EnumMap<>(InventoryMovementType.class);
        for (var summary : inventoryReport.movementsByType()) {
            movementTotals.put(summary.type(), new long[]{summary.movementCount(), summary.netQuantity()});
        }
        assertThat(movementTotals.get(InventoryMovementType.ENTRY)).containsExactly(1, 5);
        assertThat(movementTotals.get(InventoryMovementType.EXIT)).containsExactly(1, -3);
        assertThat(movementTotals.get(InventoryMovementType.LOSS)).containsExactly(1, -2);
        assertThat(movementTotals.get(InventoryMovementType.ADJUSTMENT)).containsExactly(1, -3);
        assertThat(movementTotals.get(InventoryMovementType.SALE)).containsExactly(4, -6);
        assertThat(movementTotals.get(InventoryMovementType.SALE_CANCELLATION)).containsExactly(1, 1);
        assertThat(inventoryReport.position().stream().mapToInt(item -> item.quantity()).sum()).isEqualTo(8);

        String futureFrom = Instant.now().plus(1, ChronoUnit.DAYS).toString();
        String futureTo = Instant.now().plus(2, ChronoUnit.DAYS).toString();
        DashboardResponse emptyDashboard = readBody(mockMvc.perform(get("/api/v1/dashboard")
                        .header(HttpHeaders.AUTHORIZATION, bearer(ownerToken))
                        .param("from", futureFrom).param("to", futureTo))
                .andExpect(status().isOk()).andReturn(), DashboardResponse.class);
        assertThat(emptyDashboard.revenue()).isEqualByComparingTo("0.00");
        assertThat(emptyDashboard.salesCount()).isZero();
        assertThat(emptyDashboard.averageTicket()).isEqualByComparingTo("0.00");
        assertThat(emptyDashboard.topProducts()).isEmpty();
        assertThat(emptyDashboard.lowStockCount()).isEqualTo(2);

        mockMvc.perform(get("/api/v1/dashboard")
                        .header(HttpHeaders.AUTHORIZATION, bearer(ownerToken))
                        .param("from", futureTo).param("to", futureFrom))
                .andExpect(status().isBadRequest());

        AuthResponse other = registerOwner("Outra Empresa " + shortId(), "Outro Owner", uniqueEmail("outro.owner"), PASSWORD);
        String otherToken = other.accessToken();

        mockMvc.perform(get("/api/v1/customers/{id}", customer.id())
                        .header(HttpHeaders.AUTHORIZATION, bearer(otherToken)))
                .andExpect(status().isNotFound());
        mockMvc.perform(get("/api/v1/customers/{id}/purchases", customer.id())
                        .header(HttpHeaders.AUTHORIZATION, bearer(otherToken)))
                .andExpect(status().isNotFound());
        mockMvc.perform(get("/api/v1/sales/{id}", sale1.id())
                        .header(HttpHeaders.AUTHORIZATION, bearer(otherToken)))
                .andExpect(status().isNotFound());
        mockMvc.perform(post("/api/v1/sales/{id}/cancel", sale1.id())
                        .header(HttpHeaders.AUTHORIZATION, bearer(otherToken)))
                .andExpect(status().isNotFound());
        mockMvc.perform(get("/api/v1/sales")
                        .header(HttpHeaders.AUTHORIZATION, bearer(otherToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(0));
        mockMvc.perform(get("/api/v1/customers")
                        .header(HttpHeaders.AUTHORIZATION, bearer(otherToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(0));
        mockMvc.perform(get("/api/v1/inventory/movements")
                        .header(HttpHeaders.AUTHORIZATION, bearer(otherToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(0));
        mockMvc.perform(get("/api/v1/inventory/alerts")
                        .header(HttpHeaders.AUTHORIZATION, bearer(otherToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(0)));
        mockMvc.perform(get("/api/v1/dashboard")
                        .header(HttpHeaders.AUTHORIZATION, bearer(otherToken))
                        .param("from", dayFrom).param("to", dayTo))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.revenue").value(0))
                .andExpect(jsonPath("$.salesCount").value(0))
                .andExpect(jsonPath("$.activeProductsCount").value(0));
        mockMvc.perform(get("/api/v1/reports/sales")
                        .header(HttpHeaders.AUTHORIZATION, bearer(otherToken))
                        .param("from", dayFrom).param("to", dayTo))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.salesCount").value(0))
                .andExpect(jsonPath("$.byProduct", hasSize(0)))
                .andExpect(jsonPath("$.byCustomer", hasSize(0)));
        mockMvc.perform(get("/api/v1/reports/inventory")
                        .header(HttpHeaders.AUTHORIZATION, bearer(otherToken))
                        .param("from", dayFrom).param("to", dayTo))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalProducts").value(0))
                .andExpect(jsonPath("$.movementsByType", hasSize(0)));

        mockMvc.perform(post("/api/v1/sales")
                        .header(HttpHeaders.AUTHORIZATION, bearer(otherToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(new CreateSaleRequest(null,
                                List.of(new SaleItemRequest(cafe.id(), 1, null)), null, PaymentMethod.CASH))))
                .andExpect(status().isNotFound());

        CustomerResponse otherCustomer = createCustomer(otherToken, "Cliente Teste", "52998224725", null);
        assertThat(otherCustomer.id()).isNotEqualTo(customer.id());
    }

    private void resolveUtcDayPeriod() {
        Instant from = LocalDate.now(ZoneOffset.UTC).atStartOfDay(ZoneOffset.UTC).toInstant();
        Instant to = from.plus(1, ChronoUnit.DAYS).minusMillis(1);
        dayFrom = from.toString();
        dayTo = to.toString();
    }

    private ProductResponse createProduct(String name, String sku, String purchasePrice, String salePrice,
                                          int quantity, int minimumStock) throws Exception {
        CreateProductRequest request = new CreateProductRequest(name, sku, null,
                new BigDecimal(purchasePrice), new BigDecimal(salePrice), quantity, minimumStock, null);
        MvcResult result = mockMvc.perform(post("/api/v1/products")
                        .header(HttpHeaders.AUTHORIZATION, bearer(ownerToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(request)))
                .andExpect(status().isCreated())
                .andReturn();
        return readBody(result, ProductResponse.class);
    }

    private CustomerResponse createCustomer(String token, String name, String document, String email) throws Exception {
        CustomerRequest request = new CustomerRequest(name, document, "(11) 98888-7777", email,
                "Rua A, 100", "São Paulo", "SP", "01310-100", null);
        MvcResult result = mockMvc.perform(post("/api/v1/customers")
                        .header(HttpHeaders.AUTHORIZATION, bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(request)))
                .andExpect(status().isCreated())
                .andReturn();
        return readBody(result, CustomerResponse.class);
    }

    private InventoryMovementResponse move(String path, InventoryMovementRequest request) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/v1/inventory" + path)
                        .header(HttpHeaders.AUTHORIZATION, bearer(ownerToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(request)))
                .andExpect(status().isCreated())
                .andReturn();
        return readBody(result, InventoryMovementResponse.class);
    }

    private InventoryMovementResponse adjust(InventoryAdjustmentRequest request) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/v1/inventory/adjustments")
                        .header(HttpHeaders.AUTHORIZATION, bearer(ownerToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(request)))
                .andExpect(status().isCreated())
                .andReturn();
        return readBody(result, InventoryMovementResponse.class);
    }

    private void assertStock(UUID productId, int expected) throws Exception {
        mockMvc.perform(get("/api/v1/products/{id}", productId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(ownerToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.quantity").value(expected));
    }
}
