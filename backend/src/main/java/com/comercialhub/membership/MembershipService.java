package com.comercialhub.membership;

import com.comercialhub.common.audit.AuditActions;
import com.comercialhub.common.audit.AuditService;
import com.comercialhub.common.exception.BadRequestException;
import com.comercialhub.common.exception.ConflictException;
import com.comercialhub.common.exception.ForbiddenException;
import com.comercialhub.common.exception.ResourceNotFoundException;
import com.comercialhub.company.Company;
import com.comercialhub.company.CompanyRepository;
import com.comercialhub.company.CompanyStatus;
import com.comercialhub.membership.dto.AddMemberRequest;
import com.comercialhub.membership.dto.MembershipResponse;
import com.comercialhub.membership.dto.UpdateMemberRoleRequest;
import com.comercialhub.security.context.TenantContext;
import com.comercialhub.security.context.TenantProvider;
import com.comercialhub.user.User;
import com.comercialhub.user.UserService;
import com.comercialhub.user.UserStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

@Service
public class MembershipService {

    private final CompanyMembershipRepository membershipRepository;
    private final CompanyRepository companyRepository;
    private final UserService userService;
    private final TenantProvider tenantProvider;
    private final AuditService auditService;

    public MembershipService(CompanyMembershipRepository membershipRepository,
                             CompanyRepository companyRepository,
                             UserService userService,
                             TenantProvider tenantProvider,
                             AuditService auditService) {
        this.membershipRepository = membershipRepository;
        this.companyRepository = companyRepository;
        this.userService = userService;
        this.tenantProvider = tenantProvider;
        this.auditService = auditService;
    }

    @Transactional
    public CompanyMembership createOwnerMembership(Company company, User user) {
        CompanyMembership membership = new CompanyMembership(company, user, MembershipRole.OWNER);
        return membershipRepository.saveAndFlush(membership);
    }

    @Transactional(readOnly = true)
    public List<CompanyAccess> listAccessibleCompanies(UUID userId) {
        return membershipRepository
                .findAccessibleCompanies(userId, MembershipStatus.ACTIVE, CompanyStatus.ACTIVE)
                .stream()
                .map(m -> new CompanyAccess(m.getCompany().getId(), m.getCompany().getName(), m.getRole()))
                .toList();
    }

    @Transactional(readOnly = true)
    public Optional<TenantMembership> findValidTenantMembership(UUID userId, UUID companyId) {
        if (userId == null || companyId == null) {
            return Optional.empty();
        }
        return membershipRepository.findByCompany_IdAndUser_IdAndStatus(companyId, userId, MembershipStatus.ACTIVE)
                .filter(m -> m.getUser().getStatus() == UserStatus.ACTIVE)
                .filter(m -> m.getCompany().getStatus() == CompanyStatus.ACTIVE)
                .map(m -> new TenantMembership(
                        m.getId(),
                        m.getCompany().getId(),
                        m.getUser().getId(),
                        m.getRole(),
                        m.getUser().getName(),
                        m.getUser().getEmail()
                ));
    }

    @Transactional(readOnly = true)
    public List<MembershipResponse> listMembers() {
        TenantContext actor = tenantProvider.currentTenant();
        return membershipRepository
                .findAllByCompanyIdAndStatusWithUser(actor.companyId(), MembershipStatus.ACTIVE)
                .stream()
                .map(MembershipResponse::from)
                .toList();
    }

    @Transactional
    public MembershipResponse addMember(AddMemberRequest request) {
        TenantContext actor = tenantProvider.currentTenant();
        ensureCanManage(actor.role());

        MembershipRole requestedRole = request.role();
        if (actor.role() == MembershipRole.ADMIN && requestedRole == MembershipRole.OWNER) {
            throw new ForbiddenException("Administradores não podem conceder o perfil OWNER");
        }

        User user = userService.findByEmail(request.email())
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Usuário não encontrado. O usuário precisa ter uma conta no ComercialHub."));
        if (user.getStatus() != UserStatus.ACTIVE) {
            throw new BadRequestException("Usuário inativo não pode ser vinculado a uma empresa");
        }

        boolean alreadyActive = membershipRepository
                .findByCompany_IdAndUser_IdAndStatus(actor.companyId(), user.getId(), MembershipStatus.ACTIVE)
                .isPresent();
        if (alreadyActive) {
            throw new ConflictException("Usuário já é membro ativo desta empresa");
        }

        Company company = companyRepository.getReferenceById(actor.companyId());
        CompanyMembership membership = membershipRepository.saveAndFlush(
                new CompanyMembership(company, user, requestedRole));

        auditService.record(actor.companyId(), actor.userId(), AuditActions.MEMBERSHIP_ADDED,
                "COMPANY_MEMBERSHIP", membership.getId(),
                Map.of("userId", user.getId().toString(), "role", requestedRole.name()));

        return MembershipResponse.from(membership);
    }

