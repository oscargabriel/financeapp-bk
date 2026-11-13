package com.oscargabriel.financeapp.core.application.usecase;

import java.util.UUID;

import com.oscargabriel.financeapp.compartido.domain.model.PreferenciasDeLaPeticion;
import com.oscargabriel.financeapp.core.domain.port.out.TransactionReportQueryPort;

import reactor.core.publisher.Mono;

/**
 * La moneda base del usuario. Con la misma forma que {@link ZonaDelUsuario}: en una peticion Bearer
 * del mismo usuario sale del contexto; sin eso, de la consulta de siempre.
 */
final class MonedaBaseDelUsuario {

    private MonedaBaseDelUsuario() {
    }

    static Mono<String> de(TransactionReportQueryPort reportes, UUID userId) {
        return PreferenciasDeLaPeticion.de(userId)
                .map(PreferenciasDeLaPeticion::monedaBase)
                .switchIfEmpty(Mono.defer(() -> reportes.findBaseCurrency(userId)));
    }
}
