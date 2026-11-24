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

class IntentosDeLoginPropertiesTest {

    private static final String MAX_FALLOS = "login.intentos.max-fallos";
    private static final String VENTANA = "login.intentos.ventana";
    private static final String MAX_ENTRADAS = "login.intentos.max-entradas";
    private static final String MAX_FALLOS_IP = "login.intentos.max-fallos-ip";
    private static final String VENTANA_IP = "login.intentos.ventana-ip";

    private final ApplicationContextRunner contexto = new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(ValidationAutoConfiguration.class))
            .withUserConfiguration(Config.class);

    private static String[] validas() {
        return new String[] {
                MAX_FALLOS + "=5",
                VENTANA + "=15m",
                MAX_ENTRADAS + "=10000",
                MAX_FALLOS_IP + "=30",
                VENTANA_IP + "=15m"
        };
    }

    @Test
    void conLosValoresPorDefectoDeCloudRunArranca() {
        contexto.withPropertyValues(validas()).run(arrancado -> {
            assertThat(arrancado).hasNotFailed();
            IntentosDeLoginProperties propiedades = arrancado.getBean(IntentosDeLoginProperties.class);
            assertThat(propiedades.maxFallos()).isEqualTo(5);
            assertThat(propiedades.ventana()).isEqualTo(Duration.ofMinutes(15));
            assertThat(propiedades.maxEntradas()).isEqualTo(10_000);
            assertThat(propiedades.maxFallosIp()).isEqualTo(30);
            assertThat(propiedades.ventanaIp()).isEqualTo(Duration.ofMinutes(15));
        });
    }

    @ParameterizedTest
    @ValueSource(strings = {"0", "-1"})
    void conUnMaximoDeFallosQueNoEsMayorQueCeroNoArrancaYNombraLaClave(String valor) {
        contexto.withPropertyValues(validas()).withPropertyValues(MAX_FALLOS + "=" + valor).run(arrancado -> {
            assertThat(arrancado).hasFailed();
            assertThat(nombra(arrancado.getStartupFailure(), MAX_FALLOS, "maxFallos")).isTrue();
        });
    }

    @ParameterizedTest
    @ValueSource(strings = {"0", "-1"})
    void conUnMaximoDeEntradasQueNoEsMayorQueCeroNoArrancaYNombraLaClave(String valor) {
        contexto.withPropertyValues(validas()).withPropertyValues(MAX_ENTRADAS + "=" + valor).run(arrancado -> {
            assertThat(arrancado).hasFailed();
            assertThat(nombra(arrancado.getStartupFailure(), MAX_ENTRADAS, "maxEntradas")).isTrue();
        });
    }

    @ParameterizedTest
    @ValueSource(strings = {"0s", "-1m"})
    void conUnaVentanaQueNoEsMayorQueCeroNoArrancaYNombraLaClave(String valor) {
        contexto.withPropertyValues(validas()).withPropertyValues(VENTANA + "=" + valor).run(arrancado -> {
            assertThat(arrancado).hasFailed();
            assertThat(nombra(arrancado.getStartupFailure(), VENTANA, "ventana")).isTrue();
        });
    }

    @Test
    void conUnaVentanaQueNoEsUnaDuracionNoArrancaYNombraLaClave() {
        contexto.withPropertyValues(validas()).withPropertyValues(VENTANA + "=pronto").run(arrancado -> {
            assertThat(arrancado).hasFailed();
            assertThat(nombra(arrancado.getStartupFailure(), VENTANA, "ventana")).isTrue();
        });
    }

    @ParameterizedTest
    @ValueSource(strings = {"0", "-1"})
    void conUnMaximoDeFallosPorIpQueNoEsMayorQueCeroNoArrancaYNombraLaClave(String valor) {
        contexto.withPropertyValues(validas()).withPropertyValues(MAX_FALLOS_IP + "=" + valor).run(arrancado -> {
            assertThat(arrancado).hasFailed();
            assertThat(nombra(arrancado.getStartupFailure(), MAX_FALLOS_IP, "maxFallosIp")).isTrue();
        });
    }

    @ParameterizedTest
    @ValueSource(strings = {"0s", "-1m"})
    void conUnaVentanaPorIpQueNoEsMayorQueCeroNoArrancaYNombraLaClave(String valor) {
        contexto.withPropertyValues(validas()).withPropertyValues(VENTANA_IP + "=" + valor).run(arrancado -> {
            assertThat(arrancado).hasFailed();
            assertThat(nombra(arrancado.getStartupFailure(), VENTANA_IP, "ventanaIp")).isTrue();
        });
    }

    @Test
    void conUnaVentanaPorIpQueNoEsUnaDuracionNoArrancaYNombraLaClave() {
        contexto.withPropertyValues(validas()).withPropertyValues(VENTANA_IP + "=pronto").run(arrancado -> {
            assertThat(arrancado).hasFailed();
            assertThat(nombra(arrancado.getStartupFailure(), VENTANA_IP, "ventanaIp")).isTrue();
        });
    }

    private static boolean nombra(Throwable fallo, String clave, String campo) {
        return mensajes(fallo).stream().anyMatch(m -> m.contains(clave)
                || (m.contains("login.intentos") && m.contains(campo)));
    }

    @Configuration(proxyBeanMethods = false)
    @EnableConfigurationProperties(IntentosDeLoginProperties.class)
    static class Config {
    }
}
