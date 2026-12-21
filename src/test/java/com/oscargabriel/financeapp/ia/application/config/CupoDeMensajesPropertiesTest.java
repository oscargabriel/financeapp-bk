package com.oscargabriel.financeapp.ia.application.config;

import static com.oscargabriel.financeapp.compartido.support.FallaDeArranque.mensajes;
import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.boot.validation.autoconfigure.ValidationAutoConfiguration;
import org.springframework.context.annotation.Configuration;

class CupoDeMensajesPropertiesTest {

    private final ApplicationContextRunner contexto = new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(ValidationAutoConfiguration.class))
            .withUserConfiguration(Config.class);

    @Test
    void arrancaConTopesPositivos() {
        contexto.withPropertyValues(
                "asistente.mensajes-por-minuto=10",
                "asistente.mensajes-por-24-horas=200",
                "asistente.cupo-max-entradas=10000")
                .run(arrancado -> {
                    assertThat(arrancado).hasNotFailed();
                    assertThat(arrancado.getBean(CupoDeMensajesProperties.class))
                            .isEqualTo(new CupoDeMensajesProperties(10, 200, 10000));
                });
    }

    @ParameterizedTest
    @CsvSource({
            "0, 200, 10000, mensajesPorMinuto", "-1, 200, 10000, mensajesPorMinuto",
            "10, 0, 10000, mensajesPor24Horas", "10, -1, 10000, mensajesPor24Horas",
            "10, 200, 0, cupoMaxEntradas", "10, 200, -1, cupoMaxEntradas"
    })
    void rechazaUnTopeQueNoEsPositivo(int minuto, int dia, int maxEntradas, String campo) {
        contexto.withPropertyValues(
                "asistente.mensajes-por-minuto=" + minuto,
                "asistente.mensajes-por-24-horas=" + dia,
                "asistente.cupo-max-entradas=" + maxEntradas)
                .run(arrancado -> {
                    assertThat(arrancado).hasFailed();
                    assertThat(mensajes(arrancado.getStartupFailure())).anyMatch(mensaje -> mensaje.contains(campo));
                });
    }

    @Configuration(proxyBeanMethods = false)
    @EnableConfigurationProperties(CupoDeMensajesProperties.class)
    static class Config {
    }
}
