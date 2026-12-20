package com.oscargabriel.financeapp.core.infrastructure.adapter.out.persistence;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;

import org.springframework.r2dbc.core.DatabaseClient;
import org.springframework.stereotype.Component;
import org.springframework.transaction.ReactiveTransactionManager;
import org.springframework.transaction.reactive.TransactionalOperator;

import com.oscargabriel.financeapp.core.domain.model.ExpenseShare;
import com.oscargabriel.financeapp.core.domain.model.InstallmentPurchase;
import com.oscargabriel.financeapp.core.domain.model.OriginalAmount;
import com.oscargabriel.financeapp.core.domain.model.PendingInstallmentPurchase;
import com.oscargabriel.financeapp.core.domain.model.Transaction;
import com.oscargabriel.financeapp.core.domain.model.TransactionOrigin;
import com.oscargabriel.financeapp.core.domain.model.TransactionStatus;
import com.oscargabriel.financeapp.core.domain.model.TransactionType;
import com.oscargabriel.financeapp.core.domain.port.out.TransactionRepositoryPort;

import io.r2dbc.spi.Row;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

@Component
public class TransactionR2dbcAdapter implements TransactionRepositoryPort {

    /**
     * exchange_rate y amount_base los fija trg_transactions_usd_equivalent con el equivalente en USD (FA-122);
     * amount_base va con amount solo porque la columna es NOT NULL y la app nueva puede llegar antes que el
     * update que crea el trigger. current_balance lo mueve trg_transactions_sync_balance fila a fila, dentro de
     * la misma transaccion, y solo si el movimiento entra CONFIRMED. Es una sola sentencia para todo el lote
     * (FIN-288): un arreglo por columna, con los mismos 24 parametros para 1 fila que para 500.
     */
    private static final String INSERTAR_VARIOS = """
            INSERT INTO finance.transactions
                   (id, user_id, account_id, destination_account_id, category_id, type,
                    amount, currency_code, amount_base, description, notes, occurred_at, status, origin, recurrence_id,
                    installment_purchase_id, installment_number, installment_principal,
                    destination_amount, original_amount, original_currency_code, group_id, shared_by_user_id, share_id,
                    planned_installment_count)
            SELECT f.id, f.user_id, f.account_id, f.destination_account_id, f.category_id, f.type,
                   f.amount, f.currency_code, f.amount, f.description, f.notes, f.occurred_at, f.status, f.origin,
                   f.recurrence_id, f.installment_purchase_id, f.installment_number, f.installment_principal,
                   f.destination_amount, f.original_amount, f.original_currency_code, f.group_id,
                   f.shared_by_user_id, f.share_id, f.planned_installment_count
              FROM unnest(CAST(:id AS uuid[]), CAST(:userId AS uuid[]), CAST(:accountId AS uuid[]),
                          CAST(:destinationAccountId AS uuid[]), CAST(:categoryId AS uuid[]),
                          CAST(:type AS text[]), CAST(:currencyCode AS text[]), CAST(:description AS text[]),
                          CAST(:notes AS text[]), CAST(:status AS text[]), CAST(:origin AS text[]),
                          CAST(:originalCurrencyCode AS text[]), CAST(:amount AS numeric[]),
                          CAST(:installmentPrincipal AS numeric[]), CAST(:destinationAmount AS numeric[]),
                          CAST(:originalAmount AS numeric[]), CAST(:occurredAt AS timestamptz[]),
                          CAST(:recurrenceId AS uuid[]), CAST(:installmentPurchaseId AS uuid[]),
                          CAST(:groupId AS uuid[]), CAST(:sharedByUserId AS uuid[]), CAST(:shareId AS uuid[]),
                          CAST(:installmentNumber AS smallint[]), CAST(:plannedInstallmentCount AS smallint[]))
                   WITH ORDINALITY AS f(id, user_id, account_id, destination_account_id, category_id, type,
                                        currency_code, description, notes, status, origin, original_currency_code,
                                        amount, installment_principal, destination_amount, original_amount,
                                        occurred_at, recurrence_id, installment_purchase_id, group_id,
                                        shared_by_user_id, share_id, installment_number,
                                        planned_installment_count, n)
             ORDER BY f.n
            """;

