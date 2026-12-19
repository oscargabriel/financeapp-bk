package com.oscargabriel.financeapp.core.application.usecase;

import static com.oscargabriel.financeapp.core.support.AccountMother.NOMINA_ID;
import static com.oscargabriel.financeapp.core.support.TransactionMother.AJENA_ID;
import static com.oscargabriel.financeapp.core.support.TransactionMother.AMBAS_ID;
import static com.oscargabriel.financeapp.core.support.TransactionMother.DESTINO_ID;
import static com.oscargabriel.financeapp.core.support.TransactionMother.GASTO_GUARDADO_ID;
import static com.oscargabriel.financeapp.core.support.TransactionMother.INACTIVA_ID;
import static com.oscargabriel.financeapp.core.support.TransactionMother.INGRESO_GUARDADO_ID;
import static com.oscargabriel.financeapp.core.support.TransactionMother.MERCADO_ID;
import static com.oscargabriel.financeapp.core.support.TransactionMother.ORIGEN_ID;
import static com.oscargabriel.financeapp.core.support.TransactionMother.SALARIO_ID;
import static com.oscargabriel.financeapp.core.support.TransactionMother.TRANSFERENCIA_GUARDADA_ID;
import static com.oscargabriel.financeapp.core.support.TransactionMother.USER_ID;
import static com.oscargabriel.financeapp.core.support.TransactionMother.conEstado;
import static com.oscargabriel.financeapp.core.support.TransactionMother.conFecha;
import static com.oscargabriel.financeapp.core.support.TransactionMother.en;
import static com.oscargabriel.financeapp.core.support.TransactionMother.unGastoGuardado;
import static com.oscargabriel.financeapp.core.support.TransactionMother.unGastoGuardadoEn;
import static com.oscargabriel.financeapp.core.support.TransactionMother.unIngresoGuardado;
import static com.oscargabriel.financeapp.core.support.TransactionMother.unaTransferenciaGuardada;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import org.assertj.core.groups.Tuple;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.transaction.reactive.TransactionalOperator;

import com.oscargabriel.financeapp.compartido.support.TextoEnEspanol;
import com.oscargabriel.financeapp.compartido.domain.exceptions.DomainException;
import com.oscargabriel.financeapp.compartido.domain.exceptions.ErrorCategory;
import com.oscargabriel.financeapp.compartido.domain.exceptions.ErrorCodes;
import com.oscargabriel.financeapp.compartido.domain.exceptions.DomainError;
import com.oscargabriel.financeapp.compartido.support.RelojFijo;
import com.oscargabriel.financeapp.core.domain.model.Account;
import com.oscargabriel.financeapp.core.domain.model.ApprovalChoice;
import com.oscargabriel.financeapp.core.domain.model.ExchangeRate;
import com.oscargabriel.financeapp.core.domain.model.FailedApproval;
import com.oscargabriel.financeapp.core.domain.model.OriginalAmount;
import com.oscargabriel.financeapp.compartido.domain.model.DateFormat;
import com.oscargabriel.financeapp.compartido.domain.model.NumberFormat;
import com.oscargabriel.financeapp.core.domain.model.Language;
import com.oscargabriel.financeapp.core.domain.model.PendingBatchApproval;
import com.oscargabriel.financeapp.core.domain.model.PendingInstallmentPurchase;
import com.oscargabriel.financeapp.core.domain.model.UserProfile;
import com.oscargabriel.financeapp.core.domain.model.Plan;
import com.oscargabriel.financeapp.core.domain.model.Transaction;
import com.oscargabriel.financeapp.core.domain.model.TransactionOrigin;
import com.oscargabriel.financeapp.core.domain.model.TransactionStatus;
import com.oscargabriel.financeapp.core.domain.model.TransactionType;
import com.oscargabriel.financeapp.core.domain.port.in.ResolveExchangeRatePort;
import com.oscargabriel.financeapp.core.domain.port.in.ResolvePlanPort;
import com.oscargabriel.financeapp.core.domain.port.out.AccountQueryPort;
import com.oscargabriel.financeapp.core.domain.port.out.AccountRepositoryPort;
import com.oscargabriel.financeapp.core.domain.port.out.CategoryQueryPort;
import com.oscargabriel.financeapp.core.domain.port.out.CategoryRepositoryPort;
import com.oscargabriel.financeapp.core.domain.port.out.CurrencyQueryPort;
import com.oscargabriel.financeapp.core.domain.port.out.TransactionRepositoryPort;
import com.oscargabriel.financeapp.core.domain.port.out.UserRepositoryPort;
import com.oscargabriel.financeapp.core.support.AccountMother;
import com.oscargabriel.financeapp.core.support.CurrencyMother;
import com.oscargabriel.financeapp.core.support.InstallmentMother;
import com.oscargabriel.financeapp.core.support.TransactionMother;

import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;
import reactor.test.StepVerifier;

@ExtendWith(MockitoExtension.class)
class PendingApprovalUseCaseTest {

    private static final Clock RELOJ = Clock.fixed(RelojFijo.AHORA, ZoneId.of("America/Bogota"));

    private static final UUID GRUPO_ID = UUID.fromString("71000000-0000-7000-8000-000000000001");

    @Mock
    private TransactionRepositoryPort repositorio;

    @Mock
    private AccountRepositoryPort cuentas;

    @Mock
    private CategoryRepositoryPort categorias;

    @Mock
    private AccountQueryPort cuentasDelUsuario;

    @Mock
    private CategoryQueryPort categoriasDelUsuario;

    @Mock
    private CurrencyQueryPort monedas;

    @Mock
    private UserRepositoryPort usuarios;

    @Mock
    private ResolveExchangeRatePort tasas;

    @Mock
    private ResolvePlanPort planes;

    @Mock
    private TransactionalOperator transaccion;

    @SuppressWarnings("unchecked")
    @BeforeEach
    void conAccesoTotal() {
        lenient().when(planes.effective(any())).thenReturn(Mono.just(Plan.PAID));
        lenient().when(transaccion.transactional(any(Mono.class))).thenAnswer(invocacion -> invocacion.getArgument(0));
        lenient().when(transaccion.transactional(any(Flux.class))).thenAnswer(invocacion -> invocacion.getArgument(0));
    }

    @Nested
    class Aprobar {

        private static final UUID PARTE_PENDIENTE_ID = UUID.fromString("50000000-0000-7000-8000-0000000000aa");
        private static final UUID SHARE_ID = UUID.fromString("72000000-0000-7000-8000-000000000001");

        private final Map<UUID, Account> cuentasBloqueadas = new HashMap<>();

        /** Mercado viva para todos; cualquier otra categoria, borrada. */
        @BeforeEach
        void mercadoViva() {
            cuentasBloqueadas.clear();
            lenient().when(cuentas.findActiveByIdsAndUserForUpdate(any(), eq(USER_ID)))
                    .thenAnswer(invocacion -> {
                        Collection<UUID> ids = invocacion.getArgument(0);
                        return Flux.fromIterable(ids).mapNotNull(cuentasBloqueadas::get);
                    });
            lenient().when(categorias.findActiveByIdAndUser(any(), any())).thenReturn(Mono.empty());
            lenient().when(categorias.findActiveByIdAndUser(MERCADO_ID, USER_ID))
                    .thenReturn(Mono.just(TransactionMother.categoriasDelUsuario().getFirst()));
        }

        @Test
        void unGastoConLaCategoriaBorradaEsUnConflictoSobreLaCategoriaSinConfirmar() {
            Transaction pendiente = TransactionMother.conCategoria(TransactionMother.unGastoPendiente(),
                    UUID.randomUUID());
            when(repositorio.findByIdAndUser(GASTO_GUARDADO_ID, USER_ID)).thenReturn(Mono.just(pendiente));
            conCuenta(AccountMother.efectivo(), pendiente.accountId());

            StepVerifier.create(useCase().approve(USER_ID, GASTO_GUARDADO_ID, ApprovalChoice.NONE))
                    .expectErrorSatisfies(error -> esError(error, ErrorCategory.CONFLICT, "categoryId",
                            ErrorCodes.INVALID_STATE))
                    .verify();

            verify(repositorio, never()).confirm(any(), any());
        }

        @Test
        void confirmaElPendienteYLoDevuelveConfirmado() {
            Transaction pendiente = TransactionMother.unGastoPendiente();
            when(repositorio.findByIdAndUser(GASTO_GUARDADO_ID, USER_ID)).thenReturn(Mono.just(pendiente));
            conCuenta(AccountMother.efectivo(), pendiente.accountId());
            when(repositorio.confirm(GASTO_GUARDADO_ID, USER_ID)).thenReturn(Mono.just(true));

            StepVerifier.create(useCase().approve(USER_ID, GASTO_GUARDADO_ID, ApprovalChoice.NONE))
                    .assertNext(t -> assertThat(t).isEqualTo(conEstado(pendiente, TransactionStatus.CONFIRMED)))
                    .verifyComplete();

            verify(transaccion).transactional(any(Mono.class));
            verify(cuentas).findActiveByIdsAndUserForUpdate(Set.of(pendiente.accountId()), USER_ID);
            verify(repositorio).confirm(GASTO_GUARDADO_ID, USER_ID);
        }

        /** FIN-101 y FIN-112 */
        @ParameterizedTest
        @EnumSource(value = TransactionOrigin.class, names = {"EMAIL", "WEB_CHAT"})
        void aprobarUnPendienteConservaSuOrigenYSuGrupo(TransactionOrigin origen) {
            Transaction pendiente = TransactionMother.enGrupo(
                    TransactionMother.conOrigen(TransactionMother.unGastoPendiente(), origen),
                    GRUPO_ID);
            when(repositorio.findByIdAndUser(GASTO_GUARDADO_ID, USER_ID)).thenReturn(Mono.just(pendiente));
            conCuenta(AccountMother.efectivo(), pendiente.accountId());
            when(repositorio.confirm(GASTO_GUARDADO_ID, USER_ID)).thenReturn(Mono.just(true));

            StepVerifier.create(useCase().approve(USER_ID, GASTO_GUARDADO_ID, ApprovalChoice.NONE))
                    .assertNext(t -> assertThat(t)
                            .extracting(Transaction::status, Transaction::origin, Transaction::groupId)
                            .containsExactly(TransactionStatus.CONFIRMED, origen, GRUPO_ID))
                    .verifyComplete();
        }

        @Test
        void unMovimientoInexistenteOAjenoEsNoEncontradoSinTocarNada() {
            when(repositorio.findByIdAndUser(GASTO_GUARDADO_ID, USER_ID)).thenReturn(Mono.empty());

            StepVerifier.create(useCase().approve(USER_ID, GASTO_GUARDADO_ID, ApprovalChoice.NONE))
                    .expectErrorSatisfies(error -> esError(error, ErrorCategory.NOT_FOUND, "id", ErrorCodes.NOT_FOUND))
                    .verify();

            verify(repositorio, never()).confirm(any(), any());
        }

        @Test
        void unMovimientoYaConfirmadoEsUnConflictoSobreElEstado() {
            when(repositorio.findByIdAndUser(GASTO_GUARDADO_ID, USER_ID)).thenReturn(Mono.just(unGastoGuardado()));

            StepVerifier.create(useCase().approve(USER_ID, GASTO_GUARDADO_ID, ApprovalChoice.NONE))
                    .expectErrorSatisfies(error -> esError(error, ErrorCategory.CONFLICT, "status",
                            ErrorCodes.INVALID_STATE))
                    .verify();

            verify(repositorio, never()).confirm(any(), any());
        }

