package com.oscargabriel.financeapp.core.domain.model;

/**
 * El plan efectivo de un usuario (FIN-31). Cada valor declara si da acceso total: un valor nuevo sin
 * decidirlo no compila.
 */
public enum Plan {
    FREE(false),
    PAID(true);

    private final boolean accesoTotal;

    Plan(boolean accesoTotal) {
        this.accesoTotal = accesoTotal;
    }

    public boolean daAccesoTotal() {
        return accesoTotal;
    }
}
