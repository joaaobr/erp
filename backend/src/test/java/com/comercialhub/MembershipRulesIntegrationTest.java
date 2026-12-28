package com.comercialhub;

import com.comercialhub.membership.MembershipRole;
import com.comercialhub.membership.dto.AddMemberRequest;
import com.comercialhub.membership.dto.MembershipResponse;
import com.comercialhub.membership.dto.UpdateMemberRoleRequest;
import com.comercialhub.security.auth.dto.AuthResponse;
import com.comercialhub.support.AbstractIntegrationTest;
import com.fasterxml.jackson.core.type.TypeReference;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MvcResult;

import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class MembershipRulesIntegrationTest extends AbstractIntegrationTest {

    private static final String PASSWORD = "SenhaForte123";

    @Test
    void membershipRulesEnforceHierarchyAndLastOwnerProtection() throws Exception {
        String suffix = shortId();
        AuthResponse owner1 = registerOwner("Empresa Regras " + suffix, "Ana Owner", uniqueEmail("owner1"), PASSWORD);
        String email2 = uniqueEmail("bruno");
        String email3 = uniqueEmail("carla");
        registerOwner("Empresa Bruno " + suffix, "Bruno Admin", email2, PASSWORD);
        registerOwner("Empresa Carla " + suffix, "Carla Operator", email3, PASSWORD);

        UUID companyId = owner1.activeCompany().id();
        String owner1Token = owner1.accessToken();

        MvcResult addAdminResult = mockMvc.perform(post("/api/v1/members")
                        .header(HttpHeaders.AUTHORIZATION, bearer(owner1Token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(new AddMemberRequest(email2, MembershipRole.ADMIN))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.role").value("ADMIN"))
                .andExpect(jsonPath("$.status").value("ACTIVE"))
                .andReturn();
        MembershipResponse adminMembership = readBody(addAdminResult, MembershipResponse.class);

        MvcResult addOperatorResult = mockMvc.perform(post("/api/v1/members")
                        .header(HttpHeaders.AUTHORIZATION, bearer(owner1Token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(new AddMemberRequest(email3, MembershipRole.OPERATOR))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.role").value("OPERATOR"))
                .andReturn();
        MembershipResponse operatorMembership = readBody(addOperatorResult, MembershipResponse.class);

        mockMvc.perform(post("/api/v1/members")
                        .header(HttpHeaders.AUTHORIZATION, bearer(owner1Token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(new AddMemberRequest(email3, MembershipRole.OPERATOR))))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("CONFLICT"));

        mockMvc.perform(post("/api/v1/members")
                        .header(HttpHeaders.AUTHORIZATION, bearer(owner1Token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(new AddMemberRequest(uniqueEmail("naoexiste"), MembershipRole.OPERATOR))))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("RESOURCE_NOT_FOUND"));

        MvcResult listResult = mockMvc.perform(get("/api/v1/members")
                        .header(HttpHeaders.AUTHORIZATION, bearer(owner1Token)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(3)))
                .andExpect(jsonPath("$[0].userName").value("Ana Owner"))
                .andExpect(jsonPath("$[1].userName").value("Bruno Admin"))
                .andExpect(jsonPath("$[2].userName").value("Carla Operator"))
                .andReturn();
        List<MembershipResponse> members = readBody(listResult, new TypeReference<>() {
        });
        MembershipResponse ownerMembership = members.stream()
                .filter(m -> m.userId().equals(owner1.user().id()))
                .findFirst()
                .orElseThrow();

        AuthResponse adminSession = loginAndSelect(email2, PASSWORD, companyId);
        assertThat(adminSession.role()).isEqualTo(MembershipRole.ADMIN);
        String adminToken = adminSession.accessToken();

        mockMvc.perform(post("/api/v1/members")
                        .header(HttpHeaders.AUTHORIZATION, bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(new AddMemberRequest(uniqueEmail("qualquer"), MembershipRole.OWNER))))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));

        mockMvc.perform(patch("/api/v1/members/{id}", ownerMembership.id())
                        .header(HttpHeaders.AUTHORIZATION, bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(new UpdateMemberRoleRequest(MembershipRole.OPERATOR))))
                .andExpect(status().isForbidden());
        mockMvc.perform(delete("/api/v1/members/{id}", ownerMembership.id())
                        .header(HttpHeaders.AUTHORIZATION, bearer(adminToken)))
                .andExpect(status().isForbidden());

        mockMvc.perform(patch("/api/v1/members/{id}", ownerMembership.id())
                        .header(HttpHeaders.AUTHORIZATION, bearer(owner1Token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(new UpdateMemberRoleRequest(MembershipRole.ADMIN))))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("A empresa precisa manter ao menos um OWNER ativo"));
        mockMvc.perform(delete("/api/v1/members/{id}", ownerMembership.id())
                        .header(HttpHeaders.AUTHORIZATION, bearer(owner1Token)))
                .andExpect(status().isConflict());

        mockMvc.perform(patch("/api/v1/members/{id}", adminMembership.id())
                        .header(HttpHeaders.AUTHORIZATION, bearer(owner1Token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(new UpdateMemberRoleRequest(MembershipRole.OWNER))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.role").value("OWNER"));

        mockMvc.perform(patch("/api/v1/members/{id}", operatorMembership.id())
                        .header(HttpHeaders.AUTHORIZATION, bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(new UpdateMemberRoleRequest(MembershipRole.ADMIN))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.role").value("ADMIN"));

        mockMvc.perform(patch("/api/v1/members/{id}", ownerMembership.id())
                        .header(HttpHeaders.AUTHORIZATION, bearer(owner1Token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(new UpdateMemberRoleRequest(MembershipRole.ADMIN))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.role").value("ADMIN"));

        mockMvc.perform(post("/api/v1/members")
                        .header(HttpHeaders.AUTHORIZATION, bearer(owner1Token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(new AddMemberRequest(uniqueEmail("outro"), MembershipRole.OWNER))))
                .andExpect(status().isForbidden());

        mockMvc.perform(delete("/api/v1/members/{id}", adminMembership.id())
                        .header(HttpHeaders.AUTHORIZATION, bearer(owner1Token)))
                .andExpect(status().isForbidden());

        AuthResponse owner2Refreshed = loginAndSelect(email2, PASSWORD, companyId);
        assertThat(owner2Refreshed.role()).isEqualTo(MembershipRole.OWNER);
        mockMvc.perform(delete("/api/v1/members/{id}", adminMembership.id())
                        .header(HttpHeaders.AUTHORIZATION, bearer(owner2Refreshed.accessToken())))
                .andExpect(status().isConflict());

        mockMvc.perform(delete("/api/v1/members/{id}", operatorMembership.id())
                        .header(HttpHeaders.AUTHORIZATION, bearer(owner1Token)))
                .andExpect(status().isNoContent());

        mockMvc.perform(get("/api/v1/members").header(HttpHeaders.AUTHORIZATION, bearer(owner1Token)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(2)));
    }
}
