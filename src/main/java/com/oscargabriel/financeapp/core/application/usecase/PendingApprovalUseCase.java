package com.oscargabriel.financeapp.core.application.usecase;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.IntPredicate;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

import lombok.AllArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.reactive.TransactionalOperator;

import com.oscargabriel.financeapp.compartido.domain.exceptions.DomainException;
import com.oscargabriel.financeapp.compartido.domain.exceptions.ErrorCategory;
import com.oscargabriel.financeapp.compartido.domain.exceptions.ErrorCodes;
import com.oscargabriel.financeapp.compartido.domain.exceptions.DomainError;
import com.oscargabriel.financeapp.core.domain.model.Account;
import com.oscargabriel.financeapp.core.domain.model.ApprovalChoice;
import com.oscargabriel.financeapp.core.domain.model.Currency;
import com.oscargabriel.financeapp.core.domain.model.FailedApproval;
import com.oscargabriel.financeapp.core.domain.model.PendingBatchApproval;
import com.oscargabriel.financeapp.core.domain.model.PendingInstallmentPurchase;
import com.oscargabriel.financeapp.core.domain.model.Transaction;
import com.oscargabriel.financeapp.core.domain.model.TransactionStatus;
import com.oscargabriel.financeapp.core.domain.model.TransactionType;
import com.oscargabriel.financeapp.core.domain.model.UuidV7;
import com.oscargabriel.financeapp.core.domain.port.in.PendingApprovalPort;
import com.oscargabriel.financeapp.core.domain.port.in.ResolveExchangeRatePort;
import com.oscargabriel.financeapp.core.domain.port.in.ResolvePlanPort;
import com.oscargabriel.financeapp.core.domain.port.out.AccountQueryPort;
import com.oscargabriel.financeapp.core.domain.port.out.AccountRepositoryPort;
import com.oscargabriel.financeapp.core.domain.port.out.CategoryQueryPort;
import com.oscargabriel.financeapp.core.domain.port.out.CategoryRepositoryPort;
import com.oscargabriel.financeapp.core.domain.port.out.CurrencyQueryPort;
import com.oscargabriel.financeapp.core.domain.port.out.TransactionRepositoryPort;
import com.oscargabriel.financeapp.core.domain.port.out.UserRepositoryPort;

import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

@Service
@AllArgsConstructor
public class PendingApprovalUseCase implements PendingApprovalPort {

    private final TransactionRepositoryPort repositorio;
    private final AccountRepositoryPort cuentas;
    private final CategoryRepositoryPort categorias;
    private final AccountQueryPort cuentasDelUsuario;
    private final CategoryQueryPort categoriasDelUsuario;
    private final CurrencyQueryPort monedas;
    private final UserRepositoryPort usuarios;
    private final ResolveExchangeRatePort tasas;
    private final ResolvePlanPort planes;
    private final TransactionalOperator transaccion;
    private final Clock clock;

    /**
     * Los saldos los mueve el trigger al ver el paso de PENDING a CONFIRMED (design.md de FA-76). Antes de confirmar
     * se exige lo mismo que al confirmar un grupo (AprobacionDePendientes): cuentas activas, categoria viva y saldo.
     * Un pendiente que llego sin cuenta se aprueba con la de eleccion (FIN-66); la categoria tambien, salvo que ya
     * traiga la equivalente de quien debe (FIN-155).
     */
    @Override
    public Mono<Transaction> approve(UUID userId, UUID transactionId, ApprovalChoice eleccion) {
        return pendienteDelUsuario(transactionId, userId)
                .flatMap(pendiente -> accesoSiEsCompartido(userId, pendiente))
                .flatMap(pendiente -> pendiente.accountId() == null
                        ? conLaEleccion(userId, pendiente, eleccion)
                        : Mono.fromRunnable(() -> sinEleccion(eleccion)).then(comoEsta(userId, pendiente)));
    }

