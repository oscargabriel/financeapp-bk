# Design

## Context

Motivación en `proposal.md`. Hoy:
- `TransactionR2dbcAdapter.confirmAll(List<UUID> ids, List<PendingInstallmentPurchase> compras, UUID userId)` ejecuta `confirmarVarios` (1 `UPDATE` con `ANY(:ids)`) y luego `Flux.fromIterable(compras).concatMap(compra -> convertir(compra, userId))`, donde `convertir` hace 3 sentencias por compra (`FilaDeCompra.insertar`, `CONVERTIR_EN_CUOTA` y `saveAll(demas)`).
- `PendingApprovalUseCase.confirmarAprobables` confirma los pendientes sin cuotas con `confirmPendingIn` (1 sentencia) y recorre `compras` con `concatMap(compra -> repositorio.confirmAll(List.of(), List.of(compra.getValue()), userId))`, abriendo una transacción y ejecutando 3 sentencias por cada compra.
- `CambiosDelGrupoAdapter.apply` (`puente/`) ejecuta las correcciones de un grupo con `Flux.range(...).concatMap(i -> transacciones.update(...))` dentro de una sola transacción.

`TransactionR2dbcAdapter` ya cuenta con `insertarVarios` (`INSERTAR_VARIOS` con `unnest`, FIN-288) para insertar cualquier número de filas en `finance.transactions` en una sola sentencia.

## Goals / Non-Goals

**Goals:**
- Reducir `confirmAll` y `approveBatch` con N pendientes con cuotas a un número fijo de sentencias de escritura independiente de N: 1 `INSERT` de compras, 1 `UPDATE` de conversión a cuota 1 y 1 `INSERT` de cuotas restantes (más 1 `UPDATE` si además hay pendientes sin cuotas).
- Conservar intacta la tolerancia por compra de `approveBatch` ante carreras concurrentes y ante `DomainException` (`FX001`).
- Documentar la decisión sobre `CambiosDelGrupoAdapter.apply` y su costo medido por corrección.

**Non-Goals:**
- Cambiar respuestas HTTP, códigos de error, semántica todo-o-nada de `approveGroup` o semántica parcial de `approveBatch`.
- Introducir un nuevo método en `TransactionPort` o `TransactionRepositoryPort`.
- Modificar `docs/database/schema.sql` ni el contrato en `docs/api/`.

## Decisions

### 1. Tres sentencias fijas con `unnest` en `confirmAll` y `FilaDeCompra`

Se sigue el mismo patrón de FIN-288 (`ColumnasDeMovimientos` + `unnest` con `CAST` por parámetro):
- `ColumnasDeCompras` (paquete `persistence`, `final`, constructor privado) arma los arreglos por columna para dos sentencias:
  - `bindearCompras(GenericExecuteSpec, List<InstallmentPurchase>)`: los 10 parámetros de `finance.installment_purchases` (`id`, `userId`, `accountId`, `categoryId` como `UUID[]`; `amount`, `monthlyInterestRate` como `BigDecimal[]`; `currencyCode`, `description` como `String[]`; `purchaseDate` como `LocalDate[]`; `installmentCount` como `Short[]`).
  - `bindearConversiones(GenericExecuteSpec, List<PendingInstallmentPurchase>, UUID userId)`: `userId` (`UUID`) y los 8 arreglos de `CONVERTIR_EN_CUOTAS` (`id`, `purchaseId` como `UUID[]`; `amount`, `principal`, `pendingAmount` como `BigDecimal[]`; `occurredAt`, `pendingOccurredAt` como `OffsetDateTime[]` en UTC; `pendingCount` como `Short[]`).
