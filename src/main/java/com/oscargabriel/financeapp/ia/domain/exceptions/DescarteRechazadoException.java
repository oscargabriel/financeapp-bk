package com.oscargabriel.financeapp.ia.domain.exceptions;

import com.oscargabriel.financeapp.compartido.domain.exceptions.DomainException;

/**
 * El core rechazo descartar los pendientes del mensaje (FIN-270): uno ya no esta o ya no esta pendiente. causa es lo
 * que rechazo el core. No lleva mensaje: el caso de uso arma el suyo.
 */
public class DescarteRechazadoException extends RuntimeException {

    private final DomainException causa;

    public DescarteRechazadoException(DomainException causa) {
        super(null, causa, false, false);
        this.causa = causa;
    }

    public DomainException causa() {
        return causa;
    }
}
