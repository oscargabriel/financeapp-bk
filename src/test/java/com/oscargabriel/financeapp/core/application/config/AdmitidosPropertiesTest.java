package com.oscargabriel.financeapp.core.application.config;

import static com.oscargabriel.financeapp.compartido.support.FallaDeArranque.mensajes;
import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.boot.validation.autoconfigure.ValidationAutoConfiguration;
import org.springframework.context.annotation.Configuration;

class AdmitidosPropertiesTest {

    private static final String CLAVE = "registro.admitidos.enabled";

    private final ApplicationContextRunner contexto = new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(ValidationAutoConfiguration.class))
            .withUserConfiguration(Config.class);

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void conTrueOFalseArrancaConEseValor(boolean valor) {
        contexto.withPropertyValues(CLAVE + "=" + valor).run(arrancado -> {
            assertThat(arrancado).hasNotFailed();
            assertThat(arrancado.getBean(AdmitidosProperties.class).enabled()).isEqualTo(valor);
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
    void conUnValorQueNoEsBooleanoNoArrancaYLaNombra() {
        contexto.withPropertyValues(CLAVE + "=quizas").run(arrancado -> {
            assertThat(arrancado).hasFailed();
            assertThat(nombraLaClave(arrancado.getStartupFailure())).isTrue();
        });
    }

    private static boolean nombraLaClave(Throwable fallo) {
        return mensajes(fallo).stream().anyMatch(m -> m.contains(CLAVE)
                || (m.contains("registro.admitidos") && m.contains("enabled")));
    }

    @Configuration(proxyBeanMethods = false)
    @EnableConfigurationProperties(AdmitidosProperties.class)
    static class Config {
    }
}
