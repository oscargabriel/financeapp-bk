package com.oscargabriel.financeapp.ia.domain.port.out;

import java.util.UUID;

import com.oscargabriel.financeapp.ia.domain.model.PreferenciasDelUsuario;

import reactor.core.publisher.Mono;

/** El idioma y los formatos guardados del usuario, con los que el asistente le responde. */
public interface PreferenciasQueryPort {

    /** Vacio si el usuario no existe. */
    Mono<PreferenciasDelUsuario> find(UUID userId);
}
