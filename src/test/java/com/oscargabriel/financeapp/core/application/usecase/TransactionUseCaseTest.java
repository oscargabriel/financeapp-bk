package com.oscargabriel.financeapp.core.application.usecase;

import static com.oscargabriel.financeapp.core.support.AccountMother.BOLSILLO_ID;
import static com.oscargabriel.financeapp.core.support.AccountMother.NOMINA_ID;
import static com.oscargabriel.financeapp.core.support.TransactionMother.AJENA_ID;
import static com.oscargabriel.financeapp.core.support.TransactionMother.DESTINO_ID;
import static com.oscargabriel.financeapp.core.support.TransactionMother.GASTO_GUARDADO_ID;
import static com.oscargabriel.financeapp.core.support.TransactionMother.INACTIVA_ID;
import static com.oscargabriel.financeapp.core.support.TransactionMother.INGRESO_GUARDADO_ID;
import static com.oscargabriel.financeapp.core.support.TransactionMother.MERCADO_ID;
import static com.oscargabriel.financeapp.core.support.TransactionMother.ORIGEN_ID;
import static com.oscargabriel.financeapp.core.support.TransactionMother.SALARIO_ID;
import static com.oscargabriel.financeapp.core.support.TransactionMother.TRANSFERENCIA_GUARDADA_ID;
import static com.oscargabriel.financeapp.core.support.TransactionMother.USD_ID;
import static com.oscargabriel.financeapp.core.support.TransactionMother.USER_ID;
import static com.oscargabriel.financeapp.core.support.TransactionMother.conEstado;
import static com.oscargabriel.financeapp.core.support.TransactionMother.conFecha;
import static com.oscargabriel.financeapp.core.support.TransactionMother.en;
import static com.oscargabriel.financeapp.core.support.TransactionMother.unGastoGuardado;
import static com.oscargabriel.financeapp.core.support.TransactionMother.unGastoGuardadoEn;
import static com.oscargabriel.financeapp.core.support.TransactionMother.unIngresoGuardado;
import static com.oscargabriel.financeapp.core.support.TransactionMother.unParche;
import static com.oscargabriel.financeapp.core.support.TransactionMother.unaTransferenciaGuardada;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Stream;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Captor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.transaction.reactive.TransactionalOperator;

import com.oscargabriel.financeapp.compartido.support.TextoEnEspanol;
import com.oscargabriel.financeapp.compartido.domain.exceptions.DomainException;
import com.oscargabriel.financeapp.compartido.domain.exceptions.ErrorCategory;
import com.oscargabriel.financeapp.compartido.domain.exceptions.ErrorCodes;
import com.oscargabriel.financeapp.compartido.domain.exceptions.DomainError;
import com.oscargabriel.financeapp.compartido.domain.model.DateFormat;
import com.oscargabriel.financeapp.compartido.domain.model.NumberFormat;
import com.oscargabriel.financeapp.compartido.support.RelojFijo;
import com.oscargabriel.financeapp.core.domain.model.Account;
import com.oscargabriel.financeapp.core.domain.model.AccountType;
import com.oscargabriel.financeapp.core.domain.model.CreateTransactionCommand;
import com.oscargabriel.financeapp.core.domain.model.InstallmentRef;
import com.oscargabriel.financeapp.core.domain.model.Language;
import com.oscargabriel.financeapp.core.domain.model.OriginalAmount;
import com.oscargabriel.financeapp.core.domain.model.Plan;
import com.oscargabriel.financeapp.core.domain.model.Transaction;
import com.oscargabriel.financeapp.core.domain.model.TransactionOrigin;
import com.oscargabriel.financeapp.core.domain.model.TransactionStatus;
import com.oscargabriel.financeapp.core.domain.model.TransactionType;
import com.oscargabriel.financeapp.core.domain.model.UpdateTransactionCommand;
import com.oscargabriel.financeapp.core.domain.model.UserProfile;
import com.oscargabriel.financeapp.core.domain.port.in.CreateTransactionsPort;
import com.oscargabriel.financeapp.core.domain.port.in.ResolvePlanPort;
import com.oscargabriel.financeapp.core.domain.port.out.AccountQueryPort;
import com.oscargabriel.financeapp.core.domain.port.out.AccountRepositoryPort;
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
class TransactionUseCaseTest {

    private static final Clock RELOJ = Clock.fixed(RelojFijo.AHORA, ZoneId.of("America/Bogota"));

    private static final UUID GRUPO_ID = UUID.fromString("71000000-0000-7000-8000-000000000001");

    @Mock
    private TransactionRepositoryPort repositorio;

    @Mock
    private AccountQueryPort cuentasDelUsuario;

    @Mock
    private CategoryQueryPort categoriasDelUsuario;

    @Mock
    private CreateTransactionsPort alta;

    @Mock
    private ResolvePlanPort planes;

    @Mock
    private CurrencyQueryPort monedas;

    @Mock
    private UserRepositoryPort usuarios;

    @Mock
    private AccountRepositoryPort cuentas;

    @Mock
    private TransactionalOperator transaccion;

    @Captor
    private ArgumentCaptor<Transaction> guardada;

    @SuppressWarnings("unchecked")
    @BeforeEach
    void conAccesoTotal() {
        lenient().when(planes.effective(any())).thenReturn(Mono.just(Plan.PAID));
        lenient().when(transaccion.transactional(any(Mono.class))).thenAnswer(invocacion -> invocacion.getArgument(0));
    }

    @Nested
    class Crear {

        @Test
        void delegaElLoteEnElAltaYDevuelveLoQueEsta() {
            List<CreateTransactionCommand> lote = List.of(TransactionMother.unGasto().build());
            Transaction creado = unGastoGuardado();
            when(alta.create(USER_ID, TransactionOrigin.WEB, TransactionStatus.CONFIRMED, lote))
                    .thenReturn(Flux.just(creado));

            StepVerifier.create(useCase().create(USER_ID, TransactionOrigin.WEB, TransactionStatus.CONFIRMED, lote))
                    .expectNext(creado)
                    .verifyComplete();
        }
    }

    @Nested
    class Actualizar {

        @BeforeEach
        void escenario() {
            lenient().when(cuentasDelUsuario.findByUser(USER_ID, true))
                    .thenReturn(Flux.fromIterable(TransactionMother.cuentasDelUsuario()));
            lenient().when(cuentas.findActiveByIdsAndUserForUpdate(any(), eq(USER_ID)))
                    .thenAnswer(invocacion -> {
                        Collection<UUID> ids = invocacion.getArgument(0);
                        return Flux.fromIterable(TransactionMother.cuentasDelUsuario())
                                .filter(c -> ids.contains(c.id()));
                    });
            lenient().when(categoriasDelUsuario.findActiveByUser(eq(USER_ID), any()))
                    .thenReturn(Flux.fromIterable(TransactionMother.categoriasDelUsuario()));
            lenient().when(repositorio.findByIdAndUserForUpdate(GASTO_GUARDADO_ID, USER_ID))
                    .thenReturn(Mono.just(unGastoGuardado()));
            lenient().when(repositorio.findByIdAndUserForUpdate(TRANSFERENCIA_GUARDADA_ID, USER_ID))
                    .thenReturn(Mono.just(unaTransferenciaGuardada()));
            lenient().when(repositorio.update(any())).thenReturn(Mono.just(true));
            lenient().when(repositorio.hasPendingShares(any())).thenReturn(Mono.just(false));
        }