    private static final String INSERTAR_PARTES = """
            INSERT INTO finance.expense_shares
                   (id, source_transaction_id, payer_id, debtor_id, amount, currency_code, description,
                    occurred_at, status)
            SELECT f.id, f.source_transaction_id, f.payer_id, f.debtor_id, f.amount, f.currency_code, f.description,
                   f.occurred_at, f.status
              FROM unnest(CAST(:id AS uuid[]), CAST(:sourceTransactionId AS uuid[]), CAST(:payerId AS uuid[]),
                          CAST(:debtorId AS uuid[]), CAST(:amount AS numeric[]), CAST(:currencyCode AS text[]),
                          CAST(:description AS text[]), CAST(:status AS text[]), CAST(:occurredAt AS timestamptz[]))
                   WITH ORDINALITY AS f(id, source_transaction_id, payer_id, debtor_id, amount, currency_code,
                                        description, status, occurred_at, n)
             ORDER BY f.n
            """;

    /** La compra de una cuota da su total de cuotas (FA-108). */
    static final String COLUMNAS = """
            t.id, t.user_id, t.type, t.account_id, t.destination_account_id, t.category_id,
                   t.amount, t.currency_code, t.description, t.notes, t.occurred_at, t.status, t.origin,
                   t.recurrence_id, t.destination_amount, t.original_amount, t.original_currency_code, t.group_id,
                   t.shared_by_user_id, t.share_id, t.planned_installment_count, %s"""
            .formatted(CuotaDeLaFila.COLUMNAS);

    private static final String BUSCAR = """
            SELECT %s
              FROM finance.transactions t
              %s
             WHERE t.id = :id
               AND t.user_id = :userId
            """.formatted(COLUMNAS, CuotaDeLaFila.JOIN);

    private static final String BUSCAR_PARA_ACTUALIZAR = BUSCAR + " FOR UPDATE OF t";

    private static final String PENDIENTES = """
            SELECT %s
              FROM finance.transactions t
              %s
             WHERE t.user_id = :userId
               AND t.status = 'PENDING'
             ORDER BY t.occurred_at DESC, t.id DESC
            """.formatted(COLUMNAS, CuotaDeLaFila.JOIN);

    /**
     * Los pendientes que compartio la persona de ese correo (FIN-68), en el orden de PENDIENTES. Compara con su correo
     * actual, el que la respuesta muestra en sharedBy; users.email ya se guarda normalizado.
     */
    private static final String PENDIENTES_DE = """
            SELECT %s
              FROM finance.transactions t
              JOIN finance.users quien ON quien.id = t.shared_by_user_id
              %s
             WHERE t.user_id = :userId
               AND t.status = 'PENDING'
               AND quien.email = :email
             ORDER BY t.occurred_at DESC, t.id DESC
            """.formatted(COLUMNAS, CuotaDeLaFila.JOIN);

    private static final String POR_IDS = """
            SELECT %s
              FROM finance.transactions t
              %s
             WHERE t.id = ANY(:ids)
               AND t.user_id = :userId
            """.formatted(COLUMNAS, CuotaDeLaFila.JOIN);

    /**
     * notes, currency_code y el monto original no se tocan: no son modificables. destination_amount si: el PATCH
     * lo ajusta, o lo limpia al dejar de ser una transferencia entre monedas (FA-51). Tampoco la serie ni la cuota: un movimiento
     * editado sigue en su grupo. El trigger revierte la fila vieja y aplica la nueva, asi que un cambio de
     * cuenta, tipo o monto deja los saldos coherentes.
     */
    private static final String ACTUALIZAR = """
            UPDATE finance.transactions
               SET type = :type,
                   account_id = :accountId,
                   destination_account_id = :destinationAccountId,
                   category_id = :categoryId,
                   amount = :amount,
                   amount_base = :amount,
                   destination_amount = :destinationAmount,
                   description = :description,
                   occurred_at = :occurredAt,
                   planned_installment_count = :plannedInstallmentCount
             WHERE id = :id
               AND user_id = :userId
            """;

