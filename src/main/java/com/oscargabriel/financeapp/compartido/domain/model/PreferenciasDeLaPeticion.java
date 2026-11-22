package com.oscargabriel.financeapp.compartido.domain.model;

import java.time.ZoneId;
import java.util.UUID;

import reactor.core.publisher.Mono;
import reactor.util.context.Context;

/**
 * La zona y la moneda base de quien hace la peticion Bearer, que el decoder leyo de la base junto con
 * la sesion y {@code PreferenciasDelToken} deja en el contexto de Reactor. Un caso de uso las pide con
 * {@link #de(UUID)} y, si no estan, lee la base como siempre: no hay peticion Bearer (Telegram), o el
 * caso de uso trabaja para otro usuario. Son las de antes de la peticion: dentro de la misma que
 * cambia la zona o la moneda base, quien las pida despues ve las anteriores.
 */
public record PreferenciasDeLaPeticion(UUID userId, ZoneId zona, String monedaBase) {

    /** Emite las preferencias del contexto solo si son de {@code userId}; vacio en cualquier otro caso. */
    public static Mono<PreferenciasDeLaPeticion> de(UUID userId) {
        return Mono.deferContextual(contexto -> contexto.<PreferenciasDeLaPeticion>getOrEmpty(
                PreferenciasDeLaPeticion.class)
                .filter(preferencias -> preferencias.userId().equals(userId))
                .map(Mono::just)
                .orElseGet(Mono::empty));
    }

    /** Para {@code Mono.contextWrite}: deja estas preferencias en el contexto. */
    public Context enContexto(Context contexto) {
        return contexto.put(PreferenciasDeLaPeticion.class, this);
    }
}
