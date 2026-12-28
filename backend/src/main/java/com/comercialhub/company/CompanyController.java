package com.comercialhub.company;

import com.comercialhub.company.dto.CompanyResponse;
import com.comercialhub.company.dto.CreateCompanyRequest;
import com.comercialhub.company.dto.UpdateCompanyRequest;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/companies")
@Tag(name = "Empresas", description = "Empresa ativa (tenant do token) e criação de novas empresas")
@SecurityRequirement(name = "bearerAuth")
public class CompanyController {

    private final CompanyService companyService;

    public CompanyController(CompanyService companyService) {
        this.companyService = companyService;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Cria uma nova empresa para o usuário autenticado",
            description = "O usuário torna-se OWNER da nova empresa. O token atual continua vinculado à empresa anterior; "
                    + "use /api/v1/auth/switch-company para ativar a nova empresa.")
    public CompanyResponse createCompany(@Valid @RequestBody CreateCompanyRequest request) {
        return companyService.createCompanyForCurrentUser(request);
    }

    @GetMapping("/current")
    @Operation(summary = "Obtém os dados da empresa ativa do token")
    public CompanyResponse getCurrentCompany() {
        return companyService.getCurrentCompany();
    }

    @PatchMapping("/current")
    @PreAuthorize("hasAnyRole('OWNER', 'ADMIN')")
    @Operation(summary = "Atualiza dados cadastrais da empresa ativa",
            description = "Atualização parcial: campos omitidos não são alterados; string vazia limpa campos opcionais.")
    public CompanyResponse updateCurrentCompany(@Valid @RequestBody UpdateCompanyRequest request) {
        return companyService.updateCurrentCompany(request);
    }
}
