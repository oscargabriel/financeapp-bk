package com.oscargabriel.financeapp.core.application.usecase;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

import lombok.AllArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.reactive.TransactionalOperator;

import com.oscargabriel.financeapp.compartido.domain.exceptions.DomainException;
import com.oscargabriel.financeapp.compartido.domain.exceptions.ErrorCategory;
import com.oscargabriel.financeapp.compartido.domain.exceptions.ErrorCodes;
import com.oscargabriel.financeapp.compartido.domain.exceptions.DomainError;
import com.oscargabriel.financeapp.core.domain.model.Account;
import com.oscargabriel.financeapp.core.domain.model.CreateRecurrenceCommand;
import com.oscargabriel.financeapp.core.domain.model.Currency;
import com.oscargabriel.financeapp.core.domain.model.Frequency;
import com.oscargabriel.financeapp.core.domain.model.GroupScope;
import com.oscargabriel.financeapp.core.domain.model.Recurrence;
import com.oscargabriel.financeapp.core.domain.model.RecurrenceRule;
import com.oscargabriel.financeapp.core.domain.model.RecurrenceStatus;
import com.oscargabriel.financeapp.core.domain.model.RecurrenceTemplateChange;
import com.oscargabriel.financeapp.core.domain.model.RecurrenceView;
import com.oscargabriel.financeapp.core.domain.model.Transaction;
import com.oscargabriel.financeapp.core.domain.model.UpdateRecurrenceCommand;
import com.oscargabriel.financeapp.core.domain.model.UuidV7;
import com.oscargabriel.financeapp.core.domain.port.in.RecurrencePort;
import com.oscargabriel.financeapp.core.domain.port.out.AccountQueryPort;
import com.oscargabriel.financeapp.core.domain.port.out.AccountRepositoryPort;
import com.oscargabriel.financeapp.core.domain.port.out.CategoryQueryPort;
import com.oscargabriel.financeapp.core.domain.port.out.CurrencyQueryPort;
import com.oscargabriel.financeapp.core.domain.port.out.RecurrenceRepositoryPort;
import com.oscargabriel.financeapp.core.domain.port.out.UserRepositoryPort;

import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

@Service
@AllArgsConstructor
public class RecurrenceUseCase implements RecurrencePort {

    private static final Comparator<RecurrenceView> POR_PROXIMA = Comparator.comparing(
            RecurrenceView::nextOccurrenceAt, Comparator.nullsLast(Comparator.naturalOrder()));

    private final AccountQueryPort cuentas;
    private final CategoryQueryPort categorias;
    private final CurrencyQueryPort monedas;
    private final UserRepositoryPort usuarios;
    private final RecurrenceRepositoryPort series;
    private final SeriesAlDia alDia;
    private final AccountRepositoryPort cuentasRepositorio;
    private final TransactionalOperator transaccion;
    private final Clock clock;

    /**
     * La forma de la regla ya la valido el request. Aqui queda lo que necesita al usuario: sus cuentas y
     * categorias, las monedas activas, y su zona, que decide que es "hoy" y a que instante cae cada ocurrencia.
     */
    @Override
    public Mono<RecurrenceView> create(UUID userId, CreateRecurrenceCommand alta) {
        return Mono.zip(ReferenciasDelUsuario.de(userId, cuentas, categorias),
                        monedas.findActive().collectMap(Currency::code), ZonaDelUsuario.de(usuarios, userId))
                .map(t -> preparar(userId, alta, t.getT1(), t.getT2(), t.getT3()))
                .flatMap(nueva -> transaccion.transactional(guardarConSaldoValidado(userId, nueva)));
    }

    /**
     * Pone al dia antes de leer, para que la proxima de una serie sin fin no sea una que ya paso. Una
     * sin fin cuya proxima borro el usuario a mano no tiene ninguna futura: su proxima es la que va a
     * crear, y solo entonces hace falta la zona del perfil.
     */
    @Override
    public Flux<RecurrenceView> list(UUID userId) {
        return alDia.ponerAlDia(userId)
                .thenMany(Flux.defer(() -> series.findActiveByUser(userId)))
                .collectList()
                .flatMap(vistas -> vistas.stream().anyMatch(RecurrenceUseCase::sinProxima)
                        ? ZonaDelUsuario.de(usuarios, userId).map(zona -> completar(vistas, zona))
                        : Mono.just(vistas))
                .flatMapIterable(vistas -> vistas);
    }

