package com.oscargabriel.financeapp.ia.domain.port.out;

import java.util.List;
import java.util.UUID;

import com.oscargabriel.financeapp.ia.domain.model.AssistantChannel;
import com.oscargabriel.financeapp.ia.domain.model.GroupPending;
import com.oscargabriel.financeapp.ia.domain.model.RememberedGroup;

import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/** El grupo que el asistente registro por ultima vez, a lo sumo uno por usuario y canal (FIN-269). */
public interface RememberedGroupPort {

    /** Vacio si el usuario no tiene grupo en ese canal. El vencimiento no lo mira. */
    Mono<RememberedGroup> find(UUID userId, AssistantChannel canal);

    /** Reemplaza el que hubiera en ese canal. */
    Mono<Void> save(UUID userId, AssistantChannel canal, RememberedGroup grupo);

    Mono<Void> delete(UUID userId, AssistantChannel canal);

    /** Los de esos ids que siguen PENDING y son del usuario, sin orden. */
    Flux<GroupPending> pendientes(UUID userId, List<UUID> ids);
}