    private static final String BORRAR = """
            DELETE FROM finance.transactions
             WHERE id = :id
               AND user_id = :userId
            """;

    /**
     * La condicion de estado se repite aunque el caso de uso ya la leyo: si otro request lo aprobo o lo
     * borro en medio, son cero filas, y el saldo nunca se aplica dos veces. Los saldos los mueve el
     * trigger al ver el paso de PENDING a CONFIRMED.
     */
    private static final String CONFIRMAR = """
            UPDATE finance.transactions
               SET status = 'CONFIRMED'
             WHERE id = :id
               AND user_id = :userId
               AND status = 'PENDING'
            """;

    /**
     * Un pendiente que llego sin cuenta toma la elegida al aprobarse (FIN-66), con el monto ya en su moneda. El
     * trigger de la tasa recalcula amount_base porque cambian el monto y la moneda; el de saldos aplica la fila.
     */
    private static final String CONFIRMAR_CON = """
            UPDATE finance.transactions
               SET status = 'CONFIRMED',
                   account_id = :accountId,
                   category_id = :categoryId,
                   amount = :amount,
                   amount_base = :amount,
                   currency_code = :currencyCode,
                   original_amount = :originalAmount,
                   original_currency_code = :originalCurrencyCode
             WHERE id = :id
               AND user_id = :userId
               AND status = 'PENDING'
            """;

    private static final String PAGAR_PARTE = """
            UPDATE finance.expense_shares
               SET status = 'PAID',
                   resolved_at = now()
             WHERE id = :shareId
               AND debtor_id = :userId
               AND status = 'PENDING'
            """;

    /**
     * Antes de borrar pendientes de quien debe: su parte queda rechazada, y deja de ser deuda (FIN-66). Solo los que
     * siguen pendientes, como el DELETE que sigue.
     */
    private static final String RECHAZAR_PARTES = """
            UPDATE finance.expense_shares s
               SET status = 'REJECTED',
                   resolved_at = now()
              FROM finance.transactions t
             WHERE t.id = ANY(:ids)
               AND t.user_id = :userId
               AND t.status = 'PENDING'
               AND t.type = 'EXPENSE'
               AND s.id = t.share_id
               AND s.debtor_id = :userId
               AND s.status = 'PENDING'
            """;

    /**
     * Antes de borrar el gasto de quien pago: sus partes pendientes quedan anuladas y los pendientes de esas partes
     * se borran (FIN-66). Va antes del DELETE del gasto, que pone source_transaction_id en NULL. Las pagadas y las
     * rechazadas no cambian.
     */
    private static final String ANULAR_PARTES = """
            WITH anuladas AS (
                UPDATE finance.expense_shares
                   SET status = 'VOIDED',
                       resolved_at = now()
                 WHERE source_transaction_id = ANY(:ids)
                   AND payer_id = :userId
                   AND status = 'PENDING'
             RETURNING id
            )
            DELETE FROM finance.transactions
             WHERE share_id IN (SELECT id FROM anuladas)
               AND status = 'PENDING'
            """;

    private static final String CON_PARTES_PENDIENTES = """
            SELECT EXISTS (
                SELECT 1
                  FROM finance.expense_shares
                 WHERE source_transaction_id = :id
                   AND status = 'PENDING'
            )
            """;

    private static final String BORRAR_PENDIENTE = """
            DELETE FROM finance.transactions
             WHERE id = :id
               AND user_id = :userId
               AND status = 'PENDING'
            """;

