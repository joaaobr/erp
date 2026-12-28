package com.comercialhub;

import com.comercialhub.company.CompanyStatus;
import com.comercialhub.company.dto.UpdateCompanyRequest;
import com.comercialhub.membership.MembershipRole;
import com.comercialhub.membership.dto.AddMemberRequest;
import com.comercialhub.membership.dto.MembershipResponse;
import com.comercialhub.product.dto.CreateProductRequest;
import com.comercialhub.security.auth.dto.AuthResponse;
import com.comercialhub.security.auth.dto.CompanyAccessResponse;
import com.comercialhub.security.auth.dto.CompanySelectionRequest;
import com.comercialhub.security.auth.dto.LoginRequest;
import com.comercialhub.security.auth.dto.LoginResponse;
import com.comercialhub.security.auth.dto.RegisterCompanyRequest;
import com.comercialhub.support.AbstractIntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MvcResult;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class AuthFoundationIntegrationTest extends AbstractIntegrationTest {

    private static final String PASSWORD = "SenhaForte123";

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Test
    void registerCompanyCreatesOwnerWithHashedPasswordSessionAndAuditLog() throws Exception {
        String suffix = shortId();
        String companyName = "Loja Alpha " + suffix;
        String emailInput = "Owner." + suffix + "@Teste.com";
        String normalizedEmail = emailInput.toLowerCase(Locale.ROOT);

        AuthResponse auth = registerOwner(companyName, "Maria Silva", emailInput, PASSWORD);

        assertThat(auth.tokenType()).isEqualTo("Bearer");
        assertThat(auth.accessToken()).isNotBlank();
        assertThat(auth.expiresInSeconds()).isEqualTo(7200);
        assertThat(auth.expiresAt()).isAfter(Instant.now());
        assertThat(auth.role()).isEqualTo(MembershipRole.OWNER);
        assertThat(auth.user().email()).isEqualTo(normalizedEmail);
        assertThat(auth.activeCompany().name()).isEqualTo(companyName);
        assertThat(auth.activeCompany().status()).isEqualTo(CompanyStatus.ACTIVE);
        assertThat(auth.activeCompany().createdAt()).isNotNull();
        assertThat(auth.activeCompany().updatedAt()).isNotNull();
        assertThat(auth.companies()).hasSize(1);

        String storedHash = jdbcTemplate.queryForObject(
                "select password_hash from users where email = ?", String.class, normalizedEmail);
        assertThat(storedHash).isNotNull().isNotEqualTo(PASSWORD).startsWith("$2");
        assertThat(passwordEncoder.matches(PASSWORD, storedHash)).isTrue();

        Map<String, Object> audit = jdbcTemplate.queryForMap(
                "select action, entity_id, details from audit_logs where company_id = ? and action = 'company.registered'",
                auth.activeCompany().id());
        assertThat(audit.get("action")).isEqualTo("company.registered");
        assertThat(audit.get("entity_id")).isEqualTo(auth.activeCompany().id());
        assertThat(audit.get("details").toString()).contains(normalizedEmail);

        mockMvc.perform(get("/api/v1/auth/me").header(HttpHeaders.AUTHORIZATION, bearer(auth.accessToken())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.user.email").value(normalizedEmail))
                .andExpect(jsonPath("$.activeCompany.name").value(companyName))
                .andExpect(jsonPath("$.role").value("OWNER"))
                .andExpect(jsonPath("$.companies", hasSize(1)))
                .andExpect(jsonPath("$.companies[0].companyId").value(auth.activeCompany().id().toString()));

        mockMvc.perform(get("/api/v1/companies/current").header(HttpHeaders.AUTHORIZATION, bearer(auth.accessToken())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value(companyName))
                .andExpect(jsonPath("$.status").value("ACTIVE"));

        UpdateCompanyRequest update = new UpdateCompanyRequest(
                null, "Loja Alpha LTDA", "12.345.678/0001-90", "CONTATO@LOJA.COM", "11999990000");
        mockMvc.perform(patch("/api/v1/companies/current")
                        .header(HttpHeaders.AUTHORIZATION, bearer(auth.accessToken()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(update)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value(companyName))
                .andExpect(jsonPath("$.legalName").value("Loja Alpha LTDA"))
                .andExpect(jsonPath("$.document").value("12.345.678/0001-90"))
                .andExpect(jsonPath("$.email").value("contato@loja.com"))
                .andExpect(jsonPath("$.phone").value("11999990000"));

        Integer updatedAudits = jdbcTemplate.queryForObject(
                "select count(*) from audit_logs where company_id = ? and action = 'company.updated'",
                Integer.class, auth.activeCompany().id());
        assertThat(updatedAudits).isEqualTo(1);
    }

    @Test
    void duplicateEmailIsRejectedCaseInsensitively() throws Exception {
        String email = uniqueEmail("dup");
        registerOwner(uniqueName("Empresa A"), "User One", email, PASSWORD);

        RegisterCompanyRequest duplicate = new RegisterCompanyRequest(
                "Empresa B", "User Two", email.toUpperCase(Locale.ROOT), PASSWORD);

        mockMvc.perform(post("/api/v1/auth/register-company")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(duplicate)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("CONFLICT"))
                .andExpect(jsonPath("$.message").value("E-mail já cadastrado"));
    }

    @Test
    void invalidRegistrationPayloadReturnsFieldErrors() throws Exception {
        RegisterCompanyRequest invalid = new RegisterCompanyRequest("", "A", "nao-e-email", "curta");

        mockMvc.perform(post("/api/v1/auth/register-company")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(invalid)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.fieldErrors.companyName").exists())
                .andExpect(jsonPath("$.fieldErrors.userName").exists())
                .andExpect(jsonPath("$.fieldErrors.email").exists())
                .andExpect(jsonPath("$.fieldErrors.password").exists());
    }

    @Test
    void loginIsTwoStepAndSelectionTokenCannotAccessProtectedResources() throws Exception {
        String email = uniqueEmail("login");
        AuthResponse registered = registerOwner(uniqueName("Empresa Login"), "João Login", email, PASSWORD);

        LoginResponse login = login(email, PASSWORD);
        assertThat(login.selectionToken()).isNotBlank();
        assertThat(login.tokenType()).isEqualTo("Bearer");
        assertThat(login.expiresInSeconds()).isEqualTo(600);
        assertThat(login.companies()).extracting(CompanyAccessResponse::companyId)
                .containsExactly(registered.activeCompany().id());

        mockMvc.perform(get("/api/v1/auth/me")
                        .header(HttpHeaders.AUTHORIZATION, bearer(login.selectionToken())))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"));

        AuthResponse session = selectCompany(login.selectionToken(), registered.activeCompany().id());
        assertThat(session.role()).isEqualTo(MembershipRole.OWNER);
        assertThat(session.accessToken()).isNotBlank().isNotEqualTo(login.selectionToken());
        assertThat(session.activeCompany().id()).isEqualTo(registered.activeCompany().id());

        mockMvc.perform(post("/api/v1/auth/select-company")
                        .header(HttpHeaders.AUTHORIZATION, bearer(session.accessToken()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(new CompanySelectionRequest(registered.activeCompany().id()))))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"));

        Object lastLogin = jdbcTemplate.queryForObject(
                "select last_login_at from users where email = ?", Object.class, email);
        assertThat(lastLogin).isNotNull();

        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(new LoginRequest(email, "SenhaErrada123"))))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.message").value("E-mail ou senha inválidos"));

        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(new LoginRequest(uniqueEmail("fantasma"), PASSWORD))))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
    }

    @Test
    void multiCompanyUserSelectsAndSwitchesCompaniesWithRoleEnforcement() throws Exception {
        String suffix = shortId();
        String emailA = "owner.a." + suffix + "@teste.com";
        String emailB = "owner.b." + suffix + "@teste.com";
        AuthResponse ownerA = registerOwner("Alpha " + suffix, "Owner A", emailA, PASSWORD);
        AuthResponse ownerB = registerOwner("Beta " + suffix, "Owner B", emailB, PASSWORD);

        MvcResult addResult = mockMvc.perform(post("/api/v1/members")
                        .header(HttpHeaders.AUTHORIZATION, bearer(ownerB.accessToken()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(new AddMemberRequest(emailA, MembershipRole.OPERATOR))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.userEmail").value(emailA))
                .andExpect(jsonPath("$.role").value("OPERATOR"))
                .andExpect(jsonPath("$.status").value("ACTIVE"))
                .andReturn();
        MembershipResponse added = readBody(addResult, MembershipResponse.class);
        assertThat(added.userId()).isEqualTo(ownerA.user().id());

        LoginResponse login = login(emailA, PASSWORD);
        assertThat(login.companies()).hasSize(2);
        assertThat(login.companies()).extracting(CompanyAccessResponse::companyId)
                .containsExactly(ownerA.activeCompany().id(), ownerB.activeCompany().id());
        assertThat(login.companies()).extracting(CompanyAccessResponse::role)
                .containsExactly(MembershipRole.OWNER, MembershipRole.OPERATOR);

        AuthResponse sessionA = selectCompany(login.selectionToken(), ownerA.activeCompany().id());
        assertThat(sessionA.role()).isEqualTo(MembershipRole.OWNER);

        AuthResponse sessionB = switchCompany(sessionA.accessToken(), ownerB.activeCompany().id());
        assertThat(sessionB.activeCompany().id()).isEqualTo(ownerB.activeCompany().id());
        assertThat(sessionB.role()).isEqualTo(MembershipRole.OPERATOR);
        assertThat(sessionB.companies()).hasSize(2);
        assertThat(sessionB.accessToken()).isNotEqualTo(sessionA.accessToken());

        mockMvc.perform(get("/api/v1/products").header(HttpHeaders.AUTHORIZATION, bearer(sessionB.accessToken())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content", hasSize(0)))
                .andExpect(jsonPath("$.totalElements").value(0));

        CreateProductRequest productRequest = new CreateProductRequest(
                "Produto Bloqueado", "BLOQ-001", null, new BigDecimal("10.00"), new BigDecimal("20.00"), 1, 0, null);
        mockMvc.perform(post("/api/v1/products")
                        .header(HttpHeaders.AUTHORIZATION, bearer(sessionB.accessToken()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(productRequest)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("ACCESS_DENIED"));

        mockMvc.perform(get("/api/v1/members").header(HttpHeaders.AUTHORIZATION, bearer(sessionB.accessToken())))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("ACCESS_DENIED"));

        AuthResponse backToA = switchCompany(sessionB.accessToken(), ownerA.activeCompany().id());
        assertThat(backToA.activeCompany().id()).isEqualTo(ownerA.activeCompany().id());
        assertThat(backToA.role()).isEqualTo(MembershipRole.OWNER);

        AuthResponse ownerC = registerOwner(uniqueName("Gamma"), "Owner C", uniqueEmail("ownerc"), PASSWORD);
        mockMvc.perform(post("/api/v1/auth/switch-company")
                        .header(HttpHeaders.AUTHORIZATION, bearer(backToA.accessToken()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(new CompanySelectionRequest(ownerC.activeCompany().id()))))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));

        LoginResponse freshLogin = login(emailA, PASSWORD);
        mockMvc.perform(post("/api/v1/auth/select-company")
                        .header(HttpHeaders.AUTHORIZATION, bearer(freshLogin.selectionToken()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(new CompanySelectionRequest(ownerC.activeCompany().id()))))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));
    }

    @Test
    void openApiDocumentationAndHealthEndpointArePubliclyAvailable() throws Exception {
        mockMvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.info.title").value("ComercialHub API"))
                .andExpect(jsonPath("$.paths['/api/v1/auth/login']").exists())
                .andExpect(jsonPath("$.paths['/api/v1/products']").exists())
                .andExpect(jsonPath("$.components.securitySchemes.bearerAuth").exists());

        mockMvc.perform(get("/actuator/health"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UP"));
    }

    @Test
    void corsPreflightAllowsConfiguredFrontendOrigin() throws Exception {
        mockMvc.perform(options("/api/v1/products")
                        .header(HttpHeaders.ORIGIN, "http://localhost:5173")
                        .header(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD, "POST")
                        .header(HttpHeaders.ACCESS_CONTROL_REQUEST_HEADERS, "Authorization, Content-Type"))
                .andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN, "http://localhost:5173"));
    }

    private AuthResponse switchCompany(String accessToken, UUID companyId) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/v1/auth/switch-company")
                        .header(HttpHeaders.AUTHORIZATION, bearer(accessToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(new CompanySelectionRequest(companyId))))
                .andExpect(status().isOk())
                .andReturn();
        return readBody(result, AuthResponse.class);
    }
}
