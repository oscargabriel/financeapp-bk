package com.oscargabriel.financeapp.core.infrastructure.adapter.out.persistence;

import org.springframework.r2dbc.core.DatabaseClient;

import com.oscargabriel.financeapp.core.domain.model.InstallmentPurchase;

import reactor.core.publisher.Mono;

/**
 * El INSERT de una compra en cuotas, que comparten el alta de la compra y la aprobacion de un pendiente con cuotas
 * (FA-108, FIN-266). Quien lo llama pone la transaccion.
 */
final class FilaDeCompra {

    private static final String INSERTAR = """
            INSERT INTO finance.installment_purchases
                   (id, user_id, account_id, category_id, amount, currency_code, description,
                    purchase_date, installment_count, monthly_interest_rate)
            VALUES (:id, :userId, :accountId, :categoryId, :amount, :currencyCode, :description,
                    :purchaseDate, :installmentCount, :monthlyInterestRate)
            """;

    private FilaDeCompra() {
    }

    /** Las filas insertadas: una. */
    static Mono<Long> insertar(DatabaseClient databaseClient, InstallmentPurchase compra) {
        return databaseClient.sql(INSERTAR)
                .bind("id", compra.id())
                .bind("userId", compra.userId())
                .bind("accountId", compra.accountId())
                .bind("categoryId", compra.categoryId())
                .bind("amount", compra.amount())
                .bind("currencyCode", compra.currencyCode())
                .bind("description", compra.description())
                .bind("purchaseDate", compra.purchaseDate())
                .bind("installmentCount", (short) compra.installmentCount())
                .bind("monthlyInterestRate", compra.monthlyInterestRate())
                .fetch().rowsUpdated();
    }
}
