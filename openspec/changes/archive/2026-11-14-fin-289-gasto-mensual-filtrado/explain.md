# EXPLAIN del gasto mensual (FIN-289)

Base local con `docs/database/cargar-datos-local.sql` ya cargada (1005 movimientos, 41 metas, 66
usuarios). Valores: `userId` = id de `prueba@financeapp.local` (`10000000-0000-7000-8000-000000000001`,
zona `America/Bogota`), `from` = 2025-12-01 (día 1 de hace 11 meses) y `to` = 2026-11-01 (día 1 del mes
en curso), el rango por defecto, con fecha de corrida 2026-11-13. Se corre con `EXPLAIN (ANALYZE,
BUFFERS)` y los parámetros como literales.

## Antes

Consulta (el `SQL` anterior de `MonthlySpendingR2dbcAdapter`):

```sql
SELECT period_month, currency_code, total_spent, budget_amount, remaining, percent_used,
       transaction_count, total_income
  FROM finance.v_monthly_spending
 WHERE user_id = '10000000-0000-7000-8000-000000000001'::uuid
   AND period_month BETWEEN DATE '2025-12-01' AND DATE '2026-11-01'
 ORDER BY period_month DESC;
```

Plan (resumen de lo que importa; el resto son nodos auxiliares):

```
Sort  (actual time=35.942..35.949 rows=3)   Buffers: shared hit=647
  ->  Subquery Scan on v_monthly_spending
        ->  Nested Loop
              ->  Hash Full Join
                    Hash Cond: ((b.user_id = s.user_id) AND (b.period_month = s.period_month))
                    Filter: ((COALESCE(s.period_month, b.period_month) >= '2025-12-01'::date)
                         AND (COALESCE(s.period_month, b.period_month) <= '2026-11-01'::date)
                         AND (COALESCE(s.user_id, b.user_id) = '10000000-0000-7000-8000-000000000001'::uuid))
                    Rows Removed by Filter: 79
                    ->  Nested Loop
                          ->  Seq Scan on budgets b   Filter: (category_id IS NULL)   rows=25 (16 descartadas)
                          ->  Memoize -> Index Scan using users_pkey on users u_1
                    ->  Hash
                          ->  Subquery Scan on s
                                ->  HashAggregate   (rows=81)
                                      Group Key: t.user_id, (date_trunc('month', t.occurred_at AT TIME ZONE u_2.timezone))::date
                                      ->  Hash Join   Hash Cond: (t.user_id = u_2.id)   rows=753
                                            ->  Seq Scan on transactions t   rows=753 (252 descartadas)
                                                  Filter: (type = ANY ('{EXPENSE,INCOME}') AND status = 'CONFIRMED' AND occurred_at <= now())
                                            ->  Seq Scan on users u_2   rows=66
              ->  Seq Scan on users u   Filter: (id = '10000000-0000-7000-8000-000000000001'::uuid)
Planning Time: 35.803 ms
Execution Time: 36.332 ms
```

`transactions` se lee con un `Seq Scan` sin condición de `user_id` (753 filas de todos los usuarios entran
al `HashAggregate`, 81 grupos) y el filtro de usuario y de rango queda sobre el `Hash Full Join`, después
de agregar. Ese es el estado de partida del criterio 2.

## Después

Consulta (el `SQL` nuevo del adapter, con `MontoDeLaPersona.DE_T` expandido y los binds como literales):