        private Mono<Transaction> modificarGasto(UpdateTransactionCommand parche) {
            return useCase().update(USER_ID, GASTO_GUARDADO_ID, parche);
        }

        private Mono<Transaction> modificarTransferencia(UpdateTransactionCommand parche) {
            return useCase().update(USER_ID, TRANSFERENCIA_GUARDADA_ID, parche);
        }

        /** Un 400 con un solo error en el campo dado, y la fila sin tocar. */
        private void rechazaEn(Mono<Transaction> resultado, String campo) {
            StepVerifier.create(resultado)
                    .expectErrorSatisfies(error -> {
                        DomainException bre = (DomainException) error;
                        assertThat(bre.getCategory()).isEqualTo(ErrorCategory.INVALID_INPUT);
                        assertThat(bre.getErrors())
                                .extracting(DomainError::field, DomainError::code)
                                .containsExactly(tuple(campo,
                                        ErrorCodes.VALIDATION_ERROR.getCode()));
                    })
                    .verify();
            verify(repositorio, never()).update(any());
        }

        private void respondeNoEncontrado(Mono<Transaction> resultado) {
            StepVerifier.create(resultado)
                    .expectErrorSatisfies(error -> {
                        DomainException bre = (DomainException) error;
                        assertThat(bre.getCategory()).isEqualTo(ErrorCategory.NOT_FOUND);
                        assertThat(bre.getErrors())
                                .extracting(DomainError::field, DomainError::code)
                                .containsExactly(tuple("id",
                                        ErrorCodes.NOT_FOUND.getCode()));
                    })
                    .verify();
        }

        @Test
        void cambiaMontoYDescripcionYConservaElResto() {
            StepVerifier.create(modificarGasto(unParche().amount(new BigDecimal("45000"))
                            .description("  Fruta y verdura  ").build()))
                    .assertNext(movimiento -> {
                        assertThat(movimiento.amount()).isEqualByComparingTo("45000");
                        assertThat(movimiento.description()).isEqualTo("Fruta y verdura");
                        assertThat(movimiento.id()).isEqualTo(GASTO_GUARDADO_ID);
                        assertThat(movimiento.userId()).isEqualTo(USER_ID);
                        assertThat(movimiento.type()).isEqualTo(TransactionType.EXPENSE);
                        assertThat(movimiento.accountId()).isEqualTo(ORIGEN_ID);
                        assertThat(movimiento.categoryId()).isEqualTo(MERCADO_ID);
                        assertThat(movimiento.destinationAccountId()).isNull();
                        assertThat(movimiento.notes()).isEqualTo("En la plaza");
                        assertThat(movimiento.currencyCode()).isEqualTo("COP");
                        assertThat(movimiento.occurredAt()).isEqualTo(TransactionMother.INSTANTE);
                    })
                    .verifyComplete();

            verify(transaccion).transactional(any(Mono.class));
            verify(repositorio).findByIdAndUserForUpdate(GASTO_GUARDADO_ID, USER_ID);
            verify(repositorio, never()).findByIdAndUser(any(), any());
        }

        @Test
        void unaCuotaSigueEnSuCompraConSuNumero() {
            UUID compra = UUID.fromString("90000000-0000-7000-8000-000000000001");
            when(repositorio.findByIdAndUserForUpdate(GASTO_GUARDADO_ID, USER_ID))
                    .thenReturn(Mono.just(TransactionMother.cuota(unGastoGuardado(), compra)));

            StepVerifier.create(modificarGasto(unParche().amount(new BigDecimal("400000")).build()))
                    .assertNext(movimiento -> assertThat(movimiento.installment())
                            .isEqualTo(new InstallmentRef(compra, 2, 3, new BigDecimal("400000"))))
                    .verifyComplete();
        }

        @Test
        void guardaElMovimientoQueDevuelve() {
            StepVerifier.create(modificarGasto(unParche().description("Fruta y verdura").build()))
                    .expectNextCount(1)
                    .verifyComplete();

            verify(repositorio).update(guardada.capture());
            assertThat(guardada.getValue().description()).isEqualTo("Fruta y verdura");
            assertThat(guardada.getValue().amount()).isEqualByComparingTo("30000.5");
        }

        @Test
        void cambiaLaFechaYLaGuardaEnUtc() {
            StepVerifier.create(modificarGasto(unParche().occurredAt("2026-09-21T08:00:00-05:00").build()))
                    .assertNext(movimiento -> assertThat(movimiento.occurredAt())
                            .isEqualTo(Instant.parse("2026-09-21T13:00:00Z")))
                    .verifyComplete();
        }

        @Test
        void cambiaLaCuentaPorOtraPropia() {
            StepVerifier.create(modificarGasto(unParche().accountId(DESTINO_ID.toString()).build()))
                    .assertNext(movimiento -> assertThat(movimiento.accountId()).isEqualTo(DESTINO_ID))
                    .verifyComplete();
        }

        @Test
        void gastoATransferenciaVaciaLaCategoria() {
            StepVerifier.create(modificarGasto(unParche().type("transfer")
                            .destinationAccountId(DESTINO_ID.toString()).build()))
                    .assertNext(movimiento -> {
                        assertThat(movimiento.type()).isEqualTo(TransactionType.TRANSFER);
                        assertThat(movimiento.destinationAccountId()).isEqualTo(DESTINO_ID);
                        assertThat(movimiento.categoryId()).isNull();
                    })
                    .verifyComplete();
        }

        @Test
        void gastoATransferenciaSinDestinoSeRechaza() {
            rechazaEn(modificarGasto(unParche().type("TRANSFER").build()), "destinationAccountId");
        }

        @Test
        void transferenciaAGastoVaciaElDestino() {
            StepVerifier.create(modificarTransferencia(unParche().type("EXPENSE")
                            .categoryId(MERCADO_ID.toString()).build()))
                    .assertNext(movimiento -> {
                        assertThat(movimiento.type()).isEqualTo(TransactionType.EXPENSE);
                        assertThat(movimiento.categoryId()).isEqualTo(MERCADO_ID);
                        assertThat(movimiento.destinationAccountId()).isNull();
                    })
                    .verifyComplete();
        }

        @Test
        void transferenciaAGastoSinCategoriaSeRechaza() {
            rechazaEn(modificarTransferencia(unParche().type("EXPENSE").build()), "categoryId");
        }

        @Test
        void gastoAIngresoConservaLaCategoriaSiEsCompatible() {
            StepVerifier.create(modificarGasto(unParche().type("INCOME").categoryId(SALARIO_ID.toString()).build()))
                    .assertNext(movimiento -> {
                        assertThat(movimiento.type()).isEqualTo(TransactionType.INCOME);
                        assertThat(movimiento.categoryId()).isEqualTo(SALARIO_ID);
                    })
                    .verifyComplete();
        }

