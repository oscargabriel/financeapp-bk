package com.oscargabriel.financeapp.core.domain.model;

/** Credenciales tal como llegan del cliente, antes de validarse, y la IP desde la que llegan. */
public record LoginCommand(String email, String password, String clientIp) {
}
