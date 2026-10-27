package com.oscargabriel.financeapp.compartido.domain.exceptions;

/** Naturaleza de un error de dominio; la capa web decide a que status HTTP corresponde. */
public enum ErrorCategory {
    INVALID_INPUT,
    UNAUTHENTICATED,
    FORBIDDEN,
    NOT_FOUND,
    CONFLICT,
    UPSTREAM_FAILURE
}