    private Mono<Transaction> comoEsta(UUID userId, Transaction pendiente) {
        return transaccion.transactional(AprobacionDePendientes
                .de(List.of(pendiente), userId, cuentas, categorias, monedas, clock.instant())
                .doOnNext(aprobacion -> aprobacion.exigir(pendiente))
                .flatMap(aprobacion -> comprasDe(userId, List.of(pendiente), aprobacion))
                .flatMap(compras -> {
                    PendingInstallmentPurchase compra = compras.get(pendiente.id());
                    return (compra == null
                            ? repositorio.confirm(pendiente.id(), userId)
                            : repositorio.confirmAll(List.of(), List.of(compra), userId))
                            .flatMap(PendingApprovalUseCase::exigirEscritura)
                            .thenReturn(confirmadoComo(pendiente, compras));
                }));
    }

    /**
     * La compra de cada pendiente con 2 cuotas o mas (FIN-266), por id y en el orden recibido: el plan lo calcula
     * PlanDeCompra con la tarjeta y su moneda activa, que ya cargo y exigio {@code aprobacion}, y la zona del usuario.
     * Sin ninguno no se consulta nada.
     */
    private Mono<Map<UUID, PendingInstallmentPurchase>> comprasDe(UUID userId, List<Transaction> pendientes,
            AprobacionDePendientes aprobacion) {
        List<Transaction> conCuotas = pendientes.stream().filter(AprobacionDePendientes::conCuotas).toList();
        if (conCuotas.isEmpty()) {
            return Mono.just(Map.of());
        }
        return ZonaDelUsuario.de(usuarios, userId)
                .map(zona -> {
                    Instant ahora = clock.instant();
                    Map<UUID, PendingInstallmentPurchase> compras = new LinkedHashMap<>();
                    for (Transaction p : conCuotas) {
                        Account tarjeta = aprobacion.cuenta(p.accountId());
                        compras.put(p.id(), PlanDeCompra.desdePendiente(p, tarjeta,
                                aprobacion.moneda(tarjeta.currencyCode()), zona, ahora));
                    }
                    return compras;
                });
    }

    /** Lo que la respuesta muestra de un pendiente aprobado: la cuota 1 si se convirtio en una compra. */
    private static Transaction confirmadoComo(Transaction pendiente, Map<UUID, PendingInstallmentPurchase> compras) {
        PendingInstallmentPurchase compra = compras.get(pendiente.id());
        return compra == null ? AprobacionDePendientes.confirmado(pendiente) : compra.cuotaUno();
    }

    /** Cambiar la cuenta o la categoria de un pendiente que ya las tiene sigue siendo un PATCH. */
    private static void sinEleccion(ApprovalChoice eleccion) {
        List<DomainError> errores = new ArrayList<>();
        if (eleccion.accountId() != null) {
            errores.add(ReferenciasDelUsuario.detalle("error.movimiento.pendiente-con-cuenta", "accountId"));
        }
        if (eleccion.categoryId() != null) {
            errores.add(ReferenciasDelUsuario.detalle("error.movimiento.pendiente-con-categoria",
                    "categoryId"));
        }
        rechazarSiHay(errores);
    }

    /**
     * Las referencias se validan como en el alta (400) y el saldo como en toda aprobacion (409), sobre el monto ya
     * convertido a la moneda de la cuenta con la tasa de la fecha del pendiente (design.md de FIN-66, decision 6).
     * Si es la parte de un gasto compartido, aprobarla es pagarla. La categoria es obligatoria solo si el pendiente no
     * la trae (FIN-155); con la que trae, y sin otra elegida, se valida igual que una elegida: si ya no esta viva es un
     * error de categoryId.
     */
    private Mono<Transaction> conLaEleccion(UUID userId, Transaction pendiente, ApprovalChoice eleccion) {
        List<DomainError> faltan = new ArrayList<>();
        if (vacio(eleccion.accountId())) {
            faltan.add(ReferenciasDelUsuario.detalle("error.movimiento.aprobar-sin-cuenta",
                    "accountId"));
        }
        if (pendiente.categoryId() == null && vacio(eleccion.categoryId())) {
            faltan.add(ReferenciasDelUsuario.detalle(
                    "error.movimiento.aprobar-sin-categoria", "categoryId"));
        }
        rechazarSiHay(faltan);
        Instant ahora = clock.instant();
        return Mono.zip(ReferenciasDelUsuario.de(userId, cuentasDelUsuario, categoriasDelUsuario),
                        monedas.findActive().collectMap(Currency::code))
                .flatMap(t -> convertido(con(pendiente, eleccion, t.getT1()), t.getT2())
                        .map(AprobacionDePendientes::confirmado))
                .flatMap(confirmado -> tasaDeHoy(confirmado)
                        .then(Mono.defer(() -> transaccion.transactional(Flux.defer(() -> cuentas
                                        .findActiveByIdsAndUserForUpdate(List.of(confirmado.accountId()), userId))
                                .collectMap(Account::id)
                                .doOnNext(bloqueadas -> {
                                    if (!bloqueadas.containsKey(confirmado.accountId())) {
                                        rechazarSiHay(List.of(ReferenciasDelUsuario.detalle(
                                                "error.cuenta.no-existe", "accountId")));
                                    }
                                    new SaldoNoNegativo(bloqueadas)
                                            .exigir(SaldoNoNegativo.efecto(confirmado, ahora), "amount");
                                })
                                .then(Mono.defer(() -> escribir(userId, pendiente, confirmado, ahora)))
                                .flatMap(PendingApprovalUseCase::exigirEscritura)
                                .thenReturn(confirmado)))));
    }