    /** El orden por id es el del lote que lo creo: el alta reparte ids crecientes (FIN-58). */
    private static final String DEL_GRUPO = """
            SELECT %s
              FROM finance.transactions t
              %s
             WHERE t.group_id = :groupId
               AND t.user_id = :userId
             ORDER BY t.id
            """.formatted(COLUMNAS, CuotaDeLaFila.JOIN);

    /** Como CONFIRMAR, para varios: el trigger aplica cada fila dentro de la misma transaccion. */
    private static final String CONFIRMAR_VARIOS = """
            UPDATE finance.transactions
               SET status = 'CONFIRMED'
             WHERE id = ANY(:ids)
               AND user_id = :userId
               AND status = 'PENDING'
            """;

    /**
     * Los pendientes con cuotas pasan a ser la cuota 1 de su compra (FIN-266, FIN-307): amount y occurred_at son los
     * de la cuota; original_amount queda en NULL porque describia el total. El trigger aplica cada fila como en
     * cualquier aprobacion. El WHERE exige que monto, fecha y cuotas sigan siendo los del pendiente leido: un PATCH
     * en medio deja menos filas actualizadas y el plan calculado ya no vale.
     */
    private static final String CONVERTIR_EN_CUOTAS = """
            UPDATE finance.transactions t
               SET status = 'CONFIRMED',
                   amount = f.amount,
                   occurred_at = f.occurred_at,
                   installment_purchase_id = f.purchase_id,
                   installment_number = 1,
                   installment_principal = f.principal,
                   planned_installment_count = NULL,
                   original_amount = NULL,
                   original_currency_code = NULL
              FROM unnest(CAST(:id AS uuid[]), CAST(:amount AS numeric[]), CAST(:occurredAt AS timestamptz[]),
                          CAST(:purchaseId AS uuid[]), CAST(:principal AS numeric[]),
                          CAST(:pendingAmount AS numeric[]), CAST(:pendingOccurredAt AS timestamptz[]),
                          CAST(:pendingCount AS smallint[]))
                   AS f(id, amount, occurred_at, purchase_id, principal,
                        pending_amount, pending_occurred_at, pending_count)
             WHERE t.id = f.id
               AND t.user_id = :userId
               AND t.status = 'PENDING'
               AND t.amount = f.pending_amount
               AND t.occurred_at = f.pending_occurred_at
               AND t.planned_installment_count = f.pending_count
            """;

    private static final String CONFIRMAR_PENDIENTES = """
            UPDATE finance.transactions
               SET status = 'CONFIRMED'
             WHERE id = ANY(:ids)
               AND user_id = :userId
               AND status = 'PENDING'
            RETURNING id
            """;

    private static final String BORRAR_PENDIENTES = """
            DELETE FROM finance.transactions
             WHERE id = ANY(:ids)
               AND user_id = :userId
               AND status = 'PENDING'
            """;

    private final DatabaseClient databaseClient;
    private final TransactionalOperator transaccion;

    public TransactionR2dbcAdapter(DatabaseClient databaseClient, ReactiveTransactionManager txManager) {
        this.databaseClient = databaseClient;
        this.transaccion = TransactionalOperator.create(txManager);
    }

    /**
     * Una sola sentencia para todo el lote (FIN-288). Devuelve la lista que recibio, en su orden: los ids los genera
     * la app antes de insertar. La lista se emite despues del commit: aguas abajo nadie ve un movimiento que una
     * sentencia posterior pueda deshacer. Con la lista vacia no abre la transaccion.
     */
    @Override
    public Flux<Transaction> saveAll(List<Transaction> transacciones) {
        if (transacciones.isEmpty()) {
            return Flux.empty();
        }
        return insertarVarios(transacciones)
                .thenReturn(transacciones)
                .as(transaccion::transactional)
                .onErrorMap(SinTasaDeCambio::traducir)
                .flatMapIterable(guardadas -> guardadas);
    }

