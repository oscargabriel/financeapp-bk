package com.oscargabriel.financeapp.core.domain.model;

import java.time.Instant;

/** El enlace al bot que abre el pedido de vinculacion, y cuando deja de servir (FIN-206). */
public record TelegramLink(String url, Instant expiresAt) {
}