    /**
     * El pendiente con la cuenta elegida y la categoria elegida o, sin otra, la que trae, todavia en su moneda: el
     * borrador dice si falta convertir.
     */
    private static Borrador con(Transaction p, ApprovalChoice eleccion, ReferenciasDelUsuario referencias) {
        List<DomainError> errores = new ArrayList<>();
        UUID cuenta = referencias.cuentaPropia(eleccion.accountId(), "accountId", false, errores);
        String elegida = vacio(eleccion.categoryId()) ? p.categoryId().toString() : eleccion.categoryId();
        UUID categoria = referencias.categoria(elegida, p.type(), "categoryId", errores);
        rechazarSiHay(errores);
        String moneda = referencias.moneda(cuenta);
        Transaction conCuenta = new Transaction(p.id(), p.userId(), p.type(), cuenta, null, categoria, p.amount(),
                moneda, p.description(), p.notes(), p.occurredAt(), p.status(), p.origin(), p.recurrenceId(),
                p.installment(), null, null, p.groupId(), p.sharedByUserId(), p.shareId(),
                p.plannedInstallmentCount());
        return new Borrador(conCuenta, moneda.equals(p.currencyCode()) ? null : p.currencyCode(), null, List.of(),
                false);
    }

    private Mono<Transaction> convertido(Borrador borrador, Map<String, Currency> activas) {
        return new ConversorDeMontos(tasas, activas, clock.getZone()).convertir(borrador);
    }

    /** El equivalente en USD lo congela la base al escribir, con la ultima tasa guardada (FA-122). */
    private Mono<Void> tasaDeHoy(Transaction confirmado) {
        return LocalDate.ofInstant(confirmado.occurredAt(), clock.getZone()).isBefore(LocalDate.now(clock))
                ? Mono.empty()
                : tasas.refreshToday(Set.of(confirmado.currencyCode()));
    }

    private Mono<Boolean> escribir(UUID userId, Transaction pendiente, Transaction confirmado, Instant ahora) {
        if (pendiente.shareId() == null || pendiente.type() != TransactionType.EXPENSE) {
            return repositorio.confirmWith(confirmado);
        }
        Transaction ingreso = new Transaction(UuidV7.from(ahora), pendiente.sharedByUserId(), TransactionType.INCOME,
                null, null, null, pendiente.amount(), pendiente.currencyCode(), pendiente.description(), null, ahora,
                TransactionStatus.PENDING, pendiente.origin(), null, null, null, null, UuidV7.from(ahora), userId,
                pendiente.shareId(), null);
        return repositorio.payShare(confirmado, ingreso);
    }

    private static boolean vacio(String valor) {
        return valor == null || valor.isBlank();
    }

    private static void rechazarSiHay(List<DomainError> errores) {
        if (!errores.isEmpty()) {
            throw new DomainException(ErrorCategory.INVALID_INPUT, errores);
        }
    }

    /** Rechazar es borrar: un pendiente no movio saldos, asi que no hay nada que revertir. */
    @Override
    public Mono<Void> reject(UUID userId, UUID transactionId) {
        return pendienteDelUsuario(transactionId, userId)
                .flatMap(pendiente -> accesoSiEsCompartido(userId, pendiente))
                .flatMap(pendiente -> repositorio.deletePending(transactionId, userId))
                .flatMap(PendingApprovalUseCase::exigirEscritura);
    }

