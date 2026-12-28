package com.comercialhub;

import com.comercialhub.customer.dto.CustomerRequest;
import com.comercialhub.customer.dto.CustomerResponse;
import com.comercialhub.inventory.dto.InventoryMovementRequest;
import com.comercialhub.membership.MembershipRole;
import com.comercialhub.membership.dto.AddMemberRequest;
import com.comercialhub.product.dto.CreateProductRequest;
import com.comercialhub.product.dto.ProductResponse;
import com.comercialhub.sale.PaymentMethod;
import com.comercialhub.sale.dto.CreateSaleRequest;
import com.comercialhub.sale.dto.SaleDetailResponse;
import com.comercialhub.sale.dto.SaleItemRequest;
import com.comercialhub.security.auth.dto.AuthResponse;
import com.comercialhub.support.AbstractIntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MvcResult;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class SalesConcurrencyAndRolesIntegrationTest extends AbstractIntegrationTest {

    private static final String PASSWORD = "SenhaForte123";

    @Test
    void concurrentSalesNeverDriveStockNegative() throws Exception {
        AuthResponse owner = registerOwner("Empresa Concorrencia " + shortId(), "Owner Concorrencia",
                uniqueEmail("conc.owner"), PASSWORD);
        String token = owner.accessToken();
        UUID companyId = owner.activeCompany().id();

        ProductResponse product = createProduct(token, "Produto Concorrido", "CONC-001",
                "5.00", "10.00", 10, 0);

        String saleBody = json(new CreateSaleRequest(null,
                List.of(new SaleItemRequest(product.id(), 1, null)), null, PaymentMethod.CASH));
        int threads = 12;

        List<Integer> statuses = runConcurrently(threads, i -> mockMvc.perform(post("/api/v1/sales")
                        .header(HttpHeaders.AUTHORIZATION, bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(saleBody))
                .andReturn()
                .getResponse()
                .getStatus());

        assertThat(statuses.stream().filter(status -> status == 201).count()).isEqualTo(10);
        assertThat(statuses.stream().filter(status -> status == 409).count()).isEqualTo(2);

        mockMvc.perform(get("/api/v1/products/{id}", product.id())
                        .header(HttpHeaders.AUTHORIZATION, bearer(token)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.quantity").value(0));

        Integer salesCount = jdbcTemplate.queryForObject(
                "select count(*) from sales where company_id = ?", Integer.class, companyId);
        assertThat(salesCount).isEqualTo(10);

        Integer movementCount = jdbcTemplate.queryForObject(
                "select count(*) from inventory_movements where company_id = ? and type = 'SALE' and product_id = ?",
                Integer.class, companyId, product.id());
        assertThat(movementCount).isEqualTo(10);

        List<Integer> balancesAfter = jdbcTemplate.queryForList("""
                select balance_after from inventory_movements
                where company_id = ? and type = 'SALE' and product_id = ?
                order by balance_after asc
                """, Integer.class, companyId, product.id());
        assertThat(balancesAfter).containsExactly(0, 1, 2, 3, 4, 5, 6, 7, 8, 9);

        Integer negativeBalances = jdbcTemplate.queryForObject("""
                select count(*) from inventory_movements
                where company_id = ? and (balance_before < 0 or balance_after < 0)
                """, Integer.class, companyId);
        assertThat(negativeBalances).isZero();
    }

    @Test
    void concurrentCancellationRestoresStockOnlyOnce() throws Exception {
        AuthResponse owner = registerOwner("Empresa Estorno " + shortId(), "Owner Estorno",
                uniqueEmail("estorno.owner"), PASSWORD);
        String token = owner.accessToken();
        UUID companyId = owner.activeCompany().id();
        ProductResponse product = createProduct(token, "Produto Estorno", "EST-001",
                "4.00", "8.00", 3, 1);

        SaleDetailResponse sale = createSale(token, new CreateSaleRequest(null,
                List.of(new SaleItemRequest(product.id(), 2, null)), null, PaymentMethod.PIX));
        assertThat(currentStock(token, product.id())).isEqualTo(1);

        int threads = 2;
        List<Integer> statuses = runConcurrently(threads, i -> mockMvc.perform(post("/api/v1/sales/{id}/cancel", sale.id())
                        .header(HttpHeaders.AUTHORIZATION, bearer(token)))
                .andReturn()
                .getResponse()
                .getStatus());

        assertThat(statuses).containsExactlyInAnyOrder(200, 409);
        assertThat(currentStock(token, product.id())).isEqualTo(3);

        mockMvc.perform(get("/api/v1/inventory/movements")
                        .header(HttpHeaders.AUTHORIZATION, bearer(token))
                        .param("productId", product.id().toString())
                        .param("type", "SALE_CANCELLATION"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].quantity").value(2))
                .andExpect(jsonPath("$.content[0].balanceAfter").value(3));

        mockMvc.perform(get("/api/v1/sales/{id}", sale.id())
                        .header(HttpHeaders.AUTHORIZATION, bearer(token)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CANCELLED"));
    }

    @Test
    void rolesAreEnforcedAcrossCustomersInventorySalesAndReports() throws Exception {
        AuthResponse owner = registerOwner("Empresa Papeis " + shortId(), "Owner Papeis",
                uniqueEmail("papeis.owner"), PASSWORD);
        String ownerToken = owner.accessToken();
        UUID companyId = owner.activeCompany().id();

        String operatorEmail = uniqueEmail("papeis.operator");
        registerOwner("Empresa do Operador " + shortId(), "Operador Teste", operatorEmail, PASSWORD);
        mockMvc.perform(post("/api/v1/members")
                        .header(HttpHeaders.AUTHORIZATION, bearer(ownerToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(new AddMemberRequest(operatorEmail, MembershipRole.OPERATOR))))
                .andExpect(status().isCreated());

        AuthResponse operator = loginAndSelect(operatorEmail, PASSWORD, companyId);
        assertThat(operator.role()).isEqualTo(MembershipRole.OPERATOR);
        String operatorToken = operator.accessToken();

        ProductResponse product = createProduct(ownerToken, "Produto Papeis", "PAP-001",
                "5.00", "10.00", 5, 1);
        CustomerResponse ownerCustomer = createCustomer(ownerToken, "Cliente do Owner", "52998224725");

        CustomerRequest operatorCustomerRequest = new CustomerRequest(
                "Cliente do Operador", "11.222.333/0001-81", "(11) 95555-4444", "operador@cliente.com",
                "Rua C, 50", "Santos", "SP", "11010-000", null);
        MvcResult customerResult = mockMvc.perform(post("/api/v1/customers")
                        .header(HttpHeaders.AUTHORIZATION, bearer(operatorToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(operatorCustomerRequest)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.document").value("11222333000181"))
                .andReturn();
        CustomerResponse operatorCustomer = readBody(customerResult, CustomerResponse.class);

        mockMvc.perform(put("/api/v1/customers/{id}", operatorCustomer.id())
                        .header(HttpHeaders.AUTHORIZATION, bearer(operatorToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(new CustomerRequest("Cliente do Operador Editado", "11222333000181",
                                "(11) 95555-4444", "operador@cliente.com", "Rua C, 51", "Santos", "SP",
                                "11010-000", null))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Cliente do Operador Editado"));

        mockMvc.perform(put("/api/v1/customers/{id}", operatorCustomer.id())
                        .header(HttpHeaders.AUTHORIZATION, bearer(operatorToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(new CustomerRequest("Cliente do Operador Editado", "11222333000181",
                                "(11) 95555-4444", "operador@cliente.com", "Rua C, 51", "Santos", "SP",
                                "11010-000", false))))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));

        mockMvc.perform(delete("/api/v1/customers/{id}", operatorCustomer.id())
                        .header(HttpHeaders.AUTHORIZATION, bearer(operatorToken)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("ACCESS_DENIED"));

        mockMvc.perform(post("/api/v1/products")
                        .header(HttpHeaders.AUTHORIZATION, bearer(operatorToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(new CreateProductRequest("Sem permissao", "SEM-001", null,
                                new BigDecimal("1.00"), new BigDecimal("2.00"), 1, 0, null))))
                .andExpect(status().isForbidden());
        mockMvc.perform(delete("/api/v1/products/{id}", product.id())
                        .header(HttpHeaders.AUTHORIZATION, bearer(operatorToken)))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/api/v1/inventory/entries")
                        .header(HttpHeaders.AUTHORIZATION, bearer(operatorToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(new InventoryMovementRequest(product.id(), 5, "Operador não pode"))))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/v1/inventory/movements")
                        .header(HttpHeaders.AUTHORIZATION, bearer(operatorToken)))
                .andExpect(status().isOk());

        SaleDetailResponse operatorSale = createSale(operatorToken, new CreateSaleRequest(
                operatorCustomer.id(), List.of(new SaleItemRequest(product.id(), 2, null)),
                null, PaymentMethod.DEBIT_CARD));
        assertThat(operatorSale.total()).isEqualByComparingTo("20.00");
        assertThat(currentStock(ownerToken, product.id())).isEqualTo(3);

        mockMvc.perform(get("/api/v1/sales/{id}", operatorSale.id())
                        .header(HttpHeaders.AUTHORIZATION, bearer(operatorToken)))
                .andExpect(status().isOk());
        mockMvc.perform(post("/api/v1/sales/{id}/cancel", operatorSale.id())
                        .header(HttpHeaders.AUTHORIZATION, bearer(operatorToken)))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/v1/sales/{id}", operatorSale.id())
                        .header(HttpHeaders.AUTHORIZATION, bearer(ownerToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("COMPLETED"));
        assertThat(currentStock(ownerToken, product.id())).isEqualTo(3);

        mockMvc.perform(get("/api/v1/dashboard")
                        .header(HttpHeaders.AUTHORIZATION, bearer(operatorToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.salesCount").value(1));
        mockMvc.perform(get("/api/v1/reports/sales")
                        .header(HttpHeaders.AUTHORIZATION, bearer(operatorToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.salesCount").value(1));
        mockMvc.perform(get("/api/v1/reports/inventory")
                        .header(HttpHeaders.AUTHORIZATION, bearer(operatorToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalProducts").value(1));
        mockMvc.perform(get("/api/v1/customers")
                        .header(HttpHeaders.AUTHORIZATION, bearer(operatorToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(2));

        mockMvc.perform(get("/api/v1/members")
                        .header(HttpHeaders.AUTHORIZATION, bearer(operatorToken)))
                .andExpect(status().isForbidden());
        mockMvc.perform(patch("/api/v1/companies/current")
                        .header(HttpHeaders.AUTHORIZATION, bearer(operatorToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Tentativa\"}"))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/api/v1/sales/{id}/cancel", operatorSale.id())
                        .header(HttpHeaders.AUTHORIZATION, bearer(ownerToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CANCELLED"));
        assertThat(currentStock(ownerToken, product.id())).isEqualTo(5);

        mockMvc.perform(delete("/api/v1/customers/{id}", ownerCustomer.id())
                        .header(HttpHeaders.AUTHORIZATION, bearer(ownerToken)))
                .andExpect(status().isNoContent());
        mockMvc.perform(get("/api/v1/customers/{id}/purchases", ownerCustomer.id())
                        .header(HttpHeaders.AUTHORIZATION, bearer(ownerToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.purchaseCount").value(0));
        mockMvc.perform(post("/api/v1/sales")
                        .header(HttpHeaders.AUTHORIZATION, bearer(ownerToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(new CreateSaleRequest(ownerCustomer.id(),
                                List.of(new SaleItemRequest(product.id(), 1, null)), null, PaymentMethod.CASH))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Cliente inativo não pode ser usado em uma nova venda"));
    }

    private List<Integer> runConcurrently(int threads, ThrowingIntSupplier task) throws Exception {
        ExecutorService executor = Executors.newFixedThreadPool(threads);
        CountDownLatch ready = new CountDownLatch(threads);
        CountDownLatch start = new CountDownLatch(1);
        try {
            List<Callable<Integer>> callables = new ArrayList<>();
            for (int index = 0; index < threads; index++) {
                int taskIndex = index;
                callables.add(() -> {
                    ready.countDown();
                    start.await(10, TimeUnit.SECONDS);
                    return task.apply(taskIndex);
                });
            }
            List<Future<Integer>> futures = new ArrayList<>();
            for (Callable<Integer> callable : callables) {
                futures.add(executor.submit(callable));
            }
            assertThat(ready.await(10, TimeUnit.SECONDS)).isTrue();
            start.countDown();
            List<Integer> statuses = new ArrayList<>();
            for (Future<Integer> future : futures) {
                statuses.add(future.get(30, TimeUnit.SECONDS));
            }
            return statuses;
        } finally {
            executor.shutdownNow();
        }
    }

    @FunctionalInterface
    private interface ThrowingIntSupplier {
        int apply(int index) throws Exception;
    }

    private ProductResponse createProduct(String token, String name, String sku, String purchasePrice,
                                          String salePrice, int quantity, int minimumStock) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/v1/products")
                        .header(HttpHeaders.AUTHORIZATION, bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(new CreateProductRequest(name, sku, null, new BigDecimal(purchasePrice),
                                new BigDecimal(salePrice), quantity, minimumStock, null))))
                .andExpect(status().isCreated())
                .andReturn();
        return readBody(result, ProductResponse.class);
    }

    private CustomerResponse createCustomer(String token, String name, String document) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/v1/customers")
                        .header(HttpHeaders.AUTHORIZATION, bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(new CustomerRequest(name, document, "(11) 98888-7777", "cliente@exemplo.com",
                                "Rua A, 100", "São Paulo", "SP", "01310-100", null))))
                .andExpect(status().isCreated())
                .andReturn();
        return readBody(result, CustomerResponse.class);
    }

    private SaleDetailResponse createSale(String token, CreateSaleRequest request) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/v1/sales")
                        .header(HttpHeaders.AUTHORIZATION, bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(request)))
                .andExpect(status().isCreated())
                .andReturn();
        return readBody(result, SaleDetailResponse.class);
    }

    private int currentStock(String token, UUID productId) throws Exception {
        MvcResult result = mockMvc.perform(get("/api/v1/products/{id}", productId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(token)))
                .andExpect(status().isOk())
                .andReturn();
        return readBody(result, ProductResponse.class).quantity();
    }
}
