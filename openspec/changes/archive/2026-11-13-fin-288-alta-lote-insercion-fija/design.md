# Design

## Contexto

`TransactionR2dbcAdapter` inserta movimientos con `INSERTAR` (un `VALUES` de 25 parámetros) e
`insertar(Transaction)`, y partes con `INSERTAR_PARTE` e `insertarParte(ExpenseShare)`, una sentencia
por fila. Los usan `saveAll(List)`, `saveAll(List, List, List)`, `payShare` y, a través de
`saveAll(convertido.demas())`, `convertir` de `confirmAll`. `RecurrenceR2dbcAdapter` e
`InstallmentPurchaseR2dbcAdapter` insertan sus ocurrencias y cuotas con el mismo `saveAll`, así que
también ganan.

Ningún trigger de `finance.transactions` depende del orden de las filas dentro de una sentencia:
`set_usd_equivalent` lee tasas y `sync_account_balances` suma deltas. El saldo no negativo lo valida el
caso de uso antes de insertar. Las FK de `account_id`, `category_id`, `recurrence_id` e
`installment_purchase_id` son diferidas; `expense_shares.source_transaction_id` y
`transactions.share_id` son inmediatas, por eso el orden entre sentencias sigue siendo movimientos,
partes, pendientes de otros.

## Decisiones

### `INSERT … SELECT … FROM unnest(arreglos)`, un parámetro por columna

```sql
INSERT INTO finance.transactions (id, user_id, …, planned_installment_count)
SELECT f.id, f.user_id, …, f.amount, …            -- amount va dos veces: amount y amount_base
  FROM unnest(CAST(:id AS uuid[]), CAST(:userId AS uuid[]), …, CAST(:plannedInstallmentCount AS smallint[]))
       WITH ORDINALITY AS f(id, user_id, …, planned_installment_count, n)
 ORDER BY f.n
```

El texto del SQL y sus 24 parámetros (25 columnas: `amount_base` repite `amount`) no dependen del tamaño del lote: Postgres puede reusar el plan y
el driver manda lo mismo para 1 que para 500. `r2dbc-postgresql` 1.1.2 codifica arreglos de `UUID`,
`String`, `BigDecimal`, `Short` y `OffsetDateTime`, con elementos nulos (los escribe como `NULL` en el
formato de texto del arreglo); `UUID[]` ya se usa en `POR_IDS`. Los `CAST` fijan el tipo de cada
arreglo aunque todos sus elementos sean nulos. `WITH ORDINALITY` y `ORDER BY f.n` dejan la inserción
en el orden del lote: hoy ningún trigger lo necesita, pero el log y el orden de disparo quedan iguales
a los de la versión fila a fila.

Descartadas:

- **`VALUES` de varias filas armado según el tamaño.** 25 × 500 = 12 500 parámetros (por debajo del
  tope de 65 535, pero cerca para las partes si crecen), un SQL distinto por tamaño de lote y un
  armado de texto a mano.
- **`Statement.add()` del driver.** `DatabaseClient` no lo expone sin bajar a la `Connection`, y
  sigue ejecutando una sentencia por fila: el criterio pide un número fijo de sentencias.
- **`COPY`.** No pasa por `DatabaseClient` ni por el `TransactionalOperator` sin manejar la conexión a
  mano, y no devuelve nada que el lote necesite.

### El armado de los arreglos en clases propias, probadas con JUnit

`ColumnasDeMovimientos` y `ColumnasDePartes`, `final` y de paquete en
`core/infrastructure/adapter/out/persistence/`, reciben la `GenericExecuteSpec` y la lista, y bindean
un arreglo por parámetro, en el orden de la lista y con `null` donde hoy va un `bindNull`
(`notes`, cuota, moneda original, `groupId`, `sharedByUserId`, `shareId`, cuenta del pendiente
compartido, destino, categoría, `plannedInstallmentCount`). La fecha va como `OffsetDateTime` en UTC y
`installmentNumber` y `plannedInstallmentCount` como `Short`, igual que hoy.

El adapter queda fuera de la suite (`*R2dbcAdapter` está excluido de JaCoCo y la persistencia la
verifica Bruno); las clases nuevas cuentan para la cobertura y se prueban con una `GenericExecuteSpec`
de Mockito que captura los `bind`, como `SinTasaDeCambioTest` prueba su traducción sin base.
Descartado: un test del adapter con `DatabaseClient` y `ReactiveTransactionManager` simulados, que
probaría la cadena de Mockito más que el SQL, y va contra la decisión de no probar la persistencia en
la suite.

`conCamposComunes` y `opcional` siguen para `ACTUALIZAR`; `INSERTAR` e `insertar(Transaction)` se
borran.

### `payShare` usa la misma inserción con una lista de uno

Una sola sentencia de alta de movimientos que mantener, en vez de dos SQL con las mismas 25 columnas
que pueden separarse. Para una fila, la diferencia de costo frente al `VALUES` es despreciable.

### La lista vacía no ejecuta nada

`saveAll(List.of())` devuelve vacío sin abrir sentencia, y `saveAll` con partes o pendientes de otros
vacíos omite esa sentencia. El criterio lo pide («cada una solo si hay filas») y `unnest` de arreglos
vacíos insertaría cero filas igual, pero con un viaje de más.

## Casos borde de transiciones

El change no agrega ni cambia transiciones de estado: cambia cómo se insertan las filas. Aun así, el
de lote a medias aplica: una fila que falla (`FX001` del trigger, una FK diferida al commit) aborta la
sentencia entera, y el `TransactionalOperator` de `saveAll` deshace las demás sentencias del lote, igual
que hoy.

## Riesgos

- **El `CAST` de un arreglo de texto a `varchar(10)` y `char(3)`.** Se bindea `text[]`; la conversión a
  la columna es la de asignación, la misma que hoy con un `String` suelto. Un valor fuera del `CHECK`
  falla igual.
- **Un texto con comillas, comas, llaves o la palabra `NULL` en `description` o `notes`.** El driver
  (`ArrayCodec.escapeArrayElement`) encierra cada elemento entre comillas y escapa `"` y `\`, así que
  el literal `NULL` sin comillas solo sale de un `null` de Java. La verificación manual lo comprueba
  con una descripción `Pan "integral", {x} \ NULL`.
