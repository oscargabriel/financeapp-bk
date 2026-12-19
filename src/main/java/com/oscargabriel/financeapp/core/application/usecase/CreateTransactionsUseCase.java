package com.oscargabriel.financeapp.core.application.usecase;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.Iterator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import lombok.AllArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.reactive.TransactionalOperator;

import com.oscargabriel.financeapp.compartido.domain.exceptions.DomainError;
import com.oscargabriel.financeapp.compartido.domain.exceptions.DomainException;
import com.oscargabriel.financeapp.compartido.domain.exceptions.ErrorCategory;
import com.oscargabriel.financeapp.core.domain.model.Account;
import com.oscargabriel.financeapp.core.domain.model.Category;
import com.oscargabriel.financeapp.core.domain.model.CategoryScope;
import com.oscargabriel.financeapp.core.domain.model.CreateTransactionCommand;
import com.oscargabriel.financeapp.core.domain.model.Currency;
import com.oscargabriel.financeapp.core.domain.model.ShareCommand;
import com.oscargabriel.financeapp.core.domain.model.Transaction;
import com.oscargabriel.financeapp.core.domain.model.TransactionOrigin;
import com.oscargabriel.financeapp.core.domain.model.TransactionStatus;
import com.oscargabriel.financeapp.core.domain.model.UuidV7;
import com.oscargabriel.financeapp.core.domain.port.in.CreateTransactionsPort;
import com.oscargabriel.financeapp.core.domain.port.in.ResolveExchangeRatePort;
import com.oscargabriel.financeapp.core.domain.port.in.ResolvePlanPort;
import com.oscargabriel.financeapp.core.domain.port.out.AccountQueryPort;
import com.oscargabriel.financeapp.core.domain.port.out.AccountRepositoryPort;
import com.oscargabriel.financeapp.core.domain.port.out.AffiliationRepositoryPort;
import com.oscargabriel.financeapp.core.domain.port.out.CategoryQueryPort;
import com.oscargabriel.financeapp.core.domain.port.out.CurrencyQueryPort;
import com.oscargabriel.financeapp.core.domain.port.out.TransactionRepositoryPort;
import com.oscargabriel.financeapp.core.domain.port.out.UserRepositoryPort;

import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

@Service
@AllArgsConstructor
public class CreateTransactionsUseCase implements CreateTransactionsPort {

    private final AccountQueryPort cuentas;
    private final CategoryQueryPort categorias;
    private final CurrencyQueryPort monedas;
    private final TransactionRepositoryPort repositorio;
    private final ResolveExchangeRatePort tasas;
    private final AffiliationRepositoryPort afiliaciones;
    private final ResolvePlanPort planes;
    private final UserRepositoryPort usuarios;
    private final AccountRepositoryPort cuentasRepositorio;
    private final TransactionalOperator transaccion;
    private final Clock clock;