    /**
     * Una sentencia por tabla, en el orden en que se referencian (las FK son inmediatas): los movimientos, sus
     * partes y el pendiente de cada parte (FIN-66). Lo de otras personas no se devuelve: es de ellas.
     */
    @Override
    public Flux<Transaction> saveAll(List<Transaction> transacciones, List<ExpenseShare> partes,
            List<Transaction> deOtros) {
        if (transacciones.isEmpty() && partes.isEmpty() && deOtros.isEmpty()) {
            return Flux.empty();
        }
        return insertarVarios(transacciones)
                .then(insertarPartes(partes))
                .then(insertarVarios(deOtros))
                .thenReturn(transacciones)
                .as(transaccion::transactional)
                .onErrorMap(SinTasaDeCambio::traducir)
                .flatMapIterable(guardadas -> guardadas);
    }

    @Override
    public Mono<Transaction> findByIdAndUser(UUID id, UUID userId) {
        return buscarPorId(BUSCAR, id, userId);
    }

    @Override
    public Mono<Transaction> findByIdAndUserForUpdate(UUID id, UUID userId) {
        return buscarPorId(BUSCAR_PARA_ACTUALIZAR, id, userId);
    }

    private Mono<Transaction> buscarPorId(String sql, UUID id, UUID userId) {
        return databaseClient.sql(sql)
                .bind("id", id)
                .bind("userId", userId)
                .map((row, metadata) -> toDomain(row))
                .one();
    }

    @Override
    public Mono<Boolean> update(Transaction t) {
        return conCamposComunes(databaseClient.sql(ACTUALIZAR), t)
                .fetch().rowsUpdated()
                .onErrorMap(SinTasaDeCambio::traducir)
                .map(filas -> filas > 0);
    }

    @Override
    public Mono<Boolean> deleteByIdAndUser(UUID id, UUID userId) {
        return borrarUnoConPartes(BORRAR, id, userId);
    }

    @Override
    public Flux<Transaction> findPendingByUser(UUID userId) {
        return databaseClient.sql(PENDIENTES)
                .bind("userId", userId)
                .map((row, metadata) -> toDomain(row))
                .all();
    }

    @Override
    public Flux<Transaction> findPendingSharedBy(UUID userId, String email) {
        return databaseClient.sql(PENDIENTES_DE)
                .bind("userId", userId)
                .bind("email", email)
                .map((row, metadata) -> toDomain(row))
                .all();
    }

    @Override
    public Flux<Transaction> findByIdsAndUser(List<UUID> ids, UUID userId) {
        return databaseClient.sql(POR_IDS)
                .bind("ids", ids.toArray(UUID[]::new))
                .bind("userId", userId)
                .map((row, metadata) -> toDomain(row))
                .all();
    }

    @Override
    public Mono<Boolean> confirm(UUID id, UUID userId) {
        return porIdYUsuario(CONFIRMAR, id, userId);
    }

    @Override
    public Mono<Boolean> confirmWith(Transaction confirmado) {
        return confirmarCon(confirmado)
                .onErrorMap(SinTasaDeCambio::traducir)
                .map(filas -> filas > 0);
    }

    /**
     * Si el pendiente o la parte ya no estaban pendientes (otro request los aprobo, los rechazo o borro el gasto en
     * medio), el error deshace la transaccion: la parte nunca queda pagada sin el gasto confirmado ni al reves.
     */
    @Override
    public Mono<Boolean> payShare(Transaction confirmado, Transaction ingresoDeQuienPago) {
        return confirmarCon(confirmado)
                .flatMap(this::exigirUna)
                .then(databaseClient.sql(PAGAR_PARTE)
                        .bind("shareId", confirmado.shareId())
                        .bind("userId", confirmado.userId())
                        .fetch().rowsUpdated())
                .flatMap(this::exigirUna)
                .then(insertarVarios(List.of(ingresoDeQuienPago)))
                .thenReturn(true)
                .as(transaccion::transactional)
                .onErrorMap(SinTasaDeCambio::traducir)
                .onErrorResume(GrupoCambiado.class, e -> Mono.just(false));
    }

