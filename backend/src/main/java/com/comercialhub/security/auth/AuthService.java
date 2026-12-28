package com.comercialhub.security.auth;

import com.comercialhub.common.audit.AuditActions;
import com.comercialhub.common.audit.AuditService;
import com.comercialhub.common.exception.ForbiddenException;
import com.comercialhub.common.exception.UnauthorizedException;
import com.comercialhub.company.Company;
import com.comercialhub.company.CompanyService;
import com.comercialhub.company.dto.CompanyResponse;
import com.comercialhub.membership.CompanyMembership;
import com.comercialhub.membership.MembershipRole;
import com.comercialhub.membership.MembershipService;
import com.comercialhub.membership.TenantMembership;
import com.comercialhub.security.auth.dto.AuthResponse;
import com.comercialhub.security.auth.dto.CompanyAccessResponse;
import com.comercialhub.security.auth.dto.CompanySelectionRequest;
import com.comercialhub.security.auth.dto.CurrentSessionResponse;
import com.comercialhub.security.auth.dto.LoginRequest;
import com.comercialhub.security.auth.dto.LoginResponse;
import com.comercialhub.security.auth.dto.RegisterCompanyRequest;
import com.comercialhub.security.context.TenantContext;
import com.comercialhub.security.context.TenantProvider;
import com.comercialhub.security.jwt.IssuedToken;
import com.comercialhub.security.jwt.JwtService;
import com.comercialhub.security.jwt.ParsedToken;
import com.comercialhub.security.jwt.TokenType;
import com.comercialhub.user.User;
import com.comercialhub.user.UserService;
import com.comercialhub.user.UserStatus;
import com.comercialhub.user.dto.UserResponse;
import io.jsonwebtoken.JwtException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
public class AuthService {

    private static final Logger log = LoggerFactory.getLogger(AuthService.class);
    private static final String BEARER_PREFIX = "Bearer ";

    private final UserService userService;
    private final CompanyService companyService;
    private final MembershipService membershipService;
    private final JwtService jwtService;
    private final PasswordEncoder passwordEncoder;
    private final AuditService auditService;
    private final TenantProvider tenantProvider;

    public AuthService(UserService userService,
                       CompanyService companyService,
                       MembershipService membershipService,
                       JwtService jwtService,
                       PasswordEncoder passwordEncoder,
                       AuditService auditService,
                       TenantProvider tenantProvider) {
        this.userService = userService;
        this.companyService = companyService;
        this.membershipService = membershipService;
        this.jwtService = jwtService;
        this.passwordEncoder = passwordEncoder;
        this.auditService = auditService;
        this.tenantProvider = tenantProvider;
    }

    @Transactional
    public AuthResponse registerCompany(RegisterCompanyRequest request) {
        User user = userService.createUser(request.userName(), request.email(), request.password());
        Company company = companyService.createCompany(request.companyName());
        CompanyMembership membership = membershipService.createOwnerMembership(company, user);

        auditService.record(company.getId(), user.getId(), AuditActions.COMPANY_REGISTERED,
                "COMPANY", company.getId(),
                Map.of("ownerMembershipId", membership.getId().toString(),
                        "ownerEmail", user.getEmail()));

        List<CompanyAccessResponse> companies = List.of(
                new CompanyAccessResponse(company.getId(), company.getName(), MembershipRole.OWNER));
        return buildAuthResponse(user, company, MembershipRole.OWNER, membership.getId(), companies);
    }

    @Transactional
    public LoginResponse login(LoginRequest request) {
        String email = UserService.normalizeEmail(request.email());
        User user = userService.findByEmail(email).orElse(null);
        if (user == null || !passwordEncoder.matches(request.password(), user.getPasswordHash())) {
            log.warn("Tentativa de login falhou para email={}", email);
            throw new UnauthorizedException("E-mail ou senha inválidos");
        }
        if (user.getStatus() != UserStatus.ACTIVE) {
            throw new ForbiddenException("Usuário inativo ou bloqueado");
        }

        List<CompanyAccessResponse> companies = listCompanyAccess(user.getId());
        if (companies.isEmpty()) {
            throw new ForbiddenException("Usuário não possui vínculo ativo com nenhuma empresa");
        }

        userService.recordLogin(user);
        auditService.record(null, user.getId(), AuditActions.AUTH_LOGIN, "USER", user.getId(),
                Map.of("email", user.getEmail()));

        IssuedToken selectionToken = jwtService.issueSelectionToken(user.getId());
        return new LoginResponse(selectionToken.token(), "Bearer", selectionToken.expiresInSeconds(),
                selectionToken.expiresAt(), companies);
    }

