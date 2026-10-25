package com.oscargabriel.financeapp.telegram.domain.port.out;

import java.util.UUID;

import reactor.core.publisher.Mono;

/**
 * El plan del usuario visto desde el bot (FIN-171). Quien lo decide es {@code ResolvePlanPort} del core;
 * aqui solo importa si hay acceso total.
 */
public interface PlanDelBotPort {

    /** {@code true} si el plan efectivo del usuario es de acceso total. Se consulta en cada llamada. */
    Mono<Boolean> accesoTotal(UUID usuario);
}
