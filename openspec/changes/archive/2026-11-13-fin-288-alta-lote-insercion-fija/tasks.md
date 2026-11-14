# Tasks

Mapa, todo en `src/main/java/com/oscargabriel/financeapp/core/infrastructure/adapter/out/persistence/`:

- `TransactionR2dbcAdapter.java`:
  - `INSERTAR` (`:37-49`): `VALUES` de 25 parámetros; `amount_base` recibe `:amount`. Se borra.
  - `INSERTAR_PARTE` (`:51-57`): 9 columnas de `finance.expense_shares`. Se borra.
  - `saveAll(List)` (`:298-311`) y `saveAll(List, List, List)` (`:313-329`): `concatMap(insertar)` y
    `concatMap(insertarParte)`, dentro de `transaccion::transactional`, con
    `onErrorMap(SinTasaDeCambio::traducir)` y la lista emitida tras el commit.
  - `payShare` (`:395-409`): `.then(insertar(ingresoDeQuienPago))` en `:404`.
  - `convertir` (`:483-502`): `saveAll(convertido.demas())` en `:500`; no se toca, gana solo.
  - `insertarParte` (`:586-598`) e `insertar` (`:600-629`): se borran.
  - `opcional` (`:631-634`) y `conCamposComunes` (`:636-660`): siguen, los usa `update` con
    `ACTUALIZAR`.
- Columnas y tipos: `docs/database/schema.sql` `:598-630` (`transactions`) y `:917-929`
  (`expense_shares`). `installment_number` y `planned_installment_count` son `SMALLINT`; las demás
  numéricas `NUMERIC(18,4)`; `occurred_at` `TIMESTAMPTZ`; `type`, `status`, `origin` `VARCHAR(10)`;
  monedas `CHAR(3)`.
- Test de referencia sin base: `src/test/java/.../core/infrastructure/adapter/out/persistence/SinTasaDeCambioTest.java`.
  Datos: `core/support/TransactionMother` (`unGastoGuardado`, `unGastoPendiente`, `cuota`,
  `deLaSerie`, `haciaOtraMoneda`, `convertidoDesde`).

## 1. Los arreglos por columna

- [x] 1.1 Test `ColumnasDeMovimientosTest` (mismo paquete, en `src/test`), con una
  `DatabaseClient.GenericExecuteSpec` de Mockito cuyo `bind(String, Object)` devuelve la misma spec y
  captura nombre y valor. Casos: con tres movimientos (un gasto con nota y cuota, una transferencia
  entre monedas con `destinationAmount` y moneda original, un pendiente compartido sin cuenta ni
  categoría con `groupId`, `sharedByUserId` y `shareId`), bindea **una vez cada uno** de los 24
  parámetros de abajo, cada uno un arreglo de largo 3 en el orden de la lista, con `null` donde el
  movimiento no tiene el dato; `occurredAt` es `OffsetDateTime[]` en UTC; `installmentNumber` y
  `plannedInstallmentCount` son `Short[]`; nunca llama a `bindNull`. Verlo fallar porque la clase no
  existe.
- [x] 1.2 Crear `ColumnasDeMovimientos` (`final`, de paquete, constructor privado) con
  `static DatabaseClient.GenericExecuteSpec bindear(DatabaseClient.GenericExecuteSpec, List<Transaction>)`.
  Parámetros, con los nombres de hoy: `id`, `userId`, `accountId`, `destinationAccountId`,
  `categoryId` (`UUID[]`); `type`, `currencyCode`, `description`, `notes`, `status`, `origin`,
  `originalCurrencyCode` (`String[]`, enums con `name()`); `amount`, `installmentPrincipal`,
  `destinationAmount`, `originalAmount` (`BigDecimal[]`); `occurredAt` (`OffsetDateTime[]`);
  `recurrenceId`, `installmentPurchaseId`, `groupId`, `sharedByUserId`, `shareId` (`UUID[]`);
  `installmentNumber`, `plannedInstallmentCount` (`Short[]`). `amount_base` no es parámetro: el SQL
  repite `amount` (`design.md`). Test de 1.1 en verde.
- [x] 1.3 Test `ColumnasDePartesTest` y clase `ColumnasDePartes`, igual que 1.1 y 1.2 para
  `List<ExpenseShare>`: `id`, `sourceTransactionId`, `payerId`, `debtorId` (`UUID[]`), `amount`
  (`BigDecimal[]`), `currencyCode`, `description`, `status` (`String[]`), `occurredAt`
  (`OffsetDateTime[]` en UTC). Dos partes, en orden.
- [x] 1.4 `.\gradlew.bat test --tests "*ColumnasDe*"` en verde.

## 2. Una sentencia por tabla en el adapter

- [x] 2.1 En `TransactionR2dbcAdapter`, reemplazar `INSERTAR` por `INSERTAR_VARIOS`:
  `INSERT INTO finance.transactions (<las 25 columnas de hoy, en su orden>) SELECT f.<columna>…
  FROM unnest(CAST(:id AS uuid[]), …) WITH ORDINALITY AS f(<columnas>, n) ORDER BY f.n`, con un
  `CAST` por parámetro al arreglo de su tipo (`uuid[]`, `text[]`, `numeric[]`, `timestamptz[]`,
  `smallint[]`) y `f.amount` en el lugar de `amount_base`. Mantener el javadoc del trigger
  (`exchange_rate`, `amount_base`, saldos fila a fila) y agregar que es una sola sentencia para todo
  el lote (FIN-288).