    /**
     * El formato de cada campo ya lo valido el request, y que el parche traiga algo, el controlador. Aqui
     * se aplica sobre la serie guardada y se valida la resultante. El repositorio vuelve a filtrar por
     * usuario y estado al escribir: si la cancelaron en medio, tambien es 404.
     */
    @Override
    public Mono<RecurrenceView> update(UUID userId, UUID recurrenceId, UpdateRecurrenceCommand parche) {
        return transaccion.transactional(series.findActiveByIdAndUserForUpdate(recurrenceId, userId)
                .switchIfEmpty(Mono.error(RecurrenceUseCase::noEncontrada))
                .zipWith(Mono.zip(ReferenciasDelUsuario.de(userId, cuentas, categorias),
                        ZonaDelUsuario.de(usuarios, userId)))
                .flatMap(t -> {
                    Recurrence guardada = t.getT1();
                    Hecha hecha = new Edicion(t.getT2().getT1(), t.getT2().getT2(), clock.instant())
                            .aplicar(guardada, parche);
                    return validarEdicion(userId, guardada, parche, hecha)
                            .then(Mono.defer(() -> series.update(hecha.serie(), guardada.generatedCount(),
                                    parche.scope(), hecha.ahora(), hecha.cambios(), hecha.rehechas())))
                            .flatMap(actualizada -> actualizada
                                    ? vista(hecha)
                                    : Mono.error(noEncontrada()));
                }));
    }

    /** Una sola escritura filtrada por usuario y estado: cero filas es 404, sin una lectura previa. */
    @Override
    public Mono<Void> cancel(UUID userId, UUID recurrenceId) {
        return Mono.defer(() -> series.cancel(recurrenceId, userId, clock.instant()))
                .flatMap(cancelada -> cancelada
                        ? Mono.<Void>empty()
                        : Mono.error(noEncontrada()));
    }

    /** La serie toma la moneda de su cuenta, que ya no cambia (FA-123). */
    private Nueva preparar(UUID userId, CreateRecurrenceCommand alta, ReferenciasDelUsuario referencias,
            Map<String, Currency> activas, ZoneId zona) {
        List<DomainError> errores = new ArrayList<>();
        UUID cuenta = referencias.cuentaEnMonedaActiva(alta.accountId(), "accountId", activas, errores);
        UUID categoria = referencias.categoria(alta.categoryId(), alta.type(), "categoryId", errores);
        if (!errores.isEmpty()) {
            throw new DomainException(ErrorCategory.INVALID_INPUT, errores);
        }

        Instant ahora = clock.instant();
        Recurrence serie = new Recurrence(UuidV7.from(ahora), userId, alta.type(), cuenta, categoria, alta.amount(),
                referencias.moneda(cuenta), alta.description().trim(),
                new RecurrenceRule(alta.frequency(), alta.interval(), alta.dayOfWeek(), alta.dayOfMonth(),
                        alta.startDate()),
                alta.endDate(), alta.occurrences(), 0, 0, RecurrenceStatus.ACTIVE);

        List<LocalDate> fechas = serie.pendientes(LocalDate.ofInstant(ahora, zona));
        validarCantidad(serie, fechas);
        List<Transaction> ocurrencias = fechas.stream()
                .map(fecha -> serie.ocurrencia(UuidV7.from(ahora), fecha, zona))
                .toList();
        Recurrence creada = serie.conGeneradas(fechas.size());
        return new Nueva(creada, ocurrencias, new RecurrenceView(creada, proxima(ocurrencias, ahora)), ahora);
    }