        @Test
        void siOtroRequestLoConfirmoOBorroEnMedioEsNoEncontrado() {
            Transaction pendiente = TransactionMother.unGastoPendiente();
            when(repositorio.findByIdAndUser(GASTO_GUARDADO_ID, USER_ID)).thenReturn(Mono.just(pendiente));
            conCuenta(AccountMother.efectivo(), pendiente.accountId());
            when(repositorio.confirm(GASTO_GUARDADO_ID, USER_ID)).thenReturn(Mono.just(false));

            StepVerifier.create(useCase().approve(USER_ID, GASTO_GUARDADO_ID, ApprovalChoice.NONE))
                    .expectErrorSatisfies(error -> esError(error, ErrorCategory.NOT_FOUND, "id", ErrorCodes.NOT_FOUND))
                    .verify();
        }

        @Test
        void unGastoSobreUnaCuentaDesactivadaEsUnConflictoSobreLaCuentaSinConfirmar() {
            Account inactiva = AccountMother.inactiva();
            Transaction pendiente = conEstado(unGastoGuardadoEn(inactiva.id()), TransactionStatus.PENDING);
            when(repositorio.findByIdAndUser(GASTO_GUARDADO_ID, USER_ID)).thenReturn(Mono.just(pendiente));
            conCuenta(inactiva, inactiva.id());

            StepVerifier.create(useCase().approve(USER_ID, GASTO_GUARDADO_ID, ApprovalChoice.NONE))
                    .expectErrorSatisfies(error -> esError(error, ErrorCategory.CONFLICT, "accountId",
                            ErrorCodes.INVALID_STATE))
                    .verify();

            verify(repositorio, never()).confirm(any(), any());
        }

        @Test
        void unaTransferenciaConElDestinoDesactivadoEsUnConflictoSoloSobreElDestino() {
            conTransferenciaPendiente(AccountMother.efectivo(), AccountMother.inactiva());

            StepVerifier.create(useCase().approve(USER_ID, TRANSFERENCIA_GUARDADA_ID, ApprovalChoice.NONE))
                    .expectErrorSatisfies(error -> esError(error, ErrorCategory.CONFLICT, "destinationAccountId",
                            ErrorCodes.INVALID_STATE))
                    .verify();

            verify(repositorio, never()).confirm(any(), any());
        }

        @Test
        void unaTransferenciaConLasDosCuentasDesactivadasReportaLasDos() {
            conTransferenciaPendiente(AccountMother.inactiva(), AccountMother.inactivaEnCero());

            StepVerifier.create(useCase().approve(USER_ID, TRANSFERENCIA_GUARDADA_ID, ApprovalChoice.NONE))
                    .expectErrorSatisfies(error -> {
                        DomainException bre = (DomainException) error;
                        assertThat(bre.getCategory()).isEqualTo(ErrorCategory.CONFLICT);
                        assertThat(bre.getErrors())
                                .extracting(DomainError::field, DomainError::code)
                                .containsExactlyInAnyOrder(
                                        tuple("accountId", ErrorCodes.INVALID_STATE.getCode()),
                                        tuple("destinationAccountId", ErrorCodes.INVALID_STATE.getCode()));
                    })
                    .verify();

            verify(repositorio, never()).confirm(any(), any());
        }

        @Test
        void unaTransferenciaConLasDosCuentasActivasSeConfirma() {
            Transaction pendiente = conTransferenciaPendiente(AccountMother.efectivo(), AccountMother.visa());
            when(repositorio.confirm(TRANSFERENCIA_GUARDADA_ID, USER_ID)).thenReturn(Mono.just(true));

            StepVerifier.create(useCase().approve(USER_ID, TRANSFERENCIA_GUARDADA_ID, ApprovalChoice.NONE))
                    .assertNext(t -> assertThat(t).isEqualTo(conEstado(pendiente, TransactionStatus.CONFIRMED)))
                    .verifyComplete();
        }

        private Transaction conTransferenciaPendiente(Account origen, Account destino) {
            Transaction pendiente = TransactionMother.unaTransferenciaPendienteEntre(origen.id(), destino.id());
            when(repositorio.findByIdAndUser(TRANSFERENCIA_GUARDADA_ID, USER_ID)).thenReturn(Mono.just(pendiente));
            conCuenta(origen, origen.id());
            conCuenta(destino, destino.id());
            return pendiente;
        }

        private void conCuenta(Account cuenta, UUID id) {
            cuentasBloqueadas.put(id, cuenta);
        }

        @Test
        void aprobarUnGastoSinSaldoEsUnConflictoSobreElMontoYSiguePendiente() {
            Transaction pendiente = conEstado(en(unGastoGuardado(), NOMINA_ID, null, "150000"),
                    TransactionStatus.PENDING);
            when(repositorio.findByIdAndUser(GASTO_GUARDADO_ID, USER_ID)).thenReturn(Mono.just(pendiente));
            conCuenta(AccountMother.nomina("100000"), NOMINA_ID);

            StepVerifier.create(useCase().approve(USER_ID, GASTO_GUARDADO_ID, ApprovalChoice.NONE))
                    .expectErrorSatisfies(error -> esError(error, ErrorCategory.CONFLICT, "amount",
                            ErrorCodes.INSUFFICIENT_FUNDS))
                    .verify();

            verify(repositorio, never()).confirm(any(), any());
        }

        @Test
        void conLaCuentaDesactivadaSoloSaleElErrorDeEstado() {
            Account inactiva = AccountMother.inactiva();
            Transaction pendiente = conEstado(en(unGastoGuardado(), inactiva.id(), null, "500000"),
                    TransactionStatus.PENDING);
            when(repositorio.findByIdAndUser(GASTO_GUARDADO_ID, USER_ID)).thenReturn(Mono.just(pendiente));
            conCuenta(inactiva, inactiva.id());

            StepVerifier.create(useCase().approve(USER_ID, GASTO_GUARDADO_ID, ApprovalChoice.NONE))
                    .expectErrorSatisfies(error -> esError(error, ErrorCategory.CONFLICT, "accountId",
                            ErrorCodes.INVALID_STATE))
                    .verify();
        }

        // ---- Pendientes compartidos, sin cuenta ni categoria (FIN-66) --------------------------------------

        /** La parte de USER_ID en un gasto de USUARIO_B, tal como llega: sin cuenta ni categoria. */
        private static Transaction parte(String monto, String moneda) {
            return new Transaction(PARTE_PENDIENTE_ID, USER_ID, TransactionType.EXPENSE, null, null, null,
                    new BigDecimal(monto), moneda, "Cena", null, TransactionMother.INSTANTE,
                    TransactionStatus.PENDING, TransactionOrigin.WEB, null, null, null, null, GRUPO_ID,
                    TransactionMother.USUARIO_B, SHARE_ID, null);
        }

        private void conParte(Transaction parte) {
            when(repositorio.findByIdAndUser(PARTE_PENDIENTE_ID, USER_ID)).thenReturn(Mono.just(parte));
            TransactionMother.cuentasDelUsuario().forEach(c -> cuentasBloqueadas.put(c.id(), c));
            lenient().when(cuentasDelUsuario.findByUser(USER_ID, true))
                    .thenReturn(Flux.fromIterable(TransactionMother.cuentasDelUsuario()));
            lenient().when(categoriasDelUsuario.findActiveByUser(eq(USER_ID), any()))
                    .thenReturn(Flux.fromIterable(TransactionMother.categoriasDelUsuario()));
            lenient().when(monedas.findActive()).thenReturn(Flux.just(CurrencyMother.cop(), CurrencyMother.usd()));
            lenient().when(tasas.refreshToday(any())).thenReturn(Mono.empty());
        }

        private static ApprovalChoice con(UUID cuenta, UUID categoria) {
            return new ApprovalChoice(cuenta == null ? null : cuenta.toString(),
                    categoria == null ? null : categoria.toString());
        }

        @Test
        void unPendienteSinCuentaExigeLaCuentaYLaCategoria() {
            conParte(parte("30000", "COP"));

            StepVerifier.create(useCase().approve(USER_ID, PARTE_PENDIENTE_ID, ApprovalChoice.NONE))
                    .expectErrorSatisfies(error -> {
                        DomainException bre = (DomainException) error;
                        assertThat(bre.getCategory()).isEqualTo(ErrorCategory.INVALID_INPUT);
                        assertThat(bre.getErrors())
                                .extracting(DomainError::field, DomainError::code)
                                .containsExactlyInAnyOrder(
                                        tuple("accountId", ErrorCodes.VALIDATION_ERROR.getCode()),
                                        tuple("categoryId", ErrorCodes.VALIDATION_ERROR.getCode()));
                    })
                    .verify();
            verify(repositorio, never()).payShare(any(), any());
        }

        /** La parte de USER_ID tal como llega cuando tiene una categoria equivalente (FIN-155): sin cuenta, con categoria. */
        private static Transaction parteConCategoria(UUID categoria) {
            return TransactionMother.conCategoria(parte("30000", "COP"), categoria);
        }

        private static void unSoloError(Throwable error, String campo) {
            DomainException bre = (DomainException) error;
            assertThat(bre.getCategory()).isEqualTo(ErrorCategory.INVALID_INPUT);
            assertThat(bre.getErrors())
                    .extracting(DomainError::field, DomainError::code)
                    .containsExactly(tuple(campo, ErrorCodes.VALIDATION_ERROR.getCode()));
        }

        @Test
        void unPendienteConCategoriaYSinCuerpoFaltaSoloLaCuenta() {
            conParte(parteConCategoria(MERCADO_ID));

            StepVerifier.create(useCase().approve(USER_ID, PARTE_PENDIENTE_ID, ApprovalChoice.NONE))
                    .expectErrorSatisfies(error -> unSoloError(error, "accountId"))
                    .verify();
            verify(repositorio, never()).payShare(any(), any());
        }

        @Test
        void unPendienteSinCategoriaYSoloConCuentaFaltaSoloLaCategoria() {
            conParte(parte("30000", "COP"));

            StepVerifier.create(useCase().approve(USER_ID, PARTE_PENDIENTE_ID, con(ORIGEN_ID, null)))
                    .expectErrorSatisfies(error -> unSoloError(error, "categoryId"))
                    .verify();
            verify(repositorio, never()).payShare(any(), any());
        }

        @Test
        void unPendienteConCategoriaYSoloConCuentaSePagaConLaCategoriaQueTrae() {
            conParte(parteConCategoria(MERCADO_ID));
            when(repositorio.payShare(any(), any())).thenReturn(Mono.just(true));

            StepVerifier.create(useCase().approve(USER_ID, PARTE_PENDIENTE_ID, con(ORIGEN_ID, null)))
                    .assertNext(t -> {
                        assertThat(t.status()).isEqualTo(TransactionStatus.CONFIRMED);
                        assertThat(t.accountId()).isEqualTo(ORIGEN_ID);
                        assertThat(t.categoryId()).isEqualTo(MERCADO_ID);
                    })
                    .verifyComplete();

            ArgumentCaptor<Transaction> confirmado = ArgumentCaptor.forClass(Transaction.class);
            verify(repositorio).payShare(confirmado.capture(), any());
            assertThat(confirmado.getValue().categoryId()).isEqualTo(MERCADO_ID);
        }

        @Test
        void unPendienteConCategoriaYOtroCategoryIdSePagaConLaElegida() {
            conParte(parteConCategoria(MERCADO_ID));
            when(repositorio.payShare(any(), any())).thenReturn(Mono.just(true));

            StepVerifier.create(useCase().approve(USER_ID, PARTE_PENDIENTE_ID, con(ORIGEN_ID, AMBAS_ID)))
                    .assertNext(t -> assertThat(t.categoryId()).isEqualTo(AMBAS_ID))
                    .verifyComplete();

            ArgumentCaptor<Transaction> confirmado = ArgumentCaptor.forClass(Transaction.class);
            verify(repositorio).payShare(confirmado.capture(), any());
            assertThat(confirmado.getValue().categoryId()).isEqualTo(AMBAS_ID);
        }

