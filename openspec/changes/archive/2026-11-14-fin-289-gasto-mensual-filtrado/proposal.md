## Why

FIN-289, epic FIN-74 (Calidad y mantenimiento). Sale del encargo del 10-11-2026 tras la revisión de
seguridad y rendimiento del back («ejecuta todos excepto el punto 1 de rendimiento y 3 y 4 de
seguridad»); es el punto 4 de rendimiento.

`MonthlySpendingR2dbcAdapter` lee `finance.v_monthly_spending` con
`WHERE user_id = :userId AND period_month BETWEEN :from AND :to`. La vista une gastos y metas con un
`FULL OUTER JOIN` y expone `COALESCE(s.user_id, b.user_id)` y `COALESCE(s.period_month, b.period_month)`:
Postgres no puede bajar esos filtros a sus ramas, así que agrega los movimientos de todos los usuarios
y de todos los meses y filtra al final. El `EXPLAIN` del 10-11-2026 en la base local muestra
`Seq Scan on transactions` sin condición de usuario y el filtro sobre el `Hash Full Join`. El costo
crece con la base entera, no con los datos de quien pide, y lo pagan `GET /api/monthly-spending` y
`GET /api/reports/home` en cada carga de Inicio.

## What Changes

- `MonthlySpendingR2dbcAdapter` deja de leer la vista: su consulta propia aplica las mismas reglas
  (solo `CONFIRMED`, `EXPENSE` e `INCOME`, ya ocurridos, mes cortado en la zona del usuario, montos con
  `finance.in_currency`, meta global convertida con `finance.amount_in_currency`, `FULL OUTER JOIN`
  contra la meta) pero filtra `finance.transactions` por `user_id` y por el rango de `occurred_at`
  —calculado en la zona del usuario, como `RANGO_DE_DIAS` del reporte— y `finance.budgets` por
  `user_id` y `period_month` antes de agregar.
- El `EXPLAIN` de antes y después queda en `explain.md` del change, como evidencia de la entrega.
- `docs/database/modelo-datos.md` y los comentarios que dicen que el gasto mensual sale de la vista
  pasan a decir que el API usa la consulta del adapter, que copia las reglas de la vista.
- La respuesta de los dos endpoints no cambia, ni su contrato.

Decisiones del epic que aplica: «`AGENTS.md` guarda reglas, no historia» (14-10-2026): el porqué de
la consulta propia va en `design.md` y en `modelo-datos.md`, no en `AGENTS.md`. «Los ports de salida
quedan como están» (16-10-2026, fuera de alcance del epic): `MonthlySpendingQueryPort` no cambia.

## Capabilities

### New Capabilities

Ninguna.

### Modified Capabilities

Ninguna: es una `Tarea` con etiqueta `deuda-tecnica` que no cambia comportamiento observable ni
contrato (`skip_specs: true`). Los requisitos de `reportes` sobre el gasto mensual (pendientes,
programados, moneda de la persona, ingresos, meses que trae) siguen igual y los prueba `bruno/` sin
cambiar aserciones.

## Fuera de alcance

- `schema.sql`, las vistas y los índices: `v_monthly_spending` y `v_monthly_spending_by_category`
  quedan como están (criterio del issue). La vista sigue sirviendo para consultar a mano y a
  `docs/database/test-checks.sql`.
- `v_monthly_spending_by_category` y cualquier otra consulta sobre vistas: este issue es el gasto
  mensual.
- Las consultas del asistente (`ia`), que no leen esta vista.
- `src/test/resources/db/monthly-spending-fixture.sql`, huérfano desde que se quitó su IT: no lo usa
  nada y no lo toca este change.

## Impact

- `core/infrastructure/adapter/out/persistence/MonthlySpendingR2dbcAdapter.java` (la consulta).
- Comentarios en `MonthlySpending.java`, `HomeSummary.java` y `MonthlySpendingMother.java`; el bloque
  `docs` de `bruno/monthly-spending/gasto-mensual.yml`, sin tocar sus aserciones.
- `docs/database/modelo-datos.md`, sección `v_monthly_spending`.
- Sin cambios de esquema, de contrato ni de `bruno-personal/`.
