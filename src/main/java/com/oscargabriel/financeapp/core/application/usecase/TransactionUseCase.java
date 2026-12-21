package com.oscargabriel.financeapp.core.application.usecase;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import lombok.AllArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.reactive.TransactionalOperator;

import com.oscargabriel.financeapp.compartido.domain.exceptions.DomainException;
import com.oscargabriel.financeapp.compartido.domain.exceptions.ErrorCategory;
import com.oscargabriel.financeapp.compartido.domain.exceptions.ErrorCodes;
import com.oscargabriel.financeapp.compartido.domain.exceptions.DomainError;
import com.oscargabriel.financeapp.core.domain.model.Account;
import com.oscargabriel.financeapp.core.domain.model.CreateTransactionCommand;
import com.oscargabriel.financeapp.core.domain.model.Currency;
import com.oscargabriel.financeapp.core.domain.model.Transaction;
import com.oscargabriel.financeapp.core.domain.model.TransactionOrigin;
import com.oscargabriel.financeapp.core.domain.model.TransactionStatus;
import com.oscargabriel.financeapp.core.domain.model.TransactionType;
import com.oscargabriel.financeapp.core.domain.model.UpdateTransactionCommand;
import com.oscargabriel.financeapp.core.domain.port.in.CreateTransactionsPort;
import com.oscargabriel.financeapp.core.domain.port.in.ResolvePlanPort;
import com.oscargabriel.financeapp.core.domain.port.in.TransactionPort;
import com.oscargabriel.financeapp.core.domain.port.out.AccountQueryPort;
import com.oscargabriel.financeapp.core.domain.port.out.AccountRepositoryPort;
import com.oscargabriel.financeapp.core.domain.port.out.CategoryQueryPort;
import com.oscargabriel.financeapp.core.domain.port.out.CurrencyQueryPort;
import com.oscargabriel.financeapp.core.domain.port.out.TransactionRepositoryPort;
import com.oscargabriel.financeapp.core.domain.port.out.UserRepositoryPort;

import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

@Service
@AllArgsConstructor
public class TransactionUseCase implements TransactionPort {

    private final TransactionRepositoryPort repositorio;
    private final AccountQueryPort cuentasDelUsuario;
    private final CategoryQueryPort categoriasDelUsuario;
    private final CreateTransactionsPort alta;
    private final ResolvePlanPort planes;
    private final CurrencyQueryPort monedas;
    private final UserRepositoryPort usuarios;
    private final AccountRepositoryPort cuentas;
    private final TransactionalOperator transaccion;
    private final Clock clock;

    /** El alta sigue en su caso de uso porque el asistente tambien registra por ahi (design.md de FIN-131). */
    @Override
    public Flux<Transaction> create(UUID userId, TransactionOrigin origen, TransactionStatus estado,
            List<CreateTransactionCommand> lote) {
        return alta.create(userId, origen, estado, lote);
    }

