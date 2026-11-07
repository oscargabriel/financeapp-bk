package com.oscargabriel.financeapp.ia.domain.model;

import java.util.UUID;

/**
 * Una cuenta activa del usuario: lo unico que el asistente necesita para resolverla por nombre. tarjeta es si es una
 * tarjeta de credito, para decirselo al modelo (FIN-267).
 */
public record UserAccount(UUID id, String name, String currencyCode, boolean tarjeta) {
}