    /**
     * Todo o nada (FIN-68). Lo que no es del usuario (no existe, ya se rechazo o es ajeno) sale primero, solo, como en
     * el rechazo individual, que busca antes de mirar el estado; si no hay, los confirmados. Rechazar es borrar, con
     * el mismo arrastre de partes que el individual.
     */
    @Override
    public Mono<Void> rejectBatch(UUID userId, List<UUID> ids) {
        return repositorio.findByIdsAndUser(ids, userId)
                .collectMap(Transaction::id)
                .flatMap(suyos -> {
                    List<DomainError> ausentes = erroresPorIndice(ids, i -> !suyos.containsKey(ids.get(i)),
                            ErrorCodes.NOT_FOUND, "error.movimiento.no-existe");
                    if (!ausentes.isEmpty()) {
                        return Mono.error(new DomainException(ErrorCategory.NOT_FOUND, ausentes));
                    }
                    List<DomainError> confirmados = erroresPorIndice(ids, i -> confirmado(suyos, ids.get(i)),
                            ErrorCodes.INVALID_STATE, "error.movimiento.ya-confirmado");
                    if (!confirmados.isEmpty()) {
                        return Mono.error(new DomainException(ErrorCategory.CONFLICT, confirmados));
                    }
                    return conAccesoSiHayCompartidos(userId, ids, suyos)
                            .then(Mono.defer(() -> repositorio.deleteAllPending(ids, userId)));
                })
                .flatMap(borrados -> borrados ? Mono.<Void>empty() : Mono.error(loteCambiado()));
    }

    /**
     * No es todo o nada (FIN-139). Se valida como aprobar uno, sin lanzar, con el saldo acumulado en el orden de ids
     * (AprobacionDePendientes.enOrden), y se confirma en una sola sentencia lo que siga pendiente. El que esa sentencia
     * no confirma lo resolvio otro request en medio: el mismo 404 que da esa carrera al aprobar uno.
     */
    @Override
    public Mono<PendingBatchApproval> approveBatch(UUID userId, List<UUID> ids) {
        return repositorio.findByIdsAndUser(ids, userId)
                .collectMap(Transaction::id)
                .flatMap(suyos -> {
                    List<Transaction> pendientes = ids.stream().map(suyos::get)
                            .filter(t -> t != null && t.status() == TransactionStatus.PENDING)
                            .toList();
                    return rechazadosPorPlan(userId, pendientes).flatMap(porPlan -> {
                        List<Transaction> aprobables = pendientes.stream()
                                .filter(t -> !porPlan.containsKey(t.id()))
                                .toList();
                        return aprobarEnTransaccion(userId, pendientes, aprobables, porPlan)
                                .flatMap(lote -> {
                                    Set<UUID> confirmados = new HashSet<>(lote.normalesConfirmados());
                                    Map<UUID, List<DomainError>> fallidos = new HashMap<>();
                                    return confirmarCompras(lote.compras(), userId, confirmados, fallidos)
                                            .then(Mono.fromSupplier(() -> resultadoDelLote(ids, suyos,
                                                    unir(lote.fallidos(), fallidos), confirmados, lote.compras())));
                                });
                    });
                });
    }

    /**
     * Los compartidos del lote de un usuario FREE, cada uno con el rechazo por plan: no entran en la cuenta del saldo
     * de los que siguen (FIN-170). Sin compartidos no se consulta el plan.
     */
    private Mono<Map<UUID, List<DomainError>>> rechazadosPorPlan(UUID userId, List<Transaction> pendientes) {
        List<Transaction> compartidos = pendientes.stream().filter(Transaction::pendingShared).toList();
        if (compartidos.isEmpty()) {
            return Mono.just(Map.of());
        }
        return planes.effective(userId).map(plan -> {
            Map<UUID, List<DomainError>> rechazados = new HashMap<>();
            if (!plan.daAccesoTotal()) {
                compartidos.forEach(t -> rechazados.put(t.id(), List.of(AccesoTotal.detalle("plan"))));
            }
            return rechazados;
        });
    }

