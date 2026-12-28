package com.comercialhub;

import com.comercialhub.membership.MembershipRole;
import com.comercialhub.membership.dto.AddMemberRequest;
import com.comercialhub.product.dto.CreateProductRequest;
import com.comercialhub.product.dto.ProductResponse;
import com.comercialhub.product.dto.UpdateProductRequest;
import com.comercialhub.security.auth.dto.AuthResponse;
import com.comercialhub.support.AbstractIntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MvcResult;

import java.math.BigDecimal;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class TenantIsolationIntegrationTest extends AbstractIntegrationTest {

    private static final String PASSWORD = "SenhaForte123";

    @Test
    void productsAreIsolatedByCompanyAndClientSuppliedCompanyIdIsIgnored() throws Exception {
        String suffix = shortId();
        AuthResponse companyA = registerOwner("Loja A " + suffix, "Owner A", uniqueEmail("loja.a"), PASSWORD);
        AuthResponse companyB = registerOwner("Loja B " + suffix, "Owner B", uniqueEmail("loja.b"), PASSWORD);
        UUID aId = companyA.activeCompany().id();
        UUID bId = companyB.activeCompany().id();
        String tokenA = companyA.accessToken();
        String tokenB = companyB.accessToken();

        String rawCreateA = """
                {"name":"Café Torrado 500g","sku":" sku-001 ","description":"  Grãos selecionados  ",
                 "purchasePrice":18.50,"salePrice":32.90,"quantity":10,"minimumStock":3}
                """;
        MvcResult createdA = mockMvc.perform(post("/api/v1/products")
                        .header(HttpHeaders.AUTHORIZATION, bearer(tokenA))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(rawCreateA))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.companyId").value(aId.toString()))
                .andExpect(jsonPath("$.sku").value("SKU-001"))
                .andExpect(jsonPath("$.name").value("Café Torrado 500g"))
                .andExpect(jsonPath("$.description").value("Grãos selecionados"))
                .andExpect(jsonPath("$.quantity").value(10))
                .andExpect(jsonPath("$.minimumStock").value(3))
                .andExpect(jsonPath("$.active").value(true))
                .andReturn();
        ProductResponse productA = readBody(createdA, ProductResponse.class);
        assertThat(productA.purchasePrice()).isEqualByComparingTo("18.50");
        assertThat(productA.salePrice()).isEqualByComparingTo("32.90");

        mockMvc.perform(post("/api/v1/products")
                        .header(HttpHeaders.AUTHORIZATION, bearer(tokenA))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(new CreateProductRequest("Outro", "Sku-001", null,
                                new BigDecimal("1.00"), new BigDecimal("2.00"), 1, 0, null))))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("CONFLICT"));

        MvcResult createdB = mockMvc.perform(post("/api/v1/products")
                        .header(HttpHeaders.AUTHORIZATION, bearer(tokenB))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(new CreateProductRequest("Produto B", "SKU-001", null,
                                new BigDecimal("5.00"), new BigDecimal("9.90"), 4, 1, null))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.companyId").value(bId.toString()))
                .andReturn();
        ProductResponse productB = readBody(createdB, ProductResponse.class);

        mockMvc.perform(get("/api/v1/products").header(HttpHeaders.AUTHORIZATION, bearer(tokenA)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].id").value(productA.id().toString()));
        mockMvc.perform(get("/api/v1/products").header(HttpHeaders.AUTHORIZATION, bearer(tokenB)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].id").value(productB.id().toString()));

        mockMvc.perform(get("/api/v1/products/{id}", productA.id()).header(HttpHeaders.AUTHORIZATION, bearer(tokenB)))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("RESOURCE_NOT_FOUND"));

        UpdateProductRequest updateA = new UpdateProductRequest("Alterado por B", "SKU-001", null,
                new BigDecimal("0.01"), new BigDecimal("0.02"), 0, false);
        mockMvc.perform(put("/api/v1/products/{id}", productA.id())
                        .header(HttpHeaders.AUTHORIZATION, bearer(tokenB))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(updateA)))
                .andExpect(status().isNotFound());
        mockMvc.perform(delete("/api/v1/products/{id}", productA.id())
                        .header(HttpHeaders.AUTHORIZATION, bearer(tokenB)))
                .andExpect(status().isNotFound());
        mockMvc.perform(get("/api/v1/products/{id}", productA.id()).header(HttpHeaders.AUTHORIZATION, bearer(tokenA)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Café Torrado 500g"))
                .andExpect(jsonPath("$.active").value(true));

        mockMvc.perform(get("/api/v1/products")
                        .header(HttpHeaders.AUTHORIZATION, bearer(tokenA))
                        .header("X-Company-Id", bId.toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].companyId").value(aId.toString()));
        mockMvc.perform(get("/api/v1/products")
                        .header(HttpHeaders.AUTHORIZATION, bearer(tokenB))
                        .header("X-Company-Id", aId.toString())
                        .param("companyId", aId.toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content", hasSize(1)))
                .andExpect(jsonPath("$.content[0].companyId").value(bId.toString()));

        String spoofedBody = """
                {"companyId":"%s","name":"Produto com spoof","sku":"SPOOF-001","purchasePrice":1.00,
                 "salePrice":2.00,"quantity":1,"minimumStock":0}
                """.formatted(bId);
        mockMvc.perform(post("/api/v1/products")
                        .header(HttpHeaders.AUTHORIZATION, bearer(tokenA))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(spoofedBody))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.companyId").value(aId.toString()));
        mockMvc.perform(get("/api/v1/products").header(HttpHeaders.AUTHORIZATION, bearer(tokenB)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1));

        Integer productAudits = jdbcTemplate.queryForObject(
                "select count(*) from audit_logs where company_id = ? and action = 'product.created'",
                Integer.class, aId);
        assertThat(productAudits).isEqualTo(2);

        UpdateProductRequest updateOwn = new UpdateProductRequest("Café Torrado 500g Premium", "sku-001",
                "Nova descrição", new BigDecimal("19.00"), new BigDecimal("36.50"), 5, true);
        mockMvc.perform(put("/api/v1/products/{id}", productA.id())
                        .header(HttpHeaders.AUTHORIZATION, bearer(tokenA))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(updateOwn)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.sku").value("SKU-001"))
                .andExpect(jsonPath("$.name").value("Café Torrado 500g Premium"))
                .andExpect(jsonPath("$.quantity").value(10))
                .andExpect(jsonPath("$.minimumStock").value(5));
        mockMvc.perform(get("/api/v1/products/{id}", productB.id()).header(HttpHeaders.AUTHORIZATION, bearer(tokenB)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Produto B"));

        mockMvc.perform(delete("/api/v1/products/{id}", productA.id())
                        .header(HttpHeaders.AUTHORIZATION, bearer(tokenA)))
                .andExpect(status().isNoContent());
        mockMvc.perform(get("/api/v1/products/{id}", productA.id()).header(HttpHeaders.AUTHORIZATION, bearer(tokenA)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.active").value(false));
        mockMvc.perform(get("/api/v1/products")
                        .header(HttpHeaders.AUTHORIZATION, bearer(tokenA))
                        .param("active", "true"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content", hasSize(1)))
                .andExpect(jsonPath("$.content[0].sku").value("SPOOF-001"));
        mockMvc.perform(get("/api/v1/products/{id}", productB.id()).header(HttpHeaders.AUTHORIZATION, bearer(tokenB)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.active").value(true));
    }

    @Test
    void productListSupportsSearchFilterPaginationAndRejectsInvalidParams() throws Exception {
        AuthResponse owner = registerOwner(uniqueName("Empresa Catalogo"), "Owner Catalogo",
                uniqueEmail("catalogo"), PASSWORD);
        String token = owner.accessToken();

        createProduct(token, "Acucar Refinado 1kg", "ACU-001", 10, 2, false);
        createProduct(token, "Arroz Integral 1kg", "ARR-002", 8, 2, true);
        createProduct(token, "Arroz Tipo 1 5kg", "ARR-001", 12, 3, true);
        createProduct(token, "Feijao Carioca 1kg", "FEI-001", 15, 5, true);

        mockMvc.perform(get("/api/v1/products").header(HttpHeaders.AUTHORIZATION, bearer(token))
                        .param("search", "arroz"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(2))
                .andExpect(jsonPath("$.content[0].sku").value("ARR-002"))
                .andExpect(jsonPath("$.content[1].sku").value("ARR-001"));
        mockMvc.perform(get("/api/v1/products").header(HttpHeaders.AUTHORIZATION, bearer(token))
                        .param("search", "fei"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].sku").value("FEI-001"));
        mockMvc.perform(get("/api/v1/products").header(HttpHeaders.AUTHORIZATION, bearer(token))
                        .param("search", "5kg"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].sku").value("ARR-001"));

        mockMvc.perform(get("/api/v1/products").header(HttpHeaders.AUTHORIZATION, bearer(token))
                        .param("search", "%"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(0));

        mockMvc.perform(get("/api/v1/products").header(HttpHeaders.AUTHORIZATION, bearer(token))
                        .param("active", "true"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(3));
        mockMvc.perform(get("/api/v1/products").header(HttpHeaders.AUTHORIZATION, bearer(token))
                        .param("active", "false"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].sku").value("ACU-001"));

        mockMvc.perform(get("/api/v1/products").header(HttpHeaders.AUTHORIZATION, bearer(token))
                        .param("page", "0").param("size", "2"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content", hasSize(2)))
                .andExpect(jsonPath("$.content[0].sku").value("ACU-001"))
                .andExpect(jsonPath("$.content[1].sku").value("ARR-002"))
                .andExpect(jsonPath("$.page").value(0))
                .andExpect(jsonPath("$.size").value(2))
                .andExpect(jsonPath("$.totalElements").value(4))
                .andExpect(jsonPath("$.totalPages").value(2))
                .andExpect(jsonPath("$.first").value(true))
                .andExpect(jsonPath("$.last").value(false));

        mockMvc.perform(get("/api/v1/products").header(HttpHeaders.AUTHORIZATION, bearer(token))
                        .param("page", "1").param("size", "2"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].sku").value("ARR-001"))
                .andExpect(jsonPath("$.content[1].sku").value("FEI-001"))
                .andExpect(jsonPath("$.first").value(false))
                .andExpect(jsonPath("$.last").value(true));

        mockMvc.perform(get("/api/v1/products").header(HttpHeaders.AUTHORIZATION, bearer(token))
                        .param("active", "true").param("page", "1").param("size", "2"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content", hasSize(1)))
                .andExpect(jsonPath("$.content[0].sku").value("FEI-001"))
                .andExpect(jsonPath("$.totalElements").value(3))
                .andExpect(jsonPath("$.totalPages").value(2))
                .andExpect(jsonPath("$.last").value(true));

        mockMvc.perform(get("/api/v1/products").header(HttpHeaders.AUTHORIZATION, bearer(token))
                        .param("active", "true").param("search", "arroz")
                        .param("page", "0").param("size", "2"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(2))
                .andExpect(jsonPath("$.content[0].sku").value("ARR-002"))
                .andExpect(jsonPath("$.content[1].sku").value("ARR-001"));

        mockMvc.perform(get("/api/v1/products").header(HttpHeaders.AUTHORIZATION, bearer(token))
                        .param("size", "101"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));
        mockMvc.perform(get("/api/v1/products").header(HttpHeaders.AUTHORIZATION, bearer(token))
                        .param("page", "-1"))
                .andExpect(status().isBadRequest());
        mockMvc.perform(get("/api/v1/products").header(HttpHeaders.AUTHORIZATION, bearer(token))
                        .param("active", "talvez"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_REQUEST"));
        mockMvc.perform(get("/api/v1/products/nao-e-uuid").header(HttpHeaders.AUTHORIZATION, bearer(token)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_REQUEST"));
    }

    @Test
    void productValidationUpdateConflictAndRoleRestrictions() throws Exception {
        AuthResponse owner = registerOwner(uniqueName("Empresa Produtos"), "Owner Produtos",
                uniqueEmail("produtos"), PASSWORD);
        String ownerToken = owner.accessToken();

        String emailOperator = uniqueEmail("operador");
        registerOwner(uniqueName("Empresa Operador"), "Operador", emailOperator, PASSWORD);
        mockMvc.perform(post("/api/v1/members")
                        .header(HttpHeaders.AUTHORIZATION, bearer(ownerToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(new AddMemberRequest(emailOperator, MembershipRole.OPERATOR))))
                .andExpect(status().isCreated());
        AuthResponse operatorSession = loginAndSelect(emailOperator, PASSWORD, owner.activeCompany().id());
        String operatorToken = operatorSession.accessToken();

        ProductResponse first = createProduct(ownerToken, "Produto Um", "UPD-001", 7, 1, true);
        ProductResponse second = createProduct(ownerToken, "Produto Dois", "UPD-002", 3, 1, true);

        String invalidBody = """
                {"name":"","sku":"","purchasePrice":-1.00,"salePrice":10.999,"quantity":-1,"minimumStock":-1}
                """;
        mockMvc.perform(post("/api/v1/products")
                        .header(HttpHeaders.AUTHORIZATION, bearer(ownerToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(invalidBody))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.fieldErrors.name").exists())
                .andExpect(jsonPath("$.fieldErrors.sku").exists())
                .andExpect(jsonPath("$.fieldErrors.purchasePrice").exists())
                .andExpect(jsonPath("$.fieldErrors.salePrice").exists())
                .andExpect(jsonPath("$.fieldErrors.quantity").exists())
                .andExpect(jsonPath("$.fieldErrors.minimumStock").exists());

        UpdateProductRequest conflicting = new UpdateProductRequest("Produto Dois", " upd-001 ", null,
                new BigDecimal("5.00"), new BigDecimal("9.00"), 2, null);
        mockMvc.perform(put("/api/v1/products/{id}", second.id())
                        .header(HttpHeaders.AUTHORIZATION, bearer(ownerToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(conflicting)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("CONFLICT"));

        UpdateProductRequest validUpdate = new UpdateProductRequest("Produto Dois Atualizado", "upd-002",
                "Descrição atualizada", new BigDecimal("6.50"), new BigDecimal("12.90"), 4, null);
        mockMvc.perform(put("/api/v1/products/{id}", second.id())
                        .header(HttpHeaders.AUTHORIZATION, bearer(ownerToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(validUpdate)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.sku").value("UPD-002"))
                .andExpect(jsonPath("$.name").value("Produto Dois Atualizado"))
                .andExpect(jsonPath("$.quantity").value(3))
                .andExpect(jsonPath("$.minimumStock").value(4))
                .andExpect(jsonPath("$.active").value(true));

        mockMvc.perform(get("/api/v1/products/{id}", first.id())
                        .header(HttpHeaders.AUTHORIZATION, bearer(operatorToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.sku").value("UPD-001"));
        mockMvc.perform(put("/api/v1/products/{id}", second.id())
                        .header(HttpHeaders.AUTHORIZATION, bearer(operatorToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(validUpdate)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("ACCESS_DENIED"));
        mockMvc.perform(delete("/api/v1/products/{id}", second.id())
                        .header(HttpHeaders.AUTHORIZATION, bearer(operatorToken)))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/api/v1/products")
                        .header(HttpHeaders.AUTHORIZATION, bearer(operatorToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(new CreateProductRequest("Sem permissão", "SEM-001", null,
                                new BigDecimal("1.00"), new BigDecimal("2.00"), 1, 0, null))))
                .andExpect(status().isForbidden());

        mockMvc.perform(delete("/api/v1/products/{id}", first.id())
                        .header(HttpHeaders.AUTHORIZATION, bearer(ownerToken)))
                .andExpect(status().isNoContent());
        mockMvc.perform(delete("/api/v1/products/{id}", first.id())
                        .header(HttpHeaders.AUTHORIZATION, bearer(ownerToken)))
                .andExpect(status().isNoContent());
        mockMvc.perform(get("/api/v1/products/{id}", first.id())
                        .header(HttpHeaders.AUTHORIZATION, bearer(ownerToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.active").value(false));

        UUID inexistente = UUID.randomUUID();
        mockMvc.perform(get("/api/v1/products/{id}", inexistente)
                        .header(HttpHeaders.AUTHORIZATION, bearer(ownerToken)))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("RESOURCE_NOT_FOUND"));
        mockMvc.perform(put("/api/v1/products/{id}", inexistente)
                        .header(HttpHeaders.AUTHORIZATION, bearer(ownerToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(validUpdate)))
                .andExpect(status().isNotFound());
    }

    private ProductResponse createProduct(String token, String name, String sku, int quantity,
                                          int minimumStock, boolean active) throws Exception {
        CreateProductRequest request = new CreateProductRequest(name, sku, null,
                new BigDecimal("10.00"), new BigDecimal("20.00"), quantity, minimumStock, active);
        MvcResult result = mockMvc.perform(post("/api/v1/products")
                        .header(HttpHeaders.AUTHORIZATION, bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(request)))
                .andExpect(status().isCreated())
                .andReturn();
        return readBody(result, ProductResponse.class);
    }
}