    @Transactional
    public MembershipResponse updateMemberRole(UUID membershipId, UpdateMemberRoleRequest request) {
        TenantContext actor = tenantProvider.currentTenant();
        ensureCanManage(actor.role());

        lockCompany(actor.companyId());

        CompanyMembership target = findActiveMembership(actor.companyId(), membershipId);
        MembershipRole previousRole = target.getRole();
        MembershipRole newRole = request.role();
        if (previousRole == newRole) {
            return MembershipResponse.from(target);
        }

        if (actor.role() == MembershipRole.ADMIN
                && (previousRole == MembershipRole.OWNER || newRole == MembershipRole.OWNER)) {
            throw new ForbiddenException("Administradores não podem alterar ou conceder o perfil OWNER");
        }

        if (previousRole == MembershipRole.OWNER && newRole != MembershipRole.OWNER
                && activeOwnerCount(actor.companyId()) <= 1) {
            throw new ConflictException("A empresa precisa manter ao menos um OWNER ativo");
        }

        target.changeRole(newRole);
        membershipRepository.saveAndFlush(target);

        auditService.record(actor.companyId(), actor.userId(), AuditActions.MEMBERSHIP_ROLE_UPDATED,
                "COMPANY_MEMBERSHIP", target.getId(),
                Map.of("userId", target.getUser().getId().toString(),
                        "previousRole", previousRole.name(),
                        "newRole", newRole.name()));

        return MembershipResponse.from(target);
    }

    @Transactional
    public void removeMember(UUID membershipId) {
        TenantContext actor = tenantProvider.currentTenant();
        ensureCanManage(actor.role());

        lockCompany(actor.companyId());

        CompanyMembership target = findActiveMembership(actor.companyId(), membershipId);
        if (actor.role() == MembershipRole.ADMIN && target.getRole() == MembershipRole.OWNER) {
            throw new ForbiddenException("Administradores não podem remover um OWNER");
        }
        if (target.getRole() == MembershipRole.OWNER && activeOwnerCount(actor.companyId()) <= 1) {
            throw new ConflictException("A empresa precisa manter ao menos um OWNER ativo");
        }

        MembershipRole previousRole = target.getRole();
        target.revoke();
        membershipRepository.saveAndFlush(target);

        auditService.record(actor.companyId(), actor.userId(), AuditActions.MEMBERSHIP_REMOVED,
                "COMPANY_MEMBERSHIP", target.getId(),
                Map.of("userId", target.getUser().getId().toString(),
                        "previousRole", previousRole.name()));
    }

    private void ensureCanManage(MembershipRole actorRole) {
        if (actorRole != MembershipRole.OWNER && actorRole != MembershipRole.ADMIN) {
            throw new ForbiddenException("Apenas OWNER ou ADMIN podem gerenciar membros");
        }
    }

    private void lockCompany(UUID companyId) {
        companyRepository.findByIdForUpdate(companyId)
                .orElseThrow(() -> new ResourceNotFoundException("Empresa não encontrada"));
    }

    private CompanyMembership findActiveMembership(UUID companyId, UUID membershipId) {
        return membershipRepository
                .findByIdAndCompany_IdAndStatus(membershipId, companyId, MembershipStatus.ACTIVE)
                .orElseThrow(() -> new ResourceNotFoundException("Vínculo não encontrado"));
    }

    private long activeOwnerCount(UUID companyId) {
        return membershipRepository.countByCompany_IdAndRoleAndStatus(
                companyId, MembershipRole.OWNER, MembershipStatus.ACTIVE);
    }
}
