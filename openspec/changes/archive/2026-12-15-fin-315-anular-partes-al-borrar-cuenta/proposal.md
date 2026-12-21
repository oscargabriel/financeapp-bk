# Proposal

**Origen:** issue `FIN-315` (Error, High, Backend), parte del epic `FIN-9` (*Finanzas compartidas*).

## Why

En `AccountR2dbcAdapter.java` (`BORRAR`), el borrado lógico de una cuenta elimina de `finance.transactions` los movimientos `PENDING` de esa cuenta sin anular antes sus `finance.expense_shares` pendientes ni borrar las transacciones `PENDING` asociadas de los deudores, a diferencia de `TransactionR2dbcAdapter.ANULAR_PARTES`. Al borrarse el gasto del pagador, la clave foránea `ON DELETE SET NULL` deja las `expense_shares` huérfanas con `source_transaction_id = NULL` y `status = 'PENDING'`, y los deudores siguen viendo un pendiente que ya no tiene gasto origen.

Decisiones del epic `FIN-9` que aplica este change:

- Cada parte es una fila propia (persona, monto y estado: pendiente, pagada, rechazada, anulada). La deuda abierta es la suma de las partes pendientes (13-10-2026).
- Un gasto compartido no se edita en monto ni en partes mientras tenga partes pendientes. Borrarlo anula las pendientes y deja las pagadas (13-10-2026).

## What Changes

- En `AccountR2dbcAdapter.softDelete`, ejecutar en la misma transacción: marcar la cuenta como borrada (`deleted_at = now()`), anular (`status = 'VOIDED'`, `resolved_at = now()`) las `finance.expense_shares` en estado `PENDING` cuyos `source_transaction_id` sean movimientos `PENDING` de la cuenta borrada y eliminar las transacciones `PENDING` de los deudores asociadas a esas partes (`share_id`), y finalmente eliminar los movimientos `PENDING` de la cuenta borrada.
- Dejar intactas las partes ya resueltas (`PAID` o `REJECTED`) y no tocar nada si la cuenta no se borra (inexistente, ya borrada o rechazada por validación).
- Agregar el recorrido de verificación en `bruno/shares/` (y replicarlo en `bruno-personal/`) que crea una cuenta, registra un gasto `PENDING` compartido, borra la cuenta y comprueba que el deudor deja de ver el pendiente y la parte queda en `VOIDED`.

## Capabilities

### New Capabilities

### Modified Capabilities
- `cuentas`: el requisito *Pendientes de una cuenta borrada* incorpora la anulación de las `expense_shares` pendientes y la eliminación de los movimientos `PENDING` de los deudores asociados a los gastos compartidos `PENDING` de la cuenta borrada, dentro de la misma transacción.

## Fuera de alcance

- Cuentas bancarias compartidas donde dos personas mueven la misma cuenta. Fuera de alcance del epic FIN-9.
- Cambios de esquema o scripts en `docs/database/`. Descartado al proponer: `finance.expense_shares` ya soporta `VOIDED`, `resolved_at` y `ON DELETE SET NULL`.

## Impact

- Persistencia: `AccountR2dbcAdapter` (inyecta `ReactiveTransactionManager` para usar `TransactionalOperator`, como `TransactionR2dbcAdapter`, y divide `BORRAR` en el marcado de la cuenta, la anulación de partes y pendientes de deudores, y el borrado de los pendientes de la cuenta).
- Contrato HTTP: sin cambios en rutas, códigos de estado ni payloads de `DELETE /api/accounts/{id}`.
- Verificación: nuevos requests en `bruno/shares/` (y copia en `bruno-personal/`); la suite JUnit existente (`AccountUseCaseTest`, `AccountControllerIT`, `ArquitecturaTest`) sigue en verde.