    private static Map<UUID, List<DomainError>> unir(Map<UUID, List<DomainError>> porPlan,
            Map<UUID, List<DomainError>> porSaldo) {
        Map<UUID, List<DomainError>> todos = new HashMap<>(porPlan);
        todos.putAll(porSaldo);
        return todos;
    }

    /** Resultado de la transaccion de lote antes de confirmar compras en cuotas (que hacen fallback aparte). */
    private record LoteAprobado(Map<UUID, List<DomainError>> fallidos, Set<UUID> normalesConfirmados,
            Map<UUID, PendingInstallmentPurchase> compras) {
    }

    /**
     * Bloqueo de cuentas, validacion en orden y confirmacion de los movimientos sin cuotas dentro de una sola
     * transaccion; confirmarCompras corre tras el commit para que sus rollbacks parciales no la aborten.
     */
    private Mono<LoteAprobado> aprobarEnTransaccion(UUID userId, List<Transaction> pendientes,
            List<Transaction> aprobables, Map<UUID, List<DomainError>> porPlan) {
        return transaccion.transactional(AprobacionDePendientes
                .de(aprobables, userId, cuentas, categorias, monedas, clock.instant())
                .flatMap(aprobacion -> {
                    Map<UUID, List<DomainError>> fallidos = unir(porPlan, aprobacion.enOrden(aprobables));
                    List<Transaction> sinFallo = pendientes.stream()
                            .filter(t -> !fallidos.containsKey(t.id()))
                            .toList();
                    return comprasDe(userId, sinFallo, aprobacion)
                            .flatMap(compras -> confirmarNormales(sinFallo, compras, userId)
                                    .map(normales -> new LoteAprobado(fallidos, normales, compras)));
                }));
    }

    private Mono<Set<UUID>> confirmarNormales(List<Transaction> aprobables,
            Map<UUID, PendingInstallmentPurchase> compras, UUID userId) {
        List<UUID> normales = aprobables.stream().map(Transaction::id)
                .filter(id -> !compras.containsKey(id))
                .toList();
        return normales.isEmpty()
                ? Mono.just(Set.of())
                : repositorio.confirmPendingIn(normales, userId).collect(Collectors.toSet());
    }

    private Mono<Void> confirmarCompras(Map<UUID, PendingInstallmentPurchase> compras, UUID userId,
            Set<UUID> ids, Map<UUID, List<DomainError>> fallidos) {
        if (compras.isEmpty()) {
            return Mono.empty();
        }
        if (compras.size() == 1) {
            Map.Entry<UUID, PendingInstallmentPurchase> unica = compras.entrySet().iterator().next();
            return confirmarUnaCompra(unica.getKey(), unica.getValue(), userId, ids, fallidos);
        }
        return repositorio.confirmAll(List.of(), List.copyOf(compras.values()), userId)
                .flatMap(escrito -> {
                    if (escrito) {
                        ids.addAll(compras.keySet());
                        return Mono.empty();
                    }
                    return confirmarComprasUnaAUna(compras, userId, ids, fallidos);
                })
                .onErrorResume(DomainException.class, e -> confirmarComprasUnaAUna(compras, userId, ids, fallidos));
    }

    private Mono<Void> confirmarComprasUnaAUna(Map<UUID, PendingInstallmentPurchase> compras, UUID userId,
            Set<UUID> ids, Map<UUID, List<DomainError>> fallidos) {
        return Flux.fromIterable(compras.entrySet())
                .concatMap(compra -> confirmarUnaCompra(compra.getKey(), compra.getValue(), userId, ids, fallidos))
                .then();
    }

    private Mono<Void> confirmarUnaCompra(UUID id, PendingInstallmentPurchase compra, UUID userId,
            Set<UUID> ids, Map<UUID, List<DomainError>> fallidos) {
        return repositorio.confirmAll(List.of(), List.of(compra), userId)
                .doOnNext(escrito -> {
                    if (escrito) {
                        ids.add(id);
                    }
                })
                .onErrorResume(DomainException.class, e -> {
                    fallidos.put(id, e.getErrors());
                    return Mono.empty();
                })
                .then();
    }