- [x] 2.2 Reemplazar `INSERTAR_PARTE` por `INSERTAR_PARTES`, igual sobre las 9 columnas de
  `finance.expense_shares`.
- [x] 2.3 Métodos privados `Mono<Void> insertarVarios(List<Transaction>)` e
  `insertarPartes(List<ExpenseShare>)`: con la lista vacía devuelven `Mono.empty()` sin ejecutar nada;
  si no, `ColumnasDe…bindear(databaseClient.sql(…), lista).fetch().rowsUpdated().then()`. Borrar
  `insertar(Transaction)` e `insertarParte(ExpenseShare)`.
- [x] 2.4 `saveAll(List)`: `insertarVarios(transacciones).thenReturn(transacciones)` dentro de
  `transaccion::transactional`, con el mismo `onErrorMap(SinTasaDeCambio::traducir)` y
  `flatMapIterable`. `saveAll(List, List, List)`: `insertarVarios(transacciones)`, después
  `insertarPartes(partes)`, después `insertarVarios(deOtros)`, `thenReturn(transacciones)`, en ese
  orden por las FK inmediatas (`design.md`). Actualizar los javadocs: ya no hay `concatMap`, el orden
  de la respuesta es el de la lista recibida.
- [x] 2.5 `payShare`: `.then(insertarVarios(List.of(ingresoDeQuienPago)))` en lugar de
  `insertar(ingresoDeQuienPago)`.
- [x] 2.6 `.\gradlew.bat test` en verde (el adapter no tiene tests; esto prueba que compila y que
  nada más se rompió). Las tareas 2.1 a 2.5 las verifica Bruno en el grupo 3: `transactions/`
  (`lote-de-uno`, `lote-de-varios` con el orden de la respuesta, `saldo-lote-*`, `multimoneda-*`),
  `shares/` (partes y pendientes de otros, `pagar` por `payShare`), `pending-installments/`
  (`aprobar-*`: cuotas de `confirmAll`), `recurrences/` e `installments/` (sus `saveAll`) y
  `assistant/pendientes-con-grupo` (ids de un grupo en orden).

## 3. Verificación

- [x] 3.1 `.\gradlew.bat build` en verde, con el conteo de tests y la cobertura.
- [x] 3.2 `pwsh -NoProfile -File .claude/scripts/verificar-bruno.ps1 -RecargarDatos` en verde: sale
  con 0, así que `check-saldos.sql` no lista ninguna cuenta (criterio de saldos cuadrados). Anotar
  los conteos de Bruno.
- [x] 3.3 Verificación manual, con el `probador`, después de 3.1 y 3.2 en verde. App de la rama en el
  8081 con `servidores.ps1 -Levantar LOGGING_LEVEL_IO_R2DBC_POSTGRESQL=DEBUG` (el logger
  `io.r2dbc.postgresql.QUERY` escribe `Executing query: …`), y `-Detener` al terminar. Usuario `dev@`,
  nunca `prueba@`.
  - a. `POST /api/transactions` con un lote de 1 ingreso y otro de 500 ingresos de monto 1 en una
    cuenta COP de `dev@`, con descripción `FIN-288 lote <i>` (el de 1, con
    `FIN-288 Pan "integral", {x} \ NULL`). Cada request deja en el log **exactamente una** línea
    `Executing query: INSERT INTO finance.transactions` y ninguna de `expense_shares` (criterio 1).
    Anotar el tiempo de respuesta de cada uno. La respuesta del de 500 trae los 500 en el orden
    enviado (criterio 2), y `SELECT description FROM finance.transactions WHERE description LIKE
    'FIN-288 Pan%'` devuelve el texto tal cual.
  - b. Con `test-data.sql` recién cargado, correr `bru run shares --env local` contra el 8081
    (sobrescribiendo `baseUrl` y `host`). En el log, el número de líneas
    `INSERT INTO finance.expense_shares` es igual al número de altas compartidas que respondieron 201
    (una sentencia por alta, aunque tenga dos partes), y cada una va precedida por un
    `INSERT INTO finance.transactions` y seguida por otro (los pendientes de otros).
  - c. En `psql`, dentro de `BEGIN; … ROLLBACK;`: insertar una moneda `XTS` sin tasas en
    `finance.currencies` y ejecutar el `INSERTAR_VARIOS` con dos filas de `dev@`, la segunda en `XTS`.
    Falla con SQLSTATE `FX001` y, antes del `ROLLBACK`, `SELECT count(*)` de esas dos ids da 0
    (criterios 3 y 4: la sentencia entera aborta con el estado que traduce `SinTasaDeCambio`).
  - d. Borrar los movimientos de `dev@` con `description LIKE 'FIN-288%'` y correr
    `check-saldos.sql`: sin filas.
- [x] 3.4 Paso 10 de `aplicar.md`: registrar en `pendiente`, con componente `Backend` y epic FIN-1,
  el issue de las escrituras fila a fila que quedaron fuera (*Fuera de alcance* de `proposal.md`),
  citando las líneas y el número de viajes que cuesta cada una.