    /**
     * Lee una sola vez las cuentas y categorias del usuario, valida el lote entero contra ellas y solo
     * entonces escribe. Leer todas las del usuario, en vez de las del lote, cuesta dos consultas fijas
     * sea cual sea el tamano del lote. El tamano y el formato de cada elemento ya vienen validados por
     * el controlador y CreateTransactionRequest.
     *
     * El reloj se lee una vez por lote: los elementos sin fecha comparten el instante de la peticion.
     *
     * Lo que llego en una moneda distinta a la de su cuenta se convierte con la tasa de su fecha y queda pendiente
     * (FA-51, design.md). Antes de guardar se pide la tasa de hoy de las monedas con elementos de hoy o
     * posteriores (FA-122): el equivalente en USD lo congela la base al insertar, con la ultima tasa guardada.
     *
     * El saldo se valida despues de convertir, cuando cada monto ya esta en la moneda de su cuenta y lo convertido ya
     * quedo pendiente (FA-133). Ahi mismo los pendientes del lote reciben su grupo (FIN-58).
     *
     * Las partes compartidas se resuelven contra las afiliaciones aceptadas del usuario, leidas solo si alguna
     * parte llega (FIN-66). Lo que reciben otras personas entra pendiente: no cuenta en el saldo del usuario. Cada
     * pendiente de una deuda trae la categoria de gasto de la persona que equivale a la del usuario (FIN-155), para lo
     * que se leen las categorias de cada persona con deuda, una vez por persona.
     *
     * Compartir es del acceso total (FIN-170): si algun elemento trae partes, quien registra tiene que tenerlo (403
     * antes de leer nada), y cada persona de las partes tambien, una consulta por persona distinta; la que no, es un
     * error de su parte dentro del 400 del lote. Sin partes no se consulta ningun plan.
     */
    @Override
    public Flux<Transaction> create(UUID userId, TransactionOrigin origen, TransactionStatus estado,
            List<CreateTransactionCommand> lote) {
        Mono<Void> acceso = lote.stream().allMatch(e -> e.shares().isEmpty())
                ? Mono.empty()
                : AccesoTotal.exigir(planes, userId);
        return acceso.thenMany(Flux.defer(() -> {
            Mono<Map<UUID, Account>> suyas = cuentas.findByUser(userId, true)
                    .collectMap(Account::id);
            Mono<Map<UUID, Category>> vivas = categorias
                    .findActiveByUser(userId, EnumSet.allOf(CategoryScope.class))
                    .collectMap(Category::id);
            Mono<Map<String, Currency>> activas = monedas.findActive().collectMap(Currency::code);

            Mono<Afiliadas> afiliadas = lote.stream().allMatch(e -> e.shares().isEmpty())
                    ? Mono.just(new Afiliadas(Map.of(), Set.of()))
                    : afiliaciones.findAcceptedByUser(userId)
                            .flatMap(aceptadas -> sinAccesoTotal(lote, aceptadas)
                                    .map(gratis -> new Afiliadas(aceptadas, gratis)));

            Mono<ZoneId> zona = lote.stream().anyMatch(e -> e.plannedInstallmentCount() != null
                    && e.plannedInstallmentCount() >= 2)
                    ? ZonaDelUsuario.de(usuarios, userId)
                    : Mono.just(clock.getZone());

            Instant ahora = clock.instant();
            Iterator<UUID> ids = idsCrecientes(lote.size());
            return Mono.zip(suyas, vivas, activas, afiliadas, zona)
                    .flatMap(referencias -> {
                        List<Borrador> borradores = new ValidacionDelLote(userId, referencias.getT1(),
                                referencias.getT2(), referencias.getT3(), referencias.getT4().aceptadas(),
                                referencias.getT4().gratis(), ids::next, ahora, referencias.getT5(), origen, estado)
                                .aBorradores(lote);
                        return convertir(borradores, referencias.getT3())
                                .map(this::agruparPendientes)
                                .flatMap(movimientos -> categoriasDeLasPersonas(borradores)
                                        .map(deLasPersonas -> new Alta(movimientos, PartesDelAlta.de(borradores,
                                                movimientos,
                                                new CategoriaEquivalente(referencias.getT2(), deLasPersonas),
                                                () -> UuidV7.from(clock.instant())))));
                    })
                    .flatMapMany(alta -> tasasDeHoy(alta.todos())
                            .thenMany(Flux.defer(() -> transaccion.transactional(
                                    guardarConSaldoValidado(userId, alta, ahora)))));
        }));
    }

