package com.oscargabriel.financeapp.compartido.infrastructure.config;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.util.Map;

import org.junit.jupiter.api.Test;

import io.r2dbc.spi.ConnectionFactoryOptions;
import io.r2dbc.spi.Option;

/**
 * Que Neon aplique de verdad el search_path lo verifica el arranque contra Neon documentado en
 * FA-47 (log DEBUG de io.r2dbc.postgresql.client); aqui solo la opcion que llega al driver.
 */
class R2dbcSearchPathConfigTest {

    private static final Option<Object> OPTIONS = Option.valueOf("options");

    @Test
    void mandaElSearchPathYElStatementTimeoutEnLaMismaOpcion() {
        ConnectionFactoryOptions.Builder builder = ConnectionFactoryOptions.builder();

        new R2dbcSearchPathConfig().opcionesDeArranque(Duration.ofSeconds(30)).customize(builder);

        assertThat(builder.build().getValue(OPTIONS))
                .isEqualTo(Map.of("options", "-c search_path=finance -c statement_timeout=30000"));
    }

    @Test
    void escribeElStatementTimeoutEnMilisegundosEnteros() {
        ConnectionFactoryOptions.Builder builder = ConnectionFactoryOptions.builder();

        new R2dbcSearchPathConfig().opcionesDeArranque(Duration.ofMillis(1500)).customize(builder);

        assertThat(builder.build().getValue(OPTIONS))
                .isEqualTo(Map.of("options", "-c search_path=finance -c statement_timeout=1500"));
    }
}
