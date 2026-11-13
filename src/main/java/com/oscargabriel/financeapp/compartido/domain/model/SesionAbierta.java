package com.oscargabriel.financeapp.compartido.domain.model;

/**
 * Lo que el decoder de la cadena Bearer lee del usuario cuando su sesion sigue abierta: el idioma
 * en que responde, su zona horaria (IANA) y el codigo de su moneda base.
 */
public record SesionAbierta(String idioma, String zona, String monedaBase) {
}
