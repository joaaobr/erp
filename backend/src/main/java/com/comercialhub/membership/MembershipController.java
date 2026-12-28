package com.comercialhub.membership;

import com.comercialhub.membership.dto.AddMemberRequest;
import com.comercialhub.membership.dto.MembershipResponse;
import com.comercialhub.membership.dto.UpdateMemberRoleRequest;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/members")
@Tag(name = "Membros", description = "Gestão de usuários vinculados à empresa ativa")
@SecurityRequirement(name = "bearerAuth")
public class MembershipController {

    private final MembershipService membershipService;

    public MembershipController(MembershipService membershipService) {
        this.membershipService = membershipService;
    }

    @GetMapping
    @PreAuthorize("hasAnyRole('OWNER', 'ADMIN')")
    @Operation(summary = "Lista os membros ativos da empresa atual")
    public List<MembershipResponse> listMembers() {
        return membershipService.listMembers();
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAnyRole('OWNER', 'ADMIN')")
    @Operation(summary = "Vincula um usuário já cadastrado à empresa atual",
            description = "OWNER pode conceder qualquer perfil; ADMIN não pode conceder OWNER.")
    public MembershipResponse addMember(@Valid @RequestBody AddMemberRequest request) {
        return membershipService.addMember(request);
    }

    @PatchMapping("/{membershipId}")
    @PreAuthorize("hasAnyRole('OWNER', 'ADMIN')")
    @Operation(summary = "Altera o perfil de um membro ativo",
            description = "ADMIN não altera OWNER; a empresa sempre mantém ao menos um OWNER ativo.")
    public MembershipResponse updateMemberRole(@PathVariable UUID membershipId,
                                               @Valid @RequestBody UpdateMemberRoleRequest request) {
        return membershipService.updateMemberRole(membershipId, request);
    }

    @DeleteMapping("/{membershipId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @PreAuthorize("hasAnyRole('OWNER', 'ADMIN')")
    @Operation(summary = "Revoga o vínculo de um membro",
            description = "ADMIN não remove OWNER; a empresa sempre mantém ao menos um OWNER ativo.")
    public void removeMember(@PathVariable UUID membershipId) {
        membershipService.removeMember(membershipId);
    }
}
