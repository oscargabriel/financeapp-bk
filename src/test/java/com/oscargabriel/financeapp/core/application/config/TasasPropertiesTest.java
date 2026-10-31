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

class TasasPropertiesTest {

    private static final String CLAVE = "tasas.reintento-tras-fallo";

    private final ApplicationContextRunner contexto = new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(ValidationAutoConfiguration.class))
            .withUserConfiguration(Config.class);

    @Test
    void conUnaHoraArranca() {
        contexto.withPropertyValues(CLAVE + "=1h").run(arrancado -> {
            assertThat(arrancado).hasNotFailed();
            assertThat(arrancado.getBean(TasasProperties.class).reintentoTrasFallo())
                    .isEqualTo(Duration.ofHours(1));
        });
    }

    @Test
    void conCeroArranca() {
        contexto.withPropertyValues(CLAVE + "=0s").run(arrancado -> {
            assertThat(arrancado).hasNotFailed();
            assertThat(arrancado.getBean(TasasProperties.class).reintentoTrasFallo()).isZero();
        });
    }

    @Test
    void sinLaClaveNoArrancaYLaNombra() {
        contexto.run(arrancado -> {
            assertThat(arrancado).hasFailed();
            assertThat(nombraLaClave(arrancado.getStartupFailure())).isTrue();
        });
    }

    @ParameterizedTest
    @ValueSource(strings = {"-1h", "una-hora"})
    void conUnValorNegativoOQueNoEsDuracionNoArranca(String valor) {
        contexto.withPropertyValues(CLAVE + "=" + valor).run(arrancado -> {
            assertThat(arrancado).hasFailed();
            assertThat(nombraLaClave(arrancado.getStartupFailure())).isTrue();
        });
    }

    private static boolean nombraLaClave(Throwable fallo) {
        return mensajes(fallo).stream().anyMatch(m -> m.contains(CLAVE)
                || (m.contains("tasas") && m.contains("reintentoTrasFallo")));
    }

    @Configuration(proxyBeanMethods = false)
    @EnableConfigurationProperties(TasasProperties.class)
    static class Config {
    }
}
