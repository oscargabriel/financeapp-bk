package com.oscargabriel.financeapp.core.infrastructure.adapter.in.web.dto;

import java.time.Instant;

import com.oscargabriel.financeapp.core.domain.model.TelegramLink;

/** El enlace al bot que vincula el chat y cuando deja de servir, en UTC (FIN-206). */
public record TelegramLinkResponse(String url, Instant expiresAt) {

    public static TelegramLinkResponse from(TelegramLink enlace) {
        return new TelegramLinkResponse(enlace.url(), enlace.expiresAt());
    }
}
