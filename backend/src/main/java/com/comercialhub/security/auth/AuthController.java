package com.comercialhub.security.auth;

import com.comercialhub.security.auth.dto.AuthResponse;
import com.comercialhub.security.auth.dto.CompanySelectionRequest;
import com.comercialhub.security.auth.dto.CurrentSessionResponse;
import com.comercialhub.security.auth.dto.LoginRequest;
import com.comercialhub.security.auth.dto.LoginResponse;
import com.comercialhub.security.auth.dto.RegisterCompanyRequest;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/auth")
@Tag(name = "Autenticação", description = "Cadastro, login JWT multiempresa e sessão atual")
public class AuthController {

    private final AuthService authService;

    public AuthController(AuthService authService) {
        this.authService = authService;
    }

    @PostMapping("/register-company")
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Cadastra empresa e usuário OWNER e retorna a sessão JWT",
            description = "Operação pública e atômica. O e-mail deve ser único na plataforma.")
    public AuthResponse registerCompany(@Valid @RequestBody RegisterCompanyRequest request) {
        return authService.registerCompany(request);
    }

    @PostMapping("/login")
    @Operation(summary = "Valida credenciais e retorna token de seleção de empresa",
            description = "O token de seleção (curta duração) só pode ser usado em /api/v1/auth/select-company.")
    public LoginResponse login(@Valid @RequestBody LoginRequest request) {
        return authService.login(request);
    }

    @PostMapping("/select-company")
    @Operation(summary = "Escolhe a empresa e obtém o access token JWT",
            description = "Enviar o selectionToken no header Authorization: Bearer. "
                    + "O vínculo ativo com a empresa é validado no banco.")
    public AuthResponse selectCompany(
            @RequestHeader(value = HttpHeaders.AUTHORIZATION, required = false) String authorizationHeader,
            @Valid @RequestBody CompanySelectionRequest request) {
        return authService.selectCompany(authorizationHeader, request);
    }

    @PostMapping("/switch-company")
    @SecurityRequirement(name = "bearerAuth")
    @Operation(summary = "Troca a empresa ativa do usuário autenticado",
            description = "Retorna novo access token para a empresa escolhida, se houver vínculo ativo.")
    public AuthResponse switchCompany(@Valid @RequestBody CompanySelectionRequest request) {
        return authService.switchCompany(request);
    }

    @GetMapping("/me")
    @SecurityRequirement(name = "bearerAuth")
    @Operation(summary = "Retorna usuário, empresa ativa, perfil e empresas acessíveis")
    public CurrentSessionResponse me() {
        return authService.currentSession();
    }
}
