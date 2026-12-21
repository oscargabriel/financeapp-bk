# Design

## Context

Ver `proposal.md` para la motivación y el alcance. En FIN-314 se introdujo `AccountRepositoryPort.findActiveByIdsAndUserForUpdate` (`ORDER BY id FOR UPDATE`) y el patrón de envolver validación de `SaldoNoNegativo` + escritura en `TransactionalOperator`. `RecurrenceUseCase` todavía no participa en ese patrón, `TransactionUseCase` (`update`/`delete`) lee sin `FOR UPDATE`, `AccountUseCase.delete` corre sin transacción ni bloqueo de fila, y `RecurrenceR2dbcAdapter.ACTUALIZAR` no condiciona por `generated_count`.

## Goals / Non-Goals

**Goals:**
- Validar `SaldoNoNegativo` sobre el efecto neto de ocurrencias con `occurredAt <= ahora` en `RecurrenceUseCase.create` y `RecurrenceUseCase.update` (`scope = ALL`), bajo bloqueo `FOR UPDATE` de cuentas en la misma transacción.
- Ejecutar las validaciones previas y su escritura en la misma transacción con bloqueo de fila en `TransactionUseCase` (`update`, `delete`) y `AccountUseCase` (`delete`).
- Impedir lost updates en `RecurrenceR2dbcAdapter.ACTUALIZAR` condicionando por `generated_count = :esperado`.

**Non-Goals:**
- Cambiar el comportamiento de `SeriesAlDia.ponerAlDia` respecto al saldo (las lecturas no se bloquean por saldo).
- Introducir cambios de esquema SQL o nuevos índices.

## Decisions

### 1. Efecto neto en `RecurrenceUseCase.update` (`scope = ALL`) desde ocurrencias vencidas reales
Para calcular el efecto neto sobre el saldo en `PATCH /api/recurrences/{id}` con `scope = ALL` cuando cambia `amount` o `accountId`, se agrega `RecurrenceRepositoryPort.findDueOccurrences(UUID recurrenceId, Instant ahora)` que consulta en `finance.transactions` las ocurrencias de la serie con `status = 'CONFIRMED'` y `occurred_at <= :ahora`. Sobre cada una se calcula `SaldoNoNegativo.diferencia(efectoDespues, efectoAntes)` y se acumula por cuenta.

- **Alternativa descartada**: estimar el efecto multiplicando `generatedCount` (o el conteo de fechas hasta hoy) por la diferencia de `amount`. Se descartó porque el usuario puede haber editado a mano el monto o la cuenta de ocurrencias pasadas, o haber borrado alguna; leer las filas reales reproduce exactamente lo que `APLICAR_CAMBIOS` va a modificar y cubre tanto `EXPENSE` como `INCOME` (incluyendo bajar un ingreso o cambiar su cuenta).
- **Campo del error**: `"amount"` en ambos casos (`create` y `update`), consistente con `TransactionUseCase.update` y el contrato de `generalidades.md`.

### 2. Transacción y bloqueo `FOR UPDATE` de cuentas en `RecurrenceUseCase`
`RecurrenceUseCase` inyecta `AccountRepositoryPort` y `TransactionalOperator`.
- En `create`: tras preparar `Nueva(serie, ocurrencias, vista)`, envuelve en `transaccion.transactional(...)` el bloqueo de `serie.accountId()` con `findActiveByIdsAndUserForUpdate`, verifica que la cuenta siga existente y activa, exige `SaldoNoNegativo` si el efecto neto de `ocurrencias` no está vacío, y llama a `series.save(...)`. Bloquear siempre la cuenta en `create` (incluso cuando todas las ocurrencias son futuras) serializa también el alta contra `AccountUseCase.update(isActive=false)` y `AccountUseCase.delete`.
- En `update`: envuelve lectura (`findActiveByIdAndUserForUpdate`), lectura de ocurrencias vencidas (si `scope = ALL` y cambia `amount` o `accountId`), bloqueo `FOR UPDATE` de las cuentas involucradas (todas las que aparecen en el efecto neto y/o `cambios.accountId()`), validación de cuenta activa y de `SaldoNoNegativo`, y `series.update(...)` en una sola transacción.
- `RecurrenceR2dbcAdapter.save` y `update` usan `TransactionalOperator` con propagación `REQUIRED` por defecto, por lo que se unen automáticamente a la transacción abierta por `RecurrenceUseCase`.

### 3. Bloqueo de fila en `TransactionUseCase.update` y `delete` con `FOR UPDATE OF t`
Se agrega `TransactionRepositoryPort.findByIdAndUserForUpdate(UUID id, UUID userId)` implementado en `TransactionR2dbcAdapter` como `BUSCAR + " FOR UPDATE OF t"`.
- **Por qué `OF t`**: `BUSCAR` hace `LEFT JOIN` a `finance.installment_purchases` (`CuotaDeLaFila.JOIN`). PostgreSQL rechaza un `FOR UPDATE` sin especificar tabla sobre un outer join (`FOR UPDATE cannot be applied to the nullable side of an outer join`). `FOR UPDATE OF t` bloquea únicamente la fila de `finance.transactions`.
- **Alternativa descartada**: repetir condiciones en el `WHERE` de `ACTUALIZAR`/`BORRAR` sin `FOR UPDATE`. No evita que `noCompartido`, `sinPartesPendientes` (`hasPendingShares`) y el cálculo de `diferencia` lean una versión obsoleta de la fila mientras otro request la muta.

### 4. Cierre de TOCTOU en `AccountUseCase.delete`
`AccountUseCase.update` ya corría `hasTransactions` y `countActiveByAccount` dentro de `transaccion.transactional(cuentas.findActiveByIdsAndUserForUpdate(List.of(accountId), userId)...)`. `AccountUseCase.delete` se alinea con el mismo patrón: envuelve `findActiveByIdsAndUserForUpdate(List.of(accountId), userId).next()`, `countScheduled`, `countActiveByAccount` y `softDelete` en `transaccion.transactional(...)`.

### 5. Condición optimista `generated_count = :esperado` en `RecurrenceR2dbcAdapter.ACTUALIZAR`
`RecurrenceR2dbcAdapter.ACTUALIZAR` agrega `AND generated_count = :esperado` al `WHERE`, y la firma de `RecurrenceRepositoryPort.update` recibe `int esperado` (`guardada.generatedCount()`). Junto con `findActiveByIdAndUserForUpdate` en `RecurrenceUseCase.update`, evita lost updates frente a `SeriesAlDia.ponerAlDia` incluso si otro llamador invocara `update` sin bloqueo previo.

## Risks / Trade-offs

- **Orden de bloqueos entre `transactions`, `recurrences` y `accounts`** → `TransactionUseCase` bloquea `transactions` y luego `accounts`; `RecurrenceUseCase.update` bloquea `recurrences`, luego `accounts` y después ejecuta `UPDATE finance.transactions`. En una colisión simultánea entre editar una ocurrencia suelta y editar su serie con `scope = ALL`, PostgreSQL detectaría deadlock y abortaría una de las dos transacciones sin corromper datos. En el resto de flujos (`CreateTransactionsUseCase`, `AccountUseCase`, `RecurrenceUseCase.create`), todas las cuentas se bloquean en `ORDER BY id FOR UPDATE`, sin ciclos.
- **Cambio de firma en `RecurrenceRepositoryPort.update`** → Solo afecta a `RecurrenceRepositoryPort`, `RecurrenceR2dbcAdapter`, `RecurrenceUseCase` y `RecurrenceUseCaseTest` (4 archivos).