```sql
WITH spent AS (
    SELECT date_trunc('month', t.occurred_at AT TIME ZONE u.timezone)::date AS period_month,
           SUM(finance.in_currency(u.base_currency_code, t.currency_code, t.amount, t.amount_base,
                                   (t.occurred_at AT TIME ZONE u.timezone)::date)) FILTER (WHERE t.type = 'EXPENSE') AS total_spent,
           SUM(finance.in_currency(u.base_currency_code, t.currency_code, t.amount, t.amount_base,
                                   (t.occurred_at AT TIME ZONE u.timezone)::date)) FILTER (WHERE t.type = 'INCOME')  AS total_income,
           COUNT(*) FILTER (WHERE t.type = 'EXPENSE')  AS transaction_count
      FROM finance.transactions t
      JOIN finance.users u ON u.id = t.user_id
     WHERE t.user_id = '10000000-0000-7000-8000-000000000001'::uuid
       AND t.type IN ('EXPENSE', 'INCOME')
       AND t.status = 'CONFIRMED'
       AND t.occurred_at <= now()
       AND t.occurred_at >= (CAST(DATE '2025-12-01' AS date)::timestamp AT TIME ZONE u.timezone)
       AND t.occurred_at < ((CAST(DATE '2026-11-01' AS date) + INTERVAL '1 month')::timestamp AT TIME ZONE u.timezone)
     GROUP BY 1
),
budget AS (
    SELECT b.period_month,
           finance.amount_in_currency(u.base_currency_code, b.currency_code, b.amount,
                                      b.period_month)::NUMERIC(18,4) AS budget_amount
      FROM finance.budgets b
      JOIN finance.users u ON u.id = b.user_id
     WHERE b.user_id = '10000000-0000-7000-8000-000000000001'::uuid
       AND b.category_id IS NULL
       AND b.period_month BETWEEN DATE '2025-12-01' AND DATE '2026-11-01'
)
SELECT COALESCE(s.period_month, b.period_month) AS period_month, u.base_currency_code AS currency_code,
       COALESCE(s.total_spent, 0) AS total_spent, b.budget_amount,
       b.budget_amount - COALESCE(s.total_spent, 0) AS remaining,
       CASE WHEN b.budget_amount IS NOT NULL
            THEN ROUND(COALESCE(s.total_spent, 0) * 100 / b.budget_amount, 2) END AS percent_used,
       COALESCE(s.transaction_count, 0) AS transaction_count, COALESCE(s.total_income, 0) AS total_income
  FROM spent s
  FULL OUTER JOIN budget b ON b.period_month = s.period_month
  JOIN finance.users u ON u.id = '10000000-0000-7000-8000-000000000001'::uuid
 ORDER BY period_month DESC;
```

Plan (resumen):

```
Sort  (actual time=8.801..8.806 rows=3)   Buffers: shared hit=256
  ->  Nested Loop
        ->  Seq Scan on users u   Filter: (id = '10000000-0000-7000-8000-000000000001'::uuid)
        ->  Hash Full Join   Hash Cond: (b.period_month = s.period_month)
              ->  Nested Loop
                    ->  Seq Scan on users u_1   (id = '1000...0001')
                    ->  Seq Scan on budgets b
                          Filter: (category_id IS NULL AND period_month >= '2025-12-01' AND period_month <= '2026-11-01'
                                   AND user_id = '10000000-0000-7000-8000-000000000001'::uuid)
                          rows=2 (39 descartadas)
              ->  Hash
                    ->  Subquery Scan on s
                          ->  GroupAggregate   Group Key: (date_trunc('month', ...))::date   rows=3
                                ->  Sort   rows=23
                                      ->  Nested Loop
                                            ->  Seq Scan on users u_2   (id = '1000...0001')
                                            ->  Index Scan using ix_transactions_user_date on transactions t
                                                  Index Cond: ((user_id = '10000000-0000-7000-8000-000000000001'::uuid)
                                                    AND (occurred_at >= ('2025-12-01 00:00:00' AT TIME ZONE u_2.timezone))
                                                    AND (occurred_at < ('2026-12-01 00:00:00' AT TIME ZONE u_2.timezone))
                                                    AND (occurred_at <= now()))
                                                  Filter: (type = ANY ('{EXPENSE,INCOME}') AND status = 'CONFIRMED')
                                                  Rows Removed by Filter: 2
                                                  Buffers: shared hit=3
Planning Time: 37.378 ms
Execution Time: 9.071 ms
```

`transactions` se lee con un `Index Scan` sobre `ix_transactions_user_date` con `user_id` y los dos
límites de `occurred_at` en la condición del índice, por debajo del `GroupAggregate`: 23 filas leídas en
lugar de 753 y 3 buffers en lugar de 48 en esa lectura (ejecución de 36,3 ms a 9,1 ms, 647 a 256 buffers
en total).

`budgets` sale con un `Seq Scan` y no con `ux_budgets_user_period_global`: la tabla tiene 41 filas en una
sola página y el planificador la lee entera por costo, aunque ya filtra por `user_id`, `category_id IS NULL`
y el rango dentro de la rama (2 filas devueltas, 39 descartadas), sin el filtro tardío sobre el join. Con
`SET enable_seqscan = off` (solo para comprobar que el índice sirve a la consulta, no se usa en el código)
el mismo plan lee `budgets` con:

```
Index Scan using ux_budgets_user_period_global on budgets b
  Index Cond: ((user_id = '10000000-0000-7000-8000-000000000001'::uuid)
           AND (period_month >= '2025-12-01'::date) AND (period_month <= '2026-11-01'::date))
```

Con más filas en `budgets` el planificador lo elige solo.
