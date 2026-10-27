package com.oscargabriel.financeapp.core.domain.model;

/**
 * El plan de un usuario (FIN-31, FIN-176): FREE, COURTESY (acceso total asignado a mano) y PAID (el pago de la
 * etapa 2). Cada valor declara si da acceso total: un valor nuevo sin decidirlo no compila.
 */
public enum Plan {
    FREE(false),
    COURTESY(true),
    PAID(true);

    private final boolean accesoTotal;

    Plan(boolean accesoTotal) {
        this.accesoTotal = accesoTotal;
    }

    public boolean daAccesoTotal() {
        return accesoTotal;
    }
}