    private Mono<Long> exigirUna(Long filas) {
        return filas == 1 ? Mono.just(filas) : Mono.error(new GrupoCambiado());
    }

    private Mono<Long> confirmarCon(Transaction t) {
        DatabaseClient.GenericExecuteSpec sentencia = databaseClient.sql(CONFIRMAR_CON)
                .bind("id", t.id())
                .bind("userId", t.userId())
                .bind("accountId", t.accountId())
                .bind("categoryId", t.categoryId())
                .bind("amount", t.amount())
                .bind("currencyCode", t.currencyCode());
        OriginalAmount original = t.original();
        sentencia = original == null
                ? sentencia.bindNull("originalAmount", BigDecimal.class).bindNull("originalCurrencyCode", String.class)
                : sentencia.bind("originalAmount", original.amount())
                        .bind("originalCurrencyCode", original.currencyCode());
        return sentencia.fetch().rowsUpdated();
    }

    @Override
    public Mono<Boolean> hasPendingShares(UUID sourceTransactionId) {
        return databaseClient.sql(CON_PARTES_PENDIENTES)
                .bind("id", sourceTransactionId)
                .map((row, metadata) -> row.get(0, Boolean.class))
                .one();
    }

    @Override
    public Mono<Boolean> deletePending(UUID id, UUID userId) {
        return borrarUnoConPartes(BORRAR_PENDIENTE, id, userId);
    }

    @Override
    public Flux<Transaction> findByGroup(UUID groupId, UUID userId) {
        return databaseClient.sql(DEL_GRUPO)
                .bind("groupId", groupId)
                .bind("userId", userId)
                .map((row, metadata) -> toDomain(row))
                .all();
    }

    /**
     * Si otro request aprobo o borro alguno en medio, actualiza menos filas: el error deshace la transaccion, para
     * que el grupo no quede confirmado a medias.
     */
    @Override
    public Mono<Boolean> confirmAll(List<UUID> ids, List<PendingInstallmentPurchase> compras, UUID userId) {
        return confirmarVarios(ids, userId)
                .then(convertirTodas(compras, userId))
                .thenReturn(true)
                .as(transaccion::transactional)
                .onErrorMap(SinTasaDeCambio::traducir)
                .onErrorResume(GrupoCambiado.class, e -> Mono.just(false));
    }

    private Mono<Void> confirmarVarios(List<UUID> ids, UUID userId) {
        if (ids.isEmpty()) {
            return Mono.empty();
        }
        return databaseClient.sql(CONFIRMAR_VARIOS)
                .bind("ids", ids.toArray(UUID[]::new))
                .bind("userId", userId)
                .fetch().rowsUpdated()
                .flatMap(filas -> exigir(filas, ids.size()))
                .then();
    }

    /**
     * Inserta todas las compras, convierte los pendientes en su cuota 1 y agrega las demas cuotas en tres sentencias
     * fijas (FIN-307). Las compras van primero: las cuotas las referencian. Si algun pendiente ya no estaba pendiente
     * con cuotas, exigir menos filas deshace la transaccion entera.
     */
    private Mono<Void> convertirTodas(List<PendingInstallmentPurchase> compras, UUID userId) {
        if (compras.isEmpty()) {
            return Mono.empty();
        }
        List<InstallmentPurchase> cabeceras = compras.stream().map(PendingInstallmentPurchase::compra).toList();
        List<Transaction> todasLasDemas = compras.stream().flatMap(c -> c.demas().stream()).toList();
        return FilaDeCompra.insertarVarios(databaseClient, cabeceras)
                .flatMap(filas -> exigir(filas, compras.size()))
                .then(Mono.defer(() -> ColumnasDeCompras.bindearConversiones(
                                databaseClient.sql(CONVERTIR_EN_CUOTAS), compras, userId)
                        .fetch().rowsUpdated()))
                .flatMap(filas -> exigir(filas, compras.size()))
                .then(insertarVarios(todasLasDemas));
    }

