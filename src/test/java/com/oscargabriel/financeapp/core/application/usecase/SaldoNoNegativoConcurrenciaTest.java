package com.oscargabriel.financeapp.core.application.usecase;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.locks.ReentrantLock;

import org.junit.jupiter.api.Test;
import org.springframework.transaction.reactive.TransactionCallback;
import org.springframework.transaction.reactive.TransactionalOperator;

import com.oscargabriel.financeapp.compartido.domain.exceptions.DomainError;
import com.oscargabriel.financeapp.compartido.domain.exceptions.DomainException;
import com.oscargabriel.financeapp.compartido.domain.exceptions.ErrorCategory;
import com.oscargabriel.financeapp.compartido.domain.exceptions.ErrorCodes;
import com.oscargabriel.financeapp.compartido.domain.model.DateFormat;
import com.oscargabriel.financeapp.compartido.domain.model.NumberFormat;
import com.oscargabriel.financeapp.compartido.support.RelojFijo;
import com.oscargabriel.financeapp.core.domain.model.Account;
import com.oscargabriel.financeapp.core.domain.model.CreateRecurrenceCommand;
import com.oscargabriel.financeapp.core.domain.model.CreateTransactionCommand;
import com.oscargabriel.financeapp.core.domain.model.Language;
import com.oscargabriel.financeapp.core.domain.model.RecurrenceView;
import com.oscargabriel.financeapp.core.domain.model.Transaction;
import com.oscargabriel.financeapp.core.domain.model.TransactionOrigin;
import com.oscargabriel.financeapp.core.domain.model.TransactionStatus;
import com.oscargabriel.financeapp.core.domain.model.UserProfile;
import com.oscargabriel.financeapp.core.domain.port.in.ResolveExchangeRatePort;
import com.oscargabriel.financeapp.core.domain.port.in.ResolvePlanPort;
import com.oscargabriel.financeapp.core.domain.port.out.AccountQueryPort;
import com.oscargabriel.financeapp.core.domain.port.out.AccountRepositoryPort;
import com.oscargabriel.financeapp.core.domain.port.out.AffiliationRepositoryPort;
import com.oscargabriel.financeapp.core.domain.port.out.CategoryQueryPort;
import com.oscargabriel.financeapp.core.domain.port.out.CurrencyQueryPort;
import com.oscargabriel.financeapp.core.domain.port.out.RecurrenceRepositoryPort;
import com.oscargabriel.financeapp.core.domain.port.out.TransactionRepositoryPort;
import com.oscargabriel.financeapp.core.domain.port.out.UserRepositoryPort;
import com.oscargabriel.financeapp.core.support.AccountMother;
import com.oscargabriel.financeapp.core.support.CurrencyMother;
import com.oscargabriel.financeapp.core.support.RecurrenceMother;
import com.oscargabriel.financeapp.core.support.TransactionMother;

import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

class SaldoNoNegativoConcurrenciaTest {

    private static final Clock RELOJ = Clock.fixed(RelojFijo.AHORA, ZoneId.of("America/Bogota"));
    private static final Clock RELOJ_SERIES = Clock.fixed(
            Instant.parse("2026-10-09T15:00:00Z"), ZoneId.of("America/Bogota"));