        @Test
        void siLaCategoriaQueTraeYaNoEstaVivaEsUnErrorDeLaCategoriaYNoEscribe() {
            conParte(parteConCategoria(UUID.randomUUID()));

            StepVerifier.create(useCase().approve(USER_ID, PARTE_PENDIENTE_ID, con(ORIGEN_ID, null)))
                    .expectErrorSatisfies(error -> unSoloError(error, "categoryId"))
                    .verify();
            verify(repositorio, never()).payShare(any(), any());
            verify(repositorio, never()).confirmWith(any());
        }

        @Test
        void unPendienteConCuentaNoAceptaCuerpo() {
            when(repositorio.findByIdAndUser(GASTO_GUARDADO_ID, USER_ID))
                    .thenReturn(Mono.just(TransactionMother.unGastoPendiente()));

            StepVerifier.create(useCase().approve(USER_ID, GASTO_GUARDADO_ID, con(ORIGEN_ID, null)))
                    .expectErrorSatisfies(error -> esError(error, ErrorCategory.INVALID_INPUT, "accountId",
                            ErrorCodes.VALIDATION_ERROR))
                    .verify();
            verify(repositorio, never()).confirm(any(), any());
        }

        @Test
        void unaCuentaQueNoEsDelUsuarioEsUnErrorDeLaCuenta() {
            conParte(parte("30000", "COP"));

            StepVerifier.create(useCase().approve(USER_ID, PARTE_PENDIENTE_ID, con(AJENA_ID, MERCADO_ID)))
                    .expectErrorSatisfies(error -> esError(error, ErrorCategory.INVALID_INPUT, "accountId",
                            ErrorCodes.VALIDATION_ERROR))
                    .verify();
            verify(repositorio, never()).payShare(any(), any());
        }

        @Test
        void unaCategoriaDeIngresoParaUnGastoEsUnErrorDeLaCategoria() {
            conParte(parte("30000", "COP"));

            StepVerifier.create(useCase().approve(USER_ID, PARTE_PENDIENTE_ID, con(ORIGEN_ID, SALARIO_ID)))
                    .expectErrorSatisfies(error -> esError(error, ErrorCategory.INVALID_INPUT, "categoryId",
                            ErrorCodes.VALIDATION_ERROR))
                    .verify();
        }

        @Test
        void pagarUnaParteLaConfirmaConLaCuentaElegidaYLeDaUnIngresoPendienteAQuienPago() {
            conParte(parte("30000", "COP"));
            when(repositorio.payShare(any(), any())).thenReturn(Mono.just(true));

            StepVerifier.create(useCase().approve(USER_ID, PARTE_PENDIENTE_ID, con(ORIGEN_ID, MERCADO_ID)))
                    .assertNext(t -> {
                        assertThat(t.status()).isEqualTo(TransactionStatus.CONFIRMED);
                        assertThat(t.accountId()).isEqualTo(ORIGEN_ID);
                        assertThat(t.categoryId()).isEqualTo(MERCADO_ID);
                        assertThat(t.amount()).isEqualByComparingTo("30000");
                        assertThat(t.original()).isNull();
                    })
                    .verifyComplete();

            ArgumentCaptor<Transaction> confirmado = ArgumentCaptor.forClass(Transaction.class);
            ArgumentCaptor<Transaction> ingreso = ArgumentCaptor.forClass(Transaction.class);
            verify(repositorio).payShare(confirmado.capture(), ingreso.capture());
            assertThat(confirmado.getValue().accountId()).isEqualTo(ORIGEN_ID);
            Transaction i = ingreso.getValue();
            assertThat(i.userId()).isEqualTo(TransactionMother.USUARIO_B);
            assertThat(i.type()).isEqualTo(TransactionType.INCOME);
            assertThat(i.status()).isEqualTo(TransactionStatus.PENDING);
            assertThat(i.amount()).isEqualByComparingTo("30000");
            assertThat(i.currencyCode()).isEqualTo("COP");
            assertThat(i.accountId()).isNull();
            assertThat(i.categoryId()).isNull();
            assertThat(i.description()).isEqualTo("Cena");
            assertThat(i.occurredAt()).isEqualTo(RelojFijo.AHORA);
            assertThat(i.sharedByUserId()).isEqualTo(USER_ID);
            assertThat(i.shareId()).isEqualTo(SHARE_ID);
            assertThat(i.groupId()).isNotNull().isNotEqualTo(GRUPO_ID);
        }

        @Test
        void unaParteEnOtraMonedaSeConvierteALaDeLaCuentaConLaTasaDeSuFecha() {
            conParte(parte("30", "USD"));
            when(tasas.resolve("USD", "COP", LocalDate.of(2026, 9, 20)))
                    .thenReturn(Mono.just(new ExchangeRate("USD", "COP", LocalDate.of(2026, 9, 20),
                            new BigDecimal("4100"), LocalDate.of(2026, 9, 20))));
            when(repositorio.payShare(any(), any())).thenReturn(Mono.just(true));

            StepVerifier.create(useCase().approve(USER_ID, PARTE_PENDIENTE_ID, con(ORIGEN_ID, MERCADO_ID)))
                    .assertNext(t -> {
                        assertThat(t.status()).isEqualTo(TransactionStatus.CONFIRMED);
                        assertThat(t.amount()).isEqualByComparingTo("123000");
                        assertThat(t.currencyCode()).isEqualTo("COP");
                        assertThat(t.original()).isEqualTo(new OriginalAmount(new BigDecimal("30"), "USD"));
                    })
                    .verifyComplete();

            ArgumentCaptor<Transaction> ingreso = ArgumentCaptor.forClass(Transaction.class);
            verify(repositorio).payShare(any(), ingreso.capture());
            assertThat(ingreso.getValue().amount()).isEqualByComparingTo("30");
            assertThat(ingreso.getValue().currencyCode()).isEqualTo("USD");
        }

        @Test
        void pagarUnaParteSinSaldoEsUnConflictoSobreElMonto() {
            conParte(parte("2000000", "COP"));

            StepVerifier.create(useCase().approve(USER_ID, PARTE_PENDIENTE_ID, con(ORIGEN_ID, MERCADO_ID)))
                    .expectErrorSatisfies(error -> esError(error, ErrorCategory.CONFLICT, "amount",
                            ErrorCodes.INSUFFICIENT_FUNDS))
                    .verify();
            verify(repositorio, never()).payShare(any(), any());
        }

        @Test
        void conLaEleccionPideTasaDeHoyAntesDeLaTransaccionYValidaContraElSaldoBloqueado() {
            conParte(conFecha(parte("30000", "COP"), RelojFijo.AHORA));
            Account conMenosSaldo = new Account(ORIGEN_ID, "Efectivo",
                    com.oscargabriel.financeapp.core.domain.model.AccountType.CASH, "COP",
                    new BigDecimal("10000"), new BigDecimal("10000"), null, null, null, null, true);
            cuentasBloqueadas.put(ORIGEN_ID, conMenosSaldo);

            StepVerifier.create(useCase().approve(USER_ID, PARTE_PENDIENTE_ID, con(ORIGEN_ID, MERCADO_ID)))
                    .expectErrorSatisfies(error -> esError(error, ErrorCategory.CONFLICT, "amount",
                            ErrorCodes.INSUFFICIENT_FUNDS))
                    .verify();

            InOrder orden = inOrder(tasas, transaccion, cuentas);
            orden.verify(tasas).refreshToday(Set.of("COP"));
            orden.verify(transaccion).transactional(any(Mono.class));
            orden.verify(cuentas).findActiveByIdsAndUserForUpdate(List.of(ORIGEN_ID), USER_ID);
            verify(repositorio, never()).payShare(any(), any());
        }

        @Test
        void conLaEleccionSiLaCuentaDesaparecioAlBloquearNoConfirma() {
            conParte(conFecha(parte("30000", "COP"), RelojFijo.AHORA));
            cuentasBloqueadas.remove(ORIGEN_ID);

            StepVerifier.create(useCase().approve(USER_ID, PARTE_PENDIENTE_ID, con(ORIGEN_ID, MERCADO_ID)))
                    .expectErrorSatisfies(error -> esError(error, ErrorCategory.INVALID_INPUT, "accountId",
                            ErrorCodes.VALIDATION_ERROR))
                    .verify();

            verify(cuentas).findActiveByIdsAndUserForUpdate(List.of(ORIGEN_ID), USER_ID);
            verify(repositorio, never()).payShare(any(), any());
            verify(repositorio, never()).confirmWith(any());
        }

        @Test
        void siLaParteYaNoEstaPendienteEsNoEncontrado() {
            conParte(parte("30000", "COP"));
            when(repositorio.payShare(any(), any())).thenReturn(Mono.just(false));

            StepVerifier.create(useCase().approve(USER_ID, PARTE_PENDIENTE_ID, con(ORIGEN_ID, MERCADO_ID)))
                    .expectErrorSatisfies(error -> esError(error, ErrorCategory.NOT_FOUND, "id", ErrorCodes.NOT_FOUND))
                    .verify();
        }

        /** El ingreso de una transferencia compartida no tiene parte: solo se confirma con lo elegido. */
        @Test
        void unIngresoCompartidoSinParteSoloSeConfirma() {
            Transaction ingreso = new Transaction(PARTE_PENDIENTE_ID, USER_ID, TransactionType.INCOME, null, null,
                    null, new BigDecimal("60000"), "COP", "Regalo", null, TransactionMother.INSTANTE,
                    TransactionStatus.PENDING, TransactionOrigin.WEB, null, null, null, null, GRUPO_ID,
                    TransactionMother.USUARIO_B, null, null);
            conParte(ingreso);
            when(repositorio.confirmWith(any())).thenReturn(Mono.just(true));

            StepVerifier.create(useCase().approve(USER_ID, PARTE_PENDIENTE_ID, con(ORIGEN_ID, SALARIO_ID)))
                    .assertNext(t -> {
                        assertThat(t.status()).isEqualTo(TransactionStatus.CONFIRMED);
                        assertThat(t.categoryId()).isEqualTo(SALARIO_ID);
                    })
                    .verifyComplete();
            verify(repositorio, never()).payShare(any(), any());
        }

        @Test
        void unPendienteProgramadoSeApruebaAunqueSuperaElSaldo() {
            Transaction pendiente = conFecha(conEstado(en(unGastoGuardado(), NOMINA_ID, null, "150000"),
                    TransactionStatus.PENDING), RelojFijo.DESPUES);
            when(repositorio.findByIdAndUser(GASTO_GUARDADO_ID, USER_ID)).thenReturn(Mono.just(pendiente));
            conCuenta(AccountMother.nomina("100000"), NOMINA_ID);
            when(repositorio.confirm(GASTO_GUARDADO_ID, USER_ID)).thenReturn(Mono.just(true));

            StepVerifier.create(useCase().approve(USER_ID, GASTO_GUARDADO_ID, ApprovalChoice.NONE))
                    .expectNextCount(1)
                    .verifyComplete();
        }
    }

    @Nested
    class Rechazar {

        @Test
        void borraElPendienteYCompletaVacio() {
            when(repositorio.findByIdAndUser(GASTO_GUARDADO_ID, USER_ID))
                    .thenReturn(Mono.just(TransactionMother.unGastoPendiente()));
            when(repositorio.deletePending(GASTO_GUARDADO_ID, USER_ID)).thenReturn(Mono.just(true));

            StepVerifier.create(useCase().reject(USER_ID, GASTO_GUARDADO_ID))
                    .verifyComplete();

            verify(repositorio).deletePending(GASTO_GUARDADO_ID, USER_ID);
        }

        @Test
        void unMovimientoInexistenteOAjenoEsNoEncontradoSinBorrarNada() {
            when(repositorio.findByIdAndUser(GASTO_GUARDADO_ID, USER_ID)).thenReturn(Mono.empty());

            StepVerifier.create(useCase().reject(USER_ID, GASTO_GUARDADO_ID))
                    .expectErrorSatisfies(error -> esError(error, ErrorCategory.NOT_FOUND, "id", ErrorCodes.NOT_FOUND))
                    .verify();

            verify(repositorio, never()).deletePending(any(), any());
        }

