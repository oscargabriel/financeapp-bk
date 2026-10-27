package com.oscargabriel.financeapp.core.application.config;

import static com.oscargabriel.financeapp.compartido.support.FallaDeArranque.mensajes;
import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.boot.validation.autoconfigure.ValidationAutoConfiguration;
import org.springframework.context.annotation.Configuration;

class SesionPropertiesTest {

    private static final String CLAVE = "spring.security.jwt.refresh-expiration";

    private final ApplicationContextRunner contexto = new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(ValidationAutoConfiguration.class))
            .withUserConfiguration(Config.class);

    @Test
    void conVeinticuatroHorasArranca() {
        contexto.withPropertyValues(CLAVE + "=24h").run(arrancado -> {
            assertThat(arrancado).hasNotFailed();
            assertThat(arrancado.getBean(SesionProperties.class).refreshExpiration())
                    .isEqualTo(Duration.ofHours(24));
        });
    }

    @Test
    void ignoraLasOtrasClavesDelPrefijo() {
        contexto.withPropertyValues(
                CLAVE + "=24h",
                "spring.security.jwt.secret=un-secreto-de-pruebas",
                "spring.security.jwt.issuer=financeapp").run(arrancado -> {
            assertThat(arrancado).hasNotFailed();
            assertThat(arrancado.getBean(SesionProperties.class).refreshExpiration())
                    .isEqualTo(Duration.ofHours(24));
        });
    }

    @Test
    void sinLaClaveNoArrancaYLaNombra() {
        contexto.run(arrancado -> {
            assertThat(arrancado).hasFailed();
            assertThat(nombraLaClave(arrancado.getStartupFailure())).isTrue();
        });
    }

    @Test
    void conUnValorQueNoEsDuracionNoArrancaYLaNombra() {
        contexto.withPropertyValues(CLAVE + "=mañana").run(arrancado -> {
            assertThat(arrancado).hasFailed();
            assertThat(nombraLaClave(arrancado.getStartupFailure())).isTrue();
        });
    }

    @ParameterizedTest
    @ValueSource(strings = {"0s", "-1h"})
    void conUnPlazoQueNoEsMayorQueCeroNoArranca(String plazo) {
        contexto.withPropertyValues(CLAVE + "=" + plazo).run(arrancado -> {
            assertThat(arrancado).hasFailed();
            assertThat(nombraLaClave(arrancado.getStartupFailure())).isTrue();
        });
    }

    private static boolean nombraLaClave(Throwable fallo) {
        return mensajes(fallo).stream().anyMatch(m -> m.contains(CLAVE)
                || (m.contains("spring.security.jwt") && m.contains("refreshExpiration")));
    }

    @Configuration(proxyBeanMethods = false)
    @EnableConfigurationProperties(SesionProperties.class)
    static class Config {
    }
}
