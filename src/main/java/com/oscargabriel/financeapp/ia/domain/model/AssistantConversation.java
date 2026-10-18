package com.oscargabriel.financeapp.ia.domain.model;

import java.time.Instant;
import java.util.List;

/**
 * La aclaracion de un alta que espera respuesta (FIN-136): los movimientos tal como los escribio el modelo, sin
 * resolver, y el message que recibio el usuario. Nunca lo que escribio, fotografio o grabo el usuario.
 */
public record AssistantConversation(List<AssistantDecision.CrearMovimiento> movimientos, String aclaracion,
        Instant actualizada) {

    public AssistantConversation {
        movimientos = List.copyOf(movimientos);
    }
}
