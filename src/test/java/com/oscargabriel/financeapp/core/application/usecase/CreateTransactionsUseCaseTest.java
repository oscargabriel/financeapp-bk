package com.oscargabriel.financeapp.core.application.usecase;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Stream;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.mockito.Captor;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.transaction.reactive.TransactionalOperator;
import org.assertj.core.groups.Tuple;

import com.oscargabriel.financeapp.compartido.support.TextoEnEspanol;
import com.oscargabriel.financeapp.compartido.domain.exceptions.DomainException;
import com.oscargabriel.financeapp.compartido.domain.exceptions.ErrorCategory;
import com.oscargabriel.financeapp.compartido.domain.exceptions.ErrorCodes;
import com.oscargabriel.financeapp.compartido.domain.exceptions.DomainError;
import com.oscargabriel.financeapp.compartido.domain.model.DateFormat;
import com.oscargabriel.financeapp.compartido.domain.model.NumberFormat;
import com.oscargabriel.financeapp.core.domain.model.Account;
import com.oscargabriel.financeapp.core.domain.model.AccountType;
import com.oscargabriel.financeapp.core.domain.model.Category;
import com.oscargabriel.financeapp.core.domain.model.CategoryScope;
import com.oscargabriel.financeapp.core.domain.model.CreateTransactionCommand;
import com.oscargabriel.financeapp.core.domain.model.ExchangeRate;
import com.oscargabriel.financeapp.core.domain.model.ExpenseShare;
import com.oscargabriel.financeapp.core.domain.model.Language;
import com.oscargabriel.financeapp.core.domain.model.UserProfile;
import com.oscargabriel.financeapp.core.domain.model.ShareStatus;
import com.oscargabriel.financeapp.core.domain.model.OriginalAmount;
import com.oscargabriel.financeapp.core.domain.model.Plan;
import com.oscargabriel.financeapp.core.domain.model.Transaction;
import com.oscargabriel.financeapp.core.domain.model.TransactionOrigin;
import com.oscargabriel.financeapp.core.domain.model.TransactionStatus;
import com.oscargabriel.financeapp.core.domain.model.TransactionType;
import com.oscargabriel.financeapp.core.domain.port.in.ResolveExchangeRatePort;
import com.oscargabriel.financeapp.core.domain.port.in.ResolvePlanPort;
import com.oscargabriel.financeapp.core.domain.port.out.AccountQueryPort;
import com.oscargabriel.financeapp.core.domain.port.out.AccountRepositoryPort;
import com.oscargabriel.financeapp.core.domain.port.out.AffiliationRepositoryPort;
import com.oscargabriel.financeapp.core.domain.port.out.CategoryQueryPort;
import com.oscargabriel.financeapp.core.domain.port.out.CurrencyQueryPort;
import com.oscargabriel.financeapp.core.domain.port.out.TransactionRepositoryPort;
import com.oscargabriel.financeapp.core.domain.port.out.UserRepositoryPort;
import com.oscargabriel.financeapp.core.support.AccountMother;
import com.oscargabriel.financeapp.core.support.CurrencyMother;
import com.oscargabriel.financeapp.core.support.TransactionMother;