        @Test
        void gastoAIngresoConLaCategoriaDeGastoGuardadaSeRechaza() {
            rechazaEn(modificarGasto(unParche().type("INCOME").build()), "categoryId");
        }

        @Test
        void unaCategoriaEnUnaTransferenciaSeRechaza() {
            rechazaEn(modificarTransferencia(unParche().categoryId(MERCADO_ID.toString()).build()), "categoryId");
        }

        @Test
        void unaCuentaDestinoEnUnGastoSeRechaza() {
            rechazaEn(modificarGasto(unParche().destinationAccountId(DESTINO_ID.toString()).build()),
                    "destinationAccountId");
        }

        @Test
        void elOrigenNoPuedeSerElDestinoDeLaTransferencia() {
            rechazaEn(modificarTransferencia(unParche().accountId(DESTINO_ID.toString()).build()),
                    "destinationAccountId");
        }

        @Test
        void unaCuentaAjenaSeRechaza() {
            rechazaEn(modificarGasto(unParche().accountId(AJENA_ID.toString()).build()), "accountId");
        }

        @Test
        void unaCuentaMalFormadaSeRechazaComoInexistente() {
            rechazaEn(modificarGasto(unParche().accountId("abc").build()), "accountId");
        }

        @Test
        void unaCategoriaAjenaSeRechaza() {
            rechazaEn(modificarGasto(unParche().categoryId(UUID.randomUUID().toString()).build()), "categoryId");
        }

        /** FA-51: currencyCode no cambia, asi que la cuenta nueva tiene que estar en la moneda del movimiento. */
        @Test
        void unaCuentaEnOtraMonedaSeRechaza() {
            rechazaEn(modificarGasto(unParche().accountId(USD_ID.toString()).build()), "accountId");
        }

        @Test
        void unMontoDeDestinoEnUnGastoSeRechaza() {
            rechazaEn(modificarGasto(unParche().destinationAmount(BigDecimal.TEN).build()), "destinationAmount");
        }

        @Test
        void unMontoDeDestinoEntreCuentasDeLaMismaMonedaSeRechaza() {
            rechazaEn(modificarTransferencia(unParche().destinationAmount(BigDecimal.TEN).build()),
                    "destinationAmount");
        }

        @Test
        void gastoATransferenciaEntreMonedasSinMontoDeDestinoSeRechaza() {
            rechazaEn(modificarGasto(unParche().type("TRANSFER").destinationAccountId(USD_ID.toString()).build()),
                    "destinationAmount");
        }

        @Test
        void gastoATransferenciaEntreMonedasConMontoDeDestino() {
            StepVerifier.create(modificarGasto(unParche().type("TRANSFER").destinationAccountId(USD_ID.toString())
                            .destinationAmount(new BigDecimal("7.5")).build()))
                    .assertNext(movimiento -> {
                        assertThat(movimiento.destinationAccountId()).isEqualTo(USD_ID);
                        assertThat(movimiento.destinationAmount()).isEqualByComparingTo("7.5");
                    })
                    .verifyComplete();
        }

        @Test
        void ajustaElMontoDeDestinoDeUnaTransferenciaEntreMonedas() {
            transferenciaEntreMonedasGuardada();

            StepVerifier.create(modificarTransferencia(unParche().destinationAmount(new BigDecimal("90")).build()))
                    .assertNext(movimiento -> assertThat(movimiento.destinationAmount()).isEqualByComparingTo("90"))
                    .verifyComplete();
        }

        @Test
        void conservaElMontoDeDestinoMientrasElDestinoSigaEnSuMoneda() {
            transferenciaEntreMonedasGuardada();

            StepVerifier.create(modificarTransferencia(unParche().amount(new BigDecimal("400000")).build()))
                    .assertNext(movimiento -> assertThat(movimiento.destinationAmount()).isEqualByComparingTo("95"))
                    .verifyComplete();
        }

        @Test
        void unaTransferenciaEntreMonedasQuePasaAGastoPierdeElMontoDeDestino() {
            transferenciaEntreMonedasGuardada();

            StepVerifier.create(modificarTransferencia(unParche().type("EXPENSE").categoryId(MERCADO_ID.toString())
                            .build()))
                    .assertNext(movimiento -> {
                        assertThat(movimiento.destinationAccountId()).isNull();
                        assertThat(movimiento.destinationAmount()).isNull();
                    })
                    .verifyComplete();
        }

        @Test
        void unDestinoEnLaMonedaDelMovimientoPierdeElMontoDeDestino() {
            transferenciaEntreMonedasGuardada();

            StepVerifier.create(modificarTransferencia(unParche().destinationAccountId(DESTINO_ID.toString()).build()))
                    .assertNext(movimiento -> assertThat(movimiento.destinationAmount()).isNull())
                    .verifyComplete();
        }

        @Test
        void elMontoOriginalDeUnConvertidoNoCambiaAlAjustarElMonto() {
            OriginalAmount original = new OriginalAmount(new BigDecimal("8"), "USD");
            when(repositorio.findByIdAndUserForUpdate(GASTO_GUARDADO_ID, USER_ID))
                    .thenReturn(Mono.just(TransactionMother.convertidoDesde(unGastoGuardado(), original)));

            StepVerifier.create(modificarGasto(unParche().amount(new BigDecimal("32000")).build()))
                    .assertNext(movimiento -> {
                        assertThat(movimiento.amount()).isEqualByComparingTo("32000");
                        assertThat(movimiento.original()).isEqualTo(original);
                    })
                    .verifyComplete();
        }

        /** De Efectivo (COP) a la cuenta en USD, con 95 dolares de destino. */
        private void transferenciaEntreMonedasGuardada() {
            when(repositorio.findByIdAndUserForUpdate(TRANSFERENCIA_GUARDADA_ID, USER_ID)).thenReturn(Mono.just(
                    TransactionMother.haciaOtraMoneda(unaTransferenciaGuardada(), USD_ID, new BigDecimal("95"))));
        }

        @Test
        void reuneTodosLosErroresDelParche() {
            StepVerifier.create(modificarGasto(unParche().accountId(AJENA_ID.toString())
                            .destinationAccountId(DESTINO_ID.toString()).build()))
                    .expectErrorSatisfies(error -> assertThat(((DomainException) error)
                            .getErrors())
                            .extracting(DomainError::field)
                            .containsExactlyInAnyOrder("accountId", "destinationAccountId"))
                    .verify();
        }

        @Test
        void laCuentaGuardadaDesactivadaNoImpideCorregirLaDescripcion() {
            when(repositorio.findByIdAndUserForUpdate(GASTO_GUARDADO_ID, USER_ID))
                    .thenReturn(Mono.just(unGastoGuardadoEn(INACTIVA_ID)));

            StepVerifier.create(modificarGasto(unParche().description("Fruta").build()))
                    .assertNext(movimiento -> assertThat(movimiento.accountId()).isEqualTo(INACTIVA_ID))
                    .verifyComplete();
        }

