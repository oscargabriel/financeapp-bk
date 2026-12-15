package com.oscargabriel.financeapp.core.application.usecase;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import java.util.stream.Stream;

import com.oscargabriel.financeapp.compartido.domain.exceptions.DomainException;
import com.oscargabriel.financeapp.compartido.domain.exceptions.ErrorCategory;
import com.oscargabriel.financeapp.compartido.domain.exceptions.ErrorCodes;
import com.oscargabriel.financeapp.compartido.domain.exceptions.DomainError;
import com.oscargabriel.financeapp.core.domain.model.Account;
import com.oscargabriel.financeapp.core.domain.model.Category;
import com.oscargabriel.financeapp.core.domain.model.CategoryScope;
import com.oscargabriel.financeapp.core.domain.model.Currency;
import com.oscargabriel.financeapp.core.domain.model.Transaction;
import com.oscargabriel.financeapp.core.domain.model.TransactionStatus;
import com.oscargabriel.financeapp.core.domain.model.TransactionType;
import com.oscargabriel.financeapp.core.domain.port.out.AccountRepositoryPort;
import com.oscargabriel.financeapp.core.domain.port.out.CategoryRepositoryPort;
import com.oscargabriel.financeapp.core.domain.port.out.CurrencyQueryPort;

import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/**
 * Lo que aprobar exige, uno a uno o en grupo (FIN-58): las cuentas activas, la categoria viva y del tipo, y que las
 * cuentas queden con saldo (FA-133). Los errores de estado salen solos, sin los de saldo. El trigger no mira is_active
 * ni la categoria: sin esto, aprobar moveria el saldo de una cuenta que el alta ya no acepta (FA-102).
 */
final class AprobacionDePendientes {

    private final Map<UUID, Account> cuentas;
    private final Map<UUID, Category> categorias;
    private final Map<String, Currency> monedas;
    private final Instant ahora;

    AprobacionDePendientes(Map<UUID, Account> cuentas, Map<UUID, Category> categorias,
            Map<String, Currency> monedas, Instant ahora) {
        this.cuentas = cuentas;
        this.categorias = categorias;
        this.monedas = monedas;
        this.ahora = ahora;
    }

