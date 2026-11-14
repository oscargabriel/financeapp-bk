# Tasks

El adapter es un `*R2dbcAdapter`: fuera de la cobertura y sin test en la suite (la persistencia la
verifica `bruno/`). El rojo de este change es el `EXPLAIN` de la tarea 1.1; el verde, el de la 1.3 con
`bruno/` sin cambiar aserciones. No se agregan tests JUnit: el puerto, el caso de uso y el dominio no
cambian, y `GetMonthlySpendingUseCaseTest` y `GetHomeSummaryUseCaseTest` siguen como están.

## 1. La consulta del gasto mensual filtra antes de agregar

Skills: ninguna (el adapter cambia su SQL, no su forma).

- [x] 1.1 Con la base local cargada (`psql -U postgres -d financeapp -f docs/database/cargar-datos-local.sql`
  si hace falta), correr `EXPLAIN (ANALYZE, BUFFERS)` de la consulta actual (`SQL` de
  `MonthlySpendingR2dbcAdapter`) con `:userId` = el id de `prueba@financeapp.local`
  (`SELECT id FROM finance.users WHERE email = 'prueba@financeapp.local'`), `:from` = día 1 del mes de
  hace 11 meses y `:to` = día 1 del mes en curso (el rango por defecto). Guardar el plan en
  `openspec/changes/fin-289-gasto-mensual-filtrado/explain.md`, sección `## Antes`, con la consulta
  usada. Verifica: el plan muestra `Seq Scan on transactions` sin condición de `user_id` y el filtro
  de usuario sobre el `Hash Full Join` (criterio 2, el estado de partida).
- [x] 1.2 Reescribir `SQL` en
  `src/main/java/com/oscargabriel/financeapp/core/infrastructure/adapter/out/persistence/MonthlySpendingR2dbcAdapter.java`
  según D1 de `design.md`: CTE `spent` sobre `finance.transactions` con `t.user_id = :userId` y el
  rango de `occurred_at` en la zona del usuario (límite inferior como `RANGO_DE_DIAS` de
  `TransactionReportR2dbcAdapter`; superior exclusivo `(CAST(:to AS date) + INTERVAL '1 month')`), los
  montos con `MontoDeLaPersona.DE_T` (`.formatted`, como `BalanceR2dbcAdapter`), `status = 'CONFIRMED'`,
  `type IN ('EXPENSE','INCOME')` y `occurred_at <= now()` (D2); CTE `budget` sobre `finance.budgets` con
  `b.user_id = :userId`, `category_id IS NULL` y `period_month BETWEEN :from AND :to`; el `FULL OUTER
  JOIN` por `period_month` y las columnas de salida con las mismas expresiones y nombres que
  `v_monthly_spending` (líneas 1040-1050 de `docs/database/schema.sql`), `ORDER BY period_month DESC`.
  `findByUserAndRange` y `toDomain` no cambian (mismos binds `userId`, `from`, `to`). Javadoc de la
  constante: copia las reglas de `v_monthly_spending` filtrando por usuario y rango antes de agregar
  (FIN-289); una regla que cambie en la vista se cambia también aquí. Verifica: `gradlew test` en verde y
  `pwsh -NoProfile -File .claude/scripts/verificar-bruno.ps1 -RecargarDatos -Objetivo monthly-spending`
  en verde sin tocar ninguna aserción. El resto de lo que cubre los criterios 1, 3 y 4 corre en la
  colección completa de 3.2: `gasto-mensual.yml` y `gasto-mensual-mes-con-meta-sin-movimientos.yml`
  (meta sin gasto con total 0, gasto sin meta con `budgetAmount` nulo, los dos bordes del corte por
  zona), `scheduled/gasto-mensual-con-programado.yml` (lo programado),
  `pending-installments/compras-tras-aprobar.yml` (lo pendiente), `reports/usd-gasto-mensual.yml` y
  `usd-ingresos-mensual.yml` (la moneda de la persona) y `home/` (el inicio).
- [x] 1.3 Correr el mismo `EXPLAIN (ANALYZE, BUFFERS)` con la consulta nueva y los mismos valores, y
  guardarlo en `explain.md`, sección `## Después`. Verifica: `transactions` se lee con un Index Scan (o
  Bitmap) sobre `ix_transactions_user_date` con `user_id` y los dos límites de `occurred_at` en la
  condición del índice, por debajo del `HashAggregate`/`GroupAggregate`; `budgets` con
  `ux_budgets_user_period_global`. Si el plan no lo muestra, parar y reportarlo (criterio 2).

## 2. La documentación dice de dónde sale el gasto mensual

Skills: ninguna.

- [x] 2.1 `docs/database/modelo-datos.md`, sección `### v_monthly_spending` (línea ~796): un párrafo
  que diga que el API no la lee: `MonthlySpendingR2dbcAdapter` copia sus reglas en una consulta que
  filtra por usuario y rango antes de agregar, porque un `WHERE` sobre la vista no baja a sus ramas por
  el `FULL OUTER JOIN` (FIN-289); que una regla que cambie en la vista se cambia también en el adapter;
  y que la vista queda para consultar a mano y para `test-checks.sql`. Verifica: lectura del diff.
- [x] 2.2 Comentarios que nombran la vista como origen de las filas:
  `core/domain/model/MonthlySpending.java:7` («Una fila de finance.v_monthly_spending» → una fila del
  gasto mensual), `core/domain/model/HomeSummary.java:15` y `:49`,
  `src/test/java/com/oscargabriel/financeapp/core/support/MonthlySpendingMother.java:9`, y el bloque
  `docs` de `bruno/monthly-spending/gasto-mensual.yml` (línea ~119, «Resumen de
  `finance.v_monthly_spending`…»), sin tocar sus `tests` ni sus aserciones. `bruno-personal/` no se toca:
  ningún request cambia. Verifica: `git diff bruno/` solo muestra el bloque `docs`.

## 3. Verificación

- [x] 3.1 `.\gradlew.bat build` en verde, con el conteo de tests y la cobertura.
- [x] 3.2 `pwsh -NoProfile -File .claude/scripts/verificar-bruno.ps1 -RecargarDatos` en verde, con los
  conteos de requests y aserciones (criterio 6).
- [x] 3.3 `git diff dev -- docs/database/schema.sql` vacío (criterio 5).
