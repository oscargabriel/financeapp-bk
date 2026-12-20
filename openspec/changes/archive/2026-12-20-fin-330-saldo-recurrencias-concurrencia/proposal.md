# Proposal

Origen: **FIN-330** (epic **FIN-1** — *Movimientos: alta, consulta, series y cuotas*), salido del lote de auditoría de seguridad y mejoras del 15-12-2026.

Decisiones del epic **FIN-1** que aplica:
- **11-10-2026 (FA-133)**: las cuentas que no son de crédito no pueden quedar con saldo negativo; la regla la impone el back.
- **15-12-2026** (reemplaza la del 23-10-2026): crear o editar (`scope = ALL`) una serie con ocurrencias ya vencidas (`occurredAt <= ahora`) sí valida `SaldoNoNegativo` sobre el efecto neto de esas ocurrencias y responde 409 `INSUFFICIENT_FUNDS` si deja una cuenta no crédito en negativo.

## Why

`RecurrenceUseCase` inserta ocurrencias `CONFIRMED` en `create` (`startDate <= hoy`) y actualiza ocurrencias vencidas en `update` (`scope = ALL`) sin validar `SaldoNoNegativo`, dejando un hueco que permite dejar cuentas no-`CREDIT` en negativo. Además, `TransactionUseCase` (`update`, `delete`) y `AccountUseCase` (`delete`) ejecutan validaciones previas (`noCompartido`, `sinPartesPendientes`, `countScheduled`, `countActiveByAccount`) sin bloqueo de fila o fuera de transacción, y `RecurrenceR2dbcAdapter.ACTUALIZAR` no condiciona por `generated_count`, exponiendo lost updates frente a `SeriesAlDia.ponerAlDia`.

## What Changes

- **Validación de `SaldoNoNegativo` en recurrencias vencidas**:
  - `POST /api/recurrences` (cuando existen ocurrencias con `occurredAt <= ahora`) y `PATCH /api/recurrences/{id}` (con `scope = ALL` cuando cambia `amount` o `accountId`) bloquean las cuentas involucradas con `findActiveByIdsAndUserForUpdate` dentro de la misma transacción que la escritura (reutilizando el mecanismo de FIN-314) y rechazan con `409 INSUFFICIENT_FUNDS` en `amount` si el efecto neto deja saldo negativo en una cuenta no-`CREDIT`.
  - Nota de contrato: el issue menciona `PUT /api/recurrences/{id}`, pero la ruta existente en el API es `PATCH /api/recurrences/{id}` (`docs/api/recurrentes.md` y `docs/api/contrato-api.md`); el cambio aplica sobre esa ruta sin cambiar el verbo HTTP.
- **Cierre de TOCTOU en mutaciones de movimientos y cuentas**:
  - `TransactionUseCase.update` y `TransactionUseCase.delete` leen el movimiento con `FOR UPDATE OF t` (`findByIdAndUserForUpdate`) dentro de la transacción ya abierta, de modo que `noCompartido`, `sinPartesPendientes`, `validarSaldo` y el `UPDATE`/`DELETE` corren bajo bloqueo de fila.
  - `AccountUseCase.delete` envuelve lectura, `countScheduled`, `countActiveByAccount` y `softDelete` en una sola transacción con bloqueo de fila (`findActiveByIdsAndUserForUpdate`), igual que `AccountUseCase.update` (que ya corre `hasTransactions` y `countActiveByAccount` dentro de la transacción con `FOR UPDATE`).
- **Prevención de lost updates en `RecurrenceR2dbcAdapter.ACTUALIZAR`**:
  - `RecurrenceR2dbcAdapter.ACTUALIZAR` agrega `AND generated_count = :esperado` al `WHERE`, y `RecurrenceUseCase.update` bloquea la serie con `FOR UPDATE` dentro de la transacción y pasa el `generatedCount` leído como `:esperado`.
- **Contrato y colección Bruno**:
  - Se actualiza `docs/api/recurrentes.md` (retirando la advertencia de que el alta y la edición `scope = ALL` no validan saldo y documentando `409 INSUFFICIENT_FUNDS`), `docs/api/generalidades.md` (tabla y párrafo de *Saldo no negativo*), `docs/api/contrato-api.md` si aplica, `docs/database/test-data.sql` (saldo inicial positivo para `Series otra`) y la colección `bruno/recurrences/`.

## Capabilities

### New Capabilities

(Ninguna.)

### Modified Capabilities

- `recurrentes`: reemplaza el requisito *Las series no validan el saldo* por la validación de `SaldoNoNegativo` en `POST /api/recurrences` (ocurrencias vencidas) y `PATCH /api/recurrences/{id}` (`scope = ALL`), manteniendo sin validar la puesta al día automática en lecturas (`SeriesAlDia`).

## Fuera de alcance

- Validar `SaldoNoNegativo` en las ocurrencias creadas automáticamente por `SeriesAlDia.ponerAlDia` al consultar cuentas o reportes. Descartado al proponer: la decisión del 15-12-2026 en FIN-1 acota la validación al alta y la edición `scope = ALL`, y una lectura nunca debe fallar por saldo.
- Ajustes en el formulario de series del frontend para mostrar `409 INSUFFICIENT_FUNDS` y sincronizar el contrato. FIN-333.
- Paginar el reporte de movimientos o resolver búsqueda, orden y conteo en el back. Fuera de alcance del epic FIN-1.

## Impact

- Código: `RecurrenceUseCase`, `TransactionUseCase`, `AccountUseCase`, `RecurrenceRepositoryPort`, `TransactionRepositoryPort`, `RecurrenceR2dbcAdapter`, `TransactionR2dbcAdapter` y sus tests unitarios y de concurrencia.
- Contrato y pruebas E2E: `docs/api/recurrentes.md`, `docs/api/generalidades.md`, `docs/api/contrato-api.md`, `docs/database/test-data.sql` y `bruno/recurrences/`.
- Sin cambios de esquema de base de datos ni de variables de entorno.