import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;
import reactor.test.StepVerifier;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class CreateTransactionsUseCaseTest {

    private static final Clock RELOJ = Clock.fixed(
            Instant.parse("2026-09-26T15:00:00Z"), ZoneId.of("America/Bogota"));

    private static final UUID MERCADO_DE_B = UUID.fromString("40000000-0000-7000-8000-0000000000b1");

    private static final Set<CategoryScope> ALCANCES_DE_GASTO = EnumSet.of(CategoryScope.EXPENSE, CategoryScope.BOTH);

    @Mock
    private AccountQueryPort cuentas;

    @Mock
    private CategoryQueryPort categorias;

    @Mock
    private CurrencyQueryPort monedas;

    @Mock
    private TransactionRepositoryPort repositorio;

    @Mock
    private ResolveExchangeRatePort tasas;

    @Mock
    private AffiliationRepositoryPort afiliaciones;

    @Mock
    private ResolvePlanPort planes;

    @Mock
    private UserRepositoryPort usuarios;

    @Mock
    private AccountRepositoryPort cuentasRepositorio;

    @Mock
    private TransactionalOperator transaccion;

    @Captor
    private ArgumentCaptor<List<Transaction>> guardadas;

    @Captor
    private ArgumentCaptor<List<ExpenseShare>> partes;

    @Captor
    private ArgumentCaptor<List<Transaction>> deOtros;

    @SuppressWarnings("unchecked")
    @BeforeEach
    void escenario() {
        when(transaccion.transactional(any(Flux.class))).thenAnswer(invocacion -> invocacion.getArgument(0));
        when(cuentas.findByUser(TransactionMother.USER_ID, true))
                .thenReturn(Flux.fromIterable(TransactionMother.cuentasDelUsuario()));
        when(cuentasRepositorio.findActiveByIdsAndUserForUpdate(any(), eq(TransactionMother.USER_ID)))
                .thenAnswer(invocacion -> {
                    Collection<UUID> ids = invocacion.getArgument(0);
                    return Flux.fromIterable(TransactionMother.cuentasDelUsuario())
                            .filter(c -> ids.contains(c.id()));
                });
        when(categorias.findActiveByUser(eq(TransactionMother.USER_ID), any()))
                .thenReturn(Flux.fromIterable(TransactionMother.categoriasDelUsuario()));
        when(repositorio.saveAll(anyList(), anyList(), anyList()))
                .thenAnswer(invocacion -> Flux.fromIterable(invocacion.<List<Transaction>>getArgument(0)));
        when(tasas.refreshToday(any())).thenReturn(Mono.empty());
        when(planes.effective(any())).thenReturn(Mono.just(Plan.PAID));
        when(monedas.findActive()).thenReturn(Flux.just(CurrencyMother.cop(), CurrencyMother.usd()));
        when(afiliaciones.findAcceptedByUser(TransactionMother.USER_ID)).thenReturn(Mono.just(Map.of(
                UUID.fromString(TransactionMother.AFILIACION_B), TransactionMother.USUARIO_B,
                UUID.fromString(TransactionMother.AFILIACION_C), TransactionMother.USUARIO_C)));
        when(categorias.findActiveByUser(eq(TransactionMother.USUARIO_B), any()))
                .thenReturn(Flux.just(
                        new Category(MERCADO_DE_B, "MERCADO", CategoryScope.EXPENSE, null, null, false, false)));
        when(categorias.findActiveByUser(eq(TransactionMother.USUARIO_C), any())).thenReturn(Flux.empty());
    }

    @Test
    void unGastoConPartesCreaUnaParteYUnPendienteSinCuentaParaCadaPersona() {
        CreateTransactionCommand gasto = TransactionMother.unGasto().amount(new BigDecimal("90000"))
                .shares(TransactionMother.parte(TransactionMother.AFILIACION_B, "30000"),
                        TransactionMother.parte(TransactionMother.AFILIACION_C, "25000"))
                .build();

        StepVerifier.create(useCase().create(TransactionMother.USER_ID, TransactionOrigin.WEB,
                        TransactionStatus.CONFIRMED, List.of(gasto)))
                .assertNext(t -> {
                    assertThat(t.amount()).isEqualByComparingTo("90000");
                    assertThat(t.status()).isEqualTo(TransactionStatus.CONFIRMED);
                    assertThat(t.sharedByUserId()).isNull();
                })
                .verifyComplete();

        verify(repositorio).saveAll(guardadas.capture(), partes.capture(), deOtros.capture());
        Transaction propio = guardadas.getValue().getFirst();
        assertThat(partes.getValue())
                .extracting(ExpenseShare::sourceTransactionId, ExpenseShare::payerId, ExpenseShare::debtorId,
                        ExpenseShare::amount, ExpenseShare::currencyCode, ExpenseShare::description,
                        ExpenseShare::occurredAt, ExpenseShare::status)
                .containsExactly(
                        Tuple.tuple(propio.id(), TransactionMother.USER_ID, TransactionMother.USUARIO_B,
                                new BigDecimal("30000"), "COP", "Mercado de la semana", propio.occurredAt(),
                                ShareStatus.PENDING),
                        Tuple.tuple(propio.id(), TransactionMother.USER_ID, TransactionMother.USUARIO_C,
                                new BigDecimal("25000"), "COP", "Mercado de la semana", propio.occurredAt(),
                                ShareStatus.PENDING));
        assertThat(deOtros.getValue())
                .extracting(Transaction::userId, Transaction::type, Transaction::accountId, Transaction::categoryId,
                        Transaction::amount, Transaction::currencyCode, Transaction::status,
                        Transaction::sharedByUserId, Transaction::shareId)
                .containsExactly(
                        Tuple.tuple(TransactionMother.USUARIO_B, TransactionType.EXPENSE, null, MERCADO_DE_B,
                                new BigDecimal("30000"), "COP", TransactionStatus.PENDING, TransactionMother.USER_ID,
                                partes.getValue().get(0).id()),
                        Tuple.tuple(TransactionMother.USUARIO_C, TransactionType.EXPENSE, null, null,
                                new BigDecimal("25000"), "COP", TransactionStatus.PENDING, TransactionMother.USER_ID,
                                partes.getValue().get(1).id()));
        assertThat(deOtros.getValue()).allSatisfy(p -> {
            assertThat(p.description()).isEqualTo("Mercado de la semana");
            assertThat(p.occurredAt()).isEqualTo(propio.occurredAt());
            assertThat(p.notes()).isNull();
            assertThat(p.origin()).isEqualTo(TransactionOrigin.WEB);
        });
        assertThat(deOtros.getValue()).extracting(Transaction::groupId).doesNotContainNull().doesNotHaveDuplicates();
    }

    @Test
    void sePideUnaVezPorPersonaLaCategoriaDeGastoAunqueElLoteLaRepita() {
        CreateTransactionCommand primero = TransactionMother.unGasto()
                .shares(TransactionMother.parte(TransactionMother.AFILIACION_B, "1000")).build();
        CreateTransactionCommand segundo = TransactionMother.unGasto()
                .shares(TransactionMother.parte(TransactionMother.AFILIACION_B, "2000"),
                        TransactionMother.parte(TransactionMother.AFILIACION_C, "3000"))
                .build();

        StepVerifier.create(useCase().create(TransactionMother.USER_ID, TransactionOrigin.WEB,
                        TransactionStatus.CONFIRMED, List.of(primero, segundo)))
                .expectNextCount(2)
                .verifyComplete();

        verify(categorias, times(1)).findActiveByUser(TransactionMother.USUARIO_B, ALCANCES_DE_GASTO);
        verify(categorias, times(1)).findActiveByUser(TransactionMother.USUARIO_C, ALCANCES_DE_GASTO);
        verify(repositorio).saveAll(anyList(), anyList(), deOtros.capture());
        assertThat(deOtros.getValue())
                .extracting(Transaction::userId, Transaction::categoryId)
                .containsExactly(
                        Tuple.tuple(TransactionMother.USUARIO_B, MERCADO_DE_B),
                        Tuple.tuple(TransactionMother.USUARIO_B, MERCADO_DE_B),
                        Tuple.tuple(TransactionMother.USUARIO_C, null));
    }

    @Test
    void unLoteSinPartesNoConsultaLasCategoriasDeNadieMas() {
        StepVerifier.create(useCase().create(TransactionMother.USER_ID, TransactionOrigin.WEB,
                        TransactionStatus.CONFIRMED, List.of(TransactionMother.unGasto().shares().build())))
                .expectNextCount(1)
                .verifyComplete();

        verify(categorias, never()).findActiveByUser(eq(TransactionMother.USUARIO_B), any());
        verify(categorias, never()).findActiveByUser(eq(TransactionMother.USUARIO_C), any());
    }

    @Test
    void unGastoSinPartesNoCreaPartesNiPendientesAjenos() {
        StepVerifier.create(useCase().create(TransactionMother.USER_ID, TransactionOrigin.WEB,
                        TransactionStatus.CONFIRMED, List.of(TransactionMother.unGasto().shares().build())))
                .expectNextCount(1)
                .verifyComplete();

        verify(repositorio).saveAll(anyList(), partes.capture(), deOtros.capture());
        assertThat(partes.getValue()).isEmpty();
        assertThat(deOtros.getValue()).isEmpty();
    }

    /** Las partes quedan en la moneda en que llego el gasto; cada quien convierte al aprobar (FIN-66). */
    @Test
    void lasPartesDeUnGastoEnOtraMonedaQuedanEnEsaMoneda() {
        when(tasas.resolve("USD", "COP", DIA)).thenReturn(Mono.just(tasa("USD", "COP", "4100")));
        CreateTransactionCommand gasto = TransactionMother.unGasto().amount(new BigDecimal("90")).currencyCode("usd")
                .shares(TransactionMother.parte(TransactionMother.AFILIACION_B, "30")).build();

        StepVerifier.create(useCase().create(TransactionMother.USER_ID, TransactionOrigin.WEB,
                        TransactionStatus.CONFIRMED, List.of(gasto)))
                .assertNext(t -> {
                    assertThat(t.status()).isEqualTo(TransactionStatus.PENDING);
                    assertThat(t.amount()).isEqualByComparingTo("369000");
                })
                .verifyComplete();

        verify(repositorio).saveAll(anyList(), partes.capture(), deOtros.capture());
        assertThat(partes.getValue()).singleElement()
                .satisfies(p -> {
                    assertThat(p.amount()).isEqualByComparingTo("30");
                    assertThat(p.currencyCode()).isEqualTo("USD");
                });
        assertThat(deOtros.getValue()).singleElement()
                .satisfies(p -> assertThat(p.currencyCode()).isEqualTo("USD"));
    }

    @Test
    void unaTransferenciaCompartidaQuedaComoGastoYCadaPersonaRecibeUnIngresoSinParte() {
        StepVerifier.create(useCase().create(TransactionMother.USER_ID, TransactionOrigin.WEB,
                        TransactionStatus.CONFIRMED, List.of(TransactionMother.unaTransferenciaCompartida().build())))
                .assertNext(t -> {
                    assertThat(t.type()).isEqualTo(TransactionType.EXPENSE);
                    assertThat(t.categoryId()).isEqualTo(TransactionMother.MERCADO_ID);
                    assertThat(t.destinationAccountId()).isNull();
                    assertThat(t.amount()).isEqualByComparingTo("100000");
                })
                .verifyComplete();

        verify(repositorio).saveAll(anyList(), partes.capture(), deOtros.capture());
        assertThat(partes.getValue()).isEmpty();
        assertThat(deOtros.getValue())
                .extracting(Transaction::userId, Transaction::type, Transaction::amount, Transaction::accountId,
                        Transaction::categoryId, Transaction::sharedByUserId, Transaction::shareId)
                .containsExactly(
                        Tuple.tuple(TransactionMother.USUARIO_B, TransactionType.INCOME, new BigDecimal("60000"), null,
                                null, TransactionMother.USER_ID, null),
                        Tuple.tuple(TransactionMother.USUARIO_C, TransactionType.INCOME, new BigDecimal("40000"), null,
                                null, TransactionMother.USER_ID, null));
        verify(categorias, never()).findActiveByUser(eq(TransactionMother.USUARIO_B), any());
        verify(categorias, never()).findActiveByUser(eq(TransactionMother.USUARIO_C), any());
    }

    @Test
    void unaTransferenciaCompartidaConUnaCategoriaDeIngresoSeRechaza() {
        CreateTransactionCommand transferencia = TransactionMother.unaTransferenciaCompartida()
                .categoryId(TransactionMother.SALARIO_ID.toString()).build();

        StepVerifier.create(useCase().create(TransactionMother.USER_ID, TransactionOrigin.WEB,
                        TransactionStatus.CONFIRMED, List.of(transferencia)))
                .expectErrorSatisfies(e -> assertThat(((DomainException) e).getErrors())
                        .extracting(DomainError::field).containsExactly("[0].categoryId"))
                .verify();
        verify(repositorio, never()).saveAll(any(), any(), any());
    }

    static Stream<Arguments> unaAfiliacionQueNoSirve() {
        return Stream.of(
                Arguments.of("inexistente o no aceptada", "60000000-0000-7000-8000-0000000000ff"),
                Arguments.of("mal formada", "abc"));
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("unaAfiliacionQueNoSirve")
    void unaAfiliacionQueNoEstaAceptadaRechazaElLoteSinGuardarNada(String caso, String afiliacion) {
        List<CreateTransactionCommand> lote = List.of(
                TransactionMother.unGasto().build(),
                TransactionMother.unGasto().shares(TransactionMother.parte(TransactionMother.AFILIACION_B, "100"),
                        TransactionMother.parte(afiliacion, "100")).build());

        StepVerifier.create(useCase().create(TransactionMother.USER_ID, TransactionOrigin.WEB,
                        TransactionStatus.CONFIRMED, lote))
                .expectErrorSatisfies(e -> assertThat(((DomainException) e).getErrors())
                        .extracting(DomainError::code, DomainError::field)
                        .containsExactly(Tuple.tuple("VALIDATION_ERROR", "[1].shares[1].affiliationId")))
                .verify();
        verify(repositorio, never()).saveAll(any(), any(), any());
    }

    @Test
    void unUsuarioGratisQueComparteRecibe403SinLeerNiGuardarNada() {
        when(planes.effective(TransactionMother.USER_ID)).thenReturn(Mono.just(Plan.FREE));
        CreateTransactionCommand gasto = TransactionMother.unGasto()
                .shares(TransactionMother.parte(TransactionMother.AFILIACION_B, "100")).build();

        StepVerifier.create(useCase().create(TransactionMother.USER_ID, TransactionOrigin.WEB,
                        TransactionStatus.CONFIRMED, List.of(gasto)))
                .expectErrorSatisfies(this::esElRechazoPorPlan)
                .verify();

        verify(repositorio, never()).saveAll(any(), any(), any());
        verify(cuentas, never()).findByUser(any(), eq(true));
        verifyNoInteractions(afiliaciones);
    }

    @Test
    void conPartesSoloEnUnElementoDelLoteTambienRecibe403() {
        when(planes.effective(TransactionMother.USER_ID)).thenReturn(Mono.just(Plan.FREE));
        List<CreateTransactionCommand> lote = List.of(
                TransactionMother.unGasto().build(),
                TransactionMother.unGasto().shares(TransactionMother.parte(TransactionMother.AFILIACION_B, "100")).build());

        StepVerifier.create(useCase().create(TransactionMother.USER_ID, TransactionOrigin.WEB,
                        TransactionStatus.CONFIRMED, lote))
                .expectErrorSatisfies(this::esElRechazoPorPlan)
                .verify();

        verify(repositorio, never()).saveAll(any(), any(), any());
    }

    @Test
    void unUsuarioGratisSinPartesRegistraYNoPideElPlan() {
        when(planes.effective(TransactionMother.USER_ID)).thenReturn(Mono.just(Plan.FREE));

        StepVerifier.create(useCase().create(TransactionMother.USER_ID, TransactionOrigin.WEB,
                        TransactionStatus.CONFIRMED, List.of(TransactionMother.unGasto().shares().build())))
                .expectNextCount(1)
                .verifyComplete();

        verifyNoInteractions(planes);
        verify(repositorio).saveAll(anyList(), anyList(), anyList());
    }

    @Test
    void unaPersonaGratisEnUnaParteEsUnErrorDeEsaParteYNoSeGuardaNada() {
        when(planes.effective(TransactionMother.USUARIO_C)).thenReturn(Mono.just(Plan.FREE));
        CreateTransactionCommand gasto = TransactionMother.unGasto()
                .shares(TransactionMother.parte(TransactionMother.AFILIACION_B, "100"),
                        TransactionMother.parte(TransactionMother.AFILIACION_C, "100")).build();

        StepVerifier.create(useCase().create(TransactionMother.USER_ID, TransactionOrigin.WEB,
                        TransactionStatus.CONFIRMED, List.of(gasto)))
                .expectErrorSatisfies(e -> {
                    DomainException rechazo = (DomainException) e;
                    assertThat(rechazo.getCategory()).isEqualTo(ErrorCategory.INVALID_INPUT);
                    assertThat(rechazo.getErrors())
                            .extracting(DomainError::code, DomainError::field)
                            .containsExactly(Tuple.tuple(ErrorCodes.FULL_ACCESS_REQUIRED.getCode(),
                                    "[0].shares[1].affiliationId"));
                })
                .verify();

        verify(repositorio, never()).saveAll(any(), any(), any());
    }

    @Test
    void laPersonaGratisYUnaCuentaAjenaSalenJuntasEnElMismoError() {
        when(planes.effective(TransactionMother.USUARIO_B)).thenReturn(Mono.just(Plan.FREE));
        List<CreateTransactionCommand> lote = List.of(
                TransactionMother.unGasto().shares(TransactionMother.parte(TransactionMother.AFILIACION_B, "100")).build(),
                TransactionMother.unGasto().accountId(TransactionMother.AJENA_ID.toString()).build());

        StepVerifier.create(useCase().create(TransactionMother.USER_ID, TransactionOrigin.WEB,
                        TransactionStatus.CONFIRMED, lote))
                .expectErrorSatisfies(e -> assertThat(((DomainException) e).getErrors())
                        .extracting(DomainError::code, DomainError::field)
                        .containsExactlyInAnyOrder(
                                Tuple.tuple(ErrorCodes.FULL_ACCESS_REQUIRED.getCode(), "[0].shares[0].affiliationId"),
                                Tuple.tuple(ErrorCodes.VALIDATION_ERROR.getCode(), "[1].accountId")))
                .verify();
    }

    @Test
    void laMismaPersonaEnDosElementosPideSuPlanUnaSolaVez() {
        List<CreateTransactionCommand> lote = List.of(
                TransactionMother.unGasto().shares(TransactionMother.parte(TransactionMother.AFILIACION_B, "100")).build(),
                TransactionMother.unGasto().shares(TransactionMother.parte(TransactionMother.AFILIACION_B, "200")).build());

        StepVerifier.create(useCase().create(TransactionMother.USER_ID, TransactionOrigin.WEB,
                        TransactionStatus.CONFIRMED, lote))
                .expectNextCount(2)
                .verifyComplete();

        verify(planes, times(1)).effective(TransactionMother.USUARIO_B);
        verify(planes, times(1)).effective(TransactionMother.USER_ID);
    }

    private void esElRechazoPorPlan(Throwable e) {
        DomainException rechazo = (DomainException) e;
        assertThat(rechazo.getCategory()).isEqualTo(ErrorCategory.FORBIDDEN);
        assertThat(rechazo.getErrors()).singleElement().satisfies(d -> {
            assertThat(d.code()).isEqualTo(ErrorCodes.FULL_ACCESS_REQUIRED.getCode());
            assertThat(d.field()).isEqualTo("plan");
        });
    }

    @Test
    void guardaElLoteEnOrdenYLoDevuelveEnElMismoOrden() {
        List<CreateTransactionCommand> lote = List.of(
                TransactionMother.unIngreso().build(),
                TransactionMother.unaTransferencia().build(),
                TransactionMother.unGasto().build());

        StepVerifier.create(useCase().create(TransactionMother.USER_ID, TransactionOrigin.WEB, TransactionStatus.CONFIRMED, lote))
                .assertNext(t -> assertThat(t.type()).isEqualTo(TransactionType.INCOME))
                .assertNext(t -> assertThat(t.type()).isEqualTo(TransactionType.TRANSFER))
                .assertNext(t -> assertThat(t.type()).isEqualTo(TransactionType.EXPENSE))
                .verifyComplete();

        verify(repositorio).saveAll(guardadas.capture(), anyList(), anyList());
        assertThat(guardadas.getValue()).extracting(Transaction::description)
                .containsExactly("Pago quincena", "Ahorro del mes", "Mercado de la semana");
    }

    @Test
    void unGastoQuedaConSuCategoriaEnCopYElInstanteDeLaFecha() {
        CreateTransactionCommand gasto = TransactionMother.unGasto()
                .description("  Mercado  ").notes("Pagado en efectivo").currencyCode("cop").build();

        StepVerifier.create(useCase().create(TransactionMother.USER_ID, TransactionOrigin.WEB, TransactionStatus.CONFIRMED, List.of(gasto)))
                .assertNext(t -> {
                    assertThat(t.id().version()).isEqualTo(7);
                    assertThat(t.userId()).isEqualTo(TransactionMother.USER_ID);
                    assertThat(t.accountId()).isEqualTo(TransactionMother.ORIGEN_ID);
                    assertThat(t.categoryId()).isEqualTo(TransactionMother.MERCADO_ID);
                    assertThat(t.destinationAccountId()).isNull();
                    assertThat(t.amount()).isEqualByComparingTo("50000");
                    assertThat(t.currencyCode()).isEqualTo("COP");
                    assertThat(t.description()).isEqualTo("Mercado");
                    assertThat(t.notes()).isEqualTo("Pagado en efectivo");
                    assertThat(t.occurredAt()).isEqualTo(Instant.parse("2026-09-20T15:15:00Z"));
                })
                .verifyComplete();
    }

    @Test
    void elAltaNuncaGuardaCuotasPlaneadas() {
        StepVerifier.create(useCase().create(TransactionMother.USER_ID, TransactionOrigin.TELEGRAM,
                        TransactionStatus.PENDING, List.of(TransactionMother.unGasto().build())))
                .assertNext(t -> assertThat(t.plannedInstallmentCount()).isNull())
                .verifyComplete();
    }

    @Test
    void todoLoQueEntraPorLaWebQuedaConfirmadoYConSuOrigen() {
        List<CreateTransactionCommand> lote = List.of(TransactionMother.unGasto().build(),
                TransactionMother.unIngreso().build(), TransactionMother.unaTransferencia().build());

        StepVerifier.create(useCase().create(TransactionMother.USER_ID, TransactionOrigin.WEB, TransactionStatus.CONFIRMED, lote))
                .assertNext(t -> assertThat(t).extracting(Transaction::status, Transaction::origin)
                        .containsExactly(TransactionStatus.CONFIRMED, TransactionOrigin.WEB))
                .assertNext(t -> assertThat(t).extracting(Transaction::status, Transaction::origin)
                        .containsExactly(TransactionStatus.CONFIRMED, TransactionOrigin.WEB))
                .assertNext(t -> assertThat(t).extracting(Transaction::status, Transaction::origin)
                        .containsExactly(TransactionStatus.CONFIRMED, TransactionOrigin.WEB))
                .verifyComplete();
    }

    @Test
    void loQueRegistraElAsistenteQuedaPendienteYConOrigenTelegram() {
        List<CreateTransactionCommand> lote = List.of(TransactionMother.unGasto().build());

        StepVerifier.create(useCase().create(TransactionMother.USER_ID, TransactionOrigin.TELEGRAM, TransactionStatus.PENDING, lote))
                .assertNext(t -> assertThat(t).extracting(Transaction::status, Transaction::origin)
                        .containsExactly(TransactionStatus.PENDING, TransactionOrigin.TELEGRAM))
                .verifyComplete();
    }

    @Test
    void elEstadoLoPideQuienRegistraNoElOrigen() {
        List<CreateTransactionCommand> lote = List.of(TransactionMother.unGasto().build());

        StepVerifier.create(useCase().create(TransactionMother.USER_ID, TransactionOrigin.WEB, TransactionStatus.PENDING, lote))
                .assertNext(t -> assertThat(t).extracting(Transaction::status, Transaction::origin)
                        .containsExactly(TransactionStatus.PENDING, TransactionOrigin.WEB))
                .verifyComplete();
    }

    @Test
    void losPendientesDeUnLoteCompartenUnGrupoNuevo() {
        List<CreateTransactionCommand> lote = List.of(TransactionMother.unGasto().build(),
                TransactionMother.unIngreso().build());

        StepVerifier.create(useCase().create(TransactionMother.USER_ID, TransactionOrigin.TELEGRAM, TransactionStatus.PENDING, lote)
                        .collectList())
                .assertNext(guardados -> {
                    assertThat(guardados.get(0).groupId()).isNotNull();
                    assertThat(guardados).extracting(Transaction::groupId).containsOnly(guardados.get(0).groupId());
                })
                .verifyComplete();
    }

    @Test
    void unLoteSinPendientesNoTieneGrupo() {
        List<CreateTransactionCommand> lote = List.of(TransactionMother.unGasto().build(),
                TransactionMother.unIngreso().build());

        StepVerifier.create(useCase().create(TransactionMother.USER_ID, TransactionOrigin.WEB, TransactionStatus.CONFIRMED, lote))
                .assertNext(t -> assertThat(t.groupId()).isNull())
                .assertNext(t -> assertThat(t.groupId()).isNull())
                .verifyComplete();
    }

    @Test
    void enUnLoteConfirmadoSoloLosConvertidosQuedanPendientesYCompartenGrupo() {
        when(tasas.resolve("COP", "USD", DIA)).thenReturn(Mono.just(tasa("COP", "USD", "0.0002439024")));
        CreateTransactionCommand convertido = TransactionMother.unGasto().accountId(TransactionMother.USD_ID.toString())
                .amount(new BigDecimal("41000")).currencyCode("COP").build();
        List<CreateTransactionCommand> lote = List.of(convertido, TransactionMother.unGasto().build(), convertido);

        StepVerifier.create(useCase().create(TransactionMother.USER_ID, TransactionOrigin.WEB, TransactionStatus.CONFIRMED, lote)
                        .collectList())
                .assertNext(guardados -> {
                    assertThat(guardados).extracting(Transaction::status).containsExactly(TransactionStatus.PENDING,
                            TransactionStatus.CONFIRMED, TransactionStatus.PENDING);
                    assertThat(guardados.get(0).groupId()).isNotNull().isEqualTo(guardados.get(2).groupId());
                    assertThat(guardados.get(1).groupId()).isNull();
                })
                .verifyComplete();
    }

    @Test
    void dosLotesNoCompartenGrupo() {
        List<CreateTransactionCommand> lote = List.of(TransactionMother.unGasto().build());

        StepVerifier.create(Flux.concat(
                                useCase().create(TransactionMother.USER_ID, TransactionOrigin.TELEGRAM, TransactionStatus.PENDING, lote),
                                useCase().create(TransactionMother.USER_ID, TransactionOrigin.TELEGRAM, TransactionStatus.PENDING, lote))
                        .map(Transaction::groupId).distinct())
                .expectNextCount(2)
                .verifyComplete();
    }

    @Test
    void losIdsDelLoteCrecenEnElOrdenDelLote() {
        List<CreateTransactionCommand> lote = Collections.nCopies(50, TransactionMother.unIngreso().build());

        StepVerifier.create(useCase().create(TransactionMother.USER_ID, TransactionOrigin.WEB, TransactionStatus.CONFIRMED, lote)
                        .map(Transaction::id).collectList())
                .assertNext(ids -> assertThat(ids).isSorted())
                .verifyComplete();
    }

    @Test
    void unaTransferenciaLlevaDestinoYNoLlevaCategoria() {
        StepVerifier.create(useCase().create(TransactionMother.USER_ID, TransactionOrigin.WEB, TransactionStatus.CONFIRMED,
                        List.of(TransactionMother.unaTransferencia().build())))
                .assertNext(t -> {
                    assertThat(t.destinationAccountId()).isEqualTo(TransactionMother.DESTINO_ID);
                    assertThat(t.categoryId()).isNull();
                })
                .verifyComplete();
    }

    @ParameterizedTest(name = "occurredAt = [{0}]")
    @NullSource
    @ValueSource(strings = {"", "   "})
    void unElementoSinFechaQuedaConElInstanteDelReloj(String fecha) {
        StepVerifier.create(useCase().create(TransactionMother.USER_ID, TransactionOrigin.WEB, TransactionStatus.CONFIRMED,
                        List.of(TransactionMother.unGasto().occurredAt(fecha).build())))
                .assertNext(t -> assertThat(t.occurredAt()).isEqualTo(RELOJ.instant()))
                .verifyComplete();
    }

    /**
     * Con un reloj que avanza en cada lectura, leerlo por elemento daria tres instantes distintos: la
     * prueba es que se lee una vez por lote.
     */
    @Test
    void losElementosSinFechaDelLoteCompartenElMismoInstante() {
        Clock queAvanza = new RelojQueAvanza(RELOJ.instant());
        List<CreateTransactionCommand> lote = List.of(
                TransactionMother.unGasto().occurredAt(null).build(),
                TransactionMother.unIngreso().occurredAt(null).build(),
                TransactionMother.unGasto().occurredAt(null).build());

        StepVerifier.create(new CreateTransactionsUseCase(cuentas, categorias, monedas, repositorio, tasas, afiliaciones, planes, usuarios, cuentasRepositorio, transaccion, queAvanza)
                        .create(TransactionMother.USER_ID, TransactionOrigin.WEB, TransactionStatus.CONFIRMED, lote).map(Transaction::occurredAt).distinct())
                .expectNextCount(1)
                .verifyComplete();
    }

    @Test
    void unLoteMixtoConservaLaFechaExplicita() {
        List<CreateTransactionCommand> lote = List.of(
                TransactionMother.unGasto().build(),
                TransactionMother.unGasto().occurredAt(null).build());

        StepVerifier.create(useCase().create(TransactionMother.USER_ID, TransactionOrigin.WEB, TransactionStatus.CONFIRMED, lote))
                .assertNext(t -> assertThat(t.occurredAt()).isEqualTo(Instant.parse("2026-09-20T15:15:00Z")))
                .assertNext(t -> assertThat(t.occurredAt()).isEqualTo(RELOJ.instant()))
                .verifyComplete();
    }

    @Test
    void unaCategoriaDeAmbosAlcancesSirveParaGastoEIngreso() {
        List<CreateTransactionCommand> lote = List.of(
                TransactionMother.unGasto().categoryId(TransactionMother.AMBAS_ID.toString()).build(),
                TransactionMother.unIngreso().categoryId(TransactionMother.AMBAS_ID.toString()).build());

        StepVerifier.create(useCase().create(TransactionMother.USER_ID, TransactionOrigin.WEB, TransactionStatus.CONFIRMED, lote))
                .expectNextCount(2)
                .verifyComplete();
    }

    @Test
    void consultaLasCategoriasDeLosTresAlcances() {
        StepVerifier.create(useCase().create(TransactionMother.USER_ID, TransactionOrigin.WEB, TransactionStatus.CONFIRMED,
                        List.of(TransactionMother.unGasto().build())))
                .expectNextCount(1)
                .verifyComplete();

        verify(categorias).findActiveByUser(TransactionMother.USER_ID, EnumSet.allOf(CategoryScope.class));
    }

    @Test
    void cadaMovimientoRecibeSuPropioId() {
        List<CreateTransactionCommand> lote = Collections.nCopies(3, TransactionMother.unGasto().build());

        StepVerifier.create(useCase().create(TransactionMother.USER_ID, TransactionOrigin.WEB, TransactionStatus.CONFIRMED, lote).map(Transaction::id).distinct())
                .expectNextCount(3)
                .verifyComplete();
    }

    @Test
    void aceptaElTopeDeQuinientos() {
        List<CreateTransactionCommand> lote = Collections.nCopies(500, TransactionMother.unIngreso().build());

        StepVerifier.create(useCase().create(TransactionMother.USER_ID, TransactionOrigin.WEB, TransactionStatus.CONFIRMED, lote))
                .expectNextCount(500)
                .verifyComplete();
    }

    /**
     * Lo que se decide con las cuentas y categorias del usuario. El formato de cada elemento lo prueba
     * CreateTransactionRequestTest, y el tamano del lote y los elementos nulos TransactionControllerTest.
     */
    static Stream<Arguments> unaReferenciaInvalida() {
        String ajena = TransactionMother.AJENA_ID.toString();
        String mercado = TransactionMother.MERCADO_ID.toString();
        String salario = TransactionMother.SALARIO_ID.toString();
        return Stream.of(
                Arguments.of("cuenta que no es UUID", TransactionMother.unGasto().accountId("abc"), "accountId"),
                Arguments.of("cuenta ajena", TransactionMother.unGasto().accountId(ajena), "accountId"),
                Arguments.of("cuenta desactivada",
                        TransactionMother.unGasto().accountId(TransactionMother.INACTIVA_ID.toString()),
                        "accountId"),
                Arguments.of("categoria que no es UUID", TransactionMother.unGasto().categoryId("x"), "categoryId"),
                Arguments.of("categoria ajena", TransactionMother.unGasto().categoryId(ajena), "categoryId"),
                Arguments.of("gasto con categoria de ingreso",
                        TransactionMother.unGasto().categoryId(salario), "categoryId"),
                Arguments.of("ingreso con categoria de gasto",
                        TransactionMother.unIngreso().categoryId(mercado), "categoryId"),
                Arguments.of("transferencia a cuenta ajena",
                        TransactionMother.unaTransferencia().destinationAccountId(ajena), "destinationAccountId"),
                Arguments.of("transferencia a cuenta desactivada",
                        TransactionMother.unaTransferencia()
                                .destinationAccountId(TransactionMother.INACTIVA_ID.toString()),
                        "destinationAccountId"),
                Arguments.of("moneda que no esta activa en el catalogo",
                        TransactionMother.unGasto().currencyCode("XYZ"), "currencyCode"),
                Arguments.of("monto de destino entre dos cuentas en COP",
                        TransactionMother.unaTransferencia().destinationAmount(BigDecimal.TEN), "destinationAmount"));
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("unaReferenciaInvalida")
    void rechazaLaReferenciaConSuIndiceSinGuardarNada(String caso, TransactionMother.Elemento elemento,
            String campo) {
        List<CreateTransactionCommand> lote = List.of(TransactionMother.unIngreso().build(), elemento.build());

        StepVerifier.create(useCase().create(TransactionMother.USER_ID, TransactionOrigin.WEB, TransactionStatus.CONFIRMED, lote))
                .expectErrorSatisfies(error -> {
                    DomainException bre = (DomainException) error;
                    assertThat(bre.getCategory()).isEqualTo(ErrorCategory.INVALID_INPUT);
                    assertThat(bre.getErrors())
                            .extracting(DomainError::field)
                            .containsExactly("[1]." + campo);
                    assertThat(bre.getErrors())
                            .extracting(DomainError::code)
                            .containsOnly(ErrorCodes.VALIDATION_ERROR.getCode());
                })
                .verify();

        verify(repositorio, never()).saveAll(any(), any(), any());
    }

    @Test
    void reportaTodosLosErroresDeTodosLosElementosJuntos() {
        List<CreateTransactionCommand> lote = List.of(
                TransactionMother.unGasto().build(),
                TransactionMother.unGasto().accountId(TransactionMother.AJENA_ID.toString()).build(),
                TransactionMother.unaTransferencia().destinationAccountId(TransactionMother.INACTIVA_ID.toString()).build(),
                TransactionMother.unIngreso().categoryId(TransactionMother.MERCADO_ID.toString()).build());

        StepVerifier.create(useCase().create(TransactionMother.USER_ID, TransactionOrigin.WEB, TransactionStatus.CONFIRMED, lote))
                .expectErrorSatisfies(error -> assertThat(((DomainException) error)
                        .getErrors())
                        .extracting(DomainError::field)
                        .containsExactly("[1].accountId", "[2].destinationAccountId", "[3].categoryId"))
                .verify();

        verify(repositorio, never()).saveAll(any(), any(), any());
    }

    /** La descripcion se guarda recortada: los espacios del borde no son parte de ella. */
    @Test
    void guardaLaDescripcionRecortada() {
        StepVerifier.create(useCase().create(TransactionMother.USER_ID, TransactionOrigin.WEB, TransactionStatus.CONFIRMED,
                        List.of(TransactionMother.unGasto().description("  Mercado  ").build())))
                .assertNext(movimiento -> assertThat(movimiento.description()).isEqualTo("Mercado"))
                .verifyComplete();
    }

    @Test
    void propagaElFalloDelRepositorio() {
        when(repositorio.saveAll(anyList(), anyList(), anyList())).thenReturn(Flux.error(new IllegalStateException("se cayo la base")));

        StepVerifier.create(useCase().create(TransactionMother.USER_ID, TransactionOrigin.WEB, TransactionStatus.CONFIRMED,
                        List.of(TransactionMother.unGasto().build())))
                .expectErrorMessage("se cayo la base")
                .verify();
    }

    @Test
    void noHaceNadaHastaQueAlguienSeSuscribe() {
        useCase().create(TransactionMother.USER_ID, TransactionOrigin.WEB, TransactionStatus.CONFIRMED, List.of(TransactionMother.unGasto().build()));

        verifyNoInteractions(cuentas, categorias, repositorio);
    }

    /** FA-122: la tasa del dia se pide antes de guardar, para que el equivalente en USD de lo reciente no quede viejo. */
    @Test
    void pideLaTasaDeHoyAntesDeGuardarCuandoHayUnElementoDeHoy() {
        StepVerifier.create(useCase().create(TransactionMother.USER_ID, TransactionOrigin.WEB, TransactionStatus.CONFIRMED,
                        List.of(TransactionMother.unGasto().build(), TransactionMother.unGasto().occurredAt(null).build())))
                .expectNextCount(2)
                .verifyComplete();

        InOrder orden = inOrder(tasas, repositorio);
        orden.verify(tasas).refreshToday(Set.of("COP"));
        orden.verify(repositorio).saveAll(anyList(), anyList(), anyList());
    }

    @Test
    void pideLaTasaDeHoyCuandoHayUnElementoProgramado() {
        StepVerifier.create(useCase().create(TransactionMother.USER_ID, TransactionOrigin.WEB, TransactionStatus.CONFIRMED,
                        List.of(TransactionMother.unGasto().occurredAt("2026-10-15T10:00:00-05:00").build())))
                .expectNextCount(1)
                .verifyComplete();

        verify(tasas).refreshToday(Set.of("COP"));
    }

    @Test
    void noPideLaTasaDeHoyCuandoTodoEsPasado() {
        StepVerifier.create(useCase().create(TransactionMother.USER_ID, TransactionOrigin.WEB, TransactionStatus.CONFIRMED,
                        List.of(TransactionMother.unGasto().build())))
                .expectNextCount(1)
                .verifyComplete();

        verifyNoInteractions(tasas);
    }

    @Test
    void noPideLaTasaDeHoySiElLoteEsInvalido() {
        StepVerifier.create(useCase().create(TransactionMother.USER_ID, TransactionOrigin.WEB, TransactionStatus.CONFIRMED,
                        List.of(TransactionMother.unGasto().occurredAt(null).accountId("no-es-un-uuid").build())))
                .expectError(DomainException.class)
                .verify();

        verifyNoInteractions(tasas);
    }

    /** FA-51: el movimiento se registra en la moneda de su cuenta. */
    @Test
    void unGastoEnUnaCuentaEnUsdQuedaEnUsdSinConvertir() {
        CreateTransactionCommand gasto = TransactionMother.unGasto().accountId(TransactionMother.USD_ID.toString())
                .amount(new BigDecimal("25")).currencyCode(" usd ").build();

        StepVerifier.create(useCase().create(TransactionMother.USER_ID, TransactionOrigin.WEB, TransactionStatus.CONFIRMED, List.of(gasto)))
                .assertNext(t -> {
                    assertThat(t.currencyCode()).isEqualTo("USD");
                    assertThat(t.amount()).isEqualByComparingTo("25");
                    assertThat(t.status()).isEqualTo(TransactionStatus.CONFIRMED);
                    assertThat(t.original()).isNull();
                    assertThat(t.destinationAmount()).isNull();
                })
                .verifyComplete();

        verify(tasas, never()).resolve(any(), any(), any());
    }

    @Test
    void unGastoEnOtraMonedaSeConvierteALaDeLaCuentaYQuedaPendiente() {
        when(tasas.resolve("COP", "USD", DIA)).thenReturn(Mono.just(tasa("COP", "USD", "0.0002439024")));
        CreateTransactionCommand gasto = TransactionMother.unGasto().accountId(TransactionMother.USD_ID.toString())
                .amount(new BigDecimal("41000")).currencyCode("cop").build();

        StepVerifier.create(useCase().create(TransactionMother.USER_ID, TransactionOrigin.WEB, TransactionStatus.CONFIRMED, List.of(gasto)))
                .assertNext(t -> {
                    assertThat(t.currencyCode()).isEqualTo("USD");
                    assertThat(t.amount()).isEqualTo(new BigDecimal("10.00"));
                    assertThat(t.status()).isEqualTo(TransactionStatus.PENDING);
                    assertThat(t.origin()).isEqualTo(TransactionOrigin.WEB);
                    assertThat(t.original()).isEqualTo(new OriginalAmount(new BigDecimal("41000"), "COP"));
                })
                .verifyComplete();
    }

    @Test
    void elConvertidoSeRedondeaALosDecimalesDeLaMonedaDeLaCuenta() {
        when(tasas.resolve("USD", "COP", DIA)).thenReturn(Mono.just(tasa("USD", "COP", "4100.5")));
        CreateTransactionCommand gasto = TransactionMother.unGasto().amount(new BigDecimal("10")).currencyCode("USD")
                .build();

        StepVerifier.create(useCase().create(TransactionMother.USER_ID, TransactionOrigin.WEB, TransactionStatus.CONFIRMED, List.of(gasto)))
                .assertNext(t -> assertThat(t.amount()).isEqualTo(new BigDecimal("41005")))
                .verifyComplete();
    }

    @Test
    void unaTransferenciaEntreMonedasConMontoDeDestinoQuedaConfirmadaSinConsultarTasas() {
        CreateTransactionCommand transferencia = TransactionMother.unaTransferencia()
                .destinationAccountId(TransactionMother.USD_ID.toString()).amount(new BigDecimal("410000"))
                .destinationAmount(new BigDecimal("95")).build();

        StepVerifier.create(useCase().create(TransactionMother.USER_ID, TransactionOrigin.WEB, TransactionStatus.CONFIRMED, List.of(transferencia)))
                .assertNext(t -> {
                    assertThat(t.status()).isEqualTo(TransactionStatus.CONFIRMED);
                    assertThat(t.currencyCode()).isEqualTo("COP");
                    assertThat(t.destinationAmount()).isEqualByComparingTo("95");
                    assertThat(t.original()).isNull();
                })
                .verifyComplete();

        verify(tasas, never()).resolve(any(), any(), any());
    }

    @Test
    void unaTransferenciaEntreMonedasSinMontoDeDestinoLoCalculaYQuedaPendiente() {
        when(tasas.resolve("USD", "COP", DIA)).thenReturn(Mono.just(tasa("USD", "COP", "4100")));
        CreateTransactionCommand transferencia = TransactionMother.unaTransferencia()
                .accountId(TransactionMother.USD_ID.toString()).destinationAccountId(TransactionMother.ORIGEN_ID.toString())
                .amount(new BigDecimal("10")).build();

        StepVerifier.create(useCase().create(TransactionMother.USER_ID, TransactionOrigin.WEB, TransactionStatus.CONFIRMED, List.of(transferencia)))
                .assertNext(t -> {
                    assertThat(t.currencyCode()).isEqualTo("USD");
                    assertThat(t.amount()).isEqualByComparingTo("10");
                    assertThat(t.destinationAmount()).isEqualTo(new BigDecimal("41000"));
                    assertThat(t.status()).isEqualTo(TransactionStatus.PENDING);
                    assertThat(t.original()).isNull();
                })
                .verifyComplete();
    }

    /** Diez dolares pagados desde la cuenta en pesos: el origen se convierte, y el destino sale del convertido. */
    @Test
    void unaTransferenciaRecibidaEnLaMonedaDelDestinoConvierteLasDosPatas() {
        when(tasas.resolve("USD", "COP", DIA)).thenReturn(Mono.just(tasa("USD", "COP", "4100")));
        when(tasas.resolve("COP", "USD", DIA)).thenReturn(Mono.just(tasa("COP", "USD", "0.0002439024")));
        CreateTransactionCommand transferencia = TransactionMother.unaTransferencia()
                .destinationAccountId(TransactionMother.USD_ID.toString()).amount(new BigDecimal("10"))
                .currencyCode("USD").build();

        StepVerifier.create(useCase().create(TransactionMother.USER_ID, TransactionOrigin.WEB, TransactionStatus.CONFIRMED, List.of(transferencia)))
                .assertNext(t -> {
                    assertThat(t.currencyCode()).isEqualTo("COP");
                    assertThat(t.amount()).isEqualTo(new BigDecimal("41000"));
                    assertThat(t.original()).isEqualTo(new OriginalAmount(new BigDecimal("10"), "USD"));
                    assertThat(t.destinationAmount()).isEqualTo(new BigDecimal("10.00"));
                    assertThat(t.status()).isEqualTo(TransactionStatus.PENDING);
                })
                .verifyComplete();
    }

    @Test
    void pideCadaTasaUnaVezPorParYFechaEnElLote() {
        when(tasas.resolve("COP", "USD", DIA)).thenReturn(Mono.just(tasa("COP", "USD", "0.0002439024")));
        CreateTransactionCommand gasto = TransactionMother.unGasto().accountId(TransactionMother.USD_ID.toString())
                .currencyCode("COP").build();

        StepVerifier.create(useCase().create(TransactionMother.USER_ID, TransactionOrigin.WEB, TransactionStatus.CONFIRMED, List.of(gasto, gasto, gasto)))
                .expectNextCount(3)
                .verifyComplete();

        verify(tasas, times(1)).resolve("COP", "USD", DIA);
    }

    @Test
    void sinNingunaTasaDelParRespondeElServicioExternoSinGuardarNada() {
        when(tasas.resolve("COP", "USD", DIA)).thenReturn(Mono.error(new DomainException(ErrorCategory.NOT_FOUND,
                ErrorCodes.NOT_FOUND, "No hay ninguna tasa de cambio de COP a USD", "date")));
        CreateTransactionCommand gasto = TransactionMother.unGasto().accountId(TransactionMother.USD_ID.toString())
                .currencyCode("COP").build();

        StepVerifier.create(useCase().create(TransactionMother.USER_ID, TransactionOrigin.WEB, TransactionStatus.CONFIRMED, List.of(gasto)))
                .expectErrorSatisfies(error -> {
                    DomainException bre = (DomainException) error;
                    assertThat(bre.getCategory()).isEqualTo(ErrorCategory.UPSTREAM_FAILURE);
                    assertThat(bre.getErrors()).extracting(DomainError::code, DomainError::field)
                            .containsExactly(Tuple.tuple(ErrorCodes.EXTERNAL_SERVICE_ERROR.getCode(), "server"));
                })
                .verify();

        verify(repositorio, never()).saveAll(any(), any(), any());
    }

    private static final LocalDate DIA = LocalDate.of(2026, 9, 20);

    private static ExchangeRate tasa(String desde, String hacia, String valor) {
        return new ExchangeRate(desde, hacia, DIA, new BigDecimal(valor), DIA);
    }

    @Test
    void usaElSaldoDeLasCuentasBloqueadasDentroDeLaTransaccionYNoElDeLaLecturaInicial() {
        Account conSaldoReducido = new Account(TransactionMother.ORIGEN_ID, "Efectivo", AccountType.CASH, "COP",
                new BigDecimal("500000"), new BigDecimal("500000"), null, null, null, null, true);
        when(cuentasRepositorio.findActiveByIdsAndUserForUpdate(Set.of(TransactionMother.ORIGEN_ID), TransactionMother.USER_ID))
                .thenReturn(Flux.just(conSaldoReducido));
        CreateTransactionCommand gasto = TransactionMother.unGasto().amount(new BigDecimal("800000")).build();

        StepVerifier.create(useCase().create(TransactionMother.USER_ID, TransactionOrigin.WEB,
                        TransactionStatus.CONFIRMED, List.of(gasto)))
                .expectErrorSatisfies(error -> {
                    DomainException bre = (DomainException) error;
                    assertThat(bre.getCategory()).isEqualTo(ErrorCategory.CONFLICT);
                    assertThat(bre.getErrors())
                            .extracting(DomainError::code, DomainError::field, TextoEnEspanol::es)
                            .containsExactly(Tuple.tuple(ErrorCodes.INSUFFICIENT_FUNDS.getCode(), "[0].amount",
                                    "Saldo insuficiente en Efectivo: quedaría en -300000 COP"));
                })
                .verify();

        verify(transaccion).transactional(any(Flux.class));
        verify(cuentasRepositorio).findActiveByIdsAndUserForUpdate(Set.of(TransactionMother.ORIGEN_ID),
                TransactionMother.USER_ID);
        verify(repositorio, never()).saveAll(anyList(), anyList(), anyList());
    }

    @Test
    void siLaCuentaDesaparecioAlBloquearRechazaElLoteSinGuardarNada() {
        when(cuentasRepositorio.findActiveByIdsAndUserForUpdate(Set.of(TransactionMother.ORIGEN_ID),
                TransactionMother.USER_ID))
                .thenReturn(Flux.empty());
        CreateTransactionCommand gasto = TransactionMother.unGasto().amount(new BigDecimal("10000")).build();

        StepVerifier.create(useCase().create(TransactionMother.USER_ID, TransactionOrigin.WEB,
                        TransactionStatus.CONFIRMED, List.of(gasto)))
                .expectErrorSatisfies(error -> {
                    DomainException bre = (DomainException) error;
                    assertThat(bre.getCategory()).isEqualTo(ErrorCategory.INVALID_INPUT);
                    assertThat(bre.getErrors())
                            .extracting(DomainError::code, DomainError::field, TextoEnEspanol::es)
                            .containsExactly(Tuple.tuple(ErrorCodes.VALIDATION_ERROR.getCode(), "[0].accountId",
                                    "La cuenta no existe"));
                })
                .verify();

        verify(repositorio, never()).saveAll(anyList(), anyList(), anyList());
    }

    @Test
    void siLaCuentaDestinoDesaparecioAlBloquearRechazaLaTransferenciaSinGuardarNada() {
        when(cuentasRepositorio.findActiveByIdsAndUserForUpdate(
                Set.of(TransactionMother.ORIGEN_ID, TransactionMother.DESTINO_ID), TransactionMother.USER_ID))
                .thenReturn(Flux.just(TransactionMother.cuentasDelUsuario().getFirst()));
        CreateTransactionCommand transferencia = TransactionMother.unaTransferencia()
                .amount(new BigDecimal("10000")).build();

        StepVerifier.create(useCase().create(TransactionMother.USER_ID, TransactionOrigin.WEB,
                        TransactionStatus.CONFIRMED, List.of(transferencia)))
                .expectErrorSatisfies(error -> {
                    DomainException bre = (DomainException) error;
                    assertThat(bre.getCategory()).isEqualTo(ErrorCategory.INVALID_INPUT);
                    assertThat(bre.getErrors())
                            .extracting(DomainError::code, DomainError::field, TextoEnEspanol::es)
                            .containsExactly(Tuple.tuple(ErrorCodes.VALIDATION_ERROR.getCode(),
                                    "[0].destinationAccountId", "La cuenta destino no existe"));
                })
                .verify();

        verify(repositorio, never()).saveAll(anyList(), anyList(), anyList());
    }

    @Test
    void pideLasTasasAntesDeLaTransaccionYBloqueaAntesDeGuardar() {
        when(tasas.resolve("USD", "COP", DIA)).thenReturn(Mono.just(tasa("USD", "COP", "4100")));
        List<CreateTransactionCommand> lote = List.of(
                TransactionMother.unGasto().currencyCode("USD").amount(new BigDecimal("10")).build(),
                TransactionMother.unGasto().occurredAt(null).amount(new BigDecimal("5000")).build());

        StepVerifier.create(useCase().create(TransactionMother.USER_ID, TransactionOrigin.WEB,
                        TransactionStatus.CONFIRMED, lote))
                .expectNextCount(2)
                .verifyComplete();

        InOrder orden = inOrder(tasas, transaccion, cuentasRepositorio, repositorio);
        orden.verify(tasas).resolve("USD", "COP", DIA);
        orden.verify(tasas).refreshToday(Set.of("COP"));
        orden.verify(transaccion).transactional(any(Flux.class));
        orden.verify(cuentasRepositorio).findActiveByIdsAndUserForUpdate(Set.of(TransactionMother.ORIGEN_ID),
                TransactionMother.USER_ID);
        orden.verify(repositorio).saveAll(anyList(), anyList(), anyList());
    }

    @Test
    void unGastoMayorQueElSaldoRechazaElLoteSinGuardarNada() {
        List<CreateTransactionCommand> lote = List.of(TransactionMother.unIngreso().build(),
                TransactionMother.unGasto().amount(new BigDecimal("1300000")).build());

        StepVerifier.create(useCase().create(TransactionMother.USER_ID, TransactionOrigin.WEB, TransactionStatus.CONFIRMED, lote))
                .expectErrorSatisfies(error -> {
                    DomainException bre = (DomainException) error;
                    assertThat(bre.getCategory()).isEqualTo(ErrorCategory.CONFLICT);
                    assertThat(bre.getErrors())
                            .extracting(DomainError::code, DomainError::field, TextoEnEspanol::es)
                            .containsExactly(Tuple.tuple(ErrorCodes.INSUFFICIENT_FUNDS.getCode(), "[1].amount",
                                    "Saldo insuficiente en Efectivo: quedaría en -100000 COP"));
                })
                .verify();
        verify(repositorio, never()).saveAll(anyList(), anyList(), anyList());
    }

    @Test
    void unIngresoDelMismoLoteCompensaElGasto() {
        List<CreateTransactionCommand> lote = List.of(
                TransactionMother.unGasto().amount(new BigDecimal("1100000")).build(),
                TransactionMother.unIngreso().build());

        StepVerifier.create(useCase().create(TransactionMother.USER_ID, TransactionOrigin.WEB, TransactionStatus.CONFIRMED, lote))
                .expectNextCount(2)
                .verifyComplete();
    }

    @Test
    void unGastoProgramadoNoSeValidaContraElSaldo() {
        CreateTransactionCommand programado = TransactionMother.unGasto().amount(new BigDecimal("5000000"))
                .occurredAt("2026-12-01T10:00:00-05:00").build();

        StepVerifier.create(useCase().create(TransactionMother.USER_ID, TransactionOrigin.WEB, TransactionStatus.CONFIRMED, List.of(programado)))
                .expectNextCount(1)
                .verifyComplete();
    }

    @Test
    void loQueQuedaPendienteNoSeValidaContraElSaldo() {
        CreateTransactionCommand gasto = TransactionMother.unGasto().amount(new BigDecimal("5000000")).build();

        StepVerifier.create(useCase().create(TransactionMother.USER_ID, TransactionOrigin.TELEGRAM, TransactionStatus.PENDING, List.of(gasto)))
                .expectNextCount(1)
                .verifyComplete();
    }

    private static final UUID SIN_CORTE_ID = UUID.fromString("20000000-0000-7000-8000-0000000000c1");

    /** La Visa con corte y pago y una tarjeta sin dia de corte, ademas de las cuentas de siempre. */
    private void conTarjetas() {
        List<Account> todas = new ArrayList<>(TransactionMother.cuentasDelUsuario());
        todas.add(AccountMother.visa());
        todas.add(new Account(SIN_CORTE_ID, "Visa sin corte", AccountType.CREDIT, "COP", BigDecimal.ZERO,
                BigDecimal.ZERO, new BigDecimal("1000000"), null, 5, null, true));
        when(cuentas.findByUser(TransactionMother.USER_ID, true)).thenReturn(Flux.fromIterable(todas));
        when(cuentasRepositorio.findActiveByIdsAndUserForUpdate(any(), eq(TransactionMother.USER_ID)))
                .thenAnswer(invocacion -> {
                    Collection<UUID> ids = invocacion.getArgument(0);
                    return Flux.fromIterable(todas).filter(c -> ids.contains(c.id()));
                });
        when(usuarios.findActiveProfile(TransactionMother.USER_ID)).thenReturn(Mono.just(new UserProfile(
                TransactionMother.USER_ID, "ana@ejemplo.com", "Ana", null, null, "COP", "America/Bogota",
                Language.ES, DateFormat.DMY, NumberFormat.DOT_COMMA, true, false, false)));
    }

    private static TransactionMother.Elemento gastoEnTarjeta(int cuotas) {
        return TransactionMother.unGasto().accountId(AccountMother.VISA_ID.toString())
                .amount(new BigDecimal("300000")).plannedInstallmentCount(cuotas);
    }

    @Test
    void unGastoPendienteDeTarjetaGuardaSusCuotas() {
        conTarjetas();

        StepVerifier.create(useCase().create(TransactionMother.USER_ID, TransactionOrigin.TELEGRAM,
                        TransactionStatus.PENDING, List.of(gastoEnTarjeta(3).build())))
                .assertNext(t -> assertThat(t.plannedInstallmentCount()).isEqualTo(3))
                .verifyComplete();

        verify(repositorio).saveAll(guardadas.capture(), anyList(), anyList());
        assertThat(guardadas.getValue()).extracting(Transaction::plannedInstallmentCount).containsExactly(3);
    }

    @Test
    void sinCuotasGuardaNuloYNoConsultaAlUsuario() {
        StepVerifier.create(useCase().create(TransactionMother.USER_ID, TransactionOrigin.TELEGRAM,
                        TransactionStatus.PENDING, List.of(TransactionMother.unGasto().build())))
                .assertNext(t -> assertThat(t.plannedInstallmentCount()).isNull())
                .verifyComplete();

        verifyNoInteractions(usuarios);
    }

    @Test
    void unaCuotaEsUnGastoNormalYNoConsultaAlUsuario() {
        conTarjetas();

        StepVerifier.create(useCase().create(TransactionMother.USER_ID, TransactionOrigin.TELEGRAM,
                        TransactionStatus.PENDING, List.of(gastoEnTarjeta(1).build())))
                .assertNext(t -> assertThat(t.plannedInstallmentCount()).isNull())
                .verifyComplete();

        verifyNoInteractions(usuarios);
    }

    static Stream<Arguments> cuotasQueSeRechazan() {
        String visa = AccountMother.VISA_ID.toString();
        return Stream.of(
                Arguments.of("una cuenta que no es tarjeta",
                        gastoEnTarjeta(3).accountId(TransactionMother.ORIGEN_ID.toString()),
                        TransactionStatus.PENDING, "error.cuotas.solo-tarjeta"),
                Arguments.of("una tarjeta sin dia de corte", gastoEnTarjeta(3).accountId(SIN_CORTE_ID.toString()),
                        TransactionStatus.PENDING, "error.cuotas.tarjeta-sin-dias"),
                Arguments.of("un ingreso", gastoEnTarjeta(3).type("INCOME")
                        .categoryId(TransactionMother.SALARIO_ID.toString()), TransactionStatus.PENDING,
                        "error.cuotas-planeadas.solo-gasto-pendiente"),
                Arguments.of("un lote confirmado", gastoEnTarjeta(3), TransactionStatus.CONFIRMED,
                        "error.cuotas-planeadas.solo-gasto-pendiente"),
                Arguments.of("una fecha de manana en la zona del perfil",
                        gastoEnTarjeta(3).occurredAt("2026-09-27T10:00:00-05:00"), TransactionStatus.PENDING,
                        "error.cuotas-planeadas.fecha-futura"),
                Arguments.of("un monto bajo la unidad minima por cuota",
                        gastoEnTarjeta(3).amount(new BigDecimal("2")).accountId(visa), TransactionStatus.PENDING,
                        "error.compra.monto-minimo"));
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("cuotasQueSeRechazan")
    void unaCuotaQueNoSirveRechazaElLoteSobreElCampoDeSuElemento(String caso, TransactionMother.Elemento elemento,
            TransactionStatus estado, String clave) {
        conTarjetas();

        StepVerifier.create(useCase().create(TransactionMother.USER_ID, TransactionOrigin.TELEGRAM, estado,
                        List.of(elemento.build())))
                .expectErrorSatisfies(e -> {
                    DomainException error = (DomainException) e;
                    assertThat(error.getCategory()).isEqualTo(ErrorCategory.INVALID_INPUT);
                    assertThat(error.getErrors())
                            .extracting(DomainError::code, DomainError::clave, DomainError::field)
                            .containsExactly(Tuple.tuple(ErrorCodes.VALIDATION_ERROR.getCode(), clave,
                                    "[0].plannedInstallmentCount"));
                })
                .verify();
        verify(repositorio, never()).saveAll(any(), any(), any());
    }

    @Test
    void unErrorDeCuotasEnUnElementoNoOcultaElDeCuentaDeOtro() {
        conTarjetas();
        List<CreateTransactionCommand> lote = List.of(
                gastoEnTarjeta(3).accountId(TransactionMother.AJENA_ID.toString()).build(),
                gastoEnTarjeta(3).accountId(TransactionMother.ORIGEN_ID.toString()).build());

        StepVerifier.create(useCase().create(TransactionMother.USER_ID, TransactionOrigin.TELEGRAM,
                        TransactionStatus.PENDING, lote))
                .expectErrorSatisfies(e -> assertThat(((DomainException) e).getErrors())
                        .extracting(DomainError::field)
                        .containsExactlyInAnyOrder("[0].accountId", "[1].plannedInstallmentCount"))
                .verify();
    }

    private CreateTransactionsUseCase useCase() {
        return new CreateTransactionsUseCase(cuentas, categorias, monedas, repositorio, tasas, afiliaciones, planes,
                usuarios, cuentasRepositorio, transaccion, RELOJ);
    }

    /** Avanza un milisegundo en cada lectura. */
    private static final class RelojQueAvanza extends Clock {

        private Instant ahora;

        RelojQueAvanza(Instant inicio) {
            this.ahora = inicio;
        }

        @Override
        public Instant instant() {
            Instant leido = ahora;
            ahora = ahora.plus(1, ChronoUnit.MILLIS);
            return leido;
        }

        @Override
        public ZoneId getZone() {
            return RELOJ.getZone();
        }

        @Override
        public Clock withZone(ZoneId zone) {
            throw new UnsupportedOperationException();
        }
    }
}
