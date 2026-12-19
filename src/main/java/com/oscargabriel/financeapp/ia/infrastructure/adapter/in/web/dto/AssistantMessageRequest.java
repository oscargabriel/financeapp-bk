package com.oscargabriel.financeapp.ia.infrastructure.adapter.in.web.dto;

import com.oscargabriel.financeapp.ia.domain.model.AssistantMessage;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * El texto tal como llegaria de Telegram. El tope acota el costo de cada llamada al modelo: un
 * movimiento dictado cabe de sobra (design.md de FA-77, decision 9).
 */
public record AssistantMessageRequest(
        @NotBlank(message = "error.asistente.mensaje-obligatorio")
        @Size(max = AssistantMessageRequest.TOPE, message = "error.asistente.mensaje-max-1000")
        String data) {

    public static final int TOPE = AssistantMessage.MAX_TEXTO;
}
