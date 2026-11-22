package com.oscargabriel.financeapp.ia.domain.port.out;

import java.util.UUID;

import com.oscargabriel.financeapp.ia.domain.model.GroupChanges;
import com.oscargabriel.financeapp.ia.domain.model.GroupOutcome;

import reactor.core.publisher.Mono;

/**
 * Aplica los cambios de un mensaje sobre el ultimo registro con las reglas del core (FIN-269, FIN-270): corregir,
 * descartar y confirmar, en ese orden y en una sola transaccion. Una correccion que el core rechaza sale como
 * CorreccionRechazadaException con su posicion, y un descarte, como DescarteRechazadoException: en los dos casos no
 * queda nada aplicado. Confirmar no es todo o nada: lo que el core no aprueba vuelve en GroupOutcome.failed y sigue
 * pendiente.
 */
public interface GroupChangesPort {

    Mono<GroupOutcome> apply(UUID userId, GroupChanges cambios);
}