    private static Mono<Long> exigir(Long filas, long esperadas) {
        return filas == esperadas ? Mono.just(filas) : Mono.error(new GrupoCambiado());
    }

    /** Una sola sentencia: el bloqueo de fila y status = 'PENDING' impiden confirmar dos veces (FIN-139). */
    @Override
    public Flux<UUID> confirmPendingIn(List<UUID> ids, UUID userId) {
        return databaseClient.sql(CONFIRMAR_PENDIENTES)
                .bind("ids", ids.toArray(UUID[]::new))
                .bind("userId", userId)
                .map(row -> row.get("id", UUID.class))
                .all();
    }

    @Override
    public Mono<Long> deletePendingIn(List<UUID> ids, UUID userId) {
        return borrarPendientesConPartes(ids, userId).as(transaccion::transactional);
    }

    /**
     * El borrado de deletePendingIn, todo o nada (FIN-68): si borra menos filas que ids, porque otro request aprobo o
     * rechazo alguno en medio, el error deshace tambien lo que se hizo con las partes.
     */
    @Override
    public Mono<Boolean> deleteAllPending(List<UUID> ids, UUID userId) {
        return borrarPendientesConPartes(ids, userId)
                .flatMap(filas -> filas == ids.size() ? Mono.just(true) : Mono.<Boolean>error(new GrupoCambiado()))
                .as(transaccion::transactional)
                .onErrorResume(GrupoCambiado.class, e -> Mono.just(false));
    }

    /**
     * Borrar arrastra las partes (FIN-66): si el borrado no afecta la fila, el error deshace tambien lo que se hizo
     * con ellas.
     */
    private Mono<Boolean> borrarUnoConPartes(String sql, UUID id, UUID userId) {
        return conPartes(new UUID[] {id}, userId, databaseClient.sql(sql)
                        .bind("id", id)
                        .bind("userId", userId)
                        .fetch().rowsUpdated())
                .flatMap(filas -> filas > 0 ? Mono.just(true) : Mono.<Boolean>error(new GrupoCambiado()))
                .as(transaccion::transactional)
                .onErrorResume(GrupoCambiado.class, e -> Mono.just(false));
    }

    private Mono<Long> borrarPendientesConPartes(List<UUID> ids, UUID userId) {
        UUID[] arreglo = ids.toArray(UUID[]::new);
        return conPartes(arreglo, userId, databaseClient.sql(BORRAR_PENDIENTES)
                .bind("ids", arreglo)
                .bind("userId", userId)
                .fetch().rowsUpdated());
    }

    /** Rechaza la parte de los pendientes de quien debe y anula las de los gastos de quien pago, y luego borra. */
    private Mono<Long> conPartes(UUID[] ids, UUID userId, Mono<Long> borrado) {
        return databaseClient.sql(RECHAZAR_PARTES)
                .bind("ids", ids)
                .bind("userId", userId)
                .fetch().rowsUpdated()
                .then(databaseClient.sql(ANULAR_PARTES)
                        .bind("ids", ids)
                        .bind("userId", userId)
                        .fetch().rowsUpdated())
                .then(borrado);
    }

    /** Solo existe para forzar el rollback de confirmAll, de payShare y de un borrado que no afecto la fila. */
    private static final class GrupoCambiado extends RuntimeException {

        GrupoCambiado() {
            super(null, null, false, false);
        }
    }

    private Mono<Boolean> porIdYUsuario(String sql, UUID id, UUID userId) {
        return databaseClient.sql(sql)
                .bind("id", id)
                .bind("userId", userId)
                .fetch().rowsUpdated()
                .map(filas -> filas > 0);
    }

    /** Con la lista vacia no ejecuta nada: ni un viaje a la base por una sentencia sin filas. */
    private Mono<Void> insertarPartes(List<ExpenseShare> partes) {
        if (partes.isEmpty()) {
            return Mono.empty();
        }
        return Mono.defer(() -> ColumnasDePartes.bindear(databaseClient.sql(INSERTAR_PARTES), partes)
                .fetch().rowsUpdated().then());
    }