    @Test
    void dosGastosSimultaneosQueSuperanElSaldoUnoSeConfirmaYElOtroResponde409SinDejarNegativo() throws Exception {
        BaseTransaccionalEnMemoria base = new BaseTransaccionalEnMemoria(
                List.of(AccountMother.nomina("100000")), new CyclicBarrier(2));
        CreateTransactionsUseCase useCase = casoDeUso(base);
        CreateTransactionCommand gasto = TransactionMother.unGasto()
                .accountId(AccountMother.NOMINA_ID.toString())
                .amount(new BigDecimal("70000"))
                .occurredAt(null)
                .build();

        List<Resultado> resultados = ejecutarEnParalelo(
                () -> confirmar(useCase, gasto),
                () -> confirmar(useCase, gasto));

        List<Resultado> confirmados = resultados.stream().filter(r -> r.error() == null).toList();
        List<Resultado> rechazados = resultados.stream().filter(r -> r.error() != null).toList();
        assertThat(confirmados).hasSize(1);
        assertThat(confirmados.getFirst().guardadas()).hasSize(1);
        assertThat(rechazados).hasSize(1);
        assertThat(rechazados.getFirst().error()).isInstanceOfSatisfying(DomainException.class, error -> {
            assertThat(error.getCategory()).isEqualTo(ErrorCategory.CONFLICT);
            assertThat(error.getErrors())
                    .extracting(DomainError::code, DomainError::field)
                    .containsExactly(tuple(ErrorCodes.INSUFFICIENT_FUNDS.getCode(), "[0].amount"));
        });
        assertThat(base.saldoDe(AccountMother.NOMINA_ID)).isEqualByComparingTo("30000");
    }

    @Test
    void transferenciasSimultaneasEnSentidoOpuestoAdquierenBloqueosEnOrdenSinDeadlock() throws Exception {
        BaseTransaccionalEnMemoria base = new BaseTransaccionalEnMemoria(
                List.of(AccountMother.nomina("100000"), AccountMother.bolsillo("100000")),
                new CyclicBarrier(2));
        CreateTransactionsUseCase useCase = casoDeUso(base);
        CreateTransactionCommand deNominaABolsillo = TransactionMother.unaTransferencia()
                .accountId(AccountMother.NOMINA_ID.toString())
                .destinationAccountId(AccountMother.BOLSILLO_ID.toString())
                .amount(new BigDecimal("70000"))
                .occurredAt(null)
                .build();
        CreateTransactionCommand deBolsilloANomina = TransactionMother.unaTransferencia()
                .accountId(AccountMother.BOLSILLO_ID.toString())
                .destinationAccountId(AccountMother.NOMINA_ID.toString())
                .amount(new BigDecimal("70000"))
                .occurredAt(null)
                .build();

        List<Resultado> resultados = ejecutarEnParalelo(
                () -> confirmar(useCase, deNominaABolsillo),
                () -> confirmar(useCase, deBolsilloANomina));

        assertThat(resultados).allSatisfy(r -> {
            assertThat(r.error()).isNull();
            assertThat(r.guardadas()).hasSize(1);
        });
        assertThat(base.ordenesDeBloqueo()).hasSize(2)
                .allSatisfy(orden -> assertThat(orden).containsExactly(AccountMother.NOMINA_ID, AccountMother.BOLSILLO_ID));
        assertThat(base.saldoDe(AccountMother.NOMINA_ID)).isEqualByComparingTo("100000");
        assertThat(base.saldoDe(AccountMother.BOLSILLO_ID)).isEqualByComparingTo("100000");
    }

    @Test
    void dosAltasConcurrentesDeSeriesVencidasSobreLaMismaCuentaUnaSeGuardaYLaOtraResponde409() throws Exception {
        BaseTransaccionalEnMemoria base = new BaseTransaccionalEnMemoria(
                List.of(AccountMother.nomina("100000")), new CyclicBarrier(2));
        RecurrenceUseCase useCase = casoDeUsoDeSeries(base);
        CreateRecurrenceCommand serie = RecurrenceMother.unAlta()
                .accountId(AccountMother.NOMINA_ID.toString())
                .mensual(1)
                .desde(RecurrenceMother.HOY.minusMonths(2))
                .veces(2)
                .amount("30000")
                .build();

        List<ResultadoSerie> resultados = ejecutarSeriesEnParalelo(
                () -> crearSerie(useCase, serie),
                () -> crearSerie(useCase, serie));

        List<ResultadoSerie> creadas = resultados.stream().filter(r -> r.error() == null).toList();
        List<ResultadoSerie> rechazadas = resultados.stream().filter(r -> r.error() != null).toList();
        assertThat(creadas).hasSize(1);
        assertThat(creadas.getFirst().vista()).isNotNull();
        assertThat(rechazadas).hasSize(1);
        assertThat(rechazadas.getFirst().error()).isInstanceOfSatisfying(DomainException.class, error -> {
            assertThat(error.getCategory()).isEqualTo(ErrorCategory.CONFLICT);
            assertThat(error.getErrors())
                    .extracting(DomainError::code, DomainError::field)
                    .containsExactly(tuple(ErrorCodes.INSUFFICIENT_FUNDS.getCode(), "amount"));
        });
        assertThat(base.saldoDe(AccountMother.NOMINA_ID)).isEqualByComparingTo("40000");
    }

