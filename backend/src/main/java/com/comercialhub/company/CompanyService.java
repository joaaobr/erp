package com.comercialhub.company;

import com.comercialhub.common.audit.AuditActions;
import com.comercialhub.common.audit.AuditService;
import com.comercialhub.common.exception.BadRequestException;
import com.comercialhub.common.exception.ResourceNotFoundException;
import com.comercialhub.company.dto.CompanyResponse;
import com.comercialhub.company.dto.CreateCompanyRequest;
import com.comercialhub.company.dto.UpdateCompanyRequest;
import com.comercialhub.membership.CompanyMembership;
import com.comercialhub.membership.MembershipService;
import com.comercialhub.security.context.TenantContext;
import com.comercialhub.security.context.TenantProvider;
import com.comercialhub.user.User;
import com.comercialhub.user.UserService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

@Service
public class CompanyService {

    private final CompanyRepository companyRepository;
    private final MembershipService membershipService;
    private final UserService userService;
    private final TenantProvider tenantProvider;
    private final AuditService auditService;

    public CompanyService(CompanyRepository companyRepository,
                          MembershipService membershipService,
                          UserService userService,
                          TenantProvider tenantProvider,
                          AuditService auditService) {
        this.companyRepository = companyRepository;
        this.membershipService = membershipService;
        this.userService = userService;
        this.tenantProvider = tenantProvider;
        this.auditService = auditService;
    }

    @Transactional
    public Company createCompany(String name) {
        return companyRepository.saveAndFlush(new Company(name.trim()));
    }

    @Transactional
    public CompanyResponse createCompanyForCurrentUser(CreateCompanyRequest request) {
        TenantContext actor = tenantProvider.currentTenant();
        User user = userService.getById(actor.userId());

        Company company = createCompany(request.name());
        CompanyMembership membership = membershipService.createOwnerMembership(company, user);

        auditService.record(company.getId(), actor.userId(), AuditActions.COMPANY_CREATED,
                "COMPANY", company.getId(),
                Map.of("ownerMembershipId", membership.getId().toString(),
                        "ownerEmail", user.getEmail()));

        return CompanyResponse.from(company);
    }

    @Transactional(readOnly = true)
    public CompanyResponse getCurrentCompany() {
        TenantContext actor = tenantProvider.currentTenant();
        return CompanyResponse.from(getById(actor.companyId()));
    }

    @Transactional(readOnly = true)
    public Company getById(UUID id) {
        return companyRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Empresa não encontrada"));
    }

    @Transactional
    public CompanyResponse updateCurrentCompany(UpdateCompanyRequest request) {
        TenantContext actor = tenantProvider.currentTenant();
        Company company = getById(actor.companyId());

        String name = request.name() == null ? company.getName() : request.name().trim();
        if (name.length() < 2) {
            throw new BadRequestException("O nome da empresa deve ter ao menos 2 caracteres");
        }
        String legalName = request.legalName() == null ? company.getLegalName() : trimToNull(request.legalName());
        String document = request.document() == null ? company.getDocument() : trimToNull(request.document());
        String email = request.email() == null ? company.getEmail() : normalizeOptionalEmail(request.email());
        String phone = request.phone() == null ? company.getPhone() : trimToNull(request.phone());

        List<String> changedFields = new ArrayList<>();
        if (!Objects.equals(company.getName(), name)) {
            changedFields.add("name");
        }
        if (!Objects.equals(company.getLegalName(), legalName)) {
            changedFields.add("legalName");
        }
        if (!Objects.equals(company.getDocument(), document)) {
            changedFields.add("document");
        }
        if (!Objects.equals(company.getEmail(), email)) {
            changedFields.add("email");
        }
        if (!Objects.equals(company.getPhone(), phone)) {
            changedFields.add("phone");
        }

        if (!changedFields.isEmpty()) {
            company.updateProfile(name, legalName, document, email, phone);
            companyRepository.saveAndFlush(company);
            auditService.record(actor.companyId(), actor.userId(), AuditActions.COMPANY_UPDATED,
                    "COMPANY", company.getId(), Map.of("changedFields", changedFields));
        }

        return CompanyResponse.from(company);
    }

    private static String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    private static String normalizeOptionalEmail(String value) {
        String trimmed = trimToNull(value);
        return trimmed == null ? null : trimmed.toLowerCase(Locale.ROOT);
    }
}