    private Mono<RecurrenceView> guardarConSaldoValidado(UUID userId, Nueva nueva) {
        UUID cuentaId = nueva.serie().accountId();
        return Flux.defer(() -> cuentasRepositorio.findActiveByIdsAndUserForUpdate(List.of(cuentaId), userId))
                .collectMap(Account::id)
                .doOnNext(bloqueadas -> {
                    exigirCuentaActiva(bloqueadas, cuentaId);
                    Map<UUID, BigDecimal> neto = efectoNeto(nueva.ocurrencias(), nueva.ahora());
                    if (!neto.isEmpty()) {
                        new SaldoNoNegativo(bloqueadas).exigir(neto, "amount");
                    }
                })
                .then(Mono.defer(() -> series.save(nueva.serie(), nueva.ocurrencias())))
                .thenReturn(nueva.vista());
    }

    private Mono<Void> validarEdicion(UUID userId, Recurrence guardada, UpdateRecurrenceCommand parche, Hecha hecha) {
        boolean afectaVencidas = parche.scope() == GroupScope.ALL
                && (hecha.cambios().amount() != null || hecha.cambios().accountId() != null);
        Mono<Map<UUID, BigDecimal>> diferencia = afectaVencidas
                ? series.findDueOccurrences(guardada.id(), hecha.ahora())
                        .collectList()
                        .map(vencidas -> diferenciaNeta(vencidas, hecha.cambios(), hecha.ahora()))
                : Mono.just(Map.of());

        return diferencia.flatMap(neto -> {
            Set<UUID> aBloquear = new HashSet<>(neto.keySet());
            if (hecha.cambios().accountId() != null) {
                aBloquear.add(hecha.cambios().accountId());
            }
            if (aBloquear.isEmpty()) {
                return Mono.empty();
            }
            return Flux.defer(() -> cuentasRepositorio.findActiveByIdsAndUserForUpdate(aBloquear, userId))
                    .collectMap(Account::id)
                    .doOnNext(bloqueadas -> {
                        if (hecha.cambios().accountId() != null) {
                            exigirCuentaActiva(bloqueadas, hecha.cambios().accountId());
                        }
                        if (!neto.isEmpty()) {
                            new SaldoNoNegativo(bloqueadas).exigir(neto, "amount");
                        }
                    })
                    .then();
        });
    }

    private static void exigirCuentaActiva(Map<UUID, Account> bloqueadas, UUID cuentaId) {
        Account cuenta = bloqueadas.get(cuentaId);
        if (cuenta == null) {
            throw new DomainException(ErrorCategory.INVALID_INPUT, List.of(
                    ReferenciasDelUsuario.detalle("error.cuenta.no-existe", "accountId")));
        }
        if (!cuenta.active()) {
            throw new DomainException(ErrorCategory.INVALID_INPUT, List.of(
                    ReferenciasDelUsuario.detalle("error.cuenta.desactivada", "accountId")));
        }
    }

    private static Map<UUID, BigDecimal> efectoNeto(List<Transaction> ocurrencias, Instant ahora) {
        Map<UUID, BigDecimal> neto = new HashMap<>();
        for (Transaction ocurrencia : ocurrencias) {
            SaldoNoNegativo.efecto(ocurrencia, ahora).forEach((cuenta, monto) -> neto.merge(cuenta, monto, BigDecimal::add));
        }
        neto.values().removeIf(monto -> monto.signum() == 0);
        return neto;
    }

    private static Map<UUID, BigDecimal> diferenciaNeta(List<Transaction> vencidas, RecurrenceTemplateChange cambios,
            Instant ahora) {
        Map<UUID, BigDecimal> neto = new HashMap<>();
        for (Transaction antes : vencidas) {
            Transaction despues = conCambios(antes, cambios);
            SaldoNoNegativo.diferencia(
                    SaldoNoNegativo.efecto(despues, ahora),
                    SaldoNoNegativo.efecto(antes, ahora))
                    .forEach((cuenta, monto) -> neto.merge(cuenta, monto, BigDecimal::add));
        }
        neto.values().removeIf(monto -> monto.signum() == 0);
        return neto;
    }

