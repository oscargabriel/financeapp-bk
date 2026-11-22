package com.oscargabriel.financeapp.core.infrastructure.adapter.out.persistence;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.UUID;

import lombok.AllArgsConstructor;
import org.springframework.r2dbc.core.DatabaseClient;
import org.springframework.stereotype.Component;

import com.oscargabriel.financeapp.core.domain.model.MonthRange;
import com.oscargabriel.financeapp.core.domain.model.MonthlySpending;
import com.oscargabriel.financeapp.core.domain.port.out.MonthlySpendingQueryPort;

import io.r2dbc.spi.Row;
import reactor.core.publisher.Flux;

@Component
@AllArgsConstructor
public class MonthlySpendingR2dbcAdapter implements MonthlySpendingQueryPort {

    /**
     * Copia las reglas de finance.v_monthly_spending filtrando por usuario y rango antes de agregar (FIN-289):
     * un WHERE sobre la vista no baja a sus ramas por el FULL OUTER JOIN y agregaba todas las filas de todos los
     * usuarios. Una regla que cambie en la vista se cambia tambien aqui. El limite superior es exclusivo (dia 1
     * del mes siguiente a :to en la zona del usuario) para no aplicar la zona a la columna y usar
     * ix_transactions_user_date.
     */
    private static final String SQL = """
            WITH spent AS (
                SELECT date_trunc('month', t.occurred_at AT TIME ZONE u.timezone)::date AS period_month,
                       SUM(%1$s) FILTER (WHERE t.type = 'EXPENSE') AS total_spent,
                       SUM(%1$s) FILTER (WHERE t.type = 'INCOME')  AS total_income,
                       COUNT(*) FILTER (WHERE t.type = 'EXPENSE')  AS transaction_count
                  FROM finance.transactions t
                  JOIN finance.users u ON u.id = t.user_id
                 WHERE t.user_id = :userId
                   AND t.type IN ('EXPENSE', 'INCOME')
                   AND t.status = 'CONFIRMED'
                   AND t.occurred_at <= now()
                   AND t.occurred_at >= (CAST(:from AS date)::timestamp AT TIME ZONE u.timezone)
                   AND t.occurred_at < ((CAST(:to AS date) + INTERVAL '1 month')::timestamp AT TIME ZONE u.timezone)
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
            SELECT COALESCE(s.period_month, b.period_month)     AS period_month,
                   u.base_currency_code                         AS currency_code,
                   COALESCE(s.total_spent, 0)                   AS total_spent,
                   b.budget_amount,
                   b.budget_amount - COALESCE(s.total_spent, 0) AS remaining,
                   CASE WHEN b.budget_amount IS NOT NULL
                        THEN ROUND(COALESCE(s.total_spent, 0) * 100 / b.budget_amount, 2)
                   END                                          AS percent_used,
                   COALESCE(s.transaction_count, 0)             AS transaction_count,
                   COALESCE(s.total_income, 0)                  AS total_income
              FROM spent s
              FULL OUTER JOIN budget b ON b.period_month = s.period_month
              JOIN finance.users u ON u.id = :userId
             ORDER BY period_month DESC
            """.formatted(MontoDeLaPersona.DE_T);

    private final DatabaseClient databaseClient;

    @Override
    public Flux<MonthlySpending> findByUserAndRange(UUID userId, MonthRange range) {
        return databaseClient.sql(SQL)
                .bind("userId", userId)
                .bind("from", range.from().atDay(1))
                .bind("to", range.to().atDay(1))
                .map((row, metadata) -> toDomain(row))
                .all();
    }

    private static MonthlySpending toDomain(Row row) {
        return new MonthlySpending(
                YearMonth.from(row.get("period_month", LocalDate.class)),
                row.get("currency_code", String.class),
                row.get("total_spent", BigDecimal.class),
                row.get("budget_amount", BigDecimal.class),
                row.get("remaining", BigDecimal.class),
                row.get("percent_used", BigDecimal.class),
                row.get("transaction_count", Long.class),
                row.get("total_income", BigDecimal.class));
    }
}