    /**
     * El formato de cada campo ya lo valido UpdateTransactionRequest. Aqui se aplica el parche sobre
     * lo guardado y se validan las reglas que dependen del tipo resultante y de las referencias del
     * usuario. El UPDATE vuelve a filtrar por usuario: si la fila desaparecio entre la lectura y la
     * escritura, tambien es 404.
     *
     * Despues de los 400, el saldo (FA-133): lo que el movimiento resultante le hace a cada cuenta, menos lo que le
     * hacia el guardado. Cubre cambiar cuenta, tipo, monto, destino y fecha sin casos aparte.
     */
    @Override
    public Mono<Transaction> update(UUID userId, UUID transactionId, UpdateTransactionCommand parche) {
        return transaccion.transactional(repositorio.findByIdAndUserForUpdate(transactionId, userId)
                .switchIfEmpty(Mono.error(TransactionUseCase::noEncontrado))
                .flatMap(TransactionUseCase::noCompartido)
                .flatMap(guardado -> sinPartesPendientes(guardado, parche))
                .flatMap(guardado -> Mono.zip(Mono.just(guardado),
                        ReferenciasDelUsuario.de(userId, cuentasDelUsuario, categoriasDelUsuario),
                        paraLasCuotas(guardado, parche, userId)))
                .flatMap(guardadoYReferencias -> {
                    Transaction guardado = guardadoYReferencias.getT1();
                    ReferenciasDelUsuario referencias = guardadoYReferencias.getT2();
                    Instant ahora = clock.instant();
                    Transaction modificado = new ParcheDeMovimiento(referencias, guardadoYReferencias.getT3(), ahora)
                            .aplicar(guardado, parche);
                    Map<UUID, BigDecimal> diferencia = SaldoNoNegativo.diferencia(
                            SaldoNoNegativo.efecto(modificado, ahora),
                            SaldoNoNegativo.efecto(guardado, ahora));
                    return validarSaldo(userId, cuentasConfirmadas(guardado, modificado), diferencia, "amount")
                            .then(Mono.defer(() -> repositorio.update(modificado)))
                            .flatMap(actualizado -> actualizado
                                    ? Mono.just(modificado)
                                    : Mono.error(noEncontrado()));
                }));
    }

    /**
     * El catalogo de monedas (la unidad minima sale de ahi) y la zona del usuario (el dia de «hoy») solo se leen si el
     * pendiente queda con 2 cuotas o mas.
     */
    private Mono<DatosDeCuotas> paraLasCuotas(Transaction guardado, UpdateTransactionCommand parche, UUID userId) {
        return ParcheDeMovimiento.cuotasDelResultado(guardado, parche) >= 2
                ? Mono.zip(monedas.findActive().collectMap(Currency::code), ZonaDelUsuario.de(usuarios, userId))
                        .map(t -> new DatosDeCuotas(t.getT1(), t.getT2()))
                : Mono.just(DatosDeCuotas.NINGUNOS);
    }

    private record DatosDeCuotas(Map<String, Currency> monedasActivas, ZoneId zona) {

        static final DatosDeCuotas NINGUNOS = new DatosDeCuotas(Map.of(), null);
    }

    /**
     * Mientras el gasto tenga partes pendientes, su monto y su tipo no cambian (FIN-66): son lo que las otras personas
     * deben. Solo se consulta si el parche los cambia.
     */
    private Mono<Transaction> sinPartesPendientes(Transaction guardado, UpdateTransactionCommand parche) {
        List<DomainError> errores = new ArrayList<>();
        if (parche.amount() != null && parche.amount().compareTo(guardado.amount()) != 0) {
            errores.add(bloqueado("error.movimiento.monto-con-partes", "amount"));
        }
        if (parche.type() != null && TransactionType.valueOf(parche.type().trim().toUpperCase()) != guardado.type()) {
            errores.add(bloqueado("error.movimiento.tipo-con-partes", "type"));
        }
        return errores.isEmpty()
                ? Mono.just(guardado)
                : repositorio.hasPendingShares(guardado.id()).flatMap(conPendientes -> conPendientes
                        ? Mono.error(new DomainException(ErrorCategory.CONFLICT, errores))
                        : Mono.just(guardado));
    }

    private static DomainError bloqueado(String clave, String campo) {
        return DomainError.of(ErrorCodes.INVALID_STATE.getCode(), clave, campo);
    }

    /**
     * Lee el movimiento para validar el saldo (FA-133): borrar un ingreso o una transferencia ya gastados no puede dejar
     * una cuenta en negativo. El error va en id, el de la ruta, porque el borrado no tiene cuerpo. El DELETE sigue
     * filtrando por usuario: si la fila desaparecio entre la lectura y la escritura, tambien es 404.
     */
    @Override
    public Mono<Void> delete(UUID userId, UUID transactionId) {
        return transaccion.transactional(repositorio.findByIdAndUserForUpdate(transactionId, userId)
                .switchIfEmpty(Mono.error(TransactionUseCase::noEncontrado))
                .flatMap(TransactionUseCase::noCompartido)
                .flatMap(guardado -> validarSaldo(userId,
                        cuentasConfirmadas(guardado),
                        SaldoNoNegativo.diferencia(Map.of(), SaldoNoNegativo.efecto(guardado, clock.instant())),
                        "id"))
                .then(Mono.defer(() -> repositorio.deleteByIdAndUser(transactionId, userId)))
                .flatMap(borrado -> borrado
                        ? Mono.<Void>empty()
                        : Mono.error(noEncontrado())));
    }