- `FilaDeCompra` reemplaza `INSERTAR` por `INSERTAR_VARIOS` con `INSERT INTO finance.installment_purchases (...) SELECT ... FROM unnest(...) WITH ORDINALITY AS f(..., n) ORDER BY f.n`. Expone `insertarVarios(DatabaseClient, List<InstallmentPurchase>)` y mantiene `insertar(DatabaseClient, InstallmentPurchase)` delegando en `insertarVarios(databaseClient, List.of(compra))`, de modo que `InstallmentPurchaseR2dbcAdapter` no cambia ni duplica SQL.
- En `TransactionR2dbcAdapter`:
  - `CONVERTIR_EN_CUOTA` se reemplaza por `CONVERTIR_EN_CUOTAS`: `UPDATE finance.transactions t SET ... FROM unnest(...) AS f(...) WHERE t.id = f.id AND t.user_id = :userId AND t.status = 'PENDING' AND t.amount = f.pending_amount AND t.occurred_at = f.pending_occurred_at AND t.planned_installment_count = f.pending_count`.
  - `confirmAll` ejecuta, dentro de una única `transaccion::transactional`:
    1. `confirmarVarios(ids, userId)` (0 sentencias si `ids.isEmpty()`).
    2. Si `!compras.isEmpty()`, `convertirTodas(compras, userId)`:
       - `FilaDeCompra.insertarVarios(...)` exigiendo `filas == compras.size()`.
       - `CONVERTIR_EN_CUOTAS` exigiendo `filas == compras.size()`.
       - `insertarVarios(todasLasDemas)` con todas las `demas` concatenadas en orden (sin pasar por `saveAll`, evitando re-envolver en `transaccion::transactional` y evitando un `INSERT` por compra).

**Alternativa descartada:** usar `Batch` de R2DBC con SQL interpolado. Expone al riesgo de escape en descripciones, impide reutilizar planes preparados y se aparta del patrón ya validado en FIN-288.

### 2. Tolerancia por compra en `PendingApprovalUseCase.confirmarAprobables`: lote único con fallback

En `confirmarAprobables`:
1. Los pendientes sin cuotas siguen yendo por `confirmPendingIn` (1 sentencia, tolerante a carrera parcial porque retorna los `id` confirmados).
2. Si `compras` no está vacía, se intenta primero **una sola llamada** a `repositorio.confirmAll(List.of(), List.copyOf(compras.values()), userId)`:
   - Si devuelve `true`: se agregan todos los `compras.keySet()` a `ids`. En el camino normal (sin carrera ni `FX001`) se ejecutan exactamente 3 sentencias de escritura en 1 transacción, independientemente de N.
   - Si devuelve `false` o lanza `DomainException`:
     - Cuando `compras.size() == 1`: no se reintenta (con `false` queda fuera y sale `NOT_FOUND`; con `DomainException` guarda `e.getErrors()` en `fallidos`).
     - Cuando `compras.size() > 1`: `confirmAll` ya hizo rollback limpio de toda la transacción; se ejecuta el fallback compra a compra (`confirmAll(List.of(), List.of(compra), userId)`) para que solo la compra con carrera o `FX001` quede en `failed` y las demás se aprueben.

**Alternativas descartadas:**
- *Quitar la tolerancia por compra en `approveBatch`*: cambiaría el comportamiento parcial definido en FIN-139/FIN-266 y rompería el criterio de no alterar respuestas ni errores.
- *Nuevo método `confirmPurchasesIn` en `TransactionRepositoryPort` tolerante a carreras en SQL (`SELECT ... FOR UPDATE` + `INSERT` + `UPDATE RETURNING` + `INSERT`)*: no resuelve `FX001` (que aborta la sentencia entera en PostgreSQL y exige rollback de la transacción), añade una 4.ª sentencia, duplica el flujo SQL de `confirmAll` y obliga a ampliar el puerto. El fallback resuelve tanto carreras como `FX001` sin cambiar el puerto ni duplicar SQL.

### 3. Conservar `CambiosDelGrupoAdapter.apply` sobre `TransactionPort.update`

Se conserva `CambiosDelGrupoAdapter.apply` llamando a `TransactionPort.update` por cada corrección, dentro de la transacción única que ya abre el puente.