        @Test
        void unMovimientoYaConfirmadoEsUnConflictoYNoSeBorra() {
            when(repositorio.findByIdAndUser(GASTO_GUARDADO_ID, USER_ID)).thenReturn(Mono.just(unGastoGuardado()));

            StepVerifier.create(useCase().reject(USER_ID, GASTO_GUARDADO_ID))
                    .expectErrorSatisfies(error -> esError(error, ErrorCategory.CONFLICT, "status",
                            ErrorCodes.INVALID_STATE))
                    .verify();

            verify(repositorio, never()).deletePending(any(), any());
        }

        @Test
        void siOtroRequestLoAproboOBorroEnMedioEsNoEncontrado() {
            when(repositorio.findByIdAndUser(GASTO_GUARDADO_ID, USER_ID))
                    .thenReturn(Mono.just(TransactionMother.unGastoPendiente()));
            when(repositorio.deletePending(GASTO_GUARDADO_ID, USER_ID)).thenReturn(Mono.just(false));

            StepVerifier.create(useCase().reject(USER_ID, GASTO_GUARDADO_ID))
                    .expectErrorSatisfies(error -> esError(error, ErrorCategory.NOT_FOUND, "id", ErrorCodes.NOT_FOUND))
                    .verify();
        }
    }

    @Nested
    class RechazarLote {

        private static final UUID AJENO_ID = UUID.fromString("50000000-0000-7000-8000-0000000000ff");

        @Test
        void rechazaTodosLosPendientesDelLote() {
            List<UUID> ids = List.of(GASTO_GUARDADO_ID, TRANSFERENCIA_GUARDADA_ID);
            when(repositorio.findByIdsAndUser(ids, USER_ID))
                    .thenReturn(Flux.just(transferenciaPendiente(), TransactionMother.unGastoPendiente()));
            when(repositorio.deleteAllPending(ids, USER_ID)).thenReturn(Mono.just(true));

            StepVerifier.create(useCase().rejectBatch(USER_ID, ids)).verifyComplete();

            verify(repositorio).deleteAllPending(ids, USER_ID);
        }

        @Test
        void unIdQueNoEsDelUsuarioEsNoEncontradoEnSuPosicionSinRechazarNinguno() {
            List<UUID> ids = List.of(GASTO_GUARDADO_ID, AJENO_ID);
            when(repositorio.findByIdsAndUser(ids, USER_ID)).thenReturn(Flux.just(TransactionMother.unGastoPendiente()));

            StepVerifier.create(useCase().rejectBatch(USER_ID, ids))
                    .expectErrorSatisfies(error -> esError(error, ErrorCategory.NOT_FOUND, "ids[1]", ErrorCodes.NOT_FOUND))
                    .verify();

            verify(repositorio, never()).deleteAllPending(any(), any());
        }

        @Test
        void unMovimientoConfirmadoEsUnConflictoEnSuPosicionSinRechazarNinguno() {
            List<UUID> ids = List.of(GASTO_GUARDADO_ID, INGRESO_GUARDADO_ID);
            when(repositorio.findByIdsAndUser(ids, USER_ID))
                    .thenReturn(Flux.just(unIngresoGuardado(), TransactionMother.unGastoPendiente()));

            StepVerifier.create(useCase().rejectBatch(USER_ID, ids))
                    .expectErrorSatisfies(error -> esError(error, ErrorCategory.CONFLICT, "ids[1]",
                            ErrorCodes.INVALID_STATE))
                    .verify();

            verify(repositorio, never()).deleteAllPending(any(), any());
        }

        @Test
        void conNoEncontradosYConfirmadosSaleSoloElNoEncontrado() {
            List<UUID> ids = List.of(AJENO_ID, INGRESO_GUARDADO_ID);
            when(repositorio.findByIdsAndUser(ids, USER_ID)).thenReturn(Flux.just(unIngresoGuardado()));

            StepVerifier.create(useCase().rejectBatch(USER_ID, ids))
                    .expectErrorSatisfies(error -> esError(error, ErrorCategory.NOT_FOUND, "ids[0]", ErrorCodes.NOT_FOUND))
                    .verify();
        }

        @Test
        void cadaIdAusenteLlevaSuPropioError() {
            List<UUID> ids = List.of(GASTO_GUARDADO_ID, TRANSFERENCIA_GUARDADA_ID, AJENO_ID);
            when(repositorio.findByIdsAndUser(ids, USER_ID)).thenReturn(Flux.empty());

            StepVerifier.create(useCase().rejectBatch(USER_ID, ids))
                    .expectErrorSatisfies(error -> {
                        DomainException bre = (DomainException) error;
                        assertThat(bre.getCategory()).isEqualTo(ErrorCategory.NOT_FOUND);
                        assertThat(bre.getErrors())
                                .extracting(DomainError::field, DomainError::code)
                                .containsExactly(tuple("ids[0]", "NOT_FOUND"), tuple("ids[1]", "NOT_FOUND"),
                                        tuple("ids[2]", "NOT_FOUND"));
                    })
                    .verify();
        }

        @Test
        void siOtroRequestResolvioAlgunoEnMedioEsNoEncontradoSobreElLote() {
            List<UUID> ids = List.of(GASTO_GUARDADO_ID);
            when(repositorio.findByIdsAndUser(ids, USER_ID)).thenReturn(Flux.just(TransactionMother.unGastoPendiente()));
            when(repositorio.deleteAllPending(ids, USER_ID)).thenReturn(Mono.just(false));

            StepVerifier.create(useCase().rejectBatch(USER_ID, ids))
                    .expectErrorSatisfies(error -> esError(error, ErrorCategory.NOT_FOUND, "ids", ErrorCodes.NOT_FOUND))
                    .verify();
        }

        private static Transaction transferenciaPendiente() {
            return TransactionMother.unaTransferenciaPendienteEntre(ORIGEN_ID, DESTINO_ID);
        }
    }

    /** No es todo o nada (FIN-139): cada id sale aprobado o con sus errores, en el orden de la peticion. */
    @Nested
    class AprobarLote {

        private static final UUID AJENO_ID = UUID.fromString("50000000-0000-7000-8000-0000000000ff");

        @BeforeEach
        void escenario() {
            lenient().when(cuentas.findActiveByIdsAndUserForUpdate(any(), eq(USER_ID)))
                    .thenAnswer(invocacion -> {
                        Collection<UUID> ids = invocacion.getArgument(0);
                        return Flux.fromIterable(TransactionMother.cuentasDelUsuario())
                                .filter(c -> ids.contains(c.id()));
                    });
            lenient().when(categorias.findActiveByIdAndUser(MERCADO_ID, USER_ID))
                    .thenReturn(Mono.just(TransactionMother.categoriasDelUsuario().getFirst()));
        }

        @Test
        void apruebaTodosLosAprobablesYLosDevuelveConfirmadosEnElOrdenDeLaPeticion() {
            Transaction transferencia = TransactionMother.unaTransferenciaPendienteEntre(ORIGEN_ID, DESTINO_ID);
            Transaction gasto = TransactionMother.unGastoPendiente();
            List<UUID> ids = List.of(TRANSFERENCIA_GUARDADA_ID, GASTO_GUARDADO_ID);
            when(repositorio.findByIdsAndUser(ids, USER_ID)).thenReturn(Flux.just(gasto, transferencia));
            when(repositorio.confirmPendingIn(ids, USER_ID))
                    .thenReturn(Flux.just(GASTO_GUARDADO_ID, TRANSFERENCIA_GUARDADA_ID));

            StepVerifier.create(useCase().approveBatch(USER_ID, ids))
                    .assertNext(resultado -> {
                        assertThat(resultado.approved()).containsExactly(
                                conEstado(transferencia, TransactionStatus.CONFIRMED),
                                conEstado(gasto, TransactionStatus.CONFIRMED));
                        assertThat(resultado.failed()).isEmpty();
                    })
                    .verifyComplete();
        }

        @Test
        void losQueNoSePuedenAprobarSalenConSusErroresYLosDemasSeAprueban() {
            Transaction compartido = compartido();
            List<UUID> ids = List.of(compartido.id(), AJENO_ID, GASTO_GUARDADO_ID, INGRESO_GUARDADO_ID);
            when(repositorio.findByIdsAndUser(ids, USER_ID))
                    .thenReturn(Flux.just(unIngresoGuardado(), TransactionMother.unGastoPendiente(), compartido));
            when(repositorio.confirmPendingIn(List.of(GASTO_GUARDADO_ID), USER_ID))
                    .thenReturn(Flux.just(GASTO_GUARDADO_ID));

            StepVerifier.create(useCase().approveBatch(USER_ID, ids))
                    .assertNext(resultado -> {
                        assertThat(resultado.approved()).extracting(Transaction::id, Transaction::status)
                                .containsExactly(tuple(GASTO_GUARDADO_ID, TransactionStatus.CONFIRMED));
                        assertThat(fallidos(resultado)).containsExactly(
                                tuple(compartido.id(), ErrorCodes.INVALID_STATE.getCode(), "accountId"),
                                tuple(AJENO_ID, ErrorCodes.NOT_FOUND.getCode(), "id"),
                                tuple(INGRESO_GUARDADO_ID, ErrorCodes.INVALID_STATE.getCode(), "status"));
                    })
                    .verifyComplete();
        }

        /** Aunque trae la categoria equivalente (FIN-155), le falta la cuenta: el lote no la elige. */
        @Test
        void unCompartidoConCategoriaPeroSinCuentaSigueFallandoPorLaCuentaYLosDemasSeAprueban() {
            Transaction compartido = TransactionMother.conCategoria(compartido(), MERCADO_ID);
            List<UUID> ids = List.of(compartido.id(), GASTO_GUARDADO_ID);
            when(repositorio.findByIdsAndUser(ids, USER_ID))
                    .thenReturn(Flux.just(TransactionMother.unGastoPendiente(), compartido));
            when(repositorio.confirmPendingIn(List.of(GASTO_GUARDADO_ID), USER_ID))
                    .thenReturn(Flux.just(GASTO_GUARDADO_ID));

            StepVerifier.create(useCase().approveBatch(USER_ID, ids))
                    .assertNext(resultado -> {
                        assertThat(resultado.approved()).extracting(Transaction::id)
                                .containsExactly(GASTO_GUARDADO_ID);
                        assertThat(fallidos(resultado)).containsExactly(
                                tuple(compartido.id(), ErrorCodes.INVALID_STATE.getCode(), "accountId"));
                    })
                    .verifyComplete();
        }

        @Test
        void losMensajesSonLosDeAprobarDeAUno() {
            List<UUID> ids = List.of(AJENO_ID, INGRESO_GUARDADO_ID);
            when(repositorio.findByIdsAndUser(ids, USER_ID)).thenReturn(Flux.just(unIngresoGuardado()));

            StepVerifier.create(useCase().approveBatch(USER_ID, ids))
                    .assertNext(resultado -> assertThat(resultado.failed())
                            .flatExtracting(FailedApproval::errors)
                            .extracting(TextoEnEspanol::es)
                            .containsExactly("El movimiento no existe", "El movimiento ya esta confirmado"))
                    .verifyComplete();
        }

        @Test
        void siNingunoSePuedeAprobarNoEscribe() {
            List<UUID> ids = List.of(AJENO_ID, INGRESO_GUARDADO_ID);
            when(repositorio.findByIdsAndUser(ids, USER_ID)).thenReturn(Flux.just(unIngresoGuardado()));

            StepVerifier.create(useCase().approveBatch(USER_ID, ids))
                    .assertNext(resultado -> {
                        assertThat(resultado.approved()).isEmpty();
                        assertThat(resultado.failed()).extracting(FailedApproval::id)
                                .containsExactly(AJENO_ID, INGRESO_GUARDADO_ID);
                    })
                    .verifyComplete();

            verify(repositorio, never()).confirmPendingIn(any(), any());
        }

