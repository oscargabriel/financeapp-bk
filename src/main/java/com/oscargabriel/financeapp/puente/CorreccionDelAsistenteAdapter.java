package com.oscargabriel.financeapp.puente;

import java.util.List;
import java.util.UUID;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;
import org.springframework.transaction.ReactiveTransactionManager;
import org.springframework.transaction.reactive.TransactionalOperator;

import com.oscargabriel.financeapp.compartido.domain.exceptions.DomainException;
import com.oscargabriel.financeapp.core.domain.model.UpdateTransactionCommand;
import com.oscargabriel.financeapp.core.domain.port.in.TransactionPort;
import com.oscargabriel.financeapp.ia.domain.exceptions.CorreccionRechazadaException;
import com.oscargabriel.financeapp.ia.domain.model.PendingCorrection;
import com.oscargabriel.financeapp.ia.domain.port.out.PendingCorrectionPort;

import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/**
 * Puente ia → core: cada correccion del asistente es un PATCH de /transactions, con todas sus reglas, y las de un mismo
 * mensaje entran en una sola transaccion (design.md de FIN-269, decision 2). El TransactionalOperator de
 * TransactionR2dbcAdapter se une a esta: si el core rechaza una, las anteriores se revierten.
 */
@Component
public class CorreccionDelAsistenteAdapter implements PendingCorrectionPort {

    private final TransactionPort transacciones;
    private final TransactionalOperator transaccion;

    @Autowired
    public CorreccionDelAsistenteAdapter(TransactionPort transacciones, ReactiveTransactionManager txManager) {
        this(transacciones, TransactionalOperator.create(txManager));
    }

    CorreccionDelAsistenteAdapter(TransactionPort transacciones, TransactionalOperator transaccion) {
        this.transacciones = transacciones;
        this.transaccion = transaccion;
    }

    /** En orden, una a una; un DomainException del core sale con la posicion de la correccion que lo causo. */
    @Override
    public Mono<Void> correct(UUID userId, List<PendingCorrection> correcciones) {
        return transaccion.transactional(Flux.range(0, correcciones.size())
                .concatMap(i -> transacciones.update(userId, correcciones.get(i).transactionId(), comando(correcciones.get(i)))
                        .onErrorMap(DomainException.class, e -> new CorreccionRechazadaException(i, e)))
                .then());
    }

    /** Solo lo que la correccion trae: el tipo y el destino no se tocan desde el asistente. */
    private static UpdateTransactionCommand comando(PendingCorrection c) {
        return new UpdateTransactionCommand(null, texto(c.accountId()), null, texto(c.categoryId()), c.amount(),
                c.description(), c.occurredAt(), null, c.plannedInstallmentCount());
    }

    private static String texto(UUID id) {
        return id == null ? null : id.toString();
    }
}
