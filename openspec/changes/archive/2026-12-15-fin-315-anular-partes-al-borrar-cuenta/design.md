# Design

## Context

Ver `proposal.md` (*Why*). Actualmente `AccountR2dbcAdapter.softDelete` ejecuta una sola sentencia SQL (`BORRAR`) con dos CTEs (`borrada` y `pendientes`) y recibe únicamente `DatabaseClient`. Los demás adapters R2DBC que encadenan escrituras en `core` (`TransactionR2dbcAdapter`, `RecurrenceR2dbcAdapter`, `InstallmentPurchaseR2dbcAdapter`, `UserR2dbcAdapter`) inyectan `ReactiveTransactionManager` y envuelven la operación en `TransactionalOperator.create(txManager)`.

## Goals / Non-Goals

**Goals:**
- Anular en `AccountR2dbcAdapter.softDelete` todas las `finance.expense_shares` en estado `PENDING` cuyos `source_transaction_id` correspondan a movimientos `PENDING` de la cuenta borrada, y borrar las transacciones `PENDING` asociadas de los deudores, antes de borrar los movimientos `PENDING` de la cuenta y todo dentro de la misma transacción.
- Mantener intactas las partes resueltas (`PAID` o `REJECTED`), los pendientes de otras cuentas y el comportamiento cuando la cuenta no se borra (`false`).

**Non-Goals:**
- Cambiar la firma de `AccountRepositoryPort.softDelete`, de `AccountUseCase.delete` o del endpoint `DELETE /api/accounts/{id}`.
- Rechazar partes donde el usuario sea `debtor_id`: un pendiente compartido de un deudor llega siempre con `account_id IS NULL` y `destination_account_id IS NULL` y no admite edición por `PATCH`, por lo que nunca coincide con el filtro por cuenta.

## Decisions

### `TransactionalOperator` con tres sentencias ordenadas en `AccountR2dbcAdapter.softDelete`

**Decisión:** Inyectar `ReactiveTransactionManager` en `AccountR2dbcAdapter` mediante constructor explícito (`DatabaseClient`, `ReactiveTransactionManager`) para inicializar `TransactionalOperator.create(txManager)` —patrón permitido en `AGENTS.md` e idéntico al de `TransactionR2dbcAdapter`— y ejecutar `softDelete` dentro de `transaccion.transactional(...)` en tres pasos secuenciales:

1. `BORRAR_CUENTA`: `UPDATE finance.accounts SET deleted_at = now() WHERE id = :id AND user_id = :userId AND deleted_at IS NULL` (`rowsUpdated`). Si devuelve `0`, termina con `Mono.just(false)` sin ejecutar los pasos siguientes.
2. `ANULAR_PARTES_PENDIENTES`: CTE `anuladas` que actualiza `finance.expense_shares` (`SET status = 'VOIDED', resolved_at = now()`) donde `payer_id = :userId`, `status = 'PENDING'` y `source_transaction_id` pertenece a los `PENDING` de la cuenta (`user_id = :userId AND status = 'PENDING' AND (account_id = :id OR destination_account_id = :id)`), seguido de `DELETE FROM finance.transactions WHERE share_id IN (SELECT id FROM anuladas) AND status = 'PENDING'`.
3. `BORRAR_PENDIENTES`: `DELETE FROM finance.transactions WHERE user_id = :userId AND status = 'PENDING' AND (account_id = :id OR destination_account_id = :id)`.

Cuando `BORRAR_PENDIENTES` elimina los gastos del pagador, la FK `ON DELETE SET NULL` sobre `expense_shares.source_transaction_id` actúa sobre filas que ya quedaron en `VOIDED` (o ya estaban en `PAID`/`REJECTED`).

**Alternativa descartada:** Ampliar `BORRAR` a un único `WITH` con cinco CTEs (`borrada`, `pendientes_cuenta`, `anuladas`, `pendientes_deudores`, `pendientes_borrados`) sin `TransactionalOperator`. Se descartó porque en PostgreSQL todos los data-modifying CTEs de una misma sentencia comparten el snapshot inicial y dos `DELETE` distintos sobre `finance.transactions` combinados con un `UPDATE` sobre `finance.expense_shares` y su trigger `AFTER DELETE` (`ON DELETE SET NULL`) dependen del orden implícito de ejecución de triggers de FK al cierre de la sentencia, además de apartarse del patrón explícito que ya usa `TransactionR2dbcAdapter.ANULAR_PARTES`.

### Transiciones de estado (`expense_shares`: `PENDING` → `VOIDED`)

- **Escritura concurrente sobre la misma fila:** `BORRAR_CUENTA` toma bloqueo de fila sobre `finance.accounts`; si dos borrados compiten, solo uno actualiza `deleted_at IS NULL` y el segundo devuelve `false`. Si un deudor aprueba o rechaza su parte en paralelo mientras corre `ANULAR_PARTES_PENDIENTES`, el `UPDATE` sobre `finance.expense_shares` filtra `AND status = 'PENDING'` (bloqueo de fila en PostgreSQL): si el deudor confirmó primero, la parte ya es `PAID`/`REJECTED` y no se anula; si el borrado anuló primero, la aprobación o rechazo del deudor encuentra `status = 'VOIDED'` y falla por no estar `PENDING`.
- **Fecha comparada en la zona del usuario:** no aplica; la transición usa `resolved_at = now()` y `deleted_at = now()` sin comparación de día local.
- **Referencia desactivada entre el guardado y la transición:** no aplica; el borrado de una cuenta acepta cuentas activas o desactivadas y anular partes no requiere que la afiliación ni las cuentas del deudor sigan activas.
- **Lote que falla a medias:** no aplica; toda la operación de `softDelete` corre dentro de una única transacción R2DBC (`transaccion.transactional`), de modo que cualquier fallo en los pasos 2 o 3 revierte también `deleted_at` en `finance.accounts`.

## Risks / Trade-offs

- [Integridad de datos en finanzas compartidas] Si el orden entre `ANULAR_PARTES_PENDIENTES` y `BORRAR_PENDIENTES` se invirtiera, la FK `ON DELETE SET NULL` pondría `source_transaction_id = NULL` antes del `UPDATE` y las partes quedarían huérfanas en `PENDING`. → Mitigación: orden secuencial explícito con `.then(...)` dentro de `transaccion.transactional(...)` y verificación contra PostgreSQL real en `bruno/shares/` comprobando tanto la desaparición del pendiente del deudor como `status = VOIDED` en `GET /api/affiliations/{id}/shares`.
- [Cobertura y pruebas] `AccountR2dbcAdapter` está excluido de JaCoCo y no se prueba con `@Testcontainers` (decisión de `AGENTS.md`). → Mitigación: el recorrido en `bruno/shares/` ejerce el SQL real contra PostgreSQL en cada corrida de `verificar-bruno.ps1`.