        @Test
        void unMovimientoInexistenteOAjenoEsNoEncontrado() {
            when(repositorio.findByIdAndUserForUpdate(GASTO_GUARDADO_ID, USER_ID)).thenReturn(Mono.empty());

            respondeNoEncontrado(modificarGasto(unParche().description("Fruta").build()));
            verify(repositorio, never()).update(any());
        }

        @Test
        void siElMovimientoDesapareceAntesDelUpdateEsNoEncontrado() {
            when(repositorio.update(any())).thenReturn(Mono.just(false));

            respondeNoEncontrado(modificarGasto(unParche().description("Fruta").build()));
        }

        /** Las cuentas del usuario mas Nomina y Bolsillo con los saldos dados. */
        private void conSaldos(Account... extra) {
            List<Account> todas = Stream.concat(TransactionMother.cuentasDelUsuario().stream(), Stream.of(extra))
                    .toList();
            when(cuentasDelUsuario.findByUser(USER_ID, true)).thenReturn(Flux.fromIterable(todas));
            lenient().when(cuentas.findActiveByIdsAndUserForUpdate(any(), eq(USER_ID)))
                    .thenAnswer(invocacion -> {
                        Collection<UUID> ids = invocacion.getArgument(0);
                        return Flux.fromIterable(todas).filter(c -> ids.contains(c.id()));
                    });
        }

        private void rechazaPorSaldo(Mono<Transaction> resultado, String descripcion) {
            StepVerifier.create(resultado)
                    .expectErrorSatisfies(error -> {
                        DomainException bre = (DomainException) error;
                        assertThat(bre.getCategory()).isEqualTo(ErrorCategory.CONFLICT);
                        assertThat(bre.getErrors())
                                .extracting(DomainError::code, DomainError::field, TextoEnEspanol::es)
                                .containsExactly(tuple(ErrorCodes.INSUFFICIENT_FUNDS.getCode(), "amount", descripcion));
                    })
                    .verify();
            verify(repositorio, never()).update(any());
        }

        @Test
        void subirUnGastoPorEncimaDelSaldoSeRechaza() {
            rechazaPorSaldo(modificarGasto(unParche().amount(new BigDecimal("1100000")).build()),
                    "Saldo insuficiente en Efectivo: quedaría en -69999.5 COP");
        }

        @Test
        void cambiarElGastoAUnaCuentaSinSaldoSeRechaza() {
            conSaldos(AccountMother.bolsillo("10000"));

            rechazaPorSaldo(modificarGasto(unParche().accountId(BOLSILLO_ID.toString()).build()),
                    "Saldo insuficiente en Bolsillo: quedaría en -20000.5 COP");
        }

        @Test
        void reducirUnIngresoYaGastadoSeRechaza() {
            conSaldos(AccountMother.nomina("10000"));
            when(repositorio.findByIdAndUserForUpdate(INGRESO_GUARDADO_ID, USER_ID))
                    .thenReturn(Mono.just(en(unIngresoGuardado(), NOMINA_ID, null, "100000")));

            rechazaPorSaldo(useCase().update(USER_ID, INGRESO_GUARDADO_ID,
                    unParche().amount(new BigDecimal("50000")).build()),
                    "Saldo insuficiente en Nómina: quedaría en -40000 COP");
        }

        @Test
        void pasarUnIngresoYaGastadoAFechaFuturaSeRechaza() {
            conSaldos(AccountMother.nomina("10000"));
            when(repositorio.findByIdAndUserForUpdate(INGRESO_GUARDADO_ID, USER_ID))
                    .thenReturn(Mono.just(en(unIngresoGuardado(), NOMINA_ID, null, "100000")));

            rechazaPorSaldo(useCase().update(USER_ID, INGRESO_GUARDADO_ID,
                    unParche().occurredAt("2026-12-01T10:00:00-05:00").build()),
                    "Saldo insuficiente en Nómina: quedaría en -90000 COP");
        }

        @Test
        void bajarUnGastoDeUnaCuentaEnNegativoSePermite() {
            conSaldos(AccountMother.bolsillo("-5000"));
            when(repositorio.findByIdAndUserForUpdate(GASTO_GUARDADO_ID, USER_ID))
                    .thenReturn(Mono.just(en(unGastoGuardado(), BOLSILLO_ID, null, "30000")));

            StepVerifier.create(modificarGasto(unParche().amount(new BigDecimal("20000")).build()))
                    .assertNext(t -> assertThat(t.amount()).isEqualByComparingTo("20000"))
                    .verifyComplete();
        }

        @Test
        void usaElSaldoDeLasCuentasBloqueadasDentroDeLaTransaccion() {
            Account reducido = new Account(ORIGEN_ID, "Efectivo", AccountType.CASH, "COP",
                    new BigDecimal("100000"), new BigDecimal("100000"), null, null, null, null, true);
            when(cuentas.findActiveByIdsAndUserForUpdate(Set.of(ORIGEN_ID), USER_ID))
                    .thenReturn(Flux.just(reducido));

            rechazaPorSaldo(modificarGasto(unParche().amount(new BigDecimal("200000")).build()),
                    "Saldo insuficiente en Efectivo: quedaría en -69999.5 COP");

            verify(transaccion).transactional(any(Mono.class));
            verify(cuentas).findActiveByIdsAndUserForUpdate(Set.of(ORIGEN_ID), USER_ID);
        }

        @Test
        void unPendienteNoSeValidaContraElSaldoNiBloqueaCuentas() {
            when(repositorio.findByIdAndUserForUpdate(GASTO_GUARDADO_ID, USER_ID))
                    .thenReturn(Mono.just(conEstado(unGastoGuardado(), TransactionStatus.PENDING)));

            StepVerifier.create(modificarGasto(unParche().amount(new BigDecimal("5000000")).build()))
                    .expectNextCount(1)
                    .verifyComplete();

            verify(transaccion).transactional(any(Mono.class));
            verify(cuentas, never()).findActiveByIdsAndUserForUpdate(any(), any());
        }

        @Test
        void unConfirmadoProgramadoBloqueaSusCuentasAunqueLaDiferenciaEsteVacia() {
            Transaction programada = conFecha(en(unaTransferenciaGuardada(), ORIGEN_ID, DESTINO_ID, "50000"),
                    RelojFijo.DESPUES);
            when(repositorio.findByIdAndUserForUpdate(TRANSFERENCIA_GUARDADA_ID, USER_ID)).thenReturn(Mono.just(programada));

            StepVerifier.create(modificarTransferencia(unParche().description("Ahorro programado").build()))
                    .assertNext(t -> assertThat(t.description()).isEqualTo("Ahorro programado"))
                    .verifyComplete();

            verify(transaccion).transactional(any(Mono.class));
            verify(cuentas).findActiveByIdsAndUserForUpdate(Set.of(ORIGEN_ID, DESTINO_ID), USER_ID);
        }

        // ---- Compartidos (FIN-66) ------------------------------------------------------------------------

