package com.oscargabriel.financeapp.core.domain.port.out;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import com.oscargabriel.financeapp.core.domain.model.Recurrence;
import com.oscargabriel.financeapp.core.domain.model.GroupScope;
import com.oscargabriel.financeapp.core.domain.model.RecurrenceTemplateChange;
import com.oscargabriel.financeapp.core.domain.model.RecurrenceView;
import com.oscargabriel.financeapp.core.domain.model.Transaction;

import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

public interface RecurrenceRepositoryPort {

    /** Inserta la serie y sus ocurrencias en una transaccion: o entra todo o nada. */
    Mono<Void> save(Recurrence serie, List<Transaction> ocurrencias);

    /**
     * Las activas del usuario con ocurrencias por venir (toda sin fin, y una con fin mientras le quede
     * alguna posterior a ahora), cada una con su proxima ocurrencia existente o null.
     */
    Flux<RecurrenceView> findActiveByUser(UUID userId);

    /** Vacio si no existe, es de otro usuario o esta cancelada. */
    Mono<Recurrence> findActiveByIdAndUser(UUID id, UUID userId);

    /** Igual que findActiveByIdAndUser, bloqueando la fila con FOR UPDATE en la transaccion actual. */
    Mono<Recurrence> findActiveByIdAndUserForUpdate(UUID id, UUID userId);

    /** Ocurrencias CONFIRMED de la serie con fecha hasta ahora (occurred_at <= ahora). */
    Flux<Transaction> findDueOccurrences(UUID recurrenceId, Instant ahora);

    /**
     * Las activas sin fin del usuario cuya cuenta esta activa y viva y cuya categoria esta viva: las que la
     * puesta al dia revisa (FA-116).
     */
    Flux<Recurrence> findOpenActiveByUser(UUID userId);

    /** Cuantas series activas, con la definicion del listado, tiene la cuenta del usuario. */
    Mono<Long> countActiveByAccount(UUID accountId, UUID userId);

    /** Cuantas series activas usan la categoria viva del usuario; 0 si esta borrada o es ajena. */
    Mono<Long> countActiveByCategory(UUID categoryId, UUID userId);

    /** La ocurrencia existente mas proxima con fecha posterior a ahora; vacio si no hay. */
    Mono<Instant> findNextOccurrence(UUID recurrenceId);

    /**
     * Inserta las ocurrencias y deja el contador en serie.generatedCount(), solo si en la base sigue
     * valiendo esperado. false si otra peticion ya la puso al dia: entonces no inserta nada.
     */
    Mono<Boolean> append(Recurrence serie, int esperado, List<Transaction> ocurrencias);

    /**
     * Guarda la serie (solo si en la base generated_count sigue valiendo esperado) y aplica cambios a sus
     * ocurrencias del alcance: con FUTURE, las de fecha posterior a ahora; con ALL, todas. Si rehechas no es
     * null, antes borra las futuras e inserta esas. Todo en una transaccion; false si la serie ya no estaba
     * activa o su contador cambio.
     */
    Mono<Boolean> update(Recurrence serie, int esperado, GroupScope alcance, Instant ahora,
            RecurrenceTemplateChange cambios, List<Transaction> rehechas);

    /** Borra las ocurrencias posteriores a ahora y la marca cancelada; false si no habia una activa. */
    Mono<Boolean> cancel(UUID id, UUID userId, Instant ahora);
}
