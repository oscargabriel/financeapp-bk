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

class StatusPropertiesTest {

    private static final String CLAVE = "status.check-timeout";

    private final ApplicationContextRunner contexto = new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(ValidationAutoConfiguration.class))
            .withUserConfiguration(Config.class);

    @Test
    void conDosSegundosArranca() {
        contexto.withPropertyValues(CLAVE + "=2s").run(arrancado -> {
            assertThat(arrancado).hasNotFailed();
            assertThat(arrancado.getBean(StatusProperties.class).checkTimeout())
                    .isEqualTo(Duration.ofSeconds(2));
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
    void conUnValorQueNoEsDuracionNoArranca() {
        contexto.withPropertyValues(CLAVE + "=rapido").run(arrancado -> {
            assertThat(arrancado).hasFailed();
            assertThat(nombraLaClave(arrancado.getStartupFailure())).isTrue();
        });
    }

    @ParameterizedTest
    @ValueSource(strings = {"0s", "-1s"})
    void conUnPlazoQueNoEsMayorQueCeroNoArranca(String plazo) {
        contexto.withPropertyValues(CLAVE + "=" + plazo).run(arrancado -> {
            assertThat(arrancado).hasFailed();
            assertThat(nombraLaClave(arrancado.getStartupFailure())).isTrue();
        });
    }

    private static boolean nombraLaClave(Throwable fallo) {
        return mensajes(fallo).stream().anyMatch(m -> m.contains(CLAVE)
                || (m.contains("status") && m.contains("checkTimeout")));
    }

    @Configuration(proxyBeanMethods = false)
    @EnableConfigurationProperties(StatusProperties.class)
    static class Config {
    }
}