        /** Un 409 INVALID_STATE con un solo error en el campo dado, y la fila sin tocar. */
        private void enConflictoEn(Mono<Transaction> resultado, String campo) {
            StepVerifier.create(resultado)
                    .expectErrorSatisfies(error -> {
                        DomainException bre = (DomainException) error;
                        assertThat(bre.getCategory()).isEqualTo(ErrorCategory.CONFLICT);
                        assertThat(bre.getErrors())
                                .extracting(DomainError::field, DomainError::code)
                                .containsExactly(tuple(campo, ErrorCodes.INVALID_STATE.getCode()));
                    })
                    .verify();
            verify(repositorio, never()).update(any());
        }

        @Test
        void unPendienteQueCompartioOtraPersonaNoSeModifica() {
            Transaction g = unGastoGuardado();
            when(repositorio.findByIdAndUserForUpdate(GASTO_GUARDADO_ID, USER_ID)).thenReturn(Mono.just(new Transaction(g.id(),
                    g.userId(), g.type(), null, null, null, g.amount(), g.currencyCode(), g.description(), null,
                    g.occurredAt(), TransactionStatus.PENDING, g.origin(), null, null, null, null, UUID.randomUUID(),
                    TransactionMother.USUARIO_B, UUID.randomUUID(), null)));

            enConflictoEn(modificarGasto(unParche().description("Otra").build()), "status");
            verify(repositorio).findByIdAndUserForUpdate(GASTO_GUARDADO_ID, USER_ID);
            verify(repositorio, never()).findByIdAndUser(any(), any());
        }

        @Test
        void elMontoDeUnGastoConPartesPendientesNoCambia() {
            when(repositorio.hasPendingShares(GASTO_GUARDADO_ID)).thenReturn(Mono.just(true));

            enConflictoEn(modificarGasto(unParche().amount(new BigDecimal("1000")).build()), "amount");
            verify(repositorio).findByIdAndUserForUpdate(GASTO_GUARDADO_ID, USER_ID);
        }

        @Test
        void elTipoDeUnGastoConPartesPendientesNoCambia() {
            when(repositorio.hasPendingShares(GASTO_GUARDADO_ID)).thenReturn(Mono.just(true));

            enConflictoEn(modificarGasto(unParche().type("INCOME").categoryId(SALARIO_ID.toString())
                    .build()), "type");
        }

        /** El parche no cambia el monto, asi que no se consulta: el stub es lenient para dejarlo dicho. */
        @Test
        void laDescripcionDeUnGastoConPartesPendientesSiCambia() {
            lenient().when(repositorio.hasPendingShares(GASTO_GUARDADO_ID)).thenReturn(Mono.just(true));

            StepVerifier.create(modificarGasto(unParche().description("Cena de cumpleanos").amount(
                            unGastoGuardado().amount()).build()))
                    .assertNext(t -> assertThat(t.description()).isEqualTo("Cena de cumpleanos"))
                    .verifyComplete();
        }
    }

    /** Las cuotas de un gasto pendiente (FIN-266): las reglas se miran sobre el movimiento que resulta del parche. */
    @Nested
    class CuotasDeUnPendiente {

        private static final UUID SIN_CORTE_ID = UUID.fromString("20000000-0000-7000-8000-0000000000a1");
        private static final UUID SIN_PAGO_ID = UUID.fromString("20000000-0000-7000-8000-0000000000a2");
        private static final UUID TARJETA_USD_ID = UUID.fromString("20000000-0000-7000-8000-0000000000a3");

        @BeforeEach
        void escenario() {
            List<Account> cuentas = new ArrayList<>(TransactionMother.cuentasDelUsuario());
            cuentas.add(AccountMother.visa());
            cuentas.add(new Account(SIN_CORTE_ID, "Visa sin corte", AccountType.CREDIT, "COP", BigDecimal.ZERO,
                    BigDecimal.ZERO, new BigDecimal("1000000"), null, 5, null, true));
            cuentas.add(new Account(SIN_PAGO_ID, "Visa sin pago", AccountType.CREDIT, "COP", BigDecimal.ZERO,
                    BigDecimal.ZERO, new BigDecimal("1000000"), 20, null, null, true));
            cuentas.add(new Account(TARJETA_USD_ID, "Visa USD", AccountType.CREDIT, "USD", BigDecimal.ZERO,
                    BigDecimal.ZERO, new BigDecimal("1000"), 20, 5, null, true));
            lenient().when(cuentasDelUsuario.findByUser(USER_ID, true)).thenReturn(Flux.fromIterable(cuentas));
            lenient().when(TransactionUseCaseTest.this.cuentas.findActiveByIdsAndUserForUpdate(any(), eq(USER_ID)))
                    .thenAnswer(invocacion -> {
                        Collection<UUID> ids = invocacion.getArgument(0);
                        return Flux.fromIterable(cuentas).filter(c -> ids.contains(c.id()));
                    });
            lenient().when(categoriasDelUsuario.findActiveByUser(eq(USER_ID), any()))
                    .thenReturn(Flux.fromIterable(TransactionMother.categoriasDelUsuario()));
            lenient().when(monedas.findActive()).thenReturn(Flux.just(CurrencyMother.cop(), CurrencyMother.usd()));
            lenient().when(usuarios.findActiveProfile(USER_ID)).thenReturn(Mono.just(new UserProfile(USER_ID,
                    "ana@ejemplo.com", "Ana", null, null, "COP", "America/Bogota", Language.ES, DateFormat.DMY,
                    NumberFormat.DOT_COMMA, true, false, false)));
            lenient().when(repositorio.update(any())).thenReturn(Mono.just(true));
            lenient().when(repositorio.hasPendingShares(any())).thenReturn(Mono.just(false));
        }

        /** Un gasto pendiente de 300.000 en la Visa, de septiembre: ya pasado para el reloj. */
        private Transaction pendiente() {
            return en(TransactionMother.unGastoPendiente(), AccountMother.VISA_ID, null, "300000");
        }

        private Mono<Transaction> parchar(Transaction guardado, UpdateTransactionCommand parche) {
            when(repositorio.findByIdAndUserForUpdate(GASTO_GUARDADO_ID, USER_ID)).thenReturn(Mono.just(guardado));
            return useCase().update(USER_ID, GASTO_GUARDADO_ID, parche);
        }

        private void rechazaEnLasCuotas(Mono<Transaction> resultado) {
            StepVerifier.create(resultado)
                    .expectErrorSatisfies(error -> {
                        DomainException bre = (DomainException) error;
                        assertThat(bre.getCategory()).isEqualTo(ErrorCategory.INVALID_INPUT);
                        assertThat(bre.getErrors())
                                .extracting(DomainError::field, DomainError::code)
                                .containsExactly(tuple("plannedInstallmentCount",
                                        ErrorCodes.VALIDATION_ERROR.getCode()));
                    })
                    .verify();
            verify(repositorio, never()).update(any());
        }

