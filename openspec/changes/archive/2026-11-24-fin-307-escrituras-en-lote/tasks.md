# Tasks

Mapa de archivos (ya explorados; no volver a explorar):

- `src/main/java/com/oscargabriel/financeapp/core/infrastructure/adapter/out/persistence/`:
  - `ColumnasDeCompras.java` (nuevo, paquete `persistence`, `final`, constructor privado): mismo patrón que `ColumnasDeMovimientos.java`.
  - `FilaDeCompra.java` (`:13-41`): `INSERTAR` pasa a `INSERTAR_VARIOS` con `unnest`; nuevo `insertarVarios(DatabaseClient, List<InstallmentPurchase>)` y `insertar(DatabaseClient, InstallmentPurchase)` delega en `insertarVarios(databaseClient, List.of(compra))`. `InstallmentPurchaseR2dbcAdapter.java:113` sigue llamando a `FilaDeCompra.insertar` sin cambios.
  - `TransactionR2dbcAdapter.java`:
    - `CONVERTIR_EN_CUOTA` (`:278-295`) → `CONVERTIR_EN_CUOTAS` (`UPDATE ... FROM unnest(...)`).
    - `confirmAll` (`:484-491`) y `convertir` (`:509-528`) → `convertirTodas(List<PendingInstallmentPurchase>, UUID)` usando `FilaDeCompra.insertarVarios`, `CONVERTIR_EN_CUOTAS` y `insertarVarios(todasLasDemas)`.
- `src/main/java/com/oscargabriel/financeapp/core/application/usecase/`:
  - `PendingApprovalUseCase.java`: `confirmarAprobables` (`:325-349`) intenta un solo `confirmAll(List.of(), List.copyOf(compras.values()), userId)` y hace fallback compra a compra solo cuando `compras.size() > 1` y el lote devuelve `false` o lanza `DomainException`.
- Tests de referencia:
  - `src/test/java/com/oscargabriel/financeapp/core/infrastructure/adapter/out/persistence/ColumnasDeMovimientosTest.java` (patrón de test de `GenericExecuteSpec` con Mockito).
  - `src/test/java/com/oscargabriel/financeapp/core/application/usecase/PendingApprovalUseCaseTest.java` (`:1390-1538`, clase anidada de cuotas en lote).
  - Datos de prueba: `core/support/InstallmentMother`, `core/support/TransactionMother`.
- Columnas y tipos (`docs/database/schema.sql:561-579`): `installment_purchases` tiene `id`, `user_id`, `account_id`, `category_id` (`UUID`), `amount` (`NUMERIC(18,4)`), `currency_code` (`CHAR(3)`), `description` (`VARCHAR(255)`), `purchase_date` (`DATE`), `installment_count` (`SMALLINT`), `monthly_interest_rate` (`NUMERIC(6,4)`).

## 1. Arreglos por columna para compras y conversiones

Skills: ninguna adicional (`java-testing` ya viene cargada).

- [x] 1.1 Crear `ColumnasDeComprasTest` en `src/test/java/com/oscargabriel/financeapp/core/infrastructure/adapter/out/persistence/ColumnasDeComprasTest.java` (mismo patrón Mockito sobre `DatabaseClient.GenericExecuteSpec` que `ColumnasDeMovimientosTest`). Dos casos:
  - `bindearCompras` con 2 `InstallmentPurchase` bindea una sola vez los 10 parámetros (`id`, `userId`, `accountId`, `categoryId` como `UUID[]`; `amount`, `monthlyInterestRate` como `BigDecimal[]`; `currencyCode`, `description` como `String[]`; `purchaseDate` como `LocalDate[]`; `installmentCount` como `Short[]`) en el orden de la lista y sin llamar a `bindNull`.
  - `bindearConversiones` con 2 `PendingInstallmentPurchase` y `userId` bindea `userId` (`UUID`) y una sola vez los 8 arreglos (`id`, `purchaseId` como `UUID[]`; `amount`, `principal`, `pendingAmount` como `BigDecimal[]`; `occurredAt`, `pendingOccurredAt` como `OffsetDateTime[]` en UTC; `pendingCount` como `Short[]`) en el orden de la lista y sin llamar a `bindNull`.
  Verlo fallar (RED) porque `ColumnasDeCompras` no existe.
- [x] 1.2 Crear `ColumnasDeCompras` (`final`, de paquete, constructor privado) en `src/main/java/com/oscargabriel/financeapp/core/infrastructure/adapter/out/persistence/ColumnasDeCompras.java` con `bindearCompras` y `bindearConversiones`. Verificar `.\gradlew.bat test --tests "*ColumnasDeComprasTest"` en verde.

## 2. Tres sentencias fijas en `FilaDeCompra` y `TransactionR2dbcAdapter`

Skills: ninguna adicional.

