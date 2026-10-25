package com.oscargabriel.financeapp.core.domain.model;

/**
 * Una relacion con lo que el usuario puede saber de la otra persona (FIN-170). fullAccess es nulo cuando la relacion
 * no esta aceptada: en una enviada diria si el correo tiene cuenta, y en una recibida no sirve, porque no se comparte
 * sin aceptar.
 */
public record AffiliationWithAccess(AffiliationView affiliation, Boolean fullAccess) {
}