**Costo por corrección (dentro de 1 `BEGIN`/`COMMIT` compartido para todo el bloque de correcciones y descartes):**
- `findByIdAndUser`: 1 `SELECT`.
- `sinPartesPendientes`: 0 `SELECT` si el parche no cambia monto ni tipo; 1 `SELECT` (`hasPendingShares`) si los cambia.
- `ReferenciasDelUsuario.de`: 2 `SELECT` (cuentas y categorías del usuario).
- `paraLasCuotas`: 0 `SELECT`, o 2 `SELECT` (monedas activas y zona del usuario) solo si el resultado queda con 2 cuotas o más.
- `repositorio.update`: 1 `UPDATE`.
- **Total:** 4 a 7 sentencias por corrección (1 escritura + 3 a 6 lecturas). Para un grupo típico del asistente (1 a 3 correcciones sin cuotas ni cambio de monto): 4 a 12 viajes (~0,3 a 1,2 s en Neon a 80–100 ms/viaje), detrás de una llamada al LLM de varios segundos. Para 10 correcciones: ~40 a 60 viajes (~3,5 a 5,5 s). El conteo exacto en local se confirma en la verificación manual con el `probador`.

**Alternativa descartada:** agregar `TransactionPort.updateBatch` y `TransactionRepositoryPort.updateAll`. `TransactionPort` corresponde 1-a-1 con los endpoints de `TransactionController` (`AGENTS.md`); añadir una operación sin endpoint HTTP rompería esa regla o obligaría a abrir un puerto paralelo solo para `puente/`, duplicando las reglas secuenciales de `TransactionUseCase.update` (`noCompartido`, `sinPartesPendientes`, `ParcheDeMovimiento`, `SaldoNoNegativo` acumulado y `CorreccionRechazadaException(posicion)`) para un flujo de volumen bajo. Si más adelante se agrega `PATCH /api/transactions/batch`, el puente pasará a usarlo.

### Transiciones de estado (casos borde)

- **Escritura concurrente sobre la misma fila:** `CONVERTIR_EN_CUOTAS` mantiene las guardas `status = 'PENDING'`, `amount = f.pending_amount`, `occurred_at = f.pending_occurred_at` y `planned_installment_count = f.pending_count` y exige `rowsUpdated == compras.size()`. Una modificación concurrente dispara `GrupoCambiado`, revierte la transacción completa (sin compras huérfanas) y devuelve `false`; `approve`/`approveGroup` devuelven 404 sin confirmar nada y `approveBatch` (con >1 compra) aísla la fila en el fallback.
- **Fecha comparada en la zona del usuario:** no cambia — `PlanDeCompra.desdePendiente` sigue calculando fechas en la zona del usuario antes del adapter y `CONVERTIR_EN_CUOTAS` compara el `occurred_at` exacto leído (`TIMESTAMPTZ` en UTC) para detectar un PATCH en medio.
- **Referencia desactivada entre guardado y transición:** no cambia — `AprobacionDePendientes.de` ya exige cuenta, categoría y moneda activas antes de armar `compras`; no se altera esa validación.
- **Lote que falla a medias:** en `confirmAll`, las tres sentencias comparten una única `transaccion::transactional`, de modo que un `GrupoCambiado` o un `FX001` en cualquier fila revierte todo. En `approveBatch`, el fallback compra a compra aísla la compra fallida en `failed` y confirma las demás.

## Risks / Trade-offs

- **Fallback ante fallo en `approveBatch` con varias compras** → Si una compra de un lote de N falla por carrera o `FX001`, el fallback ejecuta N transacciones individuales. Aceptable porque solo ocurre en el caso excepcional; el camino normal siempre corre en 1 transacción y 3 sentencias.
- **Tipos de arreglo `date[]` y `smallint[]` en R2DBC PostgreSQL** → `LocalDate[]` y `Short[]` deben serializarse correctamente con `CAST(... AS date[])` y `CAST(... AS smallint[])`. Se verifica contra PostgreSQL real con `bruno/` (`pending-installments/`, `pending-approve-batch/`) y con el `probador` para N = 1 y N = 20.
