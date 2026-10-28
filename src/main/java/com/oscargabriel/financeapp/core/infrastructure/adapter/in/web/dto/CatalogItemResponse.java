package com.oscargabriel.financeapp.core.infrastructure.adapter.in.web.dto;

import com.oscargabriel.financeapp.core.domain.model.AccountType;
import com.oscargabriel.financeapp.core.domain.model.Language;
import com.oscargabriel.financeapp.core.domain.model.TransactionType;

/**
 * Un valor de enum con su etiqueta en el idioma de la peticion (FIN-191). Los switch no llevan default
 * a proposito: un valor nuevo en el enum, o un idioma nuevo, no compila hasta que tenga etiqueta.
 */
public record CatalogItemResponse(String code, String description) {

    public static CatalogItemResponse from(AccountType type, Language language) {
        return new CatalogItemResponse(type.name(), switch (language) {
            case ES -> switch (type) {
                case CASH -> "Efectivo";
                case DEBIT -> "Cuenta débito";
                case CREDIT -> "Tarjeta de crédito";
                case SAVINGS -> "Cuenta de ahorros";
                case INVESTMENT -> "Inversión";
                case OTHER -> "Otra";
            };
            case EN -> switch (type) {
                case CASH -> "Cash";
                case DEBIT -> "Debit account";
                case CREDIT -> "Credit card";
                case SAVINGS -> "Savings account";
                case INVESTMENT -> "Investment";
                case OTHER -> "Other";
            };
        });
    }

    public static CatalogItemResponse from(TransactionType type, Language language) {
        return new CatalogItemResponse(type.name(), switch (language) {
            case ES -> switch (type) {
                case EXPENSE -> "Gasto";
                case INCOME -> "Ingreso";
                case TRANSFER -> "Transferencia";
            };
            case EN -> switch (type) {
                case EXPENSE -> "Expense";
                case INCOME -> "Income";
                case TRANSFER -> "Transfer";
            };
        });
    }
}