        @Test
        void elQueOtroRequestResolvioEnMedioSaleNoEncontradoYLosDemasSeAprueban() {
            List<UUID> ids = List.of(GASTO_GUARDADO_ID, TRANSFERENCIA_GUARDADA_ID);
            when(repositorio.findByIdsAndUser(ids, USER_ID)).thenReturn(Flux.just(TransactionMother.unGastoPendiente(),
                    TransactionMother.unaTransferenciaPendienteEntre(ORIGEN_ID, DESTINO_ID)));
            when(repositorio.confirmPendingIn(ids, USER_ID)).thenReturn(Flux.just(TRANSFERENCIA_GUARDADA_ID));

            StepVerifier.create(useCase().approveBatch(USER_ID, ids))
                    .assertNext(resultado -> {
                        assertThat(resultado.approved()).extracting(Transaction::id)
                                .containsExactly(TRANSFERENCIA_GUARDADA_ID);
                        assertThat(fallidos(resultado)).containsExactly(
                                tuple(GASTO_GUARDADO_ID, ErrorCodes.NOT_FOUND.getCode(), "id"));
                    })
                    .verifyComplete();
        }

        @Test
        void elSaldoSeAcumulaEnElOrdenDeLaPeticion() {
            Transaction primero = TransactionMother.conId(pendienteEnAhorros("70000"), UUID.randomUUID());
            Transaction segundo = TransactionMother.conId(pendienteEnAhorros("70000"), UUID.randomUUID());
            List<UUID> ids = List.of(primero.id(), segundo.id());
            when(repositorio.findByIdsAndUser(ids, USER_ID)).thenReturn(Flux.just(segundo, primero));
            when(repositorio.confirmPendingIn(List.of(primero.id()), USER_ID)).thenReturn(Flux.just(primero.id()));

            StepVerifier.create(useCase().approveBatch(USER_ID, ids))
                    .assertNext(resultado -> {
                        assertThat(resultado.approved()).extracting(Transaction::id).containsExactly(primero.id());
                        assertThat(fallidos(resultado)).containsExactly(
                                tuple(segundo.id(), ErrorCodes.INSUFFICIENT_FUNDS.getCode(), "amount"));
                    })
                    .verifyComplete();
        }

        private static Transaction pendienteEnAhorros(String monto) {
            return conEstado(en(unGastoGuardado(), DESTINO_ID, null, monto), TransactionStatus.PENDING);
        }

        private static Transaction compartido() {
            return new Transaction(UUID.fromString("50000000-0000-7000-8000-0000000000cc"), USER_ID,
                    TransactionType.EXPENSE, null, null, null, new BigDecimal("30000"), "COP", "Cena", null,
                    TransactionMother.INSTANTE, TransactionStatus.PENDING, TransactionOrigin.WEB, null, null, null,
                    null, UUID.randomUUID(), TransactionMother.USUARIO_B, UUID.randomUUID(), null);
        }

        private static List<Tuple> fallidos(PendingBatchApproval resultado) {
            return resultado.failed().stream()
                    .flatMap(f -> f.errors().stream().map(e -> tuple(f.id(), e.code(), e.field())))
                    .toList();
        }
    }

    @Nested
    class AprobarGrupo {

        /** Las cuentas y las categorias del usuario de TransactionMother, por id. */
        @BeforeEach
        void escenario() {
            lenient().when(cuentas.findActiveByIdsAndUserForUpdate(any(), eq(USER_ID)))
                    .thenAnswer(invocacion -> {
                        Collection<UUID> ids = invocacion.getArgument(0);
                        return Flux.fromIterable(TransactionMother.cuentasDelUsuario())
                                .filter(c -> ids.contains(c.id()));
                    });
            lenient().when(categorias.findActiveByIdAndUser(MERCADO_ID, USER_ID))
                    .thenReturn(Mono.just(TransactionMother.categoriasDelUsuario().getFirst()));
        }

        @Test
        void confirmaTodosLosPendientesYLosDevuelveConfirmadosEnElOrdenDelGrupo() {
            Transaction gasto = pendiente(TransactionMother.unGastoPendiente());
            Transaction transferencia = transferenciaPendienteDelGrupo();
            when(repositorio.findByGroup(GRUPO_ID, USER_ID)).thenReturn(Flux.just(gasto, transferencia));
            when(repositorio.confirmAll(List.of(GASTO_GUARDADO_ID, TRANSFERENCIA_GUARDADA_ID), List.of(), USER_ID))
                    .thenReturn(Mono.just(true));

            StepVerifier.create(useCase().approveGroup(USER_ID, GRUPO_ID))
                    .assertNext(t -> assertThat(t).isEqualTo(conEstado(gasto, TransactionStatus.CONFIRMED)))
                    .assertNext(t -> assertThat(t).isEqualTo(conEstado(transferencia, TransactionStatus.CONFIRMED)))
                    .verifyComplete();

            verify(transaccion).transactional(any(Flux.class));
            verify(cuentas).findActiveByIdsAndUserForUpdate(Set.of(ORIGEN_ID, DESTINO_ID), USER_ID);
        }

        /** FIN-101 y FIN-112 */
        @ParameterizedTest
        @EnumSource(value = TransactionOrigin.class, names = {"EMAIL", "WEB_CHAT"})
        void aprobarUnGrupoConservaElOrigenYElGrupo(TransactionOrigin origen) {
            Transaction gasto = pendiente(
                    TransactionMother.conOrigen(TransactionMother.unGastoPendiente(), origen));
            when(repositorio.findByGroup(GRUPO_ID, USER_ID)).thenReturn(Flux.just(gasto));
            when(repositorio.confirmAll(List.of(GASTO_GUARDADO_ID), List.of(), USER_ID)).thenReturn(Mono.just(true));

            StepVerifier.create(useCase().approveGroup(USER_ID, GRUPO_ID))
                    .assertNext(t -> assertThat(t)
                            .extracting(Transaction::status, Transaction::origin, Transaction::groupId)
                            .containsExactly(TransactionStatus.CONFIRMED, origen, GRUPO_ID))
                    .verifyComplete();
        }

        @Test
        void soloConfirmaLosQueSiguenPendientes() {
            Transaction yaAprobado = TransactionMother.enGrupo(unGastoGuardado(), GRUPO_ID);
            Transaction transferencia = transferenciaPendienteDelGrupo();
            when(repositorio.findByGroup(GRUPO_ID, USER_ID)).thenReturn(Flux.just(yaAprobado, transferencia));
            when(repositorio.confirmAll(List.of(TRANSFERENCIA_GUARDADA_ID), List.of(), USER_ID)).thenReturn(Mono.just(true));

            StepVerifier.create(useCase().approveGroup(USER_ID, GRUPO_ID))
                    .assertNext(t -> assertThat(t.id()).isEqualTo(TRANSFERENCIA_GUARDADA_ID))
                    .verifyComplete();
        }

        @Test
        void unGrupoSinMovimientosDelUsuarioEsNoEncontradoSobreElGrupo() {
            when(repositorio.findByGroup(GRUPO_ID, USER_ID)).thenReturn(Flux.empty());

            StepVerifier.create(useCase().approveGroup(USER_ID, GRUPO_ID))
                    .expectErrorSatisfies(error -> esError(error, ErrorCategory.NOT_FOUND, "groupId",
                            ErrorCodes.NOT_FOUND))
                    .verify();

            verify(repositorio, never()).confirmAll(any(), any(), any());
        }

        @Test
        void unGrupoYaConfirmadoEsUnConflictoSobreElEstado() {
            when(repositorio.findByGroup(GRUPO_ID, USER_ID))
                    .thenReturn(Flux.just(TransactionMother.enGrupo(unGastoGuardado(), GRUPO_ID)));

            StepVerifier.create(useCase().approveGroup(USER_ID, GRUPO_ID))
                    .expectErrorSatisfies(error -> esError(error, ErrorCategory.CONFLICT, "status",
                            ErrorCodes.INVALID_STATE))
                    .verify();

            verify(repositorio, never()).confirmAll(any(), any(), any());
        }

        @Test
        void siUnoNoSePuedeAprobarNoSeConfirmaNinguno() {
            Transaction gasto = pendiente(TransactionMother.unGastoPendiente());
            Transaction enInactiva = pendiente(en(unaTransferenciaGuardada(), INACTIVA_ID, DESTINO_ID, "1000"));
            when(repositorio.findByGroup(GRUPO_ID, USER_ID)).thenReturn(Flux.just(gasto, enInactiva));

            StepVerifier.create(useCase().approveGroup(USER_ID, GRUPO_ID))
                    .expectErrorSatisfies(error -> esError(error, ErrorCategory.CONFLICT, "[1].accountId",
                            ErrorCodes.INVALID_STATE))
                    .verify();

            verify(repositorio, never()).confirmAll(any(), any(), any());
        }

        @Test
        void siOtroRequestCambioElGrupoEnMedioEsNoEncontrado() {
            Transaction gasto = pendiente(TransactionMother.unGastoPendiente());
            when(repositorio.findByGroup(GRUPO_ID, USER_ID)).thenReturn(Flux.just(gasto));
            when(repositorio.confirmAll(List.of(GASTO_GUARDADO_ID), List.of(), USER_ID)).thenReturn(Mono.just(false));

            StepVerifier.create(useCase().approveGroup(USER_ID, GRUPO_ID))
                    .expectErrorSatisfies(error -> esError(error, ErrorCategory.NOT_FOUND, "groupId",
                            ErrorCodes.NOT_FOUND))
                    .verify();
        }

        private static Transaction pendiente(Transaction t) {
            return TransactionMother.enGrupo(conEstado(t, TransactionStatus.PENDING), GRUPO_ID);
        }
    }

    @Nested
    class RechazarGrupo {

        @Test
        void borraSoloLosQueSiguenPendientes() {
            Transaction yaAprobado = TransactionMother.enGrupo(unGastoGuardado(), GRUPO_ID);
            when(repositorio.findByGroup(GRUPO_ID, USER_ID))
                    .thenReturn(Flux.just(yaAprobado, transferenciaPendienteDelGrupo()));
            when(repositorio.deletePendingIn(List.of(TRANSFERENCIA_GUARDADA_ID), USER_ID)).thenReturn(Mono.just(1L));

            StepVerifier.create(useCase().rejectGroup(USER_ID, GRUPO_ID)).verifyComplete();

            verify(repositorio).deletePendingIn(List.of(TRANSFERENCIA_GUARDADA_ID), USER_ID);
        }

        @Test
        void unGrupoSinMovimientosDelUsuarioEsNoEncontradoSobreElGrupo() {
            when(repositorio.findByGroup(GRUPO_ID, USER_ID)).thenReturn(Flux.empty());

            StepVerifier.create(useCase().rejectGroup(USER_ID, GRUPO_ID))
                    .expectErrorSatisfies(error -> esError(error, ErrorCategory.NOT_FOUND, "groupId",
                            ErrorCodes.NOT_FOUND))
                    .verify();

            verify(repositorio, never()).deletePendingIn(any(), any());
        }

        @Test
        void unGrupoYaConfirmadoEsUnConflictoSobreElEstadoSinBorrarNada() {
            when(repositorio.findByGroup(GRUPO_ID, USER_ID))
                    .thenReturn(Flux.just(TransactionMother.enGrupo(unGastoGuardado(), GRUPO_ID)));

            StepVerifier.create(useCase().rejectGroup(USER_ID, GRUPO_ID))
                    .expectErrorSatisfies(error -> esError(error, ErrorCategory.CONFLICT, "status",
                            ErrorCodes.INVALID_STATE))
                    .verify();

            verify(repositorio, never()).deletePendingIn(any(), any());
        }