    private static Resultado confirmar(CreateTransactionsUseCase useCase, CreateTransactionCommand comando) {
        try {
            List<Transaction> creadas = useCase.create(TransactionMother.USER_ID, TransactionOrigin.WEB,
                    TransactionStatus.CONFIRMED, List.of(comando)).collectList().block();
            return new Resultado(creadas, null);
        } catch (Throwable error) {
            return new Resultado(List.of(), error);
        }
    }

    private static List<Resultado> ejecutarEnParalelo(Callable<Resultado> primero, Callable<Resultado> segundo)
            throws InterruptedException, ExecutionException, java.util.concurrent.TimeoutException {
        try (ExecutorService pool = Executors.newFixedThreadPool(2)) {
            Future<Resultado> f1 = pool.submit(primero);
            Future<Resultado> f2 = pool.submit(segundo);
            return List.of(f1.get(5, TimeUnit.SECONDS), f2.get(5, TimeUnit.SECONDS));
        }
    }

    private static ResultadoSerie crearSerie(RecurrenceUseCase useCase, CreateRecurrenceCommand comando) {
        try {
            RecurrenceView vista = useCase.create(TransactionMother.USER_ID, comando).block();
            return new ResultadoSerie(vista, null);
        } catch (Throwable error) {
            return new ResultadoSerie(null, error);
        }
    }

    private static List<ResultadoSerie> ejecutarSeriesEnParalelo(Callable<ResultadoSerie> primero,
            Callable<ResultadoSerie> segundo)
            throws InterruptedException, ExecutionException, java.util.concurrent.TimeoutException {
        try (ExecutorService pool = Executors.newFixedThreadPool(2)) {
            Future<ResultadoSerie> f1 = pool.submit(primero);
            Future<ResultadoSerie> f2 = pool.submit(segundo);
            return List.of(f1.get(5, TimeUnit.SECONDS), f2.get(5, TimeUnit.SECONDS));
        }
    }

    private static RecurrenceUseCase casoDeUsoDeSeries(BaseTransaccionalEnMemoria base) {
        AccountQueryPort cuentasQuery = mock(AccountQueryPort.class);
        when(cuentasQuery.findByUser(TransactionMother.USER_ID, true))
                .thenAnswer(invocacion -> base.lecturaInicial());

        AccountRepositoryPort cuentasRepo = mock(AccountRepositoryPort.class);
        when(cuentasRepo.findActiveByIdsAndUserForUpdate(any(), eq(TransactionMother.USER_ID)))
                .thenAnswer(invocacion -> base.bloquear(invocacion.getArgument(0)));

        RecurrenceRepositoryPort series = mock(RecurrenceRepositoryPort.class);
        when(series.save(any(), anyList()))
                .thenAnswer(invocacion -> base.guardarSerie(invocacion.getArgument(1)));

        CategoryQueryPort categorias = mock(CategoryQueryPort.class);
        when(categorias.findActiveByUser(eq(TransactionMother.USER_ID), any()))
                .thenReturn(Flux.fromIterable(TransactionMother.categoriasDelUsuario()));

        CurrencyQueryPort monedas = mock(CurrencyQueryPort.class);
        when(monedas.findActive()).thenReturn(Flux.just(CurrencyMother.cop()));

        UserRepositoryPort usuarios = mock(UserRepositoryPort.class);
        when(usuarios.findActiveProfile(TransactionMother.USER_ID)).thenReturn(Mono.just(
                new UserProfile(TransactionMother.USER_ID, "ana@ejemplo.com", "Ana", null, null, "COP",
                        "America/Bogota", Language.ES, DateFormat.DMY, NumberFormat.DOT_COMMA, true, false, false)));

        return new RecurrenceUseCase(
                cuentasQuery,
                categorias,
                monedas,
                usuarios,
                series,
                mock(SeriesAlDia.class),
                cuentasRepo,
                base,
                RELOJ_SERIES);
    }

