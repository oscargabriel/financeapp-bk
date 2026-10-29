package com.oscargabriel.financeapp.ia.infrastructure.adapter.out.persistence;

import java.util.Locale;
import java.util.UUID;

import lombok.AllArgsConstructor;
import org.springframework.r2dbc.core.DatabaseClient;
import org.springframework.stereotype.Component;

import com.oscargabriel.financeapp.ia.domain.port.out.LanguageQueryPort;

import reactor.core.publisher.Mono;

/** Lee finance.users.language, la misma columna que el core guarda con PATCH /users/me. */
@Component
@AllArgsConstructor
public class AsistenteIdiomaR2dbcAdapter implements LanguageQueryPort {

    private static final String IDIOMA = """
            SELECT language
              FROM finance.users
             WHERE id = :userId
            """;

    private final DatabaseClient databaseClient;

    @Override
    public Mono<Locale> findLanguage(UUID userId) {
        return databaseClient.sql(IDIOMA)
                .bind("userId", userId)
                .map((row, metadata) -> row.get("language", String.class))
                .one()
                .map(idioma -> Locale.of(idioma.trim()));
    }
}