        @Test
        void siOtroRequestLosResolvioEnMedioEsNoEncontrado() {
            when(repositorio.findByGroup(GRUPO_ID, USER_ID)).thenReturn(Flux.just(transferenciaPendienteDelGrupo()));
            when(repositorio.deletePendingIn(List.of(TRANSFERENCIA_GUARDADA_ID), USER_ID)).thenReturn(Mono.just(0L));

            StepVerifier.create(useCase().rejectGroup(USER_ID, GRUPO_ID))
                    .expectErrorSatisfies(error -> esError(error, ErrorCategory.NOT_FOUND, "groupId",
                            ErrorCodes.NOT_FOUND))
                    .verify();
        }
    }

    /** Lo compartido es del acceso total (FIN-170): en FREE se rechaza sin escribir, y lo propio sigue como siempre. */
    @Nested
    class ConPlanGratis {

        private static final UUID COMPARTIDO_ID = UUID.fromString("50000000-0000-7000-8000-0000000000cc");
        private static final UUID OTRO_COMPARTIDO_ID = UUID.fromString("50000000-0000-7000-8000-0000000000cd");
        private static final UUID AJENO_ID = UUID.fromString("50000000-0000-7000-8000-0000000000ff");

        @BeforeEach
        void gratis() {
            lenient().when(planes.effective(USER_ID)).thenReturn(Mono.just(Plan.FREE));
            lenient().when(cuentas.findActiveByIdsAndUserForUpdate(any(), eq(USER_ID)))
                    .thenAnswer(invocacion -> {
                        Collection<UUID> ids = invocacion.getArgument(0);
                        return Flux.fromIterable(TransactionMother.cuentasDelUsuario())
                                .filter(c -> ids.contains(c.id()));
                    });
            lenient().when(categorias.findActiveByIdAndUser(MERCADO_ID, USER_ID))
                    .thenReturn(Mono.just(TransactionMother.categoriasDelUsuario().getFirst()));
        }

        private static Transaction compartido(UUID id) {
            return new Transaction(id, USER_ID, TransactionType.EXPENSE, null, null, null, new BigDecimal("30000"),
                    "COP", "Cena", null, TransactionMother.INSTANTE, TransactionStatus.PENDING, TransactionOrigin.WEB,
                    null, null, null, null, GRUPO_ID, TransactionMother.USUARIO_B, UUID.randomUUID(), null);
        }

        private static List<Tuple> fallidos(PendingBatchApproval resultado) {
            return resultado.failed().stream()
                    .flatMap(f -> f.errors().stream().map(e -> tuple(f.id(), e.code(), e.field())))
                    .toList();
        }

        // ---- Aprobar y rechazar uno ----------------------------------------------------------------------------

        @Test
        void aprobarUnCompartidoEsProhibidoYNoEscribeNiLeeCuentas() {
            when(repositorio.findByIdAndUser(COMPARTIDO_ID, USER_ID)).thenReturn(Mono.just(compartido(COMPARTIDO_ID)));

            StepVerifier.create(useCase().approve(USER_ID, COMPARTIDO_ID, ApprovalChoice.NONE))
                    .expectErrorSatisfies(error -> esError(error, ErrorCategory.FORBIDDEN, "plan",
                            ErrorCodes.FULL_ACCESS_REQUIRED))
                    .verify();

            verify(repositorio).findByIdAndUser(COMPARTIDO_ID, USER_ID);
            verifyNoMoreInteractions(repositorio);
            verifyNoInteractions(cuentas, categorias);
        }

        @Test
        void aprobarUnPropioSigueComoSiempreSinPedirElPlan() {
            Transaction pendiente = TransactionMother.unGastoPendiente();
            when(repositorio.findByIdAndUser(GASTO_GUARDADO_ID, USER_ID)).thenReturn(Mono.just(pendiente));
            when(repositorio.confirm(GASTO_GUARDADO_ID, USER_ID)).thenReturn(Mono.just(true));

            StepVerifier.create(useCase().approve(USER_ID, GASTO_GUARDADO_ID, ApprovalChoice.NONE))
                    .assertNext(t -> assertThat(t.status()).isEqualTo(TransactionStatus.CONFIRMED))
                    .verifyComplete();

            verifyNoInteractions(planes);
        }

        @Test
        void rechazarUnCompartidoEsProhibidoYNoBorraNada() {
            when(repositorio.findByIdAndUser(COMPARTIDO_ID, USER_ID)).thenReturn(Mono.just(compartido(COMPARTIDO_ID)));

            StepVerifier.create(useCase().reject(USER_ID, COMPARTIDO_ID))
                    .expectErrorSatisfies(error -> esError(error, ErrorCategory.FORBIDDEN, "plan",
                            ErrorCodes.FULL_ACCESS_REQUIRED))
                    .verify();

            verify(repositorio).findByIdAndUser(COMPARTIDO_ID, USER_ID);
            verifyNoMoreInteractions(repositorio);
        }

        @Test
        void rechazarUnPropioSigueComoSiempreSinPedirElPlan() {
            when(repositorio.findByIdAndUser(GASTO_GUARDADO_ID, USER_ID))
                    .thenReturn(Mono.just(TransactionMother.unGastoPendiente()));
            when(repositorio.deletePending(GASTO_GUARDADO_ID, USER_ID)).thenReturn(Mono.just(true));

            StepVerifier.create(useCase().reject(USER_ID, GASTO_GUARDADO_ID)).verifyComplete();

            verifyNoInteractions(planes);
        }

        @Test
        void unIdAjenoSigueSiendoNoEncontradoSinPedirElPlan() {
            when(repositorio.findByIdAndUser(AJENO_ID, USER_ID)).thenReturn(Mono.empty());

            StepVerifier.create(useCase().reject(USER_ID, AJENO_ID))
                    .expectErrorSatisfies(error -> esError(error, ErrorCategory.NOT_FOUND, "id", ErrorCodes.NOT_FOUND))
                    .verify();

            verifyNoInteractions(planes);
        }

        // ---- Rechazar en lote ----------------------------------------------------------------------------------

        @Test
        void rechazarEnLoteConCompartidosEsProhibidoConUnErrorPorCadaUnoYNoBorraNinguno() {
            List<UUID> ids = List.of(COMPARTIDO_ID, GASTO_GUARDADO_ID, OTRO_COMPARTIDO_ID);
            when(repositorio.findByIdsAndUser(ids, USER_ID)).thenReturn(Flux.just(compartido(COMPARTIDO_ID),
                    TransactionMother.unGastoPendiente(), compartido(OTRO_COMPARTIDO_ID)));

            StepVerifier.create(useCase().rejectBatch(USER_ID, ids))
                    .expectErrorSatisfies(error -> {
                        DomainException bre = (DomainException) error;
                        assertThat(bre.getCategory()).isEqualTo(ErrorCategory.FORBIDDEN);
                        assertThat(bre.getErrors())
                                .extracting(DomainError::field, DomainError::code)
                                .containsExactly(
                                        tuple("ids[0]", ErrorCodes.FULL_ACCESS_REQUIRED.getCode()),
                                        tuple("ids[2]", ErrorCodes.FULL_ACCESS_REQUIRED.getCode()));
                    })
                    .verify();

            verify(repositorio).findByIdsAndUser(ids, USER_ID);
            verifyNoMoreInteractions(repositorio);
        }

        @Test
        void unIdAjenoEnElLoteSigueSiendoNoEncontradoAntesQueElPlan() {
            List<UUID> ids = List.of(AJENO_ID, COMPARTIDO_ID);
            when(repositorio.findByIdsAndUser(ids, USER_ID)).thenReturn(Flux.just(compartido(COMPARTIDO_ID)));

            StepVerifier.create(useCase().rejectBatch(USER_ID, ids))
                    .expectErrorSatisfies(error -> esError(error, ErrorCategory.NOT_FOUND, "ids[0]", ErrorCodes.NOT_FOUND))
                    .verify();

            verifyNoInteractions(planes);
        }

        @Test
        void unLoteSinCompartidosSeRechazaSinPedirElPlan() {
            List<UUID> ids = List.of(GASTO_GUARDADO_ID);
            when(repositorio.findByIdsAndUser(ids, USER_ID)).thenReturn(Flux.just(TransactionMother.unGastoPendiente()));
            when(repositorio.deleteAllPending(ids, USER_ID)).thenReturn(Mono.just(true));

            StepVerifier.create(useCase().rejectBatch(USER_ID, ids)).verifyComplete();

            verifyNoInteractions(planes);
        }

        // ---- Aprobar en lote -----------------------------------------------------------------------------------

        @Test
        void aprobarEnLoteDejaElCompartidoComoFallidoPorElPlanYApruebaElPropio() {
            List<UUID> ids = List.of(GASTO_GUARDADO_ID, COMPARTIDO_ID);
            when(repositorio.findByIdsAndUser(ids, USER_ID))
                    .thenReturn(Flux.just(compartido(COMPARTIDO_ID), TransactionMother.unGastoPendiente()));
            when(repositorio.confirmPendingIn(List.of(GASTO_GUARDADO_ID), USER_ID))
                    .thenReturn(Flux.just(GASTO_GUARDADO_ID));

            StepVerifier.create(useCase().approveBatch(USER_ID, ids))
                    .assertNext(resultado -> {
                        assertThat(resultado.approved()).extracting(Transaction::id, Transaction::status)
                                .containsExactly(tuple(GASTO_GUARDADO_ID, TransactionStatus.CONFIRMED));
                        assertThat(fallidos(resultado)).containsExactly(
                                tuple(COMPARTIDO_ID, ErrorCodes.FULL_ACCESS_REQUIRED.getCode(), "plan"));
                    })
                    .verifyComplete();
        }

        @Test
        void aprobarEnLoteSoloCompartidosNoEscribeNada() {
            List<UUID> ids = List.of(COMPARTIDO_ID);
            when(repositorio.findByIdsAndUser(ids, USER_ID)).thenReturn(Flux.just(compartido(COMPARTIDO_ID)));

            StepVerifier.create(useCase().approveBatch(USER_ID, ids))
                    .assertNext(resultado -> {
                        assertThat(resultado.approved()).isEmpty();
                        assertThat(fallidos(resultado)).containsExactly(
                                tuple(COMPARTIDO_ID, ErrorCodes.FULL_ACCESS_REQUIRED.getCode(), "plan"));
                    })
                    .verifyComplete();

            verify(repositorio, never()).confirmPendingIn(any(), any());
        }

        @Test
        void aprobarEnLoteSinCompartidosNoPideElPlan() {
            List<UUID> ids = List.of(GASTO_GUARDADO_ID);
            when(repositorio.findByIdsAndUser(ids, USER_ID)).thenReturn(Flux.just(TransactionMother.unGastoPendiente()));
            when(repositorio.confirmPendingIn(ids, USER_ID)).thenReturn(Flux.just(GASTO_GUARDADO_ID));

            StepVerifier.create(useCase().approveBatch(USER_ID, ids))
                    .assertNext(resultado -> assertThat(resultado.approved()).hasSize(1))
                    .verifyComplete();

            verifyNoInteractions(planes);
        }

        // ---- Grupos --------------------------------------------------------------------------------------------

        @Test
        void confirmarElGrupoDeUnCompartidoEsProhibidoYNoEscribe() {
            when(repositorio.findByGroup(GRUPO_ID, USER_ID)).thenReturn(Flux.just(compartido(COMPARTIDO_ID)));

            StepVerifier.create(useCase().approveGroup(USER_ID, GRUPO_ID))
                    .expectErrorSatisfies(error -> esError(error, ErrorCategory.FORBIDDEN, "plan",
                            ErrorCodes.FULL_ACCESS_REQUIRED))
                    .verify();

            verify(repositorio).findByGroup(GRUPO_ID, USER_ID);
            verifyNoMoreInteractions(repositorio);
            verifyNoInteractions(cuentas, categorias);
        }

