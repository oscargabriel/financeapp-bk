package com.oscargabriel.financeapp.core.domain.port.in;

import java.util.UUID;

import com.oscargabriel.financeapp.core.domain.model.Plan;

import reactor.core.publisher.Mono;

/**
 * El unico punto que calcula el plan de un usuario (FIN-31): ningun consumidor lo deduce por su cuenta, ni en
 * Java ni en SQL. Hoy su unica fuente es la cortesia. TODO etapa 2: sumar aqui la suscripcion (un
 * SubscriptionQueryPort) y devolver PAID si cualquiera de las dos fuentes esta vigente; ni este puerto ni sus
 * consumidores cambian.
 */
public interface ResolvePlanPort {

    /** El plan en este momento. Se consulta en cada llamada, sin cache: un cambio aplica en la siguiente. */
    Mono<Plan> effective(UUID userId);
}
