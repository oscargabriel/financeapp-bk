package com.oscargabriel.financeapp.core.infrastructure.adapter.out.persistence;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.UUID;

import lombok.AllArgsConstructor;
import org.springframework.r2dbc.core.DatabaseClient;
import org.springframework.stereotype.Component;

import com.oscargabriel.financeapp.core.domain.port.out.TelegramLinkRequestPort;

import reactor.core.publisher.Mono;

@Component
@AllArgsConstructor
public class TelegramLinkRequestR2dbcAdapter implements TelegramLinkRequestPort {

    /**
     * El core solo escribe el pedido: lo abre, lo lee y lo consume el bot, con las consultas de
     * TelegramChatR2dbcAdapter (FIN-206, decisiones 1 y 4). Reemplazar la fila invalida el hash anterior
     * y suelta el chat que lo hubiera abierto.
     */
    private static final String GUARDAR = """
            INSERT INTO finance.telegram_link_requests (user_id, token_hash, chat_id, expires_at)
            VALUES (:userId, :tokenHash, NULL, :expiresAt)
            ON CONFLICT (user_id) DO UPDATE
               SET token_hash = EXCLUDED.token_hash,
                   chat_id    = NULL,
                   expires_at = EXCLUDED.expires_at
            """;

    private final DatabaseClient databaseClient;

    @Override
    public Mono<Void> save(UUID userId, String tokenHash, Instant expiresAt) {
        return databaseClient.sql(GUARDAR)
                .bind("userId", userId)
                .bind("tokenHash", tokenHash)
                .bind("expiresAt", OffsetDateTime.ofInstant(expiresAt, ZoneOffset.UTC))
                .fetch()
                .rowsUpdated()
                .then();
    }
}