    /**
     * Con la lista vacia no ejecuta nada. Una fila que falla (FX001, una FK) aborta la sentencia entera. El armado de
     * los arreglos va en un defer: un fallo ahi es una senal de error, no una excepcion al ensamblar la cadena.
     */
    private Mono<Void> insertarVarios(List<Transaction> transacciones) {
        if (transacciones.isEmpty()) {
            return Mono.empty();
        }
        return Mono.defer(() -> ColumnasDeMovimientos.bindear(databaseClient.sql(INSERTAR_VARIOS), transacciones)
                .fetch().rowsUpdated().then());
    }

    private static DatabaseClient.GenericExecuteSpec opcional(DatabaseClient.GenericExecuteSpec sentencia,
            String nombre, UUID valor) {
        return valor == null ? sentencia.bindNull(nombre, UUID.class) : sentencia.bind(nombre, valor);
    }

    /** Los parametros del UPDATE, con sus nulos tipados. */
    private static DatabaseClient.GenericExecuteSpec conCamposComunes(DatabaseClient.GenericExecuteSpec sentencia,
            Transaction t) {
        sentencia = sentencia
                .bind("id", t.id())
                .bind("userId", t.userId())
                .bind("type", t.type().name())
                .bind("amount", t.amount())
                .bind("description", t.description())
                .bind("occurredAt", OffsetDateTime.ofInstant(t.occurredAt(), ZoneOffset.UTC));
        // Un pendiente compartido llega sin cuenta hasta que lo aprueban (FIN-66).
        sentencia = opcional(sentencia, "accountId", t.accountId());
        sentencia = t.plannedInstallmentCount() == null
                ? sentencia.bindNull("plannedInstallmentCount", Short.class)
                : sentencia.bind("plannedInstallmentCount", t.plannedInstallmentCount().shortValue());
        sentencia = t.destinationAmount() == null
                ? sentencia.bindNull("destinationAmount", BigDecimal.class)
                : sentencia.bind("destinationAmount", t.destinationAmount());
        sentencia = t.destinationAccountId() == null
                ? sentencia.bindNull("destinationAccountId", UUID.class)
                : sentencia.bind("destinationAccountId", t.destinationAccountId());
        return t.categoryId() == null
                ? sentencia.bindNull("categoryId", UUID.class)
                : sentencia.bind("categoryId", t.categoryId());
    }

    static Transaction toDomain(Row row) {
        return new Transaction(
                row.get("id", UUID.class),
                row.get("user_id", UUID.class),
                TransactionType.valueOf(row.get("type", String.class)),
                row.get("account_id", UUID.class),
                row.get("destination_account_id", UUID.class),
                row.get("category_id", UUID.class),
                row.get("amount", BigDecimal.class),
                row.get("currency_code", String.class),
                row.get("description", String.class),
                row.get("notes", String.class),
                row.get("occurred_at", OffsetDateTime.class).toInstant(),
                TransactionStatus.valueOf(row.get("status", String.class)),
                TransactionOrigin.valueOf(row.get("origin", String.class)),
                row.get("recurrence_id", UUID.class),
                CuotaDeLaFila.de(row),
                row.get("destination_amount", BigDecimal.class),
                original(row),
                row.get("group_id", UUID.class),
                row.get("shared_by_user_id", UUID.class),
                row.get("share_id", UUID.class),
                cuotasPlaneadas(row));
    }

    private static Integer cuotasPlaneadas(Row row) {
        Short cuotas = row.get("planned_installment_count", Short.class);
        return cuotas == null ? null : cuotas.intValue();
    }

    private static OriginalAmount original(Row row) {
        String moneda = row.get("original_currency_code", String.class);
        return moneda == null ? null : new OriginalAmount(row.get("original_amount", BigDecimal.class), moneda);
    }
}