    private static Transaction conCambios(Transaction antes, RecurrenceTemplateChange cambios) {
        UUID cuenta = cambios.accountId() != null ? cambios.accountId() : antes.accountId();
        BigDecimal monto = cambios.amount() != null ? cambios.amount() : antes.amount();
        return new Transaction(antes.id(), antes.userId(), antes.type(), cuenta, antes.destinationAccountId(),
                antes.categoryId(), monto, antes.currencyCode(), antes.description(), antes.notes(),
                antes.occurredAt(), antes.status(), antes.origin(), antes.recurrenceId(), antes.installment(),
                antes.destinationAmount(), antes.original(), antes.groupId(), antes.sharedByUserId(),
                antes.shareId(), antes.plannedInstallmentCount());
    }

    /** El tope de una serie sin fin se pasa por empezar muy atras; el de una con fin, por terminar muy lejos. */
    private static void validarCantidad(Recurrence serie, List<LocalDate> fechas) {
        if (fechas.size() > Recurrence.TOPE) {
            throw serie.openEnded()
                    ? invalido("error.serie.tope-hasta-hoy", "startDate", Recurrence.TOPE)
                    : invalido("error.serie.tope-con-fin", "endDate", Recurrence.TOPE);
        }
        if (fechas.isEmpty()) {
            throw invalido("error.serie.sin-ocurrencias", "endDate");
        }
    }

    /** La primera ocurrencia posterior a ahora; null si todas ya ocurrieron. */
    private static Instant proxima(List<Transaction> ocurrencias, Instant ahora) {
        return ocurrencias.stream()
                .map(Transaction::occurredAt)
                .filter(instante -> instante.isAfter(ahora))
                .min(Instant::compareTo)
                .orElse(null);
    }

    private static DomainException invalido(String clave, String campo, Object... argumentos) {
        return new DomainException(ErrorCategory.INVALID_INPUT, List.of(
                DomainError.of(ErrorCodes.VALIDATION_ERROR.getCode(), clave, campo, argumentos)));
    }

    private static boolean sinProxima(RecurrenceView vista) {
        return vista.nextOccurrenceAt() == null && vista.recurrence().openEnded();
    }

    private static List<RecurrenceView> completar(List<RecurrenceView> vistas, ZoneId zona) {
        return vistas.stream()
                .map(vista -> sinProxima(vista)
                        ? new RecurrenceView(vista.recurrence(),
                                RecurrenceRule.medianoche(vista.recurrence().siguienteACrear(), zona))
                        : vista)
                .sorted(POR_PROXIMA)
                .toList();
    }

    /**
     * Si se rehicieron las futuras, la proxima esta entre ellas; si no, es la existente mas proxima. Una
     * sin fin sin ninguna existente tiene como proxima la que va a crear.
     */
    private Mono<RecurrenceView> vista(Hecha hecha) {
        Recurrence serie = hecha.serie();
        if (hecha.rehechas() != null) {
            return Mono.just(new RecurrenceView(serie, proxima(hecha.rehechas(), hecha.ahora())));
        }
        return series.findNextOccurrence(serie.id())
                .map(proxima -> new RecurrenceView(serie, proxima))
                .defaultIfEmpty(new RecurrenceView(serie, serie.openEnded()
                        ? RecurrenceRule.medianoche(serie.siguienteACrear(), hecha.zona())
                        : null));
    }

    /** Inexistente, ajena y cancelada dan lo mismo: distinguirlas confirmaria que el id existe. */
    private static DomainException noEncontrada() {
        return new DomainException(ErrorCategory.NOT_FOUND, List.of(
                DomainError.of(ErrorCodes.NOT_FOUND.getCode(), "error.serie.no-existe", "id")));
    }

    private record Nueva(Recurrence serie, List<Transaction> ocurrencias, RecurrenceView vista, Instant ahora) {
    }

    /** rehechas es null si la periodicidad no cambio: entonces no se borra ni se crea ninguna ocurrencia. */
    private record Hecha(Recurrence serie, RecurrenceTemplateChange cambios, List<Transaction> rehechas,
            Instant ahora, ZoneId zona) {
    }