    @Transactional
    public AuthResponse selectCompany(String authorizationHeader, CompanySelectionRequest request) {
        String rawToken = extractBearerToken(authorizationHeader);
        ParsedToken parsed;
        try {
            parsed = jwtService.parse(rawToken);
        } catch (JwtException | IllegalArgumentException ex) {
            throw new UnauthorizedException("Token de seleção inválido ou expirado");
        }
        if (parsed.type() != TokenType.COMPANY_SELECTION) {
            throw new UnauthorizedException("Token de seleção inválido");
        }

        User user = userService.getById(parsed.userId());
        if (user.getStatus() != UserStatus.ACTIVE) {
            throw new ForbiddenException("Usuário inativo ou bloqueado");
        }

        TenantMembership tenant = membershipService
                .findValidTenantMembership(user.getId(), request.companyId())
                .orElseThrow(() -> new ForbiddenException("Acesso não autorizado a esta empresa"));
        Company company = companyService.getById(tenant.companyId());

        List<CompanyAccessResponse> companies = listCompanyAccess(user.getId());
        AuthResponse response = buildAuthResponse(user, company, tenant.role(), tenant.membershipId(), companies);

        auditService.record(tenant.companyId(), user.getId(), AuditActions.AUTH_COMPANY_SELECTED,
                "COMPANY", tenant.companyId(),
                Map.of("membershipId", tenant.membershipId().toString(), "role", tenant.role().name()));

        return response;
    }

    @Transactional
    public AuthResponse switchCompany(CompanySelectionRequest request) {
        TenantContext actor = tenantProvider.currentTenant();
        User user = userService.getById(actor.userId());
        if (user.getStatus() != UserStatus.ACTIVE) {
            throw new ForbiddenException("Usuário inativo ou bloqueado");
        }

        TenantMembership tenant = membershipService
                .findValidTenantMembership(actor.userId(), request.companyId())
                .orElseThrow(() -> new ForbiddenException("Acesso não autorizado a esta empresa"));
        Company company = companyService.getById(tenant.companyId());

        List<CompanyAccessResponse> companies = listCompanyAccess(user.getId());
        AuthResponse response = buildAuthResponse(user, company, tenant.role(), tenant.membershipId(), companies);

        auditService.record(tenant.companyId(), user.getId(), AuditActions.AUTH_COMPANY_SWITCHED,
                "COMPANY", tenant.companyId(),
                Map.of("fromCompanyId", actor.companyId().toString(),
                        "membershipId", tenant.membershipId().toString(),
                        "role", tenant.role().name()));

        return response;
    }

    @Transactional(readOnly = true)
    public CurrentSessionResponse currentSession() {
        TenantContext actor = tenantProvider.currentTenant();
        User user = userService.getById(actor.userId());
        Company company = companyService.getById(actor.companyId());
        return new CurrentSessionResponse(
                UserResponse.from(user),
                CompanyResponse.from(company),
                actor.role(),
                listCompanyAccess(actor.userId()));
    }

    private List<CompanyAccessResponse> listCompanyAccess(UUID userId) {
        return membershipService.listAccessibleCompanies(userId).stream()
                .map(access -> new CompanyAccessResponse(access.companyId(), access.companyName(), access.role()))
                .toList();
    }

    private AuthResponse buildAuthResponse(User user, Company company, MembershipRole role, UUID membershipId,
                                           List<CompanyAccessResponse> companies) {
        IssuedToken token = jwtService.issueAccessToken(user.getId(), company.getId(), membershipId);
        return new AuthResponse(
                token.token(),
                "Bearer",
                token.expiresInSeconds(),
                token.expiresAt(),
                UserResponse.from(user),
                CompanyResponse.from(company),
                role,
                companies);
    }

    private static String extractBearerToken(String header) {
        if (header == null || header.isBlank()) {
            throw new UnauthorizedException("Token de seleção ausente");
        }
        if (!header.regionMatches(true, 0, BEARER_PREFIX, 0, BEARER_PREFIX.length())) {
            throw new UnauthorizedException("Token de seleção inválido");
        }
        String token = header.substring(BEARER_PREFIX.length()).trim();
        if (token.isEmpty()) {
            throw new UnauthorizedException("Token de seleção ausente");
        }
        return token;
    }
}