    private static PendingBatchApproval resultadoDelLote(List<UUID> ids, Map<UUID, Transaction> suyos,
            Map<UUID, List<DomainError>> fallidos, Set<UUID> confirmados,
            Map<UUID, PendingInstallmentPurchase> compras) {
        List<Transaction> aprobados = new ArrayList<>();
        List<FailedApproval> noAprobados = new ArrayList<>();
        for (UUID id : ids) {
            Transaction t = suyos.get(id);
            if (confirmados.contains(id)) {
                aprobados.add(confirmadoComo(t, compras));
            } else if (t == null) {
                noAprobados.add(new FailedApproval(id, List.of(noExiste())));
            } else if (t.status() != TransactionStatus.PENDING) {
                noAprobados.add(new FailedApproval(id, List.of(yaConfirmado())));
            } else {
                noAprobados.add(new FailedApproval(id, fallidos.getOrDefault(id, List.of(noExiste()))));
            }
        }
        return new PendingBatchApproval(List.copyOf(aprobados), List.copyOf(noAprobados));
    }

    private static boolean confirmado(Map<UUID, Transaction> suyos, UUID id) {
        return suyos.get(id).status() != TransactionStatus.PENDING;
    }

    private static List<DomainError> erroresPorIndice(List<UUID> ids, IntPredicate falla, ErrorCodes codigo,
            String clave) {
        return IntStream.range(0, ids.size())
                .filter(falla)
                .mapToObj(i -> DomainError.of(codigo.getCode(), clave, "ids[" + i + "]"))
                .toList();
    }

    /** La escritura condicionada borro menos: otro request aprobo o rechazo alguno en medio. */
    private static DomainException loteCambiado() {
        return new DomainException(ErrorCategory.NOT_FOUND, List.of(DomainError.of(ErrorCodes.NOT_FOUND.getCode(),
                "error.movimiento.lote-cambiado", "ids")));
    }

    /**
     * Todo o nada (FIN-58): se validan juntos y se confirman en una sola transaccion. Lo aprobado o rechazado uno a
     * uno ya no esta entre los pendientes y no se toca.
     */
    @Override
    public Flux<Transaction> approveGroup(UUID userId, UUID groupId) {
        return transaccion.transactional(pendientesDelGrupo(groupId, userId)
                .flatMap(pendientes -> accesoSiHayCompartidos(userId, pendientes))
                .flatMapMany(pendientes -> AprobacionDePendientes.de(pendientes, userId, cuentas, categorias, monedas,
                                clock.instant())
                        .doOnNext(aprobacion -> aprobacion.exigirGrupo(pendientes))
                        .flatMap(aprobacion -> comprasDe(userId, pendientes, aprobacion))
                        .flatMapMany(compras -> repositorio.confirmAll(
                                        pendientes.stream().map(Transaction::id)
                                                .filter(id -> !compras.containsKey(id)).toList(),
                                        List.copyOf(compras.values()), userId)
                                .flatMap(escrito -> escrito ? Mono.empty() : Mono.error(grupoNoEncontrado()))
                                .thenMany(Flux.fromIterable(pendientes)
                                        .map(t -> confirmadoComo(t, compras))))));
    }

    /** Descartar es borrar, como rechazar uno: un pendiente no movio saldos (FIN-58). */
    @Override
    public Mono<Void> rejectGroup(UUID userId, UUID groupId) {
        return pendientesDelGrupo(groupId, userId)
                .flatMap(pendientes -> accesoSiHayCompartidos(userId, pendientes))
                .flatMap(pendientes -> repositorio.deletePendingIn(
                        pendientes.stream().map(Transaction::id).toList(), userId))
                .flatMap(borrados -> borrados > 0 ? Mono.<Void>empty() : Mono.error(grupoNoEncontrado()));
    }

    // ---- La lectura que aprobar y rechazar comparten antes de escribir: el 404 y el 409 ------------------------

    /** El movimiento si es un pendiente del usuario; si no, el error que corresponde. */
    private Mono<Transaction> pendienteDelUsuario(UUID transactionId, UUID userId) {
        return repositorio.findByIdAndUser(transactionId, userId)
                .switchIfEmpty(Mono.error(PendingApprovalUseCase::noEncontrado))
                .flatMap(t -> t.status() == TransactionStatus.PENDING
                        ? Mono.just(t)
                        : Mono.error(movimientoYaConfirmado()));
    }