        @Test
        void descartarElGrupoDeUnCompartidoEsProhibidoYNoBorra() {
            when(repositorio.findByGroup(GRUPO_ID, USER_ID)).thenReturn(Flux.just(compartido(COMPARTIDO_ID)));

            StepVerifier.create(useCase().rejectGroup(USER_ID, GRUPO_ID))
                    .expectErrorSatisfies(error -> esError(error, ErrorCategory.FORBIDDEN, "plan",
                            ErrorCodes.FULL_ACCESS_REQUIRED))
                    .verify();

            verify(repositorio).findByGroup(GRUPO_ID, USER_ID);
            verifyNoMoreInteractions(repositorio);
        }

        @Test
        void unGrupoPropioSeConfirmaYSeDescartaSinPedirElPlan() {
            Transaction propio = TransactionMother.enGrupo(TransactionMother.unGastoPendiente(), GRUPO_ID);
            when(repositorio.findByGroup(GRUPO_ID, USER_ID)).thenReturn(Flux.just(propio));
            when(repositorio.confirmAll(List.of(GASTO_GUARDADO_ID), List.of(), USER_ID)).thenReturn(Mono.just(true));
            when(repositorio.deletePendingIn(List.of(GASTO_GUARDADO_ID), USER_ID)).thenReturn(Mono.just(1L));

            StepVerifier.create(useCase().approveGroup(USER_ID, GRUPO_ID)).expectNextCount(1).verifyComplete();
            StepVerifier.create(useCase().rejectGroup(USER_ID, GRUPO_ID)).verifyComplete();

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
        void rechazarUnCompartidoLoBorra() {
            when(repositorio.findByIdAndUser(COMPARTIDO_ID, USER_ID)).thenReturn(Mono.just(compartido()));
            when(repositorio.deletePending(COMPARTIDO_ID, USER_ID)).thenReturn(Mono.just(true));

            StepVerifier.create(useCase().reject(USER_ID, COMPARTIDO_ID)).verifyComplete();

            verify(repositorio).deletePending(COMPARTIDO_ID, USER_ID);
        }

        @Test
        void rechazarEnLoteConCompartidosLosBorra() {
            List<UUID> ids = List.of(COMPARTIDO_ID);
            when(repositorio.findByIdsAndUser(ids, USER_ID)).thenReturn(Flux.just(compartido()));
            when(repositorio.deleteAllPending(ids, USER_ID)).thenReturn(Mono.just(true));

            StepVerifier.create(useCase().rejectBatch(USER_ID, ids)).verifyComplete();

            verify(repositorio).deleteAllPending(ids, USER_ID);
        }

        @Test
        void descartarElGrupoDeUnCompartidoLoBorra() {
            when(repositorio.findByGroup(GRUPO_ID, USER_ID)).thenReturn(Flux.just(compartido()));
            when(repositorio.deletePendingIn(List.of(COMPARTIDO_ID), USER_ID)).thenReturn(Mono.just(1L));

            StepVerifier.create(useCase().rejectGroup(USER_ID, GRUPO_ID)).verifyComplete();

            verify(repositorio).deletePendingIn(List.of(COMPARTIDO_ID), USER_ID);
        }
    }

    /** Aprobar un pendiente con cuotas lo convierte en la cuota 1 de una compra, siempre por confirmAll (FIN-266). */
    @Nested
    class ConCuotas {

        private static final UUID CUOTAS_ID = UUID.fromString("50000000-0000-7000-8000-0000000000c1");
        private static final UUID CUOTAS_2_ID = UUID.fromString("50000000-0000-7000-8000-0000000000c2");

        @BeforeEach
        void escenario() {
            lenient().when(cuentas.findActiveByIdsAndUserForUpdate(any(), eq(USER_ID)))
                    .thenAnswer(invocacion -> {
                        Collection<UUID> ids = invocacion.getArgument(0);
                        return Flux.fromIterable(InstallmentMother.cuentasConTarjetas())
                                .filter(c -> ids.contains(c.id()));
                    });
            lenient().when(categorias.findActiveByIdAndUser(MERCADO_ID, USER_ID))
                    .thenReturn(Mono.just(TransactionMother.categoriasDelUsuario().getFirst()));
            lenient().when(monedas.findActive()).thenReturn(Flux.just(CurrencyMother.cop()));
            lenient().when(usuarios.findActiveProfile(USER_ID)).thenReturn(Mono.just(new UserProfile(USER_ID,
                    "ana@ejemplo.com", "Ana", null, null, "COP", "America/Bogota", Language.ES, DateFormat.DMY,
                    NumberFormat.DOT_COMMA, true, false, false)));
        }

        @Test
        void aprobarUnoLlamaAConfirmAllConSuCompraYDevuelveLaCuotaUno() {
            Transaction pendiente = conCuotas();
            when(repositorio.findByIdAndUser(CUOTAS_ID, USER_ID)).thenReturn(Mono.just(pendiente));
            ArgumentCaptor<List<PendingInstallmentPurchase>> compras = comprasCapturadas();
            when(repositorio.confirmAll(eq(List.of()), compras.capture(), eq(USER_ID))).thenReturn(Mono.just(true));

            StepVerifier.create(useCase().approve(USER_ID, CUOTAS_ID, ApprovalChoice.NONE))
                    .assertNext(t -> {
                        assertThat(t.id()).isEqualTo(CUOTAS_ID);
                        assertThat(t.status()).isEqualTo(TransactionStatus.CONFIRMED);
                        assertThat(t.installment().number()).isEqualTo(1);
                        assertThat(t.installment().count()).isEqualTo(3);
                        assertThat(t.plannedInstallmentCount()).isNull();
                    })
                    .verifyComplete();

            assertThat(compras.getValue()).hasSize(1);
            PendingInstallmentPurchase compra = compras.getValue().getFirst();
            assertThat(compra.compra().amount()).isEqualByComparingTo("300000");
            assertThat(compra.compra().accountId()).isEqualTo(InstallmentMother.VISA_ID);
            assertThat(compra.cuotaUno().id()).isEqualTo(CUOTAS_ID);
            assertThat(compra.demas()).hasSize(2);
            verify(repositorio, never()).confirm(any(), any());
        }

        @Test
        void siOtroRequestLoCambioEnMedioEsNoEncontrado() {
            when(repositorio.findByIdAndUser(CUOTAS_ID, USER_ID)).thenReturn(Mono.just(conCuotas()));
            when(repositorio.confirmAll(eq(List.of()), any(), eq(USER_ID))).thenReturn(Mono.just(false));

            StepVerifier.create(useCase().approve(USER_ID, CUOTAS_ID, ApprovalChoice.NONE))
                    .expectErrorSatisfies(error -> esError(error, ErrorCategory.NOT_FOUND, "id", ErrorCodes.NOT_FOUND))
                    .verify();
        }

        @Test
        void sinCuotasSigueSiendoUnConfirmSinTocarMonedasNiPerfil() {
            Transaction pendiente = TransactionMother.unGastoPendiente();
            when(repositorio.findByIdAndUser(GASTO_GUARDADO_ID, USER_ID)).thenReturn(Mono.just(pendiente));
            when(cuentas.findActiveByIdsAndUserForUpdate(Set.of(pendiente.accountId()), USER_ID))
                    .thenReturn(Flux.just(AccountMother.efectivo()));
            when(repositorio.confirm(GASTO_GUARDADO_ID, USER_ID)).thenReturn(Mono.just(true));

            StepVerifier.create(useCase().approve(USER_ID, GASTO_GUARDADO_ID, ApprovalChoice.NONE))
                    .expectNextCount(1)
                    .verifyComplete();

            verify(repositorio, never()).confirmAll(any(), any(), any());
            verifyNoInteractions(monedas, usuarios);
        }

        @Test
        void elLoteConfirmaElDeCuotasPorConfirmAllYLosDemasPorConfirmPendingIn() {
            Transaction gasto = TransactionMother.unGastoPendiente();
            List<UUID> ids = List.of(GASTO_GUARDADO_ID, CUOTAS_ID);
            when(repositorio.findByIdsAndUser(ids, USER_ID)).thenReturn(Flux.just(conCuotas(), gasto));
            when(repositorio.confirmPendingIn(List.of(GASTO_GUARDADO_ID), USER_ID))
                    .thenReturn(Flux.just(GASTO_GUARDADO_ID));
            ArgumentCaptor<List<PendingInstallmentPurchase>> compras = comprasCapturadas();
            when(repositorio.confirmAll(eq(List.of()), compras.capture(), eq(USER_ID))).thenReturn(Mono.just(true));

            StepVerifier.create(useCase().approveBatch(USER_ID, ids))
                    .assertNext(resultado -> {
                        assertThat(resultado.failed()).isEmpty();
                        assertThat(resultado.approved()).extracting(Transaction::id)
                                .containsExactly(GASTO_GUARDADO_ID, CUOTAS_ID);
                        assertThat(resultado.approved().get(0).installment()).isNull();
                        assertThat(resultado.approved().get(1).installment().number()).isEqualTo(1);
                    })
                    .verifyComplete();

            assertThat(compras.getValue()).extracting(c -> c.cuotaUno().id()).containsExactly(CUOTAS_ID);
            InOrder orden = inOrder(transaccion, repositorio);
            orden.verify(transaccion).transactional(any(Mono.class));
            orden.verify(repositorio).confirmPendingIn(List.of(GASTO_GUARDADO_ID), USER_ID);
            orden.verify(repositorio).confirmAll(eq(List.of()), any(), eq(USER_ID));
        }

        @Test
        void siConfirmAllDevuelveFalseElDeCuotasSaleEnFailedConNotFoundSobreElId() {
            List<UUID> ids = List.of(CUOTAS_ID);
            when(repositorio.findByIdsAndUser(ids, USER_ID)).thenReturn(Flux.just(conCuotas()));
            when(repositorio.confirmAll(eq(List.of()), any(), eq(USER_ID))).thenReturn(Mono.just(false));

            StepVerifier.create(useCase().approveBatch(USER_ID, ids))
                    .assertNext(resultado -> {
                        assertThat(resultado.approved()).isEmpty();
                        assertThat(resultado.failed()).hasSize(1);
                        assertThat(resultado.failed().getFirst().id()).isEqualTo(CUOTAS_ID);
                        assertThat(resultado.failed().getFirst().errors())
                                .extracting(DomainError::code, DomainError::field)
                                .containsExactly(tuple(ErrorCodes.NOT_FOUND.getCode(), "id"));
                    })
                    .verifyComplete();
            verify(repositorio, never()).confirmPendingIn(any(), any());
        }

        @Test
        void elGrupoHaceUnaSolaConfirmAllConLosIdsSinCuotasYLasComprasYDevuelveLaCuotaUnoEnSuLugar() {
            Transaction gasto = TransactionMother.enGrupo(TransactionMother.unGastoPendiente(), GRUPO_ID);
            when(repositorio.findByGroup(GRUPO_ID, USER_ID)).thenReturn(Flux.just(conCuotas(), gasto));
            ArgumentCaptor<List<PendingInstallmentPurchase>> compras = comprasCapturadas();
            when(repositorio.confirmAll(eq(List.of(GASTO_GUARDADO_ID)), compras.capture(), eq(USER_ID)))
                    .thenReturn(Mono.just(true));

            StepVerifier.create(useCase().approveGroup(USER_ID, GRUPO_ID))
                    .assertNext(t -> {
                        assertThat(t.id()).isEqualTo(CUOTAS_ID);
                        assertThat(t.installment().number()).isEqualTo(1);
                        assertThat(t.status()).isEqualTo(TransactionStatus.CONFIRMED);
                    })
                    .assertNext(t -> assertThat(t).isEqualTo(conEstado(gasto, TransactionStatus.CONFIRMED)))
                    .verifyComplete();

            assertThat(compras.getValue()).extracting(c -> c.cuotaUno().id()).containsExactly(CUOTAS_ID);
            verify(repositorio).confirmAll(any(), any(), any());
        }

