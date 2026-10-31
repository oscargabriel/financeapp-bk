package com.oscargabriel.financeapp.ia.application.config;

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

class ConversacionPropertiesTest {

    private static final String CLAVE = "asistente.conversacion.vence";

    private final ApplicationContextRunner contexto = new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(ValidationAutoConfiguration.class))
            .withUserConfiguration(Config.class);

    @Test
    void conDiezMinutosArranca() {
        contexto.withPropertyValues(CLAVE + "=10m").run(arrancado -> {
            assertThat(arrancado).hasNotFailed();
            assertThat(arrancado.getBean(ConversacionProperties.class).vence())
                    .isEqualTo(Duration.ofMinutes(10));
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
        contexto.withPropertyValues(CLAVE + "=pronto").run(arrancado -> {
            assertThat(arrancado).hasFailed();
            assertThat(nombraLaClave(arrancado.getStartupFailure())).isTrue();
        });
    }

    @ParameterizedTest
    @ValueSource(strings = {"PT0S", "-PT1M"})
    void conUnPlazoQueNoEsMayorQueCeroNoArranca(String plazo) {
        contexto.withPropertyValues(CLAVE + "=" + plazo).run(arrancado -> {
            assertThat(arrancado).hasFailed();
            assertThat(nombraLaClave(arrancado.getStartupFailure())).isTrue();
        });
    }

    private static boolean nombraLaClave(Throwable fallo) {
        return mensajes(fallo).stream().anyMatch(m -> m.contains(CLAVE)
                || (m.contains("asistente.conversacion") && m.contains("vence")));
    }

    @Configuration(proxyBeanMethods = false)
    @EnableConfigurationProperties(ConversacionProperties.class)
    static class Config {
    }
}
