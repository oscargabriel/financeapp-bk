package com.oscargabriel.financeapp.ia.domain.exceptions;

import com.oscargabriel.financeapp.compartido.domain.exceptions.DomainException;

/**
 * Una correccion del lote que el core rechazo (FIN-269): posicion es su lugar en la lista que se pidio corregir, desde
 * 0, y causa lo que rechazo el core. No lleva mensaje: el caso de uso lo arma con el numero del movimiento.
 */
public class CorreccionRechazadaException extends RuntimeException {

    private final int posicion;
    private final DomainException causa;

    public CorreccionRechazadaException(int posicion, DomainException causa) {
        super(null, causa, false, false);
        this.posicion = posicion;
        this.causa = causa;
    }

    public int posicion() {
        return posicion;
    }

    public DomainException causa() {
        return causa;
    }
}
