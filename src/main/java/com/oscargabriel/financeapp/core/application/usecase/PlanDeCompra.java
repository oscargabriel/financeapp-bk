package com.oscargabriel.financeapp.core.application.usecase;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.stream.IntStream;
import java.util.stream.Stream;

import com.oscargabriel.financeapp.compartido.domain.exceptions.DomainError;
import com.oscargabriel.financeapp.compartido.domain.exceptions.DomainException;
import com.oscargabriel.financeapp.compartido.domain.exceptions.ErrorCategory;
import com.oscargabriel.financeapp.core.domain.model.Account;
import com.oscargabriel.financeapp.core.domain.model.CreateInstallmentPurchaseCommand;
import com.oscargabriel.financeapp.core.domain.model.Currency;
import com.oscargabriel.financeapp.core.domain.model.InstallmentPlan;
import com.oscargabriel.financeapp.core.domain.model.InstallmentPurchase;
import com.oscargabriel.financeapp.core.domain.model.InstallmentRef;
import com.oscargabriel.financeapp.core.domain.model.PendingInstallmentPurchase;
import com.oscargabriel.financeapp.core.domain.model.RecurrenceRule;
import com.oscargabriel.financeapp.core.domain.model.ScheduledInstallment;
import com.oscargabriel.financeapp.core.domain.model.Transaction;
import com.oscargabriel.financeapp.core.domain.model.TransactionOrigin;
import com.oscargabriel.financeapp.core.domain.model.TransactionStatus;
import com.oscargabriel.financeapp.core.domain.model.TransactionType;
import com.oscargabriel.financeapp.core.domain.model.UuidV7;
import com.oscargabriel.financeapp.core.domain.port.out.AccountQueryPort;
import com.oscargabriel.financeapp.core.domain.port.out.CategoryQueryPort;
import com.oscargabriel.financeapp.core.domain.port.out.CurrencyQueryPort;
import com.oscargabriel.financeapp.core.domain.port.out.UserRepositoryPort;

import reactor.core.publisher.Mono;

/**
 * Lo que la simulacion, el alta de una compra en cuotas y la aprobacion de un pendiente con cuotas comparten
 * (FA-108, FIN-266): el plan con la tasa de la tarjeta y los decimales de su moneda, y la compra con sus cuotas
 * armadas. {@code de} ademas valida la tarjeta, la categoria y la fecha contra el usuario; el formato del cuerpo ya
 * lo valido el request.
 */