        @Test
        void aprobarUnoConLaMonedaDeLaTarjetaInactivaEsUnConflictoSobreLasCuotasYSiguePendiente() {
            lenient().when(monedas.findActive()).thenReturn(Flux.empty());
            when(repositorio.findByIdAndUser(CUOTAS_ID, USER_ID)).thenReturn(Mono.just(conCuotas()));

            StepVerifier.create(useCase().approve(USER_ID, CUOTAS_ID, ApprovalChoice.NONE))
                    .expectErrorSatisfies(error -> esError(error, ErrorCategory.CONFLICT, "plannedInstallmentCount",
                            ErrorCodes.INVALID_STATE))
                    .verify();

            verify(repositorio, never()).confirmAll(any(), any(), any());
            verify(repositorio, never()).confirm(any(), any());
        }

        @Test
        void elLoteConLaMonedaInactivaDejaElDeCuotasEnFailedYApruebaLosDemas() {
            lenient().when(monedas.findActive()).thenReturn(Flux.empty());
            Transaction gasto = TransactionMother.unGastoPendiente();
            List<UUID> ids = List.of(CUOTAS_ID, GASTO_GUARDADO_ID);
            when(repositorio.findByIdsAndUser(ids, USER_ID)).thenReturn(Flux.just(conCuotas(), gasto));
            when(repositorio.confirmPendingIn(List.of(GASTO_GUARDADO_ID), USER_ID))
                    .thenReturn(Flux.just(GASTO_GUARDADO_ID));

            StepVerifier.create(useCase().approveBatch(USER_ID, ids))
                    .assertNext(resultado -> {
                        assertThat(resultado.approved()).extracting(Transaction::id)
                                .containsExactly(GASTO_GUARDADO_ID);
                        assertThat(resultado.failed()).hasSize(1);
                        assertThat(resultado.failed().getFirst().id()).isEqualTo(CUOTAS_ID);
                        assertThat(resultado.failed().getFirst().errors())
                                .extracting(DomainError::code, DomainError::field)
                                .containsExactly(tuple(ErrorCodes.INVALID_STATE.getCode(), "plannedInstallmentCount"));
                    })
                    .verifyComplete();
            verify(repositorio, never()).confirmAll(any(), any(), any());
        }

        @Test
        void elGrupoConLaMonedaInactivaEsUnConflictoConElIndiceYNoConfirmaNada() {
            lenient().when(monedas.findActive()).thenReturn(Flux.empty());
            Transaction gasto = TransactionMother.enGrupo(TransactionMother.unGastoPendiente(), GRUPO_ID);
            when(repositorio.findByGroup(GRUPO_ID, USER_ID)).thenReturn(Flux.just(conCuotas(), gasto));

            StepVerifier.create(useCase().approveGroup(USER_ID, GRUPO_ID))
                    .expectErrorSatisfies(error -> esError(error, ErrorCategory.CONFLICT,
                            "[0].plannedInstallmentCount", ErrorCodes.INVALID_STATE))
                    .verify();

            verify(repositorio, never()).confirmAll(any(), any(), any());
        }

        @Test
        void elLoteConUnErrorDeDominioEnLaCompraLoDejaEnFailedYSigueConLosDemas() {
            Transaction gasto = TransactionMother.unGastoPendiente();
            List<UUID> ids = List.of(GASTO_GUARDADO_ID, CUOTAS_ID);
            when(repositorio.findByIdsAndUser(ids, USER_ID)).thenReturn(Flux.just(conCuotas(), gasto));
            when(repositorio.confirmPendingIn(List.of(GASTO_GUARDADO_ID), USER_ID))
                    .thenReturn(Flux.just(GASTO_GUARDADO_ID));
            when(repositorio.confirmAll(eq(List.of()), any(), eq(USER_ID))).thenReturn(Mono.error(
                    new DomainException(ErrorCategory.UPSTREAM_FAILURE, ErrorCodes.EXTERNAL_SERVICE_ERROR,
                            "error.tasa.sin-tasa-para-registrar", "server")));

            StepVerifier.create(useCase().approveBatch(USER_ID, ids))
                    .assertNext(resultado -> {
                        assertThat(resultado.approved()).extracting(Transaction::id)
                                .containsExactly(GASTO_GUARDADO_ID);
                        assertThat(resultado.failed()).hasSize(1);
                        assertThat(resultado.failed().getFirst().id()).isEqualTo(CUOTAS_ID);
                        assertThat(resultado.failed().getFirst().errors())
                                .extracting(DomainError::code, DomainError::field)
                                .containsExactly(tuple(ErrorCodes.EXTERNAL_SERVICE_ERROR.getCode(), "server"));
                    })
                    .verifyComplete();
        }

        @Test
        void elLoteConVariasComprasLasConfirmaEnUnaSolaLlamadaAConfirmAll() {
            List<UUID> ids = List.of(CUOTAS_ID, CUOTAS_2_ID);
            when(repositorio.findByIdsAndUser(ids, USER_ID))
                    .thenReturn(Flux.just(conCuotas(CUOTAS_ID), conCuotas(CUOTAS_2_ID)));
            ArgumentCaptor<List<PendingInstallmentPurchase>> compras = comprasCapturadas();
            when(repositorio.confirmAll(eq(List.of()), compras.capture(), eq(USER_ID))).thenReturn(Mono.just(true));

            StepVerifier.create(useCase().approveBatch(USER_ID, ids))
                    .assertNext(resultado -> {
                        assertThat(resultado.failed()).isEmpty();
                        assertThat(resultado.approved()).extracting(Transaction::id)
                                .containsExactly(CUOTAS_ID, CUOTAS_2_ID);
                        assertThat(resultado.approved()).allSatisfy(t -> assertThat(t.installment().number()).isEqualTo(1));
                    })
                    .verifyComplete();

            verify(repositorio, times(1)).confirmAll(eq(List.of()), any(), eq(USER_ID));
            assertThat(compras.getValue()).extracting(c -> c.cuotaUno().id()).containsExactly(CUOTAS_ID, CUOTAS_2_ID);
        }

        @Test
        void siElLoteDeVariasComprasDevuelveFalseHaceFallbackCompraACompra() {
            List<UUID> ids = List.of(CUOTAS_ID, CUOTAS_2_ID);
            when(repositorio.findByIdsAndUser(ids, USER_ID))
                    .thenReturn(Flux.just(conCuotas(CUOTAS_ID), conCuotas(CUOTAS_2_ID)));
            when(repositorio.confirmAll(eq(List.of()), argThat(l -> l != null && l.size() == 2), eq(USER_ID)))
                    .thenReturn(Mono.just(false));
            when(repositorio.confirmAll(eq(List.of()),
                    argThat(l -> l != null && l.size() == 1 && l.getFirst().cuotaUno().id().equals(CUOTAS_ID)),
                    eq(USER_ID))).thenReturn(Mono.just(true));
            when(repositorio.confirmAll(eq(List.of()),
                    argThat(l -> l != null && l.size() == 1 && l.getFirst().cuotaUno().id().equals(CUOTAS_2_ID)),
                    eq(USER_ID))).thenReturn(Mono.just(false));

            StepVerifier.create(useCase().approveBatch(USER_ID, ids))
                    .assertNext(resultado -> {
                        assertThat(resultado.approved()).extracting(Transaction::id).containsExactly(CUOTAS_ID);
                        assertThat(resultado.failed()).hasSize(1);
                        assertThat(resultado.failed().getFirst().id()).isEqualTo(CUOTAS_2_ID);
                        assertThat(resultado.failed().getFirst().errors())
                                .extracting(DomainError::code, DomainError::field)
                                .containsExactly(tuple(ErrorCodes.NOT_FOUND.getCode(), "id"));
                    })
                    .verifyComplete();

            verify(repositorio).confirmAll(eq(List.of()), argThat(l -> l != null && l.size() == 2), eq(USER_ID));
        }

        @Test
        void siElLoteDeVariasComprasLanzaDomainExceptionHaceFallbackCompraACompra() {
            List<UUID> ids = List.of(CUOTAS_ID, CUOTAS_2_ID);
            when(repositorio.findByIdsAndUser(ids, USER_ID))
                    .thenReturn(Flux.just(conCuotas(CUOTAS_ID), conCuotas(CUOTAS_2_ID)));
            DomainException sinTasa = new DomainException(ErrorCategory.UPSTREAM_FAILURE,
                    ErrorCodes.EXTERNAL_SERVICE_ERROR, "error.tasa.sin-tasa-para-registrar", "server");
            when(repositorio.confirmAll(eq(List.of()), argThat(l -> l != null && l.size() == 2), eq(USER_ID)))
                    .thenReturn(Mono.error(sinTasa));
            when(repositorio.confirmAll(eq(List.of()),
                    argThat(l -> l != null && l.size() == 1 && l.getFirst().cuotaUno().id().equals(CUOTAS_ID)),
                    eq(USER_ID))).thenReturn(Mono.just(true));
            when(repositorio.confirmAll(eq(List.of()),
                    argThat(l -> l != null && l.size() == 1 && l.getFirst().cuotaUno().id().equals(CUOTAS_2_ID)),
                    eq(USER_ID))).thenReturn(Mono.error(sinTasa));

            StepVerifier.create(useCase().approveBatch(USER_ID, ids))
                    .assertNext(resultado -> {
                        assertThat(resultado.approved()).extracting(Transaction::id).containsExactly(CUOTAS_ID);
                        assertThat(resultado.failed()).hasSize(1);
                        assertThat(resultado.failed().getFirst().id()).isEqualTo(CUOTAS_2_ID);
                        assertThat(resultado.failed().getFirst().errors())
                                .extracting(DomainError::code, DomainError::field)
                                .containsExactly(tuple(ErrorCodes.EXTERNAL_SERVICE_ERROR.getCode(), "server"));
                    })
                    .verifyComplete();

            verify(repositorio).confirmAll(eq(List.of()), argThat(l -> l != null && l.size() == 2), eq(USER_ID));
        }

        @Test
        void rechazarUnoConCuotasLoBorraSinTocarCompras() {
            when(repositorio.findByIdAndUser(CUOTAS_ID, USER_ID)).thenReturn(Mono.just(conCuotas()));
            when(repositorio.deletePending(CUOTAS_ID, USER_ID)).thenReturn(Mono.just(true));

            StepVerifier.create(useCase().reject(USER_ID, CUOTAS_ID)).verifyComplete();

            verify(repositorio).deletePending(CUOTAS_ID, USER_ID);
            verify(repositorio, never()).confirmAll(any(), any(), any());
            verifyNoInteractions(monedas, usuarios);
        }

        private static Transaction conCuotas() {
            return conCuotas(CUOTAS_ID);
        }

        private static Transaction conCuotas(UUID id) {
            return TransactionMother.conId(TransactionMother.conCuotasPlaneadas(
                    en(TransactionMother.unGastoPendiente(), InstallmentMother.VISA_ID, null, "300000"), 3), id);
        }

        @SuppressWarnings("unchecked")
        private static ArgumentCaptor<List<PendingInstallmentPurchase>> comprasCapturadas() {
            return ArgumentCaptor.forClass(List.class);
        }
    }

    private PendingApprovalUseCase useCase() {
        return new PendingApprovalUseCase(repositorio, cuentas, categorias, cuentasDelUsuario, categoriasDelUsuario,
                monedas, usuarios, tasas, planes, transaccion, RELOJ);
    }

    private static Transaction transferenciaPendienteDelGrupo() {
        return TransactionMother.enGrupo(TransactionMother.unaTransferenciaPendienteEntre(ORIGEN_ID, DESTINO_ID),
                GRUPO_ID);
    }

    private static void esError(Throwable error, ErrorCategory categoria, String campo, ErrorCodes codigo) {
        DomainException bre = (DomainException) error;
        assertThat(bre.getCategory()).isEqualTo(categoria);
        assertThat(bre.getErrors())
                .extracting(DomainError::field, DomainError::code)
                .containsExactly(tuple(campo, codigo.getCode()));
    }
}
