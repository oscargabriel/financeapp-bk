package com.oscargabriel.financeapp.core.infrastructure.adapter.out.persistence;

import java.util.UUID;

import lombok.AllArgsConstructor;
import org.springframework.r2dbc.core.DatabaseClient;
import org.springframework.stereotype.Component;

import com.oscargabriel.financeapp.compartido.domain.model.SesionAbierta;
import com.oscargabriel.financeapp.compartido.domain.port.out.SesionDelTokenPort;

import reactor.core.publisher.Mono;

/**
 * Corre en cada request Bearer, por eso es una sola lectura por clave primaria. El filtro de
 * usuario activo es el mismo del login: un token no sobrevive a la desactivacion de su dueno. La
 * sesion esta abierta mientras le quede alguna fila de refresh sin revocar ni vencer: el logout y
 * el reuso de un refresh revocan todas las de la familia (FIN-286, FIN-318).
 */
@Component
@AllArgsConstructor
public class SesionDelTokenR2dbcAdapter implements SesionDelTokenPort {

    private static final String SESION_ABIERTA = """
            SELECT u.language, u.timezone, u.base_currency_code
              FROM finance.users u
             WHERE u.id = :id
               AND u.deleted_at IS NULL
               AND u.is_active
               AND u.token_version = :version
               AND EXISTS (SELECT 1
                             FROM finance.refresh_tokens r
                            WHERE r.family_id = :sesion
                              AND r.user_id = u.id
                              AND r.revoked_at IS NULL
                              AND r.expires_at > NOW())
            """;

    private final DatabaseClient databaseClient;

    @Override
    public Mono<SesionAbierta> sesionAbierta(UUID userId, long version, UUID sesion) {
        return databaseClient.sql(SESION_ABIERTA)
                .bind("id", userId)
                .bind("version", version)
                .bind("sesion", sesion)
                .map((row, metadata) -> new SesionAbierta(
                        row.get("language", String.class),
                        row.get("timezone", String.class),
                        row.get("base_currency_code", String.class)))
                .one();
    }
}