record PlanDeCompra(Account tarjeta, UUID categoria, InstallmentPlan plan, ZoneId zona, Instant ahora,
        String descripcion) {

    static Mono<PlanDeCompra> de(UUID userId, CreateInstallmentPurchaseCommand compra, AccountQueryPort cuentas,
            CategoryQueryPort categorias, CurrencyQueryPort monedas, UserRepositoryPort usuarios, Clock clock) {
        return Mono.zip(ReferenciasDelUsuario.de(userId, cuentas, categorias),
                        monedas.findActive().collectMap(Currency::code), ZonaDelUsuario.de(usuarios, userId))
                .map(t -> preparar(compra, t.getT1(), t.getT2(), t.getT3(), clock.instant()));
    }

    /**
     * El plan de un pendiente que se aprueba, con la tarjeta, la moneda y la zona ya resueltas. Sin las validaciones
     * de {@code preparar}: las garantizo el PATCH, salvo los dias de la tarjeta, que se revisan al aprobar.
     */
    static PendingInstallmentPurchase desdePendiente(Transaction pendiente, Account tarjeta, Currency moneda,
            ZoneId zona, Instant ahora) {
        InstallmentPlan plan = new InstallmentPlan(pendiente.amount(), pendiente.plannedInstallmentCount(),
                tasa(tarjeta), LocalDate.ofInstant(pendiente.occurredAt(), zona), tarjeta.statementDay(),
                tarjeta.paymentDueDay(), Boolean.TRUE.equals(tarjeta.chargesSingleInstallmentInterest()),
                moneda.decimalPlaces());
        PlanDeCompra armado = new PlanDeCompra(tarjeta, pendiente.categoryId(), plan, zona, ahora,
                pendiente.description());
        InstallmentPurchase compra = armado.compra(UuidV7.from(ahora), pendiente.userId());
        List<UUID> ids = Stream.concat(Stream.of(pendiente.id()), armado.idsNuevos(plan.count() - 1).stream()).toList();
        List<ScheduledInstallment> cuotas = armado.cuotas(ids);
        List<Transaction> demas = cuotas.stream().skip(1)
                .map(c -> movimiento(compra, c, pendiente.origin(), null, null)).toList();
        // La cuota 1 es el pendiente mismo: conserva origen, grupo y notas; su original describia el total.
        Transaction cuotaUno = movimiento(compra, cuotas.getFirst(), pendiente.origin(), pendiente.notes(),
                pendiente.groupId());
        return new PendingInstallmentPurchase(compra, cuotaUno, demas, pendiente.occurredAt());
    }

    private static PlanDeCompra preparar(CreateInstallmentPurchaseCommand compra, ReferenciasDelUsuario referencias,
            Map<String, Currency> activas, ZoneId zona, Instant ahora) {
        List<DomainError> errores = new ArrayList<>();
        Account tarjeta = referencias.tarjetaParaCuotas(compra.accountId(), "accountId", activas, errores);
        UUID categoria = referencias.categoria(compra.categoryId(), TransactionType.EXPENSE, "categoryId", errores);
        Currency moneda = tarjeta == null ? null : activas.get(tarjeta.currencyCode());
        if (moneda != null) {
            capitalMinimo(compra, moneda, errores);
        }
        if (compra.purchaseDate().isAfter(LocalDate.ofInstant(ahora, zona))) {
            errores.add(ReferenciasDelUsuario.detalle("error.compra.fecha-futura", "purchaseDate"));
        }
        if (!errores.isEmpty()) {
            throw new DomainException(ErrorCategory.INVALID_INPUT, errores);
        }
        InstallmentPlan plan = new InstallmentPlan(compra.amount(), compra.installmentCount(), tasa(tarjeta),
                compra.purchaseDate(), tarjeta.statementDay(), tarjeta.paymentDueDay(),
                Boolean.TRUE.equals(tarjeta.chargesSingleInstallmentInterest()), moneda.decimalPlaces());
        return new PlanDeCompra(tarjeta, categoria, plan, zona, ahora, compra.description().trim());
    }

    /**
     * El capital de cada cuota se reparte hacia abajo a los decimales de la moneda: con menos de una unidad
     * minima por cuota, alguna quedaria en cero (FA-123). Necesita la moneda de la tarjeta, por eso no lo
     * valida el request.
     */
    private static void capitalMinimo(CreateInstallmentPurchaseCommand compra, Currency moneda,
            List<DomainError> errores) {
        if (bajoElMinimo(compra.amount(), compra.installmentCount(), moneda)) {
            errores.add(ReferenciasDelUsuario.detalle("error.compra.monto-minimo", "amount",
                    unidadMinima(moneda).toPlainString(), moneda.code()));
        }
    }

    /** La unidad minima de la moneda: 1 con 0 decimales, 0.01 con 2. */
    static BigDecimal unidadMinima(Currency moneda) {
        return BigDecimal.ONE.movePointLeft(moneda.decimalPlaces());
    }

    /** El monto no alcanza para una unidad minima por cuota. */
    static boolean bajoElMinimo(BigDecimal monto, int cuotas, Currency moneda) {
        return monto.compareTo(unidadMinima(moneda).multiply(BigDecimal.valueOf(cuotas))) < 0;
    }

    /** Una tarjeta sin tasa cargada no cobra interes. */
    static BigDecimal tasa(Account tarjeta) {
        return Objects.requireNonNullElse(tarjeta.monthlyInterestRate(), BigDecimal.ZERO);
    }

    /** La compra de este plan, con el id y el usuario dados. */
    InstallmentPurchase compra(UUID id, UUID userId) {
        return new InstallmentPurchase(id, userId, tarjeta.id(), categoria, plan.amount(), tarjeta.currencyCode(),
                descripcion, plan.purchaseDate(), plan.count(), tasa(tarjeta));
    }

    /** Las cuotas a medianoche de su dia en la zona del usuario, con los ids de movimiento dados o null. */
    List<ScheduledInstallment> cuotas(List<UUID> transactionIds) {
        return plan.cuotas().stream()
                .map(c -> new ScheduledInstallment(c.number(),
                        transactionIds == null ? null : transactionIds.get(c.number() - 1),
                        RecurrenceRule.medianoche(c.dueDate(), zona), c.principal(), c.interest()))
                .toList();
    }

    /** Una id nueva por cuota, desde el instante del plan. */
    List<UUID> idsNuevos() {
        return idsNuevos(plan.count());
    }

    /** {@code cantidad} ids nuevas, desde el instante del plan. */
    List<UUID> idsNuevos(int cantidad) {
        return IntStream.range(0, cantidad).mapToObj(k -> UuidV7.from(ahora)).toList();
    }

    /** La cuota como gasto confirmado de la tarjeta, como la deja el alta. */
    static Transaction movimiento(InstallmentPurchase compra, ScheduledInstallment cuota) {
        return movimiento(compra, cuota, TransactionOrigin.WEB, null, null);
    }

    /** La cuota como gasto confirmado de la tarjeta, con el origen, las notas y el grupo dados. */
    private static Transaction movimiento(InstallmentPurchase compra, ScheduledInstallment cuota,
            TransactionOrigin origen, String notas, UUID grupo) {
        return new Transaction(cuota.transactionId(), compra.userId(), TransactionType.EXPENSE, compra.accountId(),
                null, compra.categoryId(), cuota.amount(), compra.currencyCode(), compra.description(), notas,
                cuota.dueAt(), TransactionStatus.CONFIRMED, origen, null,
                new InstallmentRef(compra.id(), cuota.number(), compra.installmentCount(), cuota.principal()), null,
                null, grupo, null, null, null);
    }
}