        @Test
        void guardaLasCuotasYElPendienteSigueSiendoPendiente() {
            StepVerifier.create(parchar(pendiente(), unParche().plannedInstallmentCount(3).build()))
                    .assertNext(t -> {
                        assertThat(t.plannedInstallmentCount()).isEqualTo(3);
                        assertThat(t.status()).isEqualTo(TransactionStatus.PENDING);
                        assertThat(t.installment()).isNull();
                    })
                    .verifyComplete();

            verify(repositorio).update(guardada.capture());
            assertThat(guardada.getValue().plannedInstallmentCount()).isEqualTo(3);
        }

        @Test
        void unaCuotaGuardaNullYNoEvaluaLasReglas() {
            Transaction enAhorros = en(TransactionMother.unGastoPendiente(), DESTINO_ID, null, "2");

            StepVerifier.create(parchar(TransactionMother.conCuotasPlaneadas(enAhorros, 3),
                            unParche().plannedInstallmentCount(1).build()))
                    .assertNext(t -> assertThat(t.plannedInstallmentCount()).isNull())
                    .verifyComplete();

            verifyNoInteractions(monedas);
        }

        @Test
        void unaCuotaSobreUnConfirmadoNoLoCambia() {
            Transaction confirmado = unGastoGuardado();

            StepVerifier.create(parchar(confirmado, unParche().plannedInstallmentCount(1).build()))
                    .assertNext(t -> {
                        assertThat(t).isEqualTo(confirmado);
                        assertThat(t.plannedInstallmentCount()).isNull();
                    })
                    .verifyComplete();
        }

        @Test
        void unaCuotaPermiteCambiarLaCuentaAUnaDeAhorros() {
            StepVerifier.create(parchar(TransactionMother.conCuotasPlaneadas(pendiente(), 3),
                            unParche().accountId(DESTINO_ID.toString()).plannedInstallmentCount(1).build()))
                    .assertNext(t -> {
                        assertThat(t.accountId()).isEqualTo(DESTINO_ID);
                        assertThat(t.plannedInstallmentCount()).isNull();
                    })
                    .verifyComplete();
        }

        @Test
        void sinElCampoElPendienteConservaSusCuotas() {
            StepVerifier.create(parchar(TransactionMother.conCuotasPlaneadas(pendiente(), 3),
                            unParche().description("Otra").build()))
                    .assertNext(t -> assertThat(t.plannedInstallmentCount()).isEqualTo(3))
                    .verifyComplete();
        }

        @Test
        void unGastoConfirmadoNoAdmiteCuotas() {
            rechazaEnLasCuotas(parchar(en(unGastoGuardado(), AccountMother.VISA_ID, null, "300000"),
                    unParche().plannedInstallmentCount(3).build()));
        }

        @Test
        void unIngresoPendienteNoAdmiteCuotas() {
            rechazaEnLasCuotas(parchar(conEstado(unIngresoGuardado(), TransactionStatus.PENDING),
                    unParche().plannedInstallmentCount(3).build()));
        }

        @Test
        void unaCuentaQueNoEsTarjetaNoAdmiteCuotas() {
            rechazaEnLasCuotas(parchar(en(TransactionMother.unGastoPendiente(), DESTINO_ID, null, "300000"),
                    unParche().plannedInstallmentCount(3).build()));
        }

        @Test
        void unaTarjetaSinDiaDeCorteNoAdmiteCuotas() {
            rechazaEnLasCuotas(parchar(en(TransactionMother.unGastoPendiente(), SIN_CORTE_ID, null, "300000"),
                    unParche().plannedInstallmentCount(3).build()));
        }

        @Test
        void unaTarjetaSinDiaDePagoNoAdmiteCuotas() {
            rechazaEnLasCuotas(parchar(en(TransactionMother.unGastoPendiente(), SIN_PAGO_ID, null, "300000"),
                    unParche().plannedInstallmentCount(3).build()));
        }

        @Test
        void unaFechaFuturaNoAdmiteCuotas() {
            rechazaEnLasCuotas(parchar(conFecha(pendiente(), RelojFijo.DESPUES),
                    unParche().plannedInstallmentCount(3).build()));
        }

        /** RelojFijo.AHORA es el 30 de septiembre a las 19:00 en Bogota: hoy sigue hasta las 05:00Z del 1 de octubre. */
        @Test
        void unaFechaDeHoyMasTardeEnLaZonaDelUsuarioAdmiteCuotas() {
            StepVerifier.create(parchar(conFecha(pendiente(), Instant.parse("2026-10-01T04:30:00Z")),
                            unParche().plannedInstallmentCount(3).build()))
                    .assertNext(t -> assertThat(t.plannedInstallmentCount()).isEqualTo(3))
                    .verifyComplete();
        }

        @Test
        void unaFechaDeMananaEnLaZonaDelUsuarioNoAdmiteCuotas() {
            rechazaEnLasCuotas(parchar(conFecha(pendiente(), Instant.parse("2026-10-01T05:30:00Z")),
                    unParche().plannedInstallmentCount(3).build()));
        }

        @Test
        void unMontoMenorQueLasCuotasEnPesosNoLasAdmite() {
            rechazaEnLasCuotas(parchar(en(TransactionMother.unGastoPendiente(), AccountMother.VISA_ID, null, "2"),
                    unParche().plannedInstallmentCount(3).build()));
        }

        @Test
        void unMontoMenorQueLasCuotasEnDolaresUsaLaUnidadDeCentavos() {
            Transaction enDolares = en(TransactionMother.unGastoPendiente(), TARJETA_USD_ID, null, "0.02");

            rechazaEnLasCuotas(parchar(enDolares, unParche().plannedInstallmentCount(3).build()));
        }

        @Test
        void unMontoDeUnaUnidadPorCuotaEnDolaresPasa() {
            Transaction enDolares = en(TransactionMother.unGastoPendiente(), TARJETA_USD_ID, null, "0.03");

            StepVerifier.create(parchar(enDolares, unParche().plannedInstallmentCount(3).build()))
                    .assertNext(t -> assertThat(t.plannedInstallmentCount()).isEqualTo(3))
                    .verifyComplete();
        }

        @Test
        void cambiarLaCuentaDeUnPendienteConCuotasLasRevalida() {
            rechazaEnLasCuotas(parchar(TransactionMother.conCuotasPlaneadas(pendiente(), 3),
                    unParche().accountId(DESTINO_ID.toString()).build()));
        }

        @Test
        void pasarAIngresoUnPendienteConCuotasLasRevalida() {
            rechazaEnLasCuotas(parchar(TransactionMother.conCuotasPlaneadas(pendiente(), 3),
                    unParche().type("INCOME").categoryId(SALARIO_ID.toString()).build()));
        }

        @Test
        void pasarAFechaFuturaUnPendienteConCuotasLasRevalida() {
            rechazaEnLasCuotas(parchar(TransactionMother.conCuotasPlaneadas(pendiente(), 3),
                    unParche().occurredAt("2026-10-02T10:00:00-05:00").build()));
        }

        @Test
        void bajarElMontoPorDebajoDeLasCuotasLasRevalida() {
            rechazaEnLasCuotas(parchar(TransactionMother.conCuotasPlaneadas(pendiente(), 3),
                    unParche().amount(new BigDecimal("2")).build()));
        }

