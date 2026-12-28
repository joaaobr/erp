package com.comercialhub.config;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.security.SecurityScheme;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class OpenApiConfig {

    public static final String BEARER_SCHEME = "bearerAuth";

    @Bean
    public OpenAPI comercialHubOpenApi() {
        return new OpenAPI()
                .info(new Info()
                        .title("ComercialHub API")
                        .version("v1")
                        .description("""
                                API do ERP comercial SaaS multiempresa ComercialHub.

                                Autenticação em duas etapas:
                                1. POST /api/v1/auth/login -> retorna um token de seleção (curta duração) e as empresas do usuário.
                                2. POST /api/v1/auth/select-company com o token de seleção -> retorna o access token JWT vinculado
                                   à empresa escolhida (claims de usuário, empresa e vínculo). O tenant é sempre resolvido no backend.
                                """))
                .components(new Components()
                        .addSecuritySchemes(BEARER_SCHEME, new SecurityScheme()
                                .name(BEARER_SCHEME)
                                .type(SecurityScheme.Type.HTTP)
                                .scheme("bearer")
                                .bearerFormat("JWT")
                                .description("Access token JWT obtido em /api/v1/auth/select-company, "
                                        + "ou em /api/v1/auth/register-company.")));
    }
}
