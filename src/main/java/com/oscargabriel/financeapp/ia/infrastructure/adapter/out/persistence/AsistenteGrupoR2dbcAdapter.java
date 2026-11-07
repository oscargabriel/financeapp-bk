package com.oscargabriel.financeapp.ia.infrastructure.adapter.out.persistence;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;

import lombok.AllArgsConstructor;
import org.springframework.r2dbc.core.DatabaseClient;
import org.springframework.stereotype.Component;

import com.oscargabriel.financeapp.ia.domain.model.AssistantChannel;
import com.oscargabriel.financeapp.ia.domain.model.GroupPending;
import com.oscargabriel.financeapp.ia.domain.model.RememberedGroup;
import com.oscargabriel.financeapp.ia.domain.model.TransactionType;
import com.oscargabriel.financeapp.ia.domain.port.out.RememberedGroupPort;

import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/**
 * Una fila por usuario y canal en finance.assistant_pending_groups (FIN-269), sin llave a transactions. Los pendientes
 * se leen aparte, con una consulta propia que copia la regla «pendiente = PENDING del usuario» del core (design.md,
 * decision 1): sin filtrar cuentas ni categorias activas, para que una desactivada despues siga con su nombre.
 */
@Component
@AllArgsConstructor
public class AsistenteGrupoR2dbcAdapter implements RememberedGroupPort {

    private static final String BUSCAR = """
            SELECT group_id, transaction_ids, updated_at
              FROM finance.assistant_pending_groups
             WHERE user_id = :userId
               AND channel = :channel
            """;

    private static final String GUARDAR = """
            INSERT INTO finance.assistant_pending_groups (user_id, channel, group_id, transaction_ids, updated_at)
            VALUES (:userId, :channel, :groupId, :transactionIds, :updatedAt)
            ON CONFLICT (user_id, channel) DO UPDATE
               SET group_id = EXCLUDED.group_id,
                   transaction_ids = EXCLUDED.transaction_ids,
                   updated_at = EXCLUDED.updated_at
            """;

    private static final String BORRAR = """
            DELETE FROM finance.assistant_pending_groups
             WHERE user_id = :userId
               AND channel = :channel
            """;

    private static final String PENDIENTES = """
            SELECT t.id, t.type, t.amount, t.currency_code, t.description, t.occurred_at,
                   a.name AS account_name, a.type = 'CREDIT' AS tarjeta, d.name AS destination_name,
                   c.name AS category_name, t.planned_installment_count
              FROM finance.transactions t
              JOIN finance.accounts a ON a.id = t.account_id
              LEFT JOIN finance.accounts d ON d.id = t.destination_account_id
              LEFT JOIN finance.categories c ON c.id = t.category_id
             WHERE t.user_id = :userId
               AND t.id = ANY(:ids)
               AND t.status = 'PENDING'
            """;

    private final DatabaseClient databaseClient;

    @Override
    public Mono<RememberedGroup> find(UUID userId, AssistantChannel canal) {
        return databaseClient.sql(BUSCAR)
                .bind("userId", userId)
                .bind("channel", canal.name())
                .map((row, metadata) -> new RememberedGroup(
                        row.get("group_id", UUID.class),
                        List.of(row.get("transaction_ids", UUID[].class)),
                        row.get("updated_at", OffsetDateTime.class).toInstant()))
                .one();
    }

    @Override
    public Mono<Void> save(UUID userId, AssistantChannel canal, RememberedGroup grupo) {
        return databaseClient.sql(GUARDAR)
                .bind("userId", userId)
                .bind("channel", canal.name())
                .bind("groupId", grupo.groupId())
                .bind("transactionIds", grupo.transactionIds().toArray(UUID[]::new))
                .bind("updatedAt", grupo.actualizado().atOffset(ZoneOffset.UTC))
                .fetch()
                .rowsUpdated()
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

    @Override
    public Flux<GroupPending> pendientes(UUID userId, List<UUID> ids) {
        if (ids.isEmpty()) {
            return Flux.empty();
        }
        return databaseClient.sql(PENDIENTES)
                .bind("userId", userId)
                .bind("ids", ids.toArray(UUID[]::new))
                .map((row, metadata) -> new GroupPending(
                        row.get("id", UUID.class),
                        TransactionType.valueOf(row.get("type", String.class)),
                        row.get("amount", BigDecimal.class),
                        row.get("currency_code", String.class),
                        row.get("description", String.class),
                        row.get("occurred_at", OffsetDateTime.class).toInstant(),
                        row.get("account_name", String.class),
                        Boolean.TRUE.equals(row.get("tarjeta", Boolean.class)),
                        row.get("destination_name", String.class),
                        row.get("category_name", String.class),
                        row.get("planned_installment_count", Integer.class)))
                .all();
    }
}
