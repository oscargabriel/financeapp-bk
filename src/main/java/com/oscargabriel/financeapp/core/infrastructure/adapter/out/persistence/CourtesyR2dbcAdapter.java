package com.oscargabriel.financeapp.core.infrastructure.adapter.out.persistence;

import java.time.OffsetDateTime;
import java.util.UUID;

import lombok.AllArgsConstructor;
import org.springframework.r2dbc.core.DatabaseClient;
import org.springframework.stereotype.Repository;

import com.oscargabriel.financeapp.core.domain.model.Courtesy;
import com.oscargabriel.financeapp.core.domain.port.out.CourtesyQueryPort;

import reactor.core.publisher.Mono;

@Repository
@AllArgsConstructor
public class CourtesyR2dbcAdapter implements CourtesyQueryPort {

    private static final String POR_USUARIO = """
            SELECT ends_at
              FROM finance.courtesies
             WHERE user_id = :userId
            """;

    private final DatabaseClient databaseClient;

    @Override
    public Mono<Courtesy> findByUserId(UUID userId) {
        return databaseClient.sql(POR_USUARIO)
                .bind("userId", userId)
                .map((row, metadata) -> {
                    OffsetDateTime fin = row.get("ends_at", OffsetDateTime.class);
                    return new Courtesy(fin == null ? null : fin.toInstant());
                })
                .one();
    }
}
