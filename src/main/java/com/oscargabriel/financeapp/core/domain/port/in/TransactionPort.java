package com.oscargabriel.financeapp.core.domain.port.in;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import com.oscargabriel.financeapp.core.domain.model.CreateTransactionCommand;
import com.oscargabriel.financeapp.core.domain.model.Transaction;
import com.oscargabriel.financeapp.core.domain.model.TransactionOrigin;
import com.oscargabriel.financeapp.core.domain.model.TransactionStatus;
import com.oscargabriel.financeapp.core.domain.model.UpdateTransactionCommand;

import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

public interface TransactionPort {

    /**
     * Todo o nada: o entran todos los movimientos, en el orden del lote, o no entra ninguno. Entran con el estado
     * que pide quien registra, salvo lo convertido de otra moneda, que queda pendiente igual. Los pendientes del
     * lote comparten un grupo nuevo (FIN-58).
     */
    Flux<Transaction> create(UUID userId, TransactionOrigin origen, TransactionStatus estado,
            List<CreateTransactionCommand> lote);

    /** Devuelve el movimiento como quedo. Inexistente o de otro usuario: el mismo 404. */
    Mono<Transaction> update(UUID userId, UUID transactionId, UpdateTransactionCommand parche);

    /** Borrado fisico. Inexistente o de otro usuario: el mismo 404. */
    Mono<Void> delete(UUID userId, UUID transactionId);

    /**
     * Los pendientes del usuario, del mas reciente al mas antiguo. Con sharedBy, solo los que compartio la persona de
     * ese correo (FIN-68). Ninguno: Flux vacio.
     */
    Flux<Transaction> pending(UUID userId, Optional<String> sharedBy);
}
