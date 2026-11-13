package com.oscargabriel.financeapp.core.application.usecase;

import java.time.ZoneId;
import java.util.UUID;

import com.oscargabriel.financeapp.compartido.domain.model.PreferenciasDeLaPeticion;
import com.oscargabriel.financeapp.core.domain.port.out.UserRepositoryPort;

import reactor.core.publisher.Mono;

/**
 * La zona del perfil, que decide en que dia cae cada ocurrencia de una serie y que es "hoy". En una
 * peticion Bearer del mismo usuario sale del contexto (la leyo el decoder junto con la sesion); sin
 * eso, del perfil.
 */
final class ZonaDelUsuario {

    private ZonaDelUsuario() {
    }

    static Mono<ZoneId> de(UserRepositoryPort usuarios, UUID userId) {
        return PreferenciasDeLaPeticion.de(userId)
                .map(PreferenciasDeLaPeticion::zona)
                .switchIfEmpty(Mono.defer(() -> usuarios.findActiveProfile(userId)
                        .map(perfil -> ZoneId.of(perfil.timezone()))));
    }
}
