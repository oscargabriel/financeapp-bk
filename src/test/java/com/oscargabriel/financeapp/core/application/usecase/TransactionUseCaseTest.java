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
import java.util.List;
import java.util.Optional;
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

import com.oscargabriel.financeapp.compartido.support.TextoEnEspanol;
import com.oscargabriel.financeapp.compartido.domain.exceptions.DomainException;
import com.oscargabriel.financeapp.compartido.domain.exceptions.ErrorCategory;
import com.oscargabriel.financeapp.compartido.domain.exceptions.ErrorCodes;
import com.oscargabriel.financeapp.compartido.domain.exceptions.DomainError;
import com.oscargabriel.financeapp.compartido.support.RelojFijo;
import com.oscargabriel.financeapp.core.domain.model.Account;
import com.oscargabriel.financeapp.core.domain.model.CreateTransactionCommand;
import com.oscargabriel.financeapp.core.domain.model.InstallmentRef;
import com.oscargabriel.financeapp.core.domain.model.OriginalAmount;
import com.oscargabriel.financeapp.core.domain.model.Plan;
import com.oscargabriel.financeapp.core.domain.model.Transaction;
import com.oscargabriel.financeapp.core.domain.model.TransactionOrigin;
import com.oscargabriel.financeapp.core.domain.model.TransactionStatus;
import com.oscargabriel.financeapp.core.domain.model.TransactionType;
import com.oscargabriel.financeapp.core.domain.model.UpdateTransactionCommand;
import com.oscargabriel.financeapp.core.domain.port.in.CreateTransactionsPort;
import com.oscargabriel.financeapp.core.domain.port.in.ResolvePlanPort;
import com.oscargabriel.financeapp.core.domain.port.out.AccountQueryPort;
import com.oscargabriel.financeapp.core.domain.port.out.CategoryQueryPort;
import com.oscargabriel.financeapp.core.domain.port.out.TransactionRepositoryPort;
import com.oscargabriel.financeapp.core.support.AccountMother;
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

    @Captor
    private ArgumentCaptor<Transaction> guardada;

    @BeforeEach
    void conAccesoTotal() {
        lenient().when(planes.effective(any())).thenReturn(Mono.just(Plan.PAID));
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
            lenient().when(categoriasDelUsuario.findActiveByUser(eq(USER_ID), any()))
                    .thenReturn(Flux.fromIterable(TransactionMother.categoriasDelUsuario()));
            lenient().when(repositorio.findByIdAndUser(GASTO_GUARDADO_ID, USER_ID))
                    .thenReturn(Mono.just(unGastoGuardado()));
            lenient().when(repositorio.findByIdAndUser(TRANSFERENCIA_GUARDADA_ID, USER_ID))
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
        }

        @Test
        void unaCuotaSigueEnSuCompraConSuNumero() {
            UUID compra = UUID.fromString("90000000-0000-7000-8000-000000000001");
            when(repositorio.findByIdAndUser(GASTO_GUARDADO_ID, USER_ID))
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
            when(repositorio.findByIdAndUser(GASTO_GUARDADO_ID, USER_ID))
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
            when(repositorio.findByIdAndUser(TRANSFERENCIA_GUARDADA_ID, USER_ID)).thenReturn(Mono.just(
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
            when(repositorio.findByIdAndUser(GASTO_GUARDADO_ID, USER_ID))
                    .thenReturn(Mono.just(unGastoGuardadoEn(INACTIVA_ID)));

            StepVerifier.create(modificarGasto(unParche().description("Fruta").build()))
                    .assertNext(movimiento -> assertThat(movimiento.accountId()).isEqualTo(INACTIVA_ID))
                    .verifyComplete();
        }

        @Test
        void unMovimientoInexistenteOAjenoEsNoEncontrado() {
            when(repositorio.findByIdAndUser(GASTO_GUARDADO_ID, USER_ID)).thenReturn(Mono.empty());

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
            when(cuentasDelUsuario.findByUser(USER_ID, true)).thenReturn(Flux.fromStream(Stream.concat(
                    TransactionMother.cuentasDelUsuario().stream(), Stream.of(extra))));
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
            when(repositorio.findByIdAndUser(INGRESO_GUARDADO_ID, USER_ID))
                    .thenReturn(Mono.just(en(unIngresoGuardado(), NOMINA_ID, null, "100000")));

            rechazaPorSaldo(useCase().update(USER_ID, INGRESO_GUARDADO_ID,
                    unParche().amount(new BigDecimal("50000")).build()),
                    "Saldo insuficiente en Nómina: quedaría en -40000 COP");
        }

        @Test
        void pasarUnIngresoYaGastadoAFechaFuturaSeRechaza() {
            conSaldos(AccountMother.nomina("10000"));
            when(repositorio.findByIdAndUser(INGRESO_GUARDADO_ID, USER_ID))
                    .thenReturn(Mono.just(en(unIngresoGuardado(), NOMINA_ID, null, "100000")));

            rechazaPorSaldo(useCase().update(USER_ID, INGRESO_GUARDADO_ID,
                    unParche().occurredAt("2026-12-01T10:00:00-05:00").build()),
                    "Saldo insuficiente en Nómina: quedaría en -90000 COP");
        }

        @Test
        void bajarUnGastoDeUnaCuentaEnNegativoSePermite() {
            conSaldos(AccountMother.bolsillo("-5000"));
            when(repositorio.findByIdAndUser(GASTO_GUARDADO_ID, USER_ID))
                    .thenReturn(Mono.just(en(unGastoGuardado(), BOLSILLO_ID, null, "30000")));

            StepVerifier.create(modificarGasto(unParche().amount(new BigDecimal("20000")).build()))
                    .assertNext(t -> assertThat(t.amount()).isEqualByComparingTo("20000"))
                    .verifyComplete();
        }

        @Test
        void unPendienteNoSeValidaContraElSaldo() {
            when(repositorio.findByIdAndUser(GASTO_GUARDADO_ID, USER_ID))
                    .thenReturn(Mono.just(conEstado(unGastoGuardado(), TransactionStatus.PENDING)));

            StepVerifier.create(modificarGasto(unParche().amount(new BigDecimal("5000000")).build()))
                    .expectNextCount(1)
                    .verifyComplete();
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
            when(repositorio.findByIdAndUser(GASTO_GUARDADO_ID, USER_ID)).thenReturn(Mono.just(new Transaction(g.id(),
                    g.userId(), g.type(), null, null, null, g.amount(), g.currencyCode(), g.description(), null,
                    g.occurredAt(), TransactionStatus.PENDING, g.origin(), null, null, null, null, UUID.randomUUID(),
                    TransactionMother.USUARIO_B, UUID.randomUUID())));

            enConflictoEn(modificarGasto(unParche().description("Otra").build()), "status");
        }

        @Test
        void elMontoDeUnGastoConPartesPendientesNoCambia() {
            when(repositorio.hasPendingShares(GASTO_GUARDADO_ID)).thenReturn(Mono.just(true));

            enConflictoEn(modificarGasto(unParche().amount(new BigDecimal("1000")).build()), "amount");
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

    @Nested
    class Borrar {

        @BeforeEach
        void escenario() {
            lenient().when(cuentasDelUsuario.findByUser(USER_ID, true))
                    .thenReturn(Flux.just(AccountMother.nomina("10000"), AccountMother.bolsillo("5000")));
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
            when(repositorio.findByIdAndUser(GASTO_GUARDADO_ID, USER_ID))
                    .thenReturn(Mono.just(en(unGastoGuardado(), NOMINA_ID, null, "30000")));

            StepVerifier.create(useCase().delete(USER_ID, GASTO_GUARDADO_ID))
                    .verifyComplete();

            verify(repositorio).deleteByIdAndUser(GASTO_GUARDADO_ID, USER_ID);
        }

        /** Un pendiente compartido solo se aprueba o se rechaza: borrarlo no puede saltarse el rechazo (FIN-66). */
        @Test
        void unPendienteQueCompartioOtraPersonaNoSeBorra() {
            Transaction g = unGastoGuardado();
            when(repositorio.findByIdAndUser(GASTO_GUARDADO_ID, USER_ID)).thenReturn(Mono.just(new Transaction(g.id(),
                    g.userId(), g.type(), null, null, null, g.amount(), g.currencyCode(), g.description(), null,
                    g.occurredAt(), TransactionStatus.PENDING, g.origin(), null, null, null, null, UUID.randomUUID(),
                    TransactionMother.USUARIO_B, UUID.randomUUID())));

            StepVerifier.create(useCase().delete(USER_ID, GASTO_GUARDADO_ID))
                    .expectErrorSatisfies(error -> {
                        DomainException bre = (DomainException) error;
                        assertThat(bre.getCategory()).isEqualTo(ErrorCategory.CONFLICT);
                        assertThat(bre.getErrors())
                                .extracting(DomainError::field, DomainError::code)
                                .containsExactly(tuple("status", ErrorCodes.INVALID_STATE.getCode()));
                    })
                    .verify();
            verify(repositorio, never()).deleteByIdAndUser(any(), any());
        }

        @Test
        void unMovimientoInexistenteOAjenoEsNoEncontrado() {
            when(repositorio.findByIdAndUser(GASTO_GUARDADO_ID, USER_ID)).thenReturn(Mono.empty());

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
            when(repositorio.findByIdAndUser(GASTO_GUARDADO_ID, USER_ID))
                    .thenReturn(Mono.just(en(unGastoGuardado(), NOMINA_ID, null, "30000")));
            when(repositorio.deleteByIdAndUser(GASTO_GUARDADO_ID, USER_ID)).thenReturn(Mono.just(false));

            StepVerifier.create(useCase().delete(USER_ID, GASTO_GUARDADO_ID))
                    .expectErrorSatisfies(error -> assertThat(((DomainException) error).getCategory())
                            .isEqualTo(ErrorCategory.NOT_FOUND))
                    .verify();
        }

        @Test
        void borrarUnIngresoYaGastadoSeRechaza() {
            when(repositorio.findByIdAndUser(INGRESO_GUARDADO_ID, USER_ID))
                    .thenReturn(Mono.just(en(unIngresoGuardado(), NOMINA_ID, null, "100000")));

            rechazaPorSaldo(INGRESO_GUARDADO_ID, "Saldo insuficiente en Nómina: quedaría en -90000 COP");
        }

        @Test
        void borrarUnaTransferenciaQueElDestinoYaGastoSeRechaza() {
            when(repositorio.findByIdAndUser(TRANSFERENCIA_GUARDADA_ID, USER_ID))
                    .thenReturn(Mono.just(en(unaTransferenciaGuardada(), NOMINA_ID, BOLSILLO_ID, "50000")));

            rechazaPorSaldo(TRANSFERENCIA_GUARDADA_ID, "Saldo insuficiente en Bolsillo: quedaría en -45000 COP");
        }

        @Test
        void borrarUnIngresoProgramadoSePermite() {
            when(repositorio.findByIdAndUser(INGRESO_GUARDADO_ID, USER_ID))
                    .thenReturn(Mono.just(conFecha(en(unIngresoGuardado(), NOMINA_ID, null, "100000"),
                            RelojFijo.DESPUES)));

            StepVerifier.create(useCase().delete(USER_ID, INGRESO_GUARDADO_ID))
                    .verifyComplete();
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
                    null, null, null, null, GRUPO_ID, TransactionMother.USUARIO_B, UUID.randomUUID());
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
                    UUID.randomUUID());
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
        return new TransactionUseCase(repositorio, cuentasDelUsuario, categoriasDelUsuario, alta, planes, RELOJ);
    }
}