- [x] 2.1 En `FilaDeCompra.java`, reemplazar `INSERTAR` por `INSERTAR_VARIOS` (`INSERT INTO finance.installment_purchases (...) SELECT ... FROM unnest(CAST(:id AS uuid[]), CAST(:userId AS uuid[]), CAST(:accountId AS uuid[]), CAST(:categoryId AS uuid[]), CAST(:amount AS numeric[]), CAST(:currencyCode AS text[]), CAST(:description AS text[]), CAST(:purchaseDate AS date[]), CAST(:installmentCount AS smallint[]), CAST(:monthlyInterestRate AS numeric[])) WITH ORDINALITY AS f(..., n) ORDER BY f.n`), implementar `static Mono<Long> insertarVarios(DatabaseClient, List<InstallmentPurchase>)` usando `ColumnasDeCompras.bindearCompras` (con lista vacía devuelve `Mono.just(0L)` sin ejecutar SQL; envuelto en `Mono.defer`), y dejar `insertar(DatabaseClient, InstallmentPurchase)` delegando en `insertarVarios(databaseClient, List.of(compra))`.
- [x] 2.2 En `TransactionR2dbcAdapter.java`, reemplazar `CONVERTIR_EN_CUOTA` por `CONVERTIR_EN_CUOTAS` (`UPDATE finance.transactions t SET ... FROM unnest(CAST(:id AS uuid[]), CAST(:amount AS numeric[]), CAST(:occurredAt AS timestamptz[]), CAST(:purchaseId AS uuid[]), CAST(:principal AS numeric[]), CAST(:pendingAmount AS numeric[]), CAST(:pendingOccurredAt AS timestamptz[]), CAST(:pendingCount AS smallint[])) AS f(...) WHERE t.id = f.id AND t.user_id = :userId AND t.status = 'PENDING' AND t.amount = f.pending_amount AND t.occurred_at = f.pending_occurred_at AND t.planned_installment_count = f.pending_count`).
- [x] 2.3 En `TransactionR2dbcAdapter.java`, reemplazar `convertir(PendingInstallmentPurchase, UUID)` y el `concatMap` de `confirmAll` por `convertirTodas(List<PendingInstallmentPurchase>, UUID)`: si `compras.isEmpty()` devuelve `Mono.empty()`; si no, ejecuta en secuencia (dentro de la `transaccion::transactional` de `confirmAll`): (1) `FilaDeCompra.insertarVarios` exigiendo `filas == compras.size()`, (2) `CONVERTIR_EN_CUOTAS` con `ColumnasDeCompras.bindearConversiones` exigiendo `filas == compras.size()`, (3) `insertarVarios(todasLasDemas)` concatenando `demas()` de todas las compras en orden. Verificar que compila y pasa `.\gradlew.bat test --tests "*ColumnasDe*"`.

## 3. Lote único con fallback en `PendingApprovalUseCase.confirmarAprobables`

Skills: ninguna adicional.

- [x] 3.1 En `PendingApprovalUseCaseTest.java` (dentro de la clase anidada de cuotas en lote, `:1390-1538`), escribir los tests RED:
  - `elLoteConVariasComprasLasConfirmaEnUnaSolaLlamadaAConfirmAll`: con 2 pendientes con cuotas en `approveBatch`, verifica que `repositorio.confirmAll(List.of(), <lista de 2 compras>, USER_ID)` se llama exactamente 1 vez y ambos salen en `approved` con `installment.number == 1`.
  - `siElLoteDeVariasComprasDevuelveFalseHaceFallbackCompraACompra`: con 2 pendientes con cuotas, `confirmAll` con la lista de 2 devuelve `false`, y en el fallback la primera devuelve `true` y la segunda `false`; verifica que la primera sale en `approved` y la segunda en `failed` con `NOT_FOUND` (`id`).
  - `siElLoteDeVariasComprasLanzaDomainExceptionHaceFallbackCompraACompra`: con 2 pendientes con cuotas, `confirmAll` con la lista de 2 lanza `DomainException` (`FX001`), y en el fallback la primera devuelve `true` y la segunda lanza `DomainException`; verifica que la primera sale en `approved` y la segunda en `failed` con `EXTERNAL_SERVICE_ERROR` (`server`).
  Verlos fallar (RED) contra el `concatMap` actual.
- [x] 3.2 En `PendingApprovalUseCase.java`, refactorizar `confirmarAprobables` (`:325-349`) para intentar una sola llamada a `repositorio.confirmAll(List.of(), List.copyOf(compras.values()), userId)` cuando `!compras.isEmpty()`, y hacer fallback compra a compra únicamente cuando `compras.size() > 1` y el intento en bloque devuelve `false` o lanza `DomainException` (con `compras.size() == 1` no reintenta y mantiene el resultado actual). Verificar `.\gradlew.bat test --tests "*PendingApprovalUseCaseTest"` en verde (incluidos los tests existentes de 1 compra con `false` y `DomainException`).

## 4. Verificación

Skills: `verificar` (subagente `verificador`) y `probador`.

- [x] 4.1 Correr `verificador` (`.\gradlew.bat build` + `pwsh -NoProfile -File .claude/scripts/verificar-bruno.ps1 -RecargarDatos`). Todo en verde (especialmente `pending-installments/`, `pending-approve-batch/`, `assistant/`), cobertura en umbral y `check-saldos.sql` con 0 cuentas. Anotar conteos reales.
- [x] 4.2 Verificación manual con el `probador` (tras 4.1 en verde), levantando la app de la rama en el 8081 con `servidores.ps1 -Levantar LOGGING_LEVEL_IO_R2DBC_POSTGRESQL=DEBUG` y usuario `dev@` (nunca `prueba@`), deteniéndola al terminar:
  - a. Crear y aprobar en lote con `POST /api/transactions/pending/approve` primero **N = 1** y luego **N = 20** pendientes con cuotas (tarjeta de crédito de `dev@`, 3 cuotas). Verificar en el log de `io.r2dbc.postgresql.QUERY` que tanto N = 1 como N = 20 ejecutan exactamente **1** `INSERT INTO finance.installment_purchases`, **1** `UPDATE finance.transactions` (conversión a cuota 1) y **1** `INSERT INTO finance.transactions` (cuotas restantes), y anotar los tiempos. Confirmar que `check-saldos.sql` no lista cuentas.
  - b. Corregir un grupo de `dev@` con 1 y con 3 correcciones (o correr `bru run assistant --env local` contra el 8081 sobre el escenario recién cargado, con `baseUrl` y `host` al 8081) y anotar el número real de consultas SQL por corrección en el log del driver, para dejar el costo medido en la evidencia del PR.
