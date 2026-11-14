package com.oscargabriel.financeapp.compartido.infrastructure.config;

import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.Map;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.r2dbc.autoconfigure.ConnectionFactoryOptionsBuilderCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import io.r2dbc.spi.Option;

/**
 * Fija las opciones de arranque de cada conexion: el search_path en el esquema finance, que no es
 * public, y el tope de duracion de cada sentencia (statement_timeout). Neon descarta los
 * parametros de arranque que el driver manda por su cuenta, el search_path de {@code ?schema=} y
 * el statement_timeout de su opcion {@code statementTimeout}, pero respeta
 * {@code options=-c ...}, como PGOPTIONS en psql (FA-47, FIN-290). La URL no puede llevarlo: el
 * driver parte las opciones por '=' y el valor contiene uno.
 *
 * El driver reemplaza su mapa de opciones con este, asi que un {@code ?schema=} en la URL queda
 * sin efecto: este bean es el unico lugar que decide el esquema y el tope.
 */
@Configuration
public class R2dbcSearchPathConfig {

    private static final Option<Map<String, String>> OPTIONS = Option.valueOf("options");

    @Bean
    public ConnectionFactoryOptionsBuilderCustomizer opcionesDeArranque(
            @Value("${db.statement-timeout}") Duration statementTimeout) {
        Map<String, String> opciones = new LinkedHashMap<>();
        opciones.put("options", "-c search_path=finance -c statement_timeout=" + statementTimeout.toMillis());
        return builder -> builder.option(OPTIONS, opciones);
    }
}