    private static CreateTransactionsUseCase casoDeUso(BaseTransaccionalEnMemoria base) {
        AccountQueryPort cuentasQuery = mock(AccountQueryPort.class);
        when(cuentasQuery.findByUser(TransactionMother.USER_ID, true))
                .thenAnswer(invocacion -> base.lecturaInicial());

        AccountRepositoryPort cuentasRepo = mock(AccountRepositoryPort.class);
        when(cuentasRepo.findActiveByIdsAndUserForUpdate(any(), eq(TransactionMother.USER_ID)))
                .thenAnswer(invocacion -> base.bloquear(invocacion.getArgument(0)));

        TransactionRepositoryPort repositorio = mock(TransactionRepositoryPort.class);
        when(repositorio.saveAll(anyList(), anyList(), anyList()))
                .thenAnswer(invocacion -> base.guardar(invocacion.getArgument(0)));

        CategoryQueryPort categorias = mock(CategoryQueryPort.class);
        when(categorias.findActiveByUser(eq(TransactionMother.USER_ID), any()))
                .thenReturn(Flux.fromIterable(TransactionMother.categoriasDelUsuario()));

        CurrencyQueryPort monedas = mock(CurrencyQueryPort.class);
        when(monedas.findActive()).thenReturn(Flux.just(CurrencyMother.cop()));

        ResolveExchangeRatePort tasas = mock(ResolveExchangeRatePort.class);
        lenient().when(tasas.refreshToday(any())).thenReturn(Mono.empty());

        return new CreateTransactionsUseCase(
                cuentasQuery,
                categorias,
                monedas,
                repositorio,
                tasas,
                mock(AffiliationRepositoryPort.class),
                mock(ResolvePlanPort.class),
                mock(UserRepositoryPort.class),
                cuentasRepo,
                base,
                RELOJ);
    }

    private record Resultado(List<Transaction> guardadas, Throwable error) {
    }

    private record ResultadoSerie(RecurrenceView vista, Throwable error) {
    }

    /**
     * Simula lectura sin bloqueo, {@code ORDER BY id FOR UPDATE} por fila con {@link ReentrantLock} y commit/rollback
     * al completar o fallar el pipeline de {@link TransactionalOperator}.
     */
    private static final class BaseTransaccionalEnMemoria implements TransactionalOperator {

        private final ConcurrentHashMap<UUID, Account> cuentas = new ConcurrentHashMap<>();
        private final ConcurrentHashMap<UUID, ReentrantLock> locks = new ConcurrentHashMap<>();
        private final List<List<UUID>> ordenesDeBloqueo = Collections.synchronizedList(new ArrayList<>());
        private final CyclicBarrier barreraLecturaInicial;

        BaseTransaccionalEnMemoria(List<Account> iniciales, CyclicBarrier barreraLecturaInicial) {
            iniciales.forEach(c -> cuentas.put(c.id(), c));
            this.barreraLecturaInicial = barreraLecturaInicial;
        }

        Flux<Account> lecturaInicial() {
            return Flux.defer(() -> {
                List<Account> snapshot = List.copyOf(cuentas.values());
                esperarBarrera();
                return Flux.fromIterable(snapshot);
            });
        }

