package com.oscargabriel.financeapp.ia.infrastructure.adapter.out.persistence;

import java.util.Locale;
import java.util.UUID;

import lombok.AllArgsConstructor;
import org.springframework.r2dbc.core.DatabaseClient;
import org.springframework.stereotype.Component;

import com.oscargabriel.financeapp.compartido.domain.model.DateFormat;
import com.oscargabriel.financeapp.compartido.domain.model.NumberFormat;
import com.oscargabriel.financeapp.ia.domain.model.PreferenciasDelUsuario;
import com.oscargabriel.financeapp.ia.domain.port.out.PreferenciasQueryPort;

import reactor.core.publisher.Mono;

/** Lee finance.users.language, date_format y number_format, las columnas que el core guarda con PATCH /users/me/preferences. */
@Component
@AllArgsConstructor
public class AsistentePreferenciasR2dbcAdapter implements PreferenciasQueryPort {

    private static final String PREFERENCIAS = """
            SELECT language, date_format, number_format
              FROM finance.users
             WHERE id = :userId
            """;

    private final DatabaseClient databaseClient;

    @Override
    public Mono<PreferenciasDelUsuario> find(UUID userId) {
        return databaseClient.sql(PREFERENCIAS)
                .bind("userId", userId)
                .map((row, metadata) -> new PreferenciasDelUsuario(
                        Locale.of(row.get("language", String.class).trim()),
                        DateFormat.of(row.get("date_format", String.class)),
                        NumberFormat.of(row.get("number_format", String.class))))
                .one();
    }
}
