package com.comercialhub.support;

import com.comercialhub.security.auth.dto.AuthResponse;
import com.comercialhub.security.auth.dto.CompanySelectionRequest;
import com.comercialhub.security.auth.dto.LoginRequest;
import com.comercialhub.security.auth.dto.LoginResponse;
import com.comercialhub.security.auth.dto.RegisterCompanyRequest;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.utility.DockerImageName;

import java.nio.charset.StandardCharsets;
import java.util.UUID;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
public abstract class AbstractIntegrationTest {

    static final PostgreSQLContainer<?> POSTGRES =
            new PostgreSQLContainer<>(DockerImageName.parse("postgres:16-alpine"))
                    .withDatabaseName("comercialhub_test")
                    .withUsername("comercialhub")
                    .withPassword("comercialhub");

    static {
        POSTGRES.start();
    }

    @DynamicPropertySource
    static void registerDatasource(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        registry.add("spring.datasource.username", POSTGRES::getUsername);
        registry.add("spring.datasource.password", POSTGRES::getPassword);
    }

    @Autowired
    protected MockMvc mockMvc;

    @Autowired
    protected ObjectMapper objectMapper;

    @Autowired
    protected JdbcTemplate jdbcTemplate;

    protected static String shortId() {
        return UUID.randomUUID().toString().substring(0, 8);
    }

    protected static String uniqueEmail(String prefix) {
        return prefix + "." + shortId() + "@teste.com";
    }

    protected static String uniqueName(String prefix) {
        return prefix + " " + shortId();
    }

    protected static String bearer(String token) {
        return "Bearer " + token;
    }

    protected static String authorization() {
        return HttpHeaders.AUTHORIZATION;
    }

    protected String json(Object value) throws Exception {
        return objectMapper.writeValueAsString(value);
    }

    protected AuthResponse registerOwner(String companyName, String userName, String email, String password) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/v1/auth/register-company")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(new RegisterCompanyRequest(companyName, userName, email, password))))
                .andExpect(status().isCreated())
                .andReturn();
        return readBody(result, AuthResponse.class);
    }

    protected LoginResponse login(String email, String password) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(new LoginRequest(email, password))))
                .andExpect(status().isOk())
                .andReturn();
        return readBody(result, LoginResponse.class);
    }

    protected AuthResponse selectCompany(String selectionToken, UUID companyId) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/v1/auth/select-company")
                        .header(HttpHeaders.AUTHORIZATION, bearer(selectionToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(new CompanySelectionRequest(companyId))))
                .andExpect(status().isOk())
                .andReturn();
        return readBody(result, AuthResponse.class);
    }

    protected AuthResponse loginAndSelect(String email, String password, UUID companyId) throws Exception {
        LoginResponse loginResponse = login(email, password);
        return selectCompany(loginResponse.selectionToken(), companyId);
    }

    protected <T> T readBody(MvcResult result, Class<T> type) throws Exception {
        return objectMapper.readValue(result.getResponse().getContentAsString(StandardCharsets.UTF_8), type);
    }

    protected <T> T readBody(MvcResult result, TypeReference<T> type) throws Exception {
        return objectMapper.readValue(result.getResponse().getContentAsString(StandardCharsets.UTF_8), type);
    }
}
