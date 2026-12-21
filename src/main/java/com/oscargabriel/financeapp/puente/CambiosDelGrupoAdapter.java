package com.oscargabriel.financeapp.puente;

import java.util.List;
import java.util.UUID;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;
import org.springframework.transaction.ReactiveTransactionManager;
import org.springframework.transaction.reactive.TransactionalOperator;

import com.oscargabriel.financeapp.compartido.domain.exceptions.DomainException;
import com.oscargabriel.financeapp.core.domain.model.PendingBatchApproval;
import com.oscargabriel.financeapp.core.domain.model.UpdateTransactionCommand;
import com.oscargabriel.financeapp.core.domain.port.in.PendingApprovalPort;
import com.oscargabriel.financeapp.core.domain.port.in.TransactionPort;
import com.oscargabriel.financeapp.ia.domain.exceptions.CorreccionRechazadaException;
import com.oscargabriel.financeapp.ia.domain.exceptions.DescarteRechazadoException;
import com.oscargabriel.financeapp.ia.domain.model.FailedConfirmation;
import com.oscargabriel.financeapp.ia.domain.model.GroupChanges;
import com.oscargabriel.financeapp.ia.domain.model.GroupOutcome;
import com.oscargabriel.financeapp.ia.domain.model.PendingCorrection;
import com.oscargabriel.financeapp.ia.domain.port.out.GroupChangesPort;

import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/**
 * Puente ia → core: lo que un mensaje del asistente hace sobre el ultimo registro. Cada correccion es un PATCH de
 * /transactions, con todas sus reglas; despues van los descartes (rejectBatch) y las confirmaciones (approveBatch). Los
 * PATCH y los descartes entran en una sola transaccion (design.md de FIN-269, decision 2, y de FIN-270, decision 3): si
 * el core rechaza una correccion o un descarte, lo anterior se revierte. Las confirmaciones van despues del commit, fuera
 * de ella: confirmAll del core abre su propia transaccion por compra en cuotas, que dentro de esta se uniria a ella, y
 * un error de dominio que approveBatch absorbe la dejaria marcada para rollback y el commit fallaria.
 */
@Component
public class CambiosDelGrupoAdapter implements GroupChangesPort {

    private final TransactionPort transacciones;
    private final PendingApprovalPort aprobaciones;
    private final TransactionalOperator transaccion;

    @Autowired
    public CambiosDelGrupoAdapter(TransactionPort transacciones, PendingApprovalPort aprobaciones,
            ReactiveTransactionManager txManager) {
        this(transacciones, aprobaciones, TransactionalOperator.create(txManager));
    }

    CambiosDelGrupoAdapter(TransactionPort transacciones, PendingApprovalPort aprobaciones,
            TransactionalOperator transaccion) {
        this.transacciones = transacciones;
        this.aprobaciones = aprobaciones;
        this.transaccion = transaccion;
    }

    /**
     * Corrige en orden, una a una (un DomainException del core sale con la posicion de la correccion que lo causo),
     * descarta si hay que descartar (su DomainException sale como DescarteRechazadoException), todo dentro de una
     * transaccion, y despues, fuera de ella, confirma si hay que confirmar: lo que approveBatch no aprueba vuelve en el
     * GroupOutcome y no revierte nada.
     */
    @Override
    public Mono<GroupOutcome> apply(UUID userId, GroupChanges cambios) {
        List<PendingCorrection> correcciones = cambios.correcciones();
        if (correcciones.isEmpty() && cambios.descartar().isEmpty()) {
            return Mono.defer(() -> confirmar(userId, cambios.confirmar()));
        }
        return transaccion.transactional(Flux.range(0, correcciones.size())
                .concatMap(i -> transacciones.update(userId, correcciones.get(i).transactionId(),
                        comando(correcciones.get(i)))
                        .onErrorMap(DomainException.class, e -> new CorreccionRechazadaException(i, e)))
                .then(Mono.defer(() -> descartar(userId, cambios.descartar()))))
                .then(Mono.defer(() -> confirmar(userId, cambios.confirmar())));
    }

    private Mono<Void> descartar(UUID userId, List<UUID> ids) {
        return ids.isEmpty() ? Mono.empty()
                : aprobaciones.rejectBatch(userId, ids)
                        .onErrorMap(DomainException.class, DescarteRechazadoException::new);
    }

    private Mono<GroupOutcome> confirmar(UUID userId, List<UUID> ids) {
        return ids.isEmpty() ? Mono.just(new GroupOutcome(List.of()))
                : aprobaciones.approveBatch(userId, ids).map(CambiosDelGrupoAdapter::resultado);
    }

    private static GroupOutcome resultado(PendingBatchApproval aprobacion) {
        return new GroupOutcome(aprobacion.failed().stream()
                .map(f -> new FailedConfirmation(f.id(), f.errors()))
                .toList());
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