        @Test
        void elErrorDeLasCuotasSaleJuntoConOtroErrorDelParche() {
            StepVerifier.create(parchar(en(TransactionMother.unGastoPendiente(), DESTINO_ID, null, "300000"),
                            unParche().plannedInstallmentCount(3).categoryId(AJENA_ID.toString()).build()))
                    .expectErrorSatisfies(error -> assertThat(((DomainException) error).getErrors())
                            .extracting(DomainError::field)
                            .containsExactlyInAnyOrder("plannedInstallmentCount", "categoryId"))
                    .verify();
        }

        @Test
        void unPendienteCompartidoSigueEnConflictoSobreElEstadoSinMirarLasCuotas() {
            Transaction g = pendiente();
            Transaction compartido = new Transaction(g.id(), g.userId(), g.type(), null, null, null, g.amount(),
                    g.currencyCode(), g.description(), null, g.occurredAt(), TransactionStatus.PENDING, g.origin(),
                    null, null, null, null, UUID.randomUUID(), TransactionMother.USUARIO_B, UUID.randomUUID(), null);

            StepVerifier.create(parchar(compartido, unParche().plannedInstallmentCount(3).build()))
                    .expectErrorSatisfies(error -> {
                        DomainException bre = (DomainException) error;
                        assertThat(bre.getCategory()).isEqualTo(ErrorCategory.CONFLICT);
                        assertThat(bre.getErrors())
                                .extracting(DomainError::field, DomainError::code)
                                .containsExactly(tuple("status", ErrorCodes.INVALID_STATE.getCode()));
                    })
                    .verify();
            verify(repositorio, never()).update(any());
            verifyNoInteractions(monedas);
        }
    }

    @Nested
    class Borrar {

        @BeforeEach
        void escenario() {
            List<Account> dePrueba = List.of(AccountMother.nomina("10000"), AccountMother.bolsillo("5000"));
            lenient().when(cuentas.findActiveByIdsAndUserForUpdate(any(), eq(USER_ID)))
                    .thenAnswer(invocacion -> {
                        Collection<UUID> ids = invocacion.getArgument(0);
                        return Flux.fromIterable(dePrueba).filter(c -> ids.contains(c.id()));
                    });
            lenient().when(repositorio.deleteByIdAndUser(any(), any())).thenReturn(Mono.just(true));
        }

        private void rechazaPorSaldo(UUID id, String descripcion) {
            StepVerifier.create(useCase().delete(USER_ID, id))
                    .expectErrorSatisfies(error -> {
                        DomainException bre = (DomainException) error;
                        assertThat(bre.getCategory()).isEqualTo(ErrorCategory.CONFLICT);
                        assertThat(bre.getErrors())
                                .extracting(DomainError::code, DomainError::field, TextoEnEspanol::es)
                                .containsExactly(tuple(ErrorCodes.INSUFFICIENT_FUNDS.getCode(), "id", descripcion));
                    })
                    .verify();
            verify(repositorio, never()).deleteByIdAndUser(any(), any());
        }

        @Test
        void borraElMovimientoDelUsuarioYCompletaVacio() {
            when(repositorio.findByIdAndUserForUpdate(GASTO_GUARDADO_ID, USER_ID))
                    .thenReturn(Mono.just(en(unGastoGuardado(), NOMINA_ID, null, "30000")));

            StepVerifier.create(useCase().delete(USER_ID, GASTO_GUARDADO_ID))
                    .verifyComplete();

            verify(transaccion).transactional(any(Mono.class));
            verify(repositorio).findByIdAndUserForUpdate(GASTO_GUARDADO_ID, USER_ID);
            verify(repositorio, never()).findByIdAndUser(any(), any());
            verify(cuentas).findActiveByIdsAndUserForUpdate(Set.of(NOMINA_ID), USER_ID);
            verify(repositorio).deleteByIdAndUser(GASTO_GUARDADO_ID, USER_ID);
        }

        /** Un pendiente compartido solo se aprueba o se rechaza: borrarlo no puede saltarse el rechazo (FIN-66). */
        @Test
        void unPendienteQueCompartioOtraPersonaNoSeBorra() {
            Transaction g = unGastoGuardado();
            when(repositorio.findByIdAndUserForUpdate(GASTO_GUARDADO_ID, USER_ID)).thenReturn(Mono.just(new Transaction(g.id(),
                    g.userId(), g.type(), null, null, null, g.amount(), g.currencyCode(), g.description(), null,
                    g.occurredAt(), TransactionStatus.PENDING, g.origin(), null, null, null, null, UUID.randomUUID(),
                    TransactionMother.USUARIO_B, UUID.randomUUID(), null)));

            StepVerifier.create(useCase().delete(USER_ID, GASTO_GUARDADO_ID))
                    .expectErrorSatisfies(error -> {
                        DomainException bre = (DomainException) error;
                        assertThat(bre.getCategory()).isEqualTo(ErrorCategory.CONFLICT);
                        assertThat(bre.getErrors())
                                .extracting(DomainError::field, DomainError::code)
                                .containsExactly(tuple("status", ErrorCodes.INVALID_STATE.getCode()));
                    })
                    .verify();
            verify(repositorio).findByIdAndUserForUpdate(GASTO_GUARDADO_ID, USER_ID);
            verify(repositorio, never()).findByIdAndUser(any(), any());
            verify(repositorio, never()).deleteByIdAndUser(any(), any());
        }

        @Test
        void unMovimientoInexistenteOAjenoEsNoEncontrado() {
            when(repositorio.findByIdAndUserForUpdate(GASTO_GUARDADO_ID, USER_ID)).thenReturn(Mono.empty());

            StepVerifier.create(useCase().delete(USER_ID, GASTO_GUARDADO_ID))
                    .expectErrorSatisfies(error -> {
                        DomainException bre = (DomainException) error;
                        assertThat(bre.getCategory()).isEqualTo(ErrorCategory.NOT_FOUND);
                        assertThat(bre.getErrors())
                                .extracting(DomainError::field, DomainError::code)
                                .containsExactly(tuple("id", ErrorCodes.NOT_FOUND.getCode()));
                    })
                    .verify();
            verify(repositorio, never()).deleteByIdAndUser(any(), any());
        }

        @Test
        void siDesaparecioAntesDeBorrarloEsNoEncontrado() {
            when(repositorio.findByIdAndUserForUpdate(GASTO_GUARDADO_ID, USER_ID))
                    .thenReturn(Mono.just(en(unGastoGuardado(), NOMINA_ID, null, "30000")));
            when(repositorio.deleteByIdAndUser(GASTO_GUARDADO_ID, USER_ID)).thenReturn(Mono.just(false));

            StepVerifier.create(useCase().delete(USER_ID, GASTO_GUARDADO_ID))
                    .expectErrorSatisfies(error -> assertThat(((DomainException) error).getCategory())
                            .isEqualTo(ErrorCategory.NOT_FOUND))
                    .verify();
        }