    private static Set<UUID> cuentasConfirmadas(Transaction... movimientos) {
        return Stream.of(movimientos)
                .filter(t -> t.status() == TransactionStatus.CONFIRMED)
                .flatMap(t -> Stream.of(t.accountId(), t.destinationAccountId()))
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());
    }

    private Mono<Void> validarSaldo(UUID userId, Set<UUID> aBloquear, Map<UUID, BigDecimal> diferencia, String campo) {
        if (aBloquear.isEmpty()) {
            return Mono.empty();
        }
        return cuentas.findActiveByIdsAndUserForUpdate(aBloquear, userId)
                .collectMap(Account::id)
                .doOnNext(bloqueadas -> {
                    if (!diferencia.isEmpty()) {
                        new SaldoNoNegativo(bloqueadas).exigir(diferencia, campo);
                    }
                })
                .then();
    }

    /**
     * El correo se normaliza como en el registro, que es como se guarda (FIN-68). Lo compartido es del acceso total
     * (FIN-170): en FREE la lista deja fuera los pendientes compartidos, con o sin filtro, y no los borra. El plan se
     * consulta solo si hay alguno.
     */
    @Override
    public Flux<Transaction> pending(UUID userId, Optional<String> sharedBy) {
        return sharedBy
                .map(correo -> repositorio.findPendingSharedBy(userId, correo.trim().toLowerCase()))
                .orElseGet(() -> repositorio.findPendingByUser(userId))
                .collectList()
                .flatMapMany(lista -> lista.stream().noneMatch(Transaction::pendingShared)
                        ? Flux.fromIterable(lista)
                        : planes.effective(userId).flatMapMany(plan -> !plan.daAccesoTotal()
                                ? Flux.fromIterable(lista).filter(t -> !t.pendingShared())
                                : Flux.fromIterable(lista)));
    }

    /** Lo que otra persona compartio con el usuario solo se aprueba o se rechaza (FIN-66). */
    private static Mono<Transaction> noCompartido(Transaction t) {
        return t.pendingShared()
                ? Mono.error(new DomainException(ErrorCategory.CONFLICT, List.of(DomainError.of(
                        ErrorCodes.INVALID_STATE.getCode(),
                        "error.movimiento.compartido-solo-aprobar-o-rechazar", "status"))))
                : Mono.just(t);
    }

    /** Inexistente y ajeno dan lo mismo: distinguirlos confirmaria que el id existe para otro usuario. */
    private static DomainException noEncontrado() {
        return new DomainException(ErrorCategory.NOT_FOUND, List.of(noExiste()));
    }

    private static DomainError noExiste() {
        return DomainError.of(ErrorCodes.NOT_FOUND.getCode(), "error.movimiento.no-existe", "id");
    }

    /** Aplica un parche sobre un movimiento guardado y acumula todos sus errores antes de lanzar. */
    private static final class ParcheDeMovimiento {

        private static final String CUOTAS = "plannedInstallmentCount";

        private final ReferenciasDelUsuario referencias;
        private final DatosDeCuotas datosDeCuotas;
        private final Instant ahora;
        private final List<DomainError> errores = new ArrayList<>();

        ParcheDeMovimiento(ReferenciasDelUsuario referencias, DatosDeCuotas datosDeCuotas, Instant ahora) {
            this.referencias = referencias;
            this.datosDeCuotas = datosDeCuotas;
            this.ahora = ahora;
        }

        /** Las cuotas con que queda el movimiento: las del parche si vienen, si no las que tenia. 1 es una sola. */
        static int cuotasDelResultado(Transaction guardado, UpdateTransactionCommand parche) {
            Integer cuotas = parche.plannedInstallmentCount() == null
                    ? guardado.plannedInstallmentCount()
                    : parche.plannedInstallmentCount();
            return cuotas == null ? 1 : cuotas;
        }

        Transaction aplicar(Transaction guardado, UpdateTransactionCommand parche) {
            TransactionType tipo = parche.type() == null
                    ? guardado.type()
                    : TransactionType.valueOf(parche.type().trim().toUpperCase());
            UUID cuenta = parche.accountId() == null
                    ? guardado.accountId()
                    : referencias.cuentaPropia(parche.accountId(), "accountId", false, errores);

            UUID destino;
            UUID categoria;
            if (tipo == TransactionType.TRANSFER) {
                destino = destino(guardado, parche, cuenta);
                categoria = null;
                if (parche.categoryId() != null) {
                    errores.add(ReferenciasDelUsuario.detalle("error.movimiento.transferencia-sin-categoria", "categoryId"));
                }
            } else {
                destino = null;
                categoria = categoria(guardado, parche, tipo);
                if (parche.destinationAccountId() != null) {
                    errores.add(ReferenciasDelUsuario.detalle("error.movimiento.destino-solo-transferencia",
                            "destinationAccountId"));
                }
            }

            if (parche.accountId() != null && cuenta != null
                    && !referencias.moneda(cuenta).equals(guardado.currencyCode())) {
                errores.add(ReferenciasDelUsuario.detalle("error.movimiento.cuenta-en-moneda", "accountId",
                        guardado.currencyCode()));
            }
            BigDecimal montoDestino = montoDestino(guardado, parche, tipo, destino);
            BigDecimal monto = parche.amount() == null ? guardado.amount() : parche.amount();
            Instant fecha = parche.occurredAt() == null
                    ? guardado.occurredAt()
                    : OffsetDateTime.parse(parche.occurredAt().trim()).toInstant();
            int cuotas = cuotasDelResultado(guardado, parche);
            if (cuotas >= 2) {
                validarCuotas(cuotas, guardado, tipo, cuenta, monto, fecha);
            }

            if (!errores.isEmpty()) {
                throw new DomainException(ErrorCategory.INVALID_INPUT, errores);
            }
            return new Transaction(guardado.id(), guardado.userId(), tipo, cuenta, destino, categoria,
                    monto, guardado.currencyCode(),
                    parche.description() == null ? guardado.description() : parche.description().trim(),
                    guardado.notes(), fecha,
                    guardado.status(), guardado.origin(), guardado.recurrenceId(), guardado.installment(), montoDestino, guardado.original(), guardado.groupId(), guardado.sharedByUserId(), guardado.shareId(),
                    cuotas >= 2 ? cuotas : null);
        }

        /**
         * Las reglas de las cuotas sobre el movimiento que resulta del parche (FIN-266): solo un gasto pendiente en una
         * tarjeta con corte y pago, que no sea de fecha futura y cuyo monto alcance para una unidad minima por cuota.
         */
        private void validarCuotas(int cuotas, Transaction guardado, TransactionType tipo, UUID cuenta,
                BigDecimal monto, Instant fecha) {
            if (guardado.status() != TransactionStatus.PENDING || tipo != TransactionType.EXPENSE) {
                errores.add(ReferenciasDelUsuario.detalle("error.cuotas-planeadas.solo-gasto-pendiente", CUOTAS));
                return;
            }
            if (cuenta != null) {
                Account tarjeta = referencias.cuenta(cuenta);
                String sinCuotas = ReferenciasDelUsuario.claveSiNoAdmiteCuotas(tarjeta);
                if (sinCuotas != null) {
                    errores.add(ReferenciasDelUsuario.detalle(sinCuotas, CUOTAS));
                }
                Currency moneda = datosDeCuotas.monedasActivas().get(tarjeta.currencyCode());
                if (moneda != null && PlanDeCompra.bajoElMinimo(monto, cuotas, moneda)) {
                    errores.add(ReferenciasDelUsuario.detalle("error.compra.monto-minimo", CUOTAS,
                            PlanDeCompra.unidadMinima(moneda).toPlainString(), moneda.code()));
                }
            }
            ZoneId zona = datosDeCuotas.zona();
            if (LocalDate.ofInstant(fecha, zona).isAfter(LocalDate.ofInstant(ahora, zona))) {
                errores.add(ReferenciasDelUsuario.detalle("error.cuotas-planeadas.fecha-futura", CUOTAS));
            }
        }

        /**
         * Lo que entra al destino solo existe en una transferencia entre monedas distintas (FA-51). Vale el del parche;
         * si no trae, el guardado, mientras el destino siga en la misma moneda. Sin ninguno, no hay como mover el
         * destino. El original de un convertido no se toca: registra lo que llego.
         */
        private BigDecimal montoDestino(Transaction guardado, UpdateTransactionCommand parche, TransactionType tipo,
                UUID destino) {
            if (tipo == TransactionType.TRANSFER && destino == null) {
                return null;
            }
            boolean entreMonedas = tipo == TransactionType.TRANSFER
                    && !referencias.moneda(destino).equals(guardado.currencyCode());
            if (!entreMonedas) {
                if (parche.destinationAmount() != null) {
                    errores.add(ReferenciasDelUsuario.detalle(
                            "error.movimiento.monto-destino-solo-transferencia-entre-monedas",
                            "destinationAmount"));
                }
                return null;
            }
            if (parche.destinationAmount() != null) {
                return parche.destinationAmount();
            }
            if (guardado.destinationAmount() != null
                    && referencias.moneda(guardado.destinationAccountId()).equals(referencias.moneda(destino))) {
                return guardado.destinationAmount();
            }
            errores.add(ReferenciasDelUsuario.detalle(
                    "error.movimiento.transferencia-sin-monto-destino",
                    "destinationAmount"));
            return null;
        }

        /** La guardada sirve si ya era transferencia; si no, el parche tiene que traerla. */
        private UUID destino(Transaction guardado, UpdateTransactionCommand parche, UUID cuenta) {
            UUID destino;
            if (parche.destinationAccountId() != null) {
                destino = referencias.cuentaPropia(parche.destinationAccountId(), "destinationAccountId",
                        true, errores);
            } else if (guardado.destinationAccountId() != null) {
                destino = guardado.destinationAccountId();
            } else {
                errores.add(ReferenciasDelUsuario.detalle("error.movimiento.destino-obligatorio", "destinationAccountId"));
                return null;
            }
            if (destino != null && destino.equals(cuenta)) {
                errores.add(ReferenciasDelUsuario.detalle("error.movimiento.destino-distinto-del-origen",
                        "destinationAccountId"));
            }
            return destino;
        }

        /**
         * La guardada se conserva sin revalidar mientras el tipo no cambie. Si cambia entre gasto e
         * ingreso, su alcance puede dejar de servir; si el movimiento era transferencia, no hay ninguna.
         */
        private UUID categoria(Transaction guardado, UpdateTransactionCommand parche, TransactionType tipo) {
            if (parche.categoryId() != null) {
                return referencias.categoria(parche.categoryId(), tipo, "categoryId", errores);
            }
            if (guardado.categoryId() == null) {
                errores.add(ReferenciasDelUsuario.detalle("error.movimiento.categoria-obligatoria",
                        "categoryId"));
                return null;
            }
            return tipo == guardado.type()
                    ? guardado.categoryId()
                    : referencias.categoria(guardado.categoryId().toString(), tipo, "categoryId", errores);
        }
    }
}