    /** Un pendiente compartido solo lo atiende quien tiene acceso total (FIN-170); uno propio no pide el plan. */
    private Mono<Transaction> accesoSiEsCompartido(UUID userId, Transaction pendiente) {
        return pendiente.pendingShared()
                ? AccesoTotal.exigir(planes, userId).thenReturn(pendiente)
                : Mono.just(pendiente);
    }

    private Mono<List<Transaction>> accesoSiHayCompartidos(UUID userId, List<Transaction> pendientes) {
        return pendientes.stream().anyMatch(Transaction::pendingShared)
                ? AccesoTotal.exigir(planes, userId).thenReturn(pendientes)
                : Mono.just(pendientes);
    }

    /**
     * En FREE el lote con compartidos es un 403 con un error por cada uno, sobre su ids[i] (FIN-170). Va despues del
     * 404 y del 409 del lote, que se deciden sin mirar el plan.
     */
    private Mono<Void> conAccesoSiHayCompartidos(UUID userId, List<UUID> ids, Map<UUID, Transaction> suyos) {
        List<DomainError> compartidos = IntStream.range(0, ids.size())
                .filter(i -> suyos.get(ids.get(i)).pendingShared())
                .mapToObj(i -> AccesoTotal.detalle("ids[" + i + "]"))
                .toList();
        if (compartidos.isEmpty()) {
            return Mono.empty();
        }
        return planes.effective(userId)
                .filter(plan -> !plan.daAccesoTotal())
                .flatMap(plan -> Mono.<Void>error(new DomainException(ErrorCategory.FORBIDDEN, compartidos)));
    }

    /** La escritura condicionada no afecto filas: otro request lo aprobo o lo borro en medio. */
    private static Mono<Void> exigirEscritura(boolean escrito) {
        return escrito ? Mono.empty() : Mono.error(noEncontrado());
    }

    /** Inexistente y ajeno dan lo mismo: distinguirlos confirmaria que el id existe para otro usuario. */
    private static DomainException noEncontrado() {
        return new DomainException(ErrorCategory.NOT_FOUND, List.of(noExiste()));
    }

    private static DomainError noExiste() {
        return DomainError.of(ErrorCodes.NOT_FOUND.getCode(), "error.movimiento.no-existe", "id");
    }

    private static DomainException movimientoYaConfirmado() {
        return new DomainException(ErrorCategory.CONFLICT, List.of(yaConfirmado()));
    }

    private static DomainError yaConfirmado() {
        return DomainError.of(ErrorCodes.INVALID_STATE.getCode(), "error.movimiento.ya-confirmado", "status");
    }

    // ---- La lectura que confirmar y descartar un grupo comparten antes de escribir (FIN-58) ---------------------

    /**
     * Lo que sigue pendiente del grupo, en el orden en que entro. Sin movimientos del usuario en el grupo (no existe,
     * es de otro o ya se descarto) es 404; con movimientos pero ninguno pendiente, ya se confirmo: 409.
     */
    private Mono<List<Transaction>> pendientesDelGrupo(UUID groupId, UUID userId) {
        return repositorio.findByGroup(groupId, userId).collectList()
                .flatMap(grupo -> {
                    if (grupo.isEmpty()) {
                        return Mono.error(grupoNoEncontrado());
                    }
                    List<Transaction> pendientes = grupo.stream()
                            .filter(t -> t.status() == TransactionStatus.PENDING).toList();
                    return pendientes.isEmpty() ? Mono.error(grupoYaConfirmado()) : Mono.just(pendientes);
                });
    }

    private static DomainException grupoNoEncontrado() {
        return new DomainException(ErrorCategory.NOT_FOUND, List.of(
                DomainError.of(ErrorCodes.NOT_FOUND.getCode(), "error.movimiento.grupo-no-existe", "groupId")));
    }

    private static DomainException grupoYaConfirmado() {
        return new DomainException(ErrorCategory.CONFLICT, List.of(DomainError.of(
                ErrorCodes.INVALID_STATE.getCode(), "error.movimiento.grupo-confirmado", "status")));
    }
}