    private Flux<Transaction> guardarConSaldoValidado(UUID userId, Alta alta, Instant ahora) {
        Set<UUID> afectadas = alta.movimientos().stream()
                .flatMap(t -> Stream.of(t.accountId(), t.destinationAccountId()))
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());
        return Flux.defer(() -> cuentasRepositorio.findActiveByIdsAndUserForUpdate(afectadas, userId))
                .collectMap(Account::id)
                .doOnNext(bloqueadas -> {
                    exigirCuentasPresentes(alta.movimientos(), bloqueadas);
                    new SaldoNoNegativo(bloqueadas).exigirLote(alta.movimientos(), ahora);
                })
                .thenMany(Flux.defer(() -> repositorio.saveAll(alta.movimientos(), alta.compartido().partes(),
                        alta.compartido().deOtros())));
    }

    private static void exigirCuentasPresentes(List<Transaction> movimientos, Map<UUID, Account> bloqueadas) {
        List<DomainError> errores = new ArrayList<>();
        for (int i = 0; i < movimientos.size(); i++) {
            Transaction t = movimientos.get(i);
            if (!bloqueadas.containsKey(t.accountId())) {
                errores.add(ReferenciasDelUsuario.detalle("error.cuenta.no-existe", "[" + i + "].accountId"));
            }
            if (t.destinationAccountId() != null && !bloqueadas.containsKey(t.destinationAccountId())) {
                errores.add(ReferenciasDelUsuario.detalle("error.cuenta.destino-no-existe",
                        "[" + i + "].destinationAccountId"));
            }
        }
        if (!errores.isEmpty()) {
            throw new DomainException(ErrorCategory.INVALID_INPUT, errores);
        }
    }

    /** Las afiliaciones aceptadas del usuario, y las personas de ellas que estan en FREE. */
    private record Afiliadas(Map<UUID, UUID> aceptadas, Set<UUID> gratis) {
    }

    /**
     * Las personas de las partes del lote que no tienen acceso total, con una consulta de plan por persona distinta.
     * Una afiliacion que no resuelve a nadie no consulta: su error ya lo da el validador.
     */
    private Mono<Set<UUID>> sinAccesoTotal(List<CreateTransactionCommand> lote, Map<UUID, UUID> aceptadas) {
        Set<UUID> personas = lote.stream()
                .flatMap(e -> e.shares().stream())
                .map(ShareCommand::affiliationId)
                .map(ValidacionDelLote::uuid)
                .filter(afiliacion -> afiliacion != null)
                .map(aceptadas::get)
                .filter(persona -> persona != null)
                .collect(Collectors.toCollection(LinkedHashSet::new));
        return Flux.fromIterable(personas)
                .concatMap(persona -> planes.effective(persona)
                        .filter(plan -> !plan.daAccesoTotal())
                        .map(plan -> persona))
                .collect(Collectors.toSet());
    }

    /**
     * Las categorias vivas de gasto de cada persona con deuda, una consulta por persona distinta (FIN-155). Las
     * transferencias compartidas no cuentan: su ingreso no lleva categoria.
     */
    private Mono<Map<UUID, List<Category>>> categoriasDeLasPersonas(List<Borrador> borradores) {
        Set<UUID> personas = borradores.stream()
                .filter(b -> !b.sinDeuda())
                .flatMap(b -> b.partes().stream())
                .map(Borrador.Destinatario::persona)
                .collect(Collectors.toCollection(LinkedHashSet::new));
        if (personas.isEmpty()) {
            return Mono.just(Map.of());
        }
        return Flux.fromIterable(personas)
                .concatMap(persona -> categorias
                        .findActiveByUser(persona, EnumSet.of(CategoryScope.EXPENSE, CategoryScope.BOTH))
                        .collectList()
                        .map(vivas -> Map.entry(persona, vivas)))
                .collectMap(Map.Entry::getKey, Map.Entry::getValue);
    }

    /** Lo del usuario y lo que reciben otras personas: las tasas de hoy se piden para todo lo que se inserta. */
    private record Alta(List<Transaction> movimientos, PartesDelAlta compartido) {

        List<Transaction> todos() {
            return Stream.concat(movimientos.stream(), compartido.deOtros().stream()).toList();
        }
    }

    /**
     * Ordenados, para que el orden por id de un grupo sea el del lote: dos UuidV7 del mismo milisegundo salen en orden
     * aleatorio, y los errores de confirmar un grupo llevan la posicion de cada pendiente (FIN-58).
     */
    private Iterator<UUID> idsCrecientes(int cuantos) {
        return Stream.generate(() -> UuidV7.from(clock.instant())).limit(cuantos).sorted().iterator();
    }

    /** Los pendientes de una misma peticion se confirman o se descartan juntos (FIN-58). */
    private List<Transaction> agruparPendientes(List<Transaction> movimientos) {
        if (movimientos.stream().noneMatch(t -> t.status() == TransactionStatus.PENDING)) {
            return movimientos;
        }
        UUID grupo = UuidV7.from(clock.instant());
        return movimientos.stream()
                .map(t -> t.status() == TransactionStatus.PENDING ? enGrupo(t, grupo) : t)
                .toList();
    }

    private static Transaction enGrupo(Transaction t, UUID grupo) {
        return new Transaction(t.id(), t.userId(), t.type(), t.accountId(), t.destinationAccountId(), t.categoryId(),
                t.amount(), t.currencyCode(), t.description(), t.notes(), t.occurredAt(), t.status(), t.origin(),
                t.recurrenceId(), t.installment(), t.destinationAmount(), t.original(), grupo, t.sharedByUserId(), t.shareId(),
                t.plannedInstallmentCount());
    }

    /** En el orden del lote: el lote vuelve en ese orden, y el conversor no pide dos veces la misma tasa. */
    private Mono<List<Transaction>> convertir(List<Borrador> borradores, Map<String, Currency> activas) {
        ConversorDeMontos conversor = new ConversorDeMontos(tasas, activas, clock.getZone());
        return Flux.fromIterable(borradores).concatMap(conversor::convertir).collectList();
    }

    private Mono<Void> tasasDeHoy(List<Transaction> movimientos) {
        LocalDate hoy = LocalDate.now(clock);
        Set<String> monedas = movimientos.stream()
                .filter(t -> !LocalDate.ofInstant(t.occurredAt(), clock.getZone()).isBefore(hoy))
                .map(Transaction::currencyCode)
                .collect(Collectors.toSet());
        return monedas.isEmpty() ? Mono.empty() : tasas.refreshToday(monedas);
    }
}
