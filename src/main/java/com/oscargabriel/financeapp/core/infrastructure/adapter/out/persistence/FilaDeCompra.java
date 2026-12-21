package com.oscargabriel.financeapp.core.infrastructure.adapter.out.persistence;

import java.util.List;

import org.springframework.r2dbc.core.DatabaseClient;

import com.oscargabriel.financeapp.core.domain.model.InstallmentPurchase;

import reactor.core.publisher.Mono;

/**
 * El INSERT de compras en cuotas, que comparten el alta de la compra y la aprobacion en lote de pendientes con
 * cuotas (FA-108, FIN-266, FIN-307). Quien lo llama pone la transaccion.
 */
final class FilaDeCompra {

    private static final String INSERTAR_VARIOS = """
            INSERT INTO finance.installment_purchases
                   (id, user_id, account_id, category_id, amount, currency_code, description,
                    purchase_date, installment_count, monthly_interest_rate)
            SELECT f.id, f.user_id, f.account_id, f.category_id, f.amount, f.currency_code, f.description,
                   f.purchase_date, f.installment_count, f.monthly_interest_rate
              FROM unnest(CAST(:id AS uuid[]), CAST(:userId AS uuid[]), CAST(:accountId AS uuid[]),
                          CAST(:categoryId AS uuid[]), CAST(:amount AS numeric[]), CAST(:currencyCode AS text[]),
                          CAST(:description AS text[]), CAST(:purchaseDate AS date[]),
                          CAST(:installmentCount AS smallint[]), CAST(:monthlyInterestRate AS numeric[]))
                   WITH ORDINALITY AS f(id, user_id, account_id, category_id, amount, currency_code, description,
                                        purchase_date, installment_count, monthly_interest_rate, n)
             ORDER BY f.n
            """;

    private FilaDeCompra() {
    }

    /** Las filas insertadas: una. */
    static Mono<Long> insertar(DatabaseClient databaseClient, InstallmentPurchase compra) {
        return insertarVarios(databaseClient, List.of(compra));
    }

    /** Con la lista vacia no ejecuta SQL y devuelve 0. */
    static Mono<Long> insertarVarios(DatabaseClient databaseClient, List<InstallmentPurchase> compras) {
        if (compras.isEmpty()) {
            return Mono.just(0L);
        }
        return Mono.defer(() -> ColumnasDeCompras.bindearCompras(databaseClient.sql(INSERTAR_VARIOS), compras)
                .fetch().rowsUpdated());
    }
}
