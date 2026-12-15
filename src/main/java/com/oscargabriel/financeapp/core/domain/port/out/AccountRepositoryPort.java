package com.oscargabriel.financeapp.core.domain.port.out;

import java.util.Collection;
import java.util.UUID;

import com.oscargabriel.financeapp.core.domain.model.Account;
import com.oscargabriel.financeapp.core.domain.model.NewAccount;

import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

public interface AccountRepositoryPort {

    /**
     * Inserta la cuenta y la devuelve como quedo en la base. Un nombre que ya usa otra cuenta no
     * borrada del usuario sale como DomainException con categoria CONFLICT.
     */
    Mono<Account> create(NewAccount account);

    /** La cuenta no borrada del usuario, activa o no, o vacio si no existe, esta borrada o es de otro. */
    Mono<Account> findActiveByIdAndUser(UUID accountId, UUID userId);

    /**
     * Las cuentas no borradas del usuario indicadas en {@code accountIds}, bloqueadas con
     * {@code ORDER BY id FOR UPDATE} dentro de la transaccion actual. Vacio si {@code accountIds} esta vacio.
     */
    Flux<Account> findActiveByIdsAndUserForUpdate(Collection<UUID> accountIds, UUID userId);

    /** Si algun movimiento sale de la cuenta o llega a ella. */
    Mono<Boolean> hasTransactions(UUID accountId);

    /**
     * Cuantos movimientos programados (CONFIRMED con fecha posterior a ahora) salen de la cuenta o
     * llegan a ella (FA-115).
     */
    Mono<Long> countScheduled(UUID accountId);

    /**
     * Reemplaza nombre, moneda, saldo inicial, cupo, dias y estado de la cuenta no borrada del usuario
     * y la devuelve como quedo, con el saldo vigente que corrio la base, o vacio si ya no esta. El
     * nombre repetido sale como en create.
     */
    Mono<Account> update(UUID userId, Account account);

    /**
     * Marca como borrada la cuenta viva del usuario y elimina, en la misma operacion, los movimientos
     * PENDING que la tienen como origen o destino. False si no existe, ya estaba borrada o es de otro,
     * y entonces no elimina nada.
     */
    Mono<Boolean> softDelete(UUID accountId, UUID userId);
}
