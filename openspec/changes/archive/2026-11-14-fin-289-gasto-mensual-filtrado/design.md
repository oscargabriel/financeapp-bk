## Context

Ver proposal.md (Why). Hoy la regla del gasto mensual vive solo en `finance.v_monthly_spending`
(`docs/database/schema.sql`, líneas 990-1058): dos CTE (`spent` sobre `transactions` y `budget` sobre
`budgets`), unidas con `FULL OUTER JOIN` por `user_id` y `period_month`, y un `JOIN users` por el
`COALESCE` de los dos. El adapter la filtra desde fuera.

`TransactionReportR2dbcAdapter` ya corta por día en la zona del usuario sin aplicar la zona a la
columna (`RANGO_DE_DIAS`), y reutiliza `MontoDeLaPersona.DE_T` para el monto en la moneda de la
persona; así usa `ix_transactions_user_date (user_id, occurred_at DESC)`. Para la meta global existe
`ux_budgets_user_period_global (user_id, period_month) WHERE category_id IS NULL`.

Restricción del issue: `schema.sql` no cambia.

## Goals / Non-Goals

**Goals:**
- Que la consulta lea solo las filas de `transactions` y `budgets` del usuario y del rango pedido, con
  los dos índices de arriba, y que el `EXPLAIN` lo muestre.
- Mismo resultado fila por fila que la vista, para cualquier rango.

**Non-Goals:**
- Cambiar el puerto, el caso de uso o el dominio: `MonthlySpendingQueryPort.findByUserAndRange` y
  `MonthlySpending` quedan igual.
- Quitar o modificar la vista.

## Decisions

### D1. Consulta propia en el adapter, con las reglas de la vista copiadas

La consulta pasa al adapter con la misma forma de la vista y los filtros dentro de cada rama:

```sql
WITH spent AS (
    SELECT date_trunc('month', t.occurred_at AT TIME ZONE u.timezone)::date AS period_month,
           SUM(<MontoDeLaPersona.DE_T>) FILTER (WHERE t.type = 'EXPENSE') AS total_spent,
           SUM(<MontoDeLaPersona.DE_T>) FILTER (WHERE t.type = 'INCOME')  AS total_income,
           COUNT(*) FILTER (WHERE t.type = 'EXPENSE')                     AS transaction_count
      FROM finance.transactions t
      JOIN finance.users u ON u.id = t.user_id
     WHERE t.user_id = :userId
       AND t.type IN ('EXPENSE', 'INCOME')
       AND t.status = 'CONFIRMED'
       AND t.occurred_at <= now()
       AND t.occurred_at >= (CAST(:from AS date)::timestamp AT TIME ZONE u.timezone)
       AND t.occurred_at <  ((CAST(:to AS date) + INTERVAL '1 month')::timestamp AT TIME ZONE u.timezone)
     GROUP BY 1
),
budget AS (
    SELECT b.period_month,
           finance.amount_in_currency(u.base_currency_code, b.currency_code, b.amount,
                                      b.period_month)::NUMERIC(18,4) AS budget_amount
      FROM finance.budgets b
      JOIN finance.users u ON u.id = b.user_id
     WHERE b.user_id = :userId
       AND b.category_id IS NULL
       AND b.period_month BETWEEN :from AND :to
)
SELECT COALESCE(s.period_month, b.period_month) AS period_month,
       u.base_currency_code                     AS currency_code,
       ... (mismas columnas y expresiones que la vista)
  FROM spent s
  FULL OUTER JOIN budget b ON b.period_month = s.period_month
  JOIN finance.users u ON u.id = :userId
 ORDER BY 1 DESC
```

`:from` y `:to` siguen siendo el día 1 del primer y del último mes, como hoy. El límite superior es
exclusivo, el día 1 del mes siguiente a `:to` a medianoche en la zona del usuario: el mismo corte que
`date_trunc('month', occurred_at AT TIME ZONE timezone)` de la vista, pero sin aplicar la función a
la columna. `user_id` va como constante en cada rama para que la condición del índice no dependa del
orden del join.

Alternativas descartadas:
- **Una función SQL con parámetros** (`finance.monthly_spending(user, from, to)`) que reemplazara a la
  vista: mantiene la regla en un solo lugar, pero cambia `schema.sql`, que el issue prohíbe, y pide un
  `update/` en Neon.
- **Seguir leyendo la vista y filtrar dentro de ella** con una vista por rama o con
  `security_barrier`: también cambia el esquema, y el `FULL OUTER JOIN` con `COALESCE` sigue
  impidiendo bajar el filtro de la parte unida.
- **Dos consultas desde Java** (gastos y metas) unidas en el adapter: evita el `FULL OUTER JOIN` en SQL
  pero mueve al código una regla de la vista (qué mes aparece y con qué nulos) y duplica el viaje a la
  base.

Precio aceptado: las reglas viven en dos lugares, la vista y el adapter. Lo mitigan el javadoc del
adapter y la sección de la vista en `modelo-datos.md`, que lo dicen, y `bruno/`, que prueba el
endpoint con aserciones exactas sobre el corte por zona, los pendientes, los programados, la moneda y
los meses sin meta o sin gasto. Ninguna otra clase del API lee la vista después de este change.

### D2. `now()` y no el `Clock` para dejar fuera lo programado

La vista usa `occurred_at <= now()`. El adapter conserva `now()`: el criterio es que la respuesta sea
la misma, y el mes en curso de `bruno/` depende de ese corte. Pasar a un `:hasta` del `Clock` (como
`GASTOS_OCURRIDOS` del reporte) sería otro cambio, con su propio criterio.

### Transiciones de estado

No aplica: el change no agrega ni cambia ninguna transición; es una lectura.

## Risks / Trade-offs

- [La consulta y la vista se separan con un cambio futuro de una sola] → `modelo-datos.md` y el
  javadoc del adapter dicen que una regla de la vista se cambia también en el adapter; `bruno/` falla
  si el endpoint se aparta de lo esperado.
- [El límite por zona horaria deja fuera o cuela un movimiento del borde] → `gasto-mensual.yml`
  comprueba que el gasto de las 21:30 (hora de Bogotá) del último día del mes en curso, ya del mes
  siguiente en UTC, cae en el mes en curso (límite superior, con `to` en el mes en curso) y
  `gasto-mensual-mes-con-meta-sin-movimientos.yml` que no se cuela en el mes siguiente (límite
  inferior).
- [El plan no usa el índice pese a los filtros] → el `EXPLAIN` de la tarea 1.3 lo comprueba antes de
  entregar; si no lo usa, se para y se dice en chat.

## Migration Plan

Solo cambia la imagen. Sin `update/` ni pasos en Neon. Revertir es revertir el commit.
