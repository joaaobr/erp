package com.comercialhub.config;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;

import java.util.Arrays;
import java.util.List;
import java.util.Locale;

@Component
public class EnvironmentInfo {

    private static final Logger log = LoggerFactory.getLogger(EnvironmentInfo.class);
    private static final List<String> ALLOWED = List.of("dev", "test", "prod");

    public EnvironmentInfo(@Value("${app.environment}") String appEnvironment, Environment springEnvironment) {
        String normalized = appEnvironment == null ? "" : appEnvironment.trim().toLowerCase(Locale.ROOT);
        if (!ALLOWED.contains(normalized)) {
            throw new IllegalStateException("app.environment inválido. Use APP_ENV=dev, test ou prod.");
        }
        String[] profiles = springEnvironment.getActiveProfiles().length > 0
                ? springEnvironment.getActiveProfiles()
                : springEnvironment.getDefaultProfiles();
        log.info("ComercialHub iniciando | ambiente={} | perfis={}",
                normalized.toUpperCase(Locale.ROOT), Arrays.toString(profiles));
        if ("prod".equals(normalized)) {
            log.info("Modo produção: Swagger desabilitado por padrão e credenciais obrigatórias via ambiente");
        } else if ("test".equals(normalized)) {
            log.warn("Modo de teste ativo: banco dedicado de testes, BCrypt strength=4 e segredo de teste");
        }
    }
}
