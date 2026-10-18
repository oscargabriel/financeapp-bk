package com.oscargabriel.financeapp.ia.infrastructure.adapter.out.persistence;

import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;

import lombok.AllArgsConstructor;
import org.springframework.r2dbc.core.DatabaseClient;
import org.springframework.stereotype.Component;

import com.oscargabriel.financeapp.ia.domain.model.AssistantChannel;
import com.oscargabriel.financeapp.ia.domain.model.AssistantConversation;
import com.oscargabriel.financeapp.ia.domain.model.AssistantDecision;
import com.oscargabriel.financeapp.ia.domain.port.out.ConversationPort;

import reactor.core.publisher.Mono;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;

/**
 * Una fila por usuario y canal en finance.assistant_conversations (FIN-136). Sin logs: lo guardado viene del
 * usuario a traves del modelo.
 */
@Component
@AllArgsConstructor
public class AsistenteConversacionR2dbcAdapter implements ConversationPort {

    private static final TypeReference<List<AssistantDecision.CrearMovimiento>> MOVIMIENTOS = new TypeReference<>() {
    };

    private static final String BUSCAR = """
            SELECT movements::text AS movements, clarification, updated_at
              FROM finance.assistant_conversations
             WHERE user_id = :userId
               AND channel = :channel
            """;

    private static final String GUARDAR = """
            INSERT INTO finance.assistant_conversations (user_id, channel, movements, clarification, updated_at)
            VALUES (:userId, :channel, CAST(:movements AS jsonb), :clarification, :updatedAt)
            ON CONFLICT (user_id, channel) DO UPDATE
               SET movements = EXCLUDED.movements,
                   clarification = EXCLUDED.clarification,
                   updated_at = EXCLUDED.updated_at
            """;

    private static final String BORRAR = """
            DELETE FROM finance.assistant_conversations
             WHERE user_id = :userId
               AND channel = :channel
            """;

    private final DatabaseClient databaseClient;
    private final ObjectMapper objectMapper;

    @Override
    public Mono<AssistantConversation> find(UUID userId, AssistantChannel canal) {
        return databaseClient.sql(BUSCAR)
                .bind("userId", userId)
                .bind("channel", canal.name())
                .map((row, metadata) -> new AssistantConversation(
                        objectMapper.readValue(row.get("movements", String.class), MOVIMIENTOS),
                        row.get("clarification", String.class),
                        row.get("updated_at", OffsetDateTime.class).toInstant()))
                .one();
    }

    @Override
    public Mono<Void> save(UUID userId, AssistantChannel canal, AssistantConversation conversacion) {
        return Mono.defer(() -> databaseClient.sql(GUARDAR)
                        .bind("userId", userId)
                        .bind("channel", canal.name())
                        .bind("movements", objectMapper.writeValueAsString(conversacion.movimientos()))
                        .bind("clarification", conversacion.aclaracion())
                        .bind("updatedAt", conversacion.actualizada().atOffset(ZoneOffset.UTC))
                        .fetch()
                        .rowsUpdated())
                .then();
    }

    @Override
    public Mono<Void> delete(UUID userId, AssistantChannel canal) {
        return databaseClient.sql(BORRAR)
                .bind("userId", userId)
                .bind("channel", canal.name())
                .fetch()
                .rowsUpdated()
                .then();
    }
}
