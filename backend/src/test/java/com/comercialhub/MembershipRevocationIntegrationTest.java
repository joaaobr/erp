package com.comercialhub;

import com.comercialhub.membership.MembershipRole;
import com.comercialhub.membership.dto.AddMemberRequest;
import com.comercialhub.membership.dto.MembershipResponse;
import com.comercialhub.security.auth.dto.AuthResponse;
import com.comercialhub.security.auth.dto.CompanyAccessResponse;
import com.comercialhub.security.auth.dto.CompanySelectionRequest;
import com.comercialhub.security.auth.dto.LoginResponse;
import com.comercialhub.support.AbstractIntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MvcResult;

import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class MembershipRevocationIntegrationTest extends AbstractIntegrationTest {

    private static final String PASSWORD = "SenhaForte123";

    @Test
    void revokedMembershipInvalidatesTokenImmediatelyAndReactivationRequiresNewSession() throws Exception {
        String emailMember = uniqueEmail("membro");
        AuthResponse owner = registerOwner("Empresa Revogacao " + shortId(), "Owner Revogacao",
                uniqueEmail("owner.rev"), PASSWORD);
        AuthResponse memberOwnCompany = registerOwner("Empresa do Membro " + shortId(), "Bruno Membro",
                emailMember, PASSWORD);

        UUID companyId = owner.activeCompany().id();
        String ownerToken = owner.accessToken();

        MvcResult addResult = mockMvc.perform(post("/api/v1/members")
                        .header(HttpHeaders.AUTHORIZATION, bearer(ownerToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(new AddMemberRequest(emailMember, MembershipRole.OPERATOR))))
                .andExpect(status().isCreated())
                .andReturn();
        MembershipResponse firstMembership = readBody(addResult, MembershipResponse.class);

        AuthResponse memberSession = loginAndSelect(emailMember, PASSWORD, companyId);
        assertThat(memberSession.role()).isEqualTo(MembershipRole.OPERATOR);
        String oldToken = memberSession.accessToken();

        mockMvc.perform(get("/api/v1/products").header(HttpHeaders.AUTHORIZATION, bearer(oldToken)))
                .andExpect(status().isOk());

        mockMvc.perform(delete("/api/v1/members/{id}", firstMembership.id())
                        .header(HttpHeaders.AUTHORIZATION, bearer(ownerToken)))
                .andExpect(status().isNoContent());

        mockMvc.perform(get("/api/v1/products").header(HttpHeaders.AUTHORIZATION, bearer(oldToken)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("TENANT_ACCESS_DENIED"));

        LoginResponse loginAfterRevoke = login(emailMember, PASSWORD);
        assertThat(loginAfterRevoke.companies()).extracting(CompanyAccessResponse::companyId)
                .containsExactly(memberOwnCompany.activeCompany().id());
        mockMvc.perform(post("/api/v1/auth/select-company")
                        .header(HttpHeaders.AUTHORIZATION, bearer(loginAfterRevoke.selectionToken()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(new CompanySelectionRequest(companyId))))
                .andExpect(status().isForbidden());

        MvcResult readdResult = mockMvc.perform(post("/api/v1/members")
                        .header(HttpHeaders.AUTHORIZATION, bearer(ownerToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(new AddMemberRequest(emailMember, MembershipRole.OPERATOR))))
                .andExpect(status().isCreated())
                .andReturn();
        MembershipResponse secondMembership = readBody(readdResult, MembershipResponse.class);
        assertThat(secondMembership.id()).isNotEqualTo(firstMembership.id());

        mockMvc.perform(get("/api/v1/products").header(HttpHeaders.AUTHORIZATION, bearer(oldToken)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("TENANT_ACCESS_DENIED"));

        AuthResponse newSession = loginAndSelect(emailMember, PASSWORD, companyId);
        assertThat(newSession.role()).isEqualTo(MembershipRole.OPERATOR);
        mockMvc.perform(get("/api/v1/products").header(HttpHeaders.AUTHORIZATION, bearer(newSession.accessToken())))
                .andExpect(status().isOk());

        Map<String, Object> counts = jdbcTemplate.queryForMap("""
                select count(*) filter (where status = 'REVOKED') as revoked,
                       count(*) filter (where status = 'ACTIVE') as active
                from company_memberships
                where company_id = ? and user_id = ?
                """, companyId, memberOwnCompany.user().id());
        assertThat(((Number) counts.get("revoked")).longValue()).isEqualTo(1);
        assertThat(((Number) counts.get("active")).longValue()).isEqualTo(1);
    }
}