    /** Aplica un parche sobre la serie guardada y acumula todos sus errores antes de lanzar. */
    private static final class Edicion {

        private final ReferenciasDelUsuario referencias;
        private final ZoneId zona;
        private final Instant ahora;
        private final List<DomainError> errores = new ArrayList<>();

        Edicion(ReferenciasDelUsuario referencias, ZoneId zona, Instant ahora) {
            this.referencias = referencias;
            this.zona = zona;
            this.ahora = ahora;
        }

        Hecha aplicar(Recurrence guardada, UpdateRecurrenceCommand parche) {
            UUID cuenta = parche.accountId() == null
                    ? null
                    : referencias.cuentaEnMoneda(parche.accountId(), "accountId", guardada.currencyCode(),
                            errores);
            UUID categoria = parche.categoryId() == null
                    ? null
                    : referencias.categoria(parche.categoryId(), guardada.type(), "categoryId", errores);
            String descripcion = parche.description() == null ? null : parche.description().trim();
            RecurrenceRule regla = regla(guardada.rule(), parche);

            if (!errores.isEmpty()) {
                throw new DomainException(ErrorCategory.INVALID_INPUT, errores);
            }

            RecurrenceTemplateChange cambios = new RecurrenceTemplateChange(cuenta, categoria, parche.amount(),
                    descripcion);
            Recurrence editada = guardada.conPlantilla(
                    Objects.requireNonNullElse(cuenta, guardada.accountId()),
                    Objects.requireNonNullElse(categoria, guardada.categoryId()),
                    Objects.requireNonNullElse(parche.amount(), guardada.amount()),
                    Objects.requireNonNullElse(descripcion, guardada.description()));
            if (mismaRegla(guardada.rule(), regla)) {
                return new Hecha(editada, cambios, null, ahora, zona);
            }
            return rehacer(editada.conRegla(regla, LocalDate.ofInstant(ahora, zona)), cambios);
        }

        /**
         * La regla resultante: lo que no trae el parche se hereda de la guardada, salvo el dia que deja de
         * aplicar al cambiar de frecuencia. Un dia enviado que no aplica si es error.
         */
        private RecurrenceRule regla(RecurrenceRule guardada, UpdateRecurrenceCommand parche) {
            Frequency frecuencia = Objects.requireNonNullElse(parche.frequency(), guardada.frequency());
            int interval = Objects.requireNonNullElse(parche.interval(), guardada.interval());
            boolean misma = frecuencia == guardada.frequency();
            DayOfWeek diaSemana = parche.dayOfWeek() != null || !misma ? parche.dayOfWeek() : guardada.dayOfWeek();
            Integer diaMes = parche.dayOfMonth() != null || !misma ? parche.dayOfMonth() : guardada.dayOfMonth();
            errores.addAll(RecurrenceRule.errores(frecuencia, interval, diaSemana, diaMes));
            return new RecurrenceRule(frecuencia, interval, diaSemana, diaMes, guardada.startDate());
        }

        /** Las futuras se borran y se crean de nuevo con la regla nueva, que empieza manana. */
        private Hecha rehacer(Recurrence serie, RecurrenceTemplateChange cambios) {
            List<LocalDate> fechas = serie.pendientes(LocalDate.ofInstant(ahora, zona));
            if (fechas.size() > Recurrence.TOPE) {
                throw invalido("error.serie.tope-regla-nueva", "endDate", Recurrence.TOPE);
            }
            List<Transaction> rehechas = fechas.stream()
                    .map(fecha -> serie.ocurrencia(UuidV7.from(ahora), fecha, zona))
                    .toList();
            return new Hecha(serie.conGeneradas(rehechas.size()), cambios, rehechas, ahora, zona);
        }

        private static boolean mismaRegla(RecurrenceRule guardada, RecurrenceRule nueva) {
            return guardada.frequency() == nueva.frequency()
                    && guardada.interval() == nueva.interval()
                    && Objects.equals(guardada.dayOfWeek(), nueva.dayOfWeek())
                    && Objects.equals(guardada.dayOfMonth(), nueva.dayOfMonth());
        }
    }
}