    /**
     * Las cuentas y las categorias vivas que nombran los pendientes. Una cuenta ausente solo seria una borrada, y esas
     * ya no tienen pendientes; una categoria ausente es una borrada. Las monedas activas se leen solo si algun
     * pendiente va a convertirse en compra en cuotas (FIN-266).
     */
    static Mono<AprobacionDePendientes> de(List<Transaction> pendientes, UUID userId, AccountRepositoryPort cuentas,
            CategoryRepositoryPort categorias, CurrencyQueryPort monedas, Instant ahora) {
        Set<UUID> idsDeCuentas = pendientes.stream()
                .flatMap(t -> Stream.of(t.accountId(), t.destinationAccountId()))
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());
        Mono<Map<UUID, Account>> suyas = cuentas.findActiveByIdsAndUserForUpdate(idsDeCuentas, userId)
                .collectMap(Account::id);
        Mono<Map<UUID, Category>> vivas = Flux.fromStream(pendientes.stream()
                        .map(Transaction::categoryId).filter(Objects::nonNull).distinct())
                .concatMap(id -> categorias.findActiveByIdAndUser(id, userId))
                .collectMap(Category::id);
        Mono<Map<String, Currency>> activas = pendientes.stream().anyMatch(AprobacionDePendientes::conCuotas)
                ? monedas.findActive().collectMap(Currency::code)
                : Mono.just(Map.of());
        return Mono.zip(suyas, vivas, activas)
                .map(t -> new AprobacionDePendientes(t.getT1(), t.getT2(), t.getT3(), ahora));
    }

    void exigir(Transaction pendiente) {
        rechazarSiHay(deEstado(pendiente, ""));
        new SaldoNoNegativo(cuentas).exigir(SaldoNoNegativo.efecto(confirmado(pendiente), ahora), "amount");
    }

    /** Cada error lleva el indice del pendiente en el grupo; el saldo, sobre el efecto de todos juntos. */
    void exigirGrupo(List<Transaction> pendientes) {
        rechazarSiHay(IntStream.range(0, pendientes.size())
                .mapToObj(i -> deEstado(pendientes.get(i), "[" + i + "]."))
                .flatMap(List::stream)
                .toList());
        new SaldoNoNegativo(cuentas).exigirLote(pendientes.stream().map(AprobacionDePendientes::confirmado).toList(),
                ahora);
    }

    /**
     * La aprobacion en lote (FIN-139): cada pendiente con sus errores, sin lanzar, en el orden de la peticion. El saldo
     * se acumula en ese orden: cada uno se valida sumado a los que pasaron antes que el, y lo que falla no cuenta para
     * los que siguen. Un ingreso posterior no rescata un gasto anterior. Solo salen los que fallan.
     */
    Map<UUID, List<DomainError>> enOrden(List<Transaction> pendientes) {
        SaldoNoNegativo saldo = new SaldoNoNegativo(cuentas);
        Map<UUID, BigDecimal> acumulado = new HashMap<>();
        Map<UUID, List<DomainError>> fallidos = new LinkedHashMap<>();
        for (Transaction pendiente : pendientes) {
            List<DomainError> errores = deEstado(pendiente, "");
            if (!errores.isEmpty()) {
                fallidos.put(pendiente.id(), errores);
                continue;
            }
            Map<UUID, BigDecimal> efecto = SaldoNoNegativo.efecto(confirmado(pendiente), ahora);
            errores = saldo.faltantes(acumulado, efecto, "amount");
            if (errores.isEmpty()) {
                efecto.forEach((cuenta, monto) -> acumulado.merge(cuenta, monto, BigDecimal::add));
            } else {
                fallidos.put(pendiente.id(), errores);
            }
        }
        return fallidos;
    }

    static Transaction confirmado(Transaction t) {
        return new Transaction(t.id(), t.userId(), t.type(), t.accountId(), t.destinationAccountId(),
                t.categoryId(), t.amount(), t.currencyCode(), t.description(), t.notes(), t.occurredAt(),
                TransactionStatus.CONFIRMED, t.origin(), t.recurrenceId(), t.installment(), t.destinationAmount(),
                t.original(), t.groupId(), t.sharedByUserId(), t.shareId(), t.plannedInstallmentCount());
    }

    private List<DomainError> deEstado(Transaction t, String prefijo) {
        List<DomainError> errores = new ArrayList<>();
        // Un pendiente compartido llega sin cuenta: se aprueba uno a uno, eligiendola (FIN-66, FIN-155).
        if (t.accountId() == null) {
            errores.add(invalido("error.aprobacion.sin-cuenta",
                    prefijo + "accountId"));
            return errores;
        }
        if (desactivada(t.accountId())) {
            errores.add(invalido("error.aprobacion.cuenta-desactivada", prefijo + "accountId"));
        }
        if (conCuotas(t)) {
            Account tarjeta = cuentas.get(t.accountId());
            if (sinDiasDeTarjeta(tarjeta)) {
                errores.add(invalido("error.cuotas-planeadas.tarjeta-sin-dias", prefijo + "plannedInstallmentCount"));
            } else if (monedaInactiva(tarjeta)) {
                errores.add(invalido("error.cuenta.moneda-inactiva", prefijo + "plannedInstallmentCount"));
            }
        }
        if (desactivada(t.destinationAccountId())) {
            errores.add(invalido("error.aprobacion.destino-desactivado", prefijo + "destinationAccountId"));
        }
        if (t.type() != TransactionType.TRANSFER) {
            Category categoria = categorias.get(t.categoryId());
            if (categoria == null) {
                errores.add(invalido("error.aprobacion.categoria-borrada", prefijo + "categoryId"));
            } else if (!alcance(t.type()).compatibles().contains(categoria.appliesTo())) {
                errores.add(invalido("error.categoria.no-aplica",
                        prefijo + "categoryId", t.type().name()));
            }
        }
        return errores;
    }

    /** Se convierte en una compra en cuotas al aprobarse (FIN-266). */
    static boolean conCuotas(Transaction t) {
        return t.plannedInstallmentCount() != null && t.plannedInstallmentCount() >= 2;
    }

    /** La cuenta viva que nombra un pendiente, que cargo {@code de}. */
    Account cuenta(UUID id) {
        return cuentas.get(id);
    }

    /** Sin el corte o el pago no hay fechas que calcular; una cuenta ausente o desactivada ya tiene su propio error. */
    private static boolean sinDiasDeTarjeta(Account cuenta) {
        return cuenta != null && cuenta.active() && (cuenta.statementDay() == null || cuenta.paymentDueDay() == null);
    }

    /** La moneda de la tarjeta se desactivo despues de planear las cuotas: el plan no tiene sus decimales. */
    private boolean monedaInactiva(Account cuenta) {
        return cuenta != null && cuenta.active() && !monedas.containsKey(cuenta.currencyCode());
    }

    /** La moneda activa de una cuenta viva, para armar el plan de la compra. */
    Currency moneda(String codigo) {
        return monedas.get(codigo);
    }

    private boolean desactivada(UUID cuenta) {
        Account guardada = cuenta == null ? null : cuentas.get(cuenta);
        return guardada != null && !guardada.active();
    }

    private static CategoryScope alcance(TransactionType tipo) {
        return tipo == TransactionType.EXPENSE ? CategoryScope.EXPENSE : CategoryScope.INCOME;
    }

    private static DomainError invalido(String clave, String campo, Object... argumentos) {
        return DomainError.of(ErrorCodes.INVALID_STATE.getCode(), clave, campo, argumentos);
    }

    private static void rechazarSiHay(List<DomainError> errores) {
        if (!errores.isEmpty()) {
            throw new DomainException(ErrorCategory.CONFLICT, errores);
        }
    }
}
