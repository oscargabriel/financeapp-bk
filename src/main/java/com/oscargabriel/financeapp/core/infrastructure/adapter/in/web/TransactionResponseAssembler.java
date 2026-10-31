package com.oscargabriel.financeapp.core.infrastructure.adapter.in.web;

import java.time.Clock;
import java.time.Instant;
import java.util.List;

import org.springframework.security.oauth2.jwt.Jwt;

import com.oscargabriel.financeapp.compartido.infrastructure.adapter.in.web.UsuarioDelToken;
import com.oscargabriel.financeapp.core.domain.model.Sharing;
import com.oscargabriel.financeapp.core.domain.model.Transaction;
import com.oscargabriel.financeapp.core.domain.port.in.DescribeSharingPort;
import com.oscargabriel.financeapp.core.infrastructure.adapter.in.web.dto.TransactionResponse;

import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/** Como se arma un TransactionResponse con lo compartido: lo comparten los controllers que responden movimientos. */
final class TransactionResponseAssembler {

    private TransactionResponseAssembler() {
    }

    /**
     * Cada movimiento con lo compartido (FIN-66), leido con una sola consulta para toda la lista. Mono de la lista:
     * el alta y la confirmacion de grupo responden solo si se guardo todo.
     */
    static Mono<List<TransactionResponse>> responder(DescribeSharingPort compartido, Clock clock, Jwt jwt,
            Flux<Transaction> movimientos) {
        return movimientos.collectList()
                .flatMap(lista -> compartido.describe(UsuarioDelToken.de(jwt), lista.stream().map(Transaction::id).toList())
                        .map(porId -> {
                            Instant ahora = clock.instant();
                            return lista.stream()
                                    .map(t -> TransactionResponse.from(t, ahora, porId.getOrDefault(t.id(), Sharing.NONE)))
                                    .toList();
                        }));
    }

    static Mono<TransactionResponse> responder(DescribeSharingPort compartido, Clock clock, Jwt jwt,
            Transaction movimiento) {
        return responder(compartido, clock, jwt, Flux.just(movimiento)).map(List::getFirst);
    }
}