        Flux<Account> bloquear(Collection<UUID> accountIds) {
            List<UUID> ordenadas = accountIds.stream().distinct().sorted().toList();
            return Flux.deferContextual(ctx -> {
                TxEnCurso tx = ctx.get(TxEnCurso.class);
                List<Account> bloqueadas = new ArrayList<>(ordenadas.size());
                for (UUID id : ordenadas) {
                    ReentrantLock lock = locks.computeIfAbsent(id, ignored -> new ReentrantLock());
                    lock.lock();
                    tx.registrarLock(lock);
                    Account actual = cuentas.get(id);
                    if (actual != null) {
                        bloqueadas.add(actual);
                    }
                }
                ordenesDeBloqueo.add(ordenadas);
                return Flux.fromIterable(bloqueadas);
            });
        }

        Flux<Transaction> guardar(List<Transaction> movimientos) {
            return Flux.deferContextual(ctx -> {
                TxEnCurso tx = ctx.get(TxEnCurso.class);
                for (Transaction t : movimientos) {
                    SaldoNoNegativo.efecto(t, RELOJ.instant()).forEach(tx::acumularDelta);
                }
                return Flux.fromIterable(movimientos);
            });
        }

        Mono<Void> guardarSerie(List<Transaction> ocurrencias) {
            return Mono.deferContextual(ctx -> {
                TxEnCurso tx = ctx.get(TxEnCurso.class);
                for (Transaction t : ocurrencias) {
                    SaldoNoNegativo.efecto(t, RELOJ_SERIES.instant()).forEach(tx::acumularDelta);
                }
                return Mono.empty();
            });
        }

        BigDecimal saldoDe(UUID accountId) {
            return cuentas.get(accountId).currentBalance();
        }

        List<List<UUID>> ordenesDeBloqueo() {
            return List.copyOf(ordenesDeBloqueo);
        }

        @Override
        public <T> Mono<T> transactional(Mono<T> mono) {
            return Mono.defer(() -> {
                TxEnCurso tx = new TxEnCurso();
                return mono
                        .doOnSuccess(ignored -> tx.commit(cuentas))
                        .doFinally(signal -> tx.liberar())
                        .contextWrite(ctx -> ctx.put(TxEnCurso.class, tx));
            });
        }

        @Override
        public <T> Flux<T> transactional(Flux<T> flux) {
            return Flux.defer(() -> {
                TxEnCurso tx = new TxEnCurso();
                return flux
                        .doOnComplete(() -> tx.commit(cuentas))
                        .doFinally(signal -> tx.liberar())
                        .contextWrite(ctx -> ctx.put(TxEnCurso.class, tx));
            });
        }

        @Override
        public <T> Flux<T> execute(TransactionCallback<T> action) {
            throw new UnsupportedOperationException();
        }

        private void esperarBarrera() {
            try {
                barreraLecturaInicial.await(5, TimeUnit.SECONDS);
            } catch (Exception e) {
                throw new IllegalStateException(e);
            }
        }
    }

    private static final class TxEnCurso {

        private final List<ReentrantLock> locks = new ArrayList<>();
        private final Map<UUID, BigDecimal> deltas = new HashMap<>();

        void registrarLock(ReentrantLock lock) {
            locks.add(lock);
        }

        void acumularDelta(UUID accountId, BigDecimal monto) {
            deltas.merge(accountId, monto, BigDecimal::add);
        }

        void commit(ConcurrentHashMap<UUID, Account> cuentas) {
            deltas.forEach((id, delta) -> cuentas.computeIfPresent(id, (ignored, a) -> new Account(
                    a.id(), a.name(), a.type(), a.currencyCode(), a.initialBalance(),
                    a.currentBalance().add(delta), a.creditLimit(), a.statementDay(), a.paymentDueDay(),
                    a.monthlyInterestRate(), a.chargesSingleInstallmentInterest(), a.active(),
                    a.committedCredit())));
        }

        void liberar() {
            for (int i = locks.size() - 1; i >= 0; i--) {
                locks.get(i).unlock();
            }
        }
    }
}