        @Test
        void borrarUnIngresoYaGastadoSeRechaza() {
            when(repositorio.findByIdAndUserForUpdate(INGRESO_GUARDADO_ID, USER_ID))
                    .thenReturn(Mono.just(en(unIngresoGuardado(), NOMINA_ID, null, "100000")));

            rechazaPorSaldo(INGRESO_GUARDADO_ID, "Saldo insuficiente en Nómina: quedaría en -90000 COP");
        }

        @Test
        void borrarUnaTransferenciaQueElDestinoYaGastoSeRechaza() {
            when(repositorio.findByIdAndUserForUpdate(TRANSFERENCIA_GUARDADA_ID, USER_ID))
                    .thenReturn(Mono.just(en(unaTransferenciaGuardada(), NOMINA_ID, BOLSILLO_ID, "50000")));

            rechazaPorSaldo(TRANSFERENCIA_GUARDADA_ID, "Saldo insuficiente en Bolsillo: quedaría en -45000 COP");
        }

        @Test
        void borrarUnIngresoProgramadoSePermiteYBloqueaSuCuenta() {
            when(repositorio.findByIdAndUserForUpdate(INGRESO_GUARDADO_ID, USER_ID))
                    .thenReturn(Mono.just(conFecha(en(unIngresoGuardado(), NOMINA_ID, null, "100000"),
                            RelojFijo.DESPUES)));

            StepVerifier.create(useCase().delete(USER_ID, INGRESO_GUARDADO_ID))
                    .verifyComplete();

            verify(transaccion).transactional(any(Mono.class));
            verify(cuentas).findActiveByIdsAndUserForUpdate(Set.of(NOMINA_ID), USER_ID);
            verify(repositorio).deleteByIdAndUser(INGRESO_GUARDADO_ID, USER_ID);
        }

        @Test
        void borrarUnPendienteNoBloqueaCuentas() {
            when(repositorio.findByIdAndUserForUpdate(GASTO_GUARDADO_ID, USER_ID))
                    .thenReturn(Mono.just(conEstado(en(unGastoGuardado(), NOMINA_ID, null, "30000"),
                            TransactionStatus.PENDING)));

            StepVerifier.create(useCase().delete(USER_ID, GASTO_GUARDADO_ID))
                    .verifyComplete();

            verify(transaccion).transactional(any(Mono.class));
            verify(cuentas, never()).findActiveByIdsAndUserForUpdate(any(), any());
            verify(repositorio).deleteByIdAndUser(GASTO_GUARDADO_ID, USER_ID);
        }
    }

    @Nested
    class Pendientes {

        @Test
        void devuelveLosPendientesDelUsuarioEnElOrdenDelRepositorio() {
            Transaction primero = TransactionMother.unGastoPendiente();
            Transaction segundo = conEstado(unaTransferenciaGuardada(), primero.status());
            when(repositorio.findPendingByUser(USER_ID)).thenReturn(Flux.just(primero, segundo));

            StepVerifier.create(useCase().pending(USER_ID, Optional.empty()))
                    .expectNext(primero, segundo)
                    .verifyComplete();

            verify(repositorio, never()).findPendingSharedBy(any(), any());
        }

        @Test
        void conFiltroPideSoloLosDeEsaPersonaConElCorreoNormalizado() {
            Transaction compartido = TransactionMother.unGastoPendiente();
            when(repositorio.findPendingSharedBy(USER_ID, "laura@correo.com")).thenReturn(Flux.just(compartido));

            StepVerifier.create(useCase().pending(USER_ID, Optional.of("  Laura@Correo.COM ")))
                    .expectNext(compartido)
                    .verifyComplete();

            verify(repositorio, never()).findPendingByUser(any());
        }
    }

    /** Lo compartido es del acceso total (FIN-170): en FREE se rechaza sin escribir, y lo propio sigue como siempre. */
    @Nested
    class ConPlanGratis {

        private static final UUID COMPARTIDO_ID = UUID.fromString("50000000-0000-7000-8000-0000000000cc");

        @BeforeEach
        void gratis() {
            lenient().when(planes.effective(USER_ID)).thenReturn(Mono.just(Plan.FREE));
        }

        private static Transaction compartido(UUID id) {
            return new Transaction(id, USER_ID, TransactionType.EXPENSE, null, null, null, new BigDecimal("30000"),
                    "COP", "Cena", null, TransactionMother.INSTANTE, TransactionStatus.PENDING, TransactionOrigin.WEB,
                    null, null, null, null, GRUPO_ID, TransactionMother.USUARIO_B, UUID.randomUUID(), null);
        }

        // ---- Listar --------------------------------------------------------------------------------------------

        @Test
        void laListaDejaFueraLosPendientesCompartidos() {
            Transaction propio = TransactionMother.unGastoPendiente();
            when(repositorio.findPendingByUser(USER_ID))
                    .thenReturn(Flux.just(propio, compartido(COMPARTIDO_ID)));

            StepVerifier.create(useCase().pending(USER_ID, Optional.empty()))
                    .expectNext(propio)
                    .verifyComplete();
        }

        @Test
        void conSharedByNoDevuelveLoQueLeCompartieron() {
            when(repositorio.findPendingSharedBy(USER_ID, "laura@correo.com"))
                    .thenReturn(Flux.just(compartido(COMPARTIDO_ID)));

            StepVerifier.create(useCase().pending(USER_ID, Optional.of("laura@correo.com")))
                    .verifyComplete();
        }

        @Test
        void unaListaSinCompartidosNoPideElPlan() {
            Transaction propio = TransactionMother.unGastoPendiente();
            when(repositorio.findPendingByUser(USER_ID)).thenReturn(Flux.just(propio));

            StepVerifier.create(useCase().pending(USER_ID, Optional.empty()))
                    .expectNext(propio)
                    .verifyComplete();

            verifyNoInteractions(planes);
        }
    }

    /** Con acceso total todo sigue como antes de FIN-170. */
    @Nested
    class ConPlanPago {

        private static final UUID COMPARTIDO_ID = UUID.fromString("50000000-0000-7000-8000-0000000000cc");

        private static Transaction compartido() {
            return new Transaction(COMPARTIDO_ID, USER_ID, TransactionType.EXPENSE, null, null, null,
                    new BigDecimal("30000"), "COP", "Cena", null, TransactionMother.INSTANTE, TransactionStatus.PENDING,
                    TransactionOrigin.WEB, null, null, null, null, GRUPO_ID, TransactionMother.USUARIO_B,
                    UUID.randomUUID(), null);
        }

        @Test
        void laListaTraeLosCompartidos() {
            Transaction compartido = compartido();
            when(repositorio.findPendingByUser(USER_ID)).thenReturn(Flux.just(compartido));

            StepVerifier.create(useCase().pending(USER_ID, Optional.empty()))
                    .expectNext(compartido)
                    .verifyComplete();
        }
    }

    private TransactionUseCase useCase() {
        return new TransactionUseCase(repositorio, cuentasDelUsuario, categoriasDelUsuario, alta, planes, monedas,
                usuarios, cuentas, transaccion, RELOJ);
    }
}
