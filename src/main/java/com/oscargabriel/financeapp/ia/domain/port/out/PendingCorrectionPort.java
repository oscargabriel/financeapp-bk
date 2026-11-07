package com.oscargabriel.financeapp.ia.domain.port.out;

import java.util.List;
import java.util.UUID;

import com.oscargabriel.financeapp.ia.domain.model.PendingCorrection;

import reactor.core.publisher.Mono;

/**
 * Corrige pendientes del usuario con las reglas del PATCH de /transactions (FIN-269): todas o ninguna. Lo que el core
 * rechaza sale como CorreccionRechazadaException con la posicion de la correccion en la lista.
 */
public interface PendingCorrectionPort {

    Mono<Void> correct(UUID userId, List<PendingCorrection> correcciones);
}
