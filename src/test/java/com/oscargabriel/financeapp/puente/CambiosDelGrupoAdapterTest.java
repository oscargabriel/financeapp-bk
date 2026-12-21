package com.oscargabriel.financeapp.puente;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.transaction.reactive.TransactionalOperator;

import com.oscargabriel.financeapp.compartido.domain.exceptions.DomainError;
import com.oscargabriel.financeapp.compartido.domain.exceptions.DomainException;
import com.oscargabriel.financeapp.compartido.domain.exceptions.ErrorCategory;
import com.oscargabriel.financeapp.compartido.domain.exceptions.ErrorCodes;
import com.oscargabriel.financeapp.core.domain.model.FailedApproval;
import com.oscargabriel.financeapp.core.domain.model.PendingBatchApproval;
import com.oscargabriel.financeapp.core.domain.model.UpdateTransactionCommand;
import com.oscargabriel.financeapp.core.domain.port.in.PendingApprovalPort;
import com.oscargabriel.financeapp.core.domain.port.in.TransactionPort;
import com.oscargabriel.financeapp.ia.domain.exceptions.CorreccionRechazadaException;
import com.oscargabriel.financeapp.ia.domain.exceptions.DescarteRechazadoException;
import com.oscargabriel.financeapp.ia.domain.model.FailedConfirmation;
import com.oscargabriel.financeapp.ia.domain.model.GroupChanges;
import com.oscargabriel.financeapp.ia.domain.model.GroupOutcome;
import com.oscargabriel.financeapp.ia.domain.model.PendingCorrection;

import reactor.core.publisher.Mono;
import reactor.test.StepVerifier;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class CambiosDelGrupoAdapterTest {

    private static final UUID USUARIO = UUID.fromString("00000000-0000-7000-8000-000000000001");
    private static final UUID CUENTA = UUID.fromString("10000000-0000-7000-8000-000000000001");
    private static final UUID CATEGORIA = UUID.fromString("20000000-0000-7000-8000-000000000001");
    private static final UUID PRIMERO = UUID.fromString("30000000-0000-7000-8000-0000000000a1");
    private static final UUID SEGUNDO = UUID.fromString("30000000-0000-7000-8000-0000000000a2");
    private static final UUID TERCERO = UUID.fromString("30000000-0000-7000-8000-0000000000a3");

    @Mock
    private TransactionPort transacciones;

    @Mock
    private PendingApprovalPort aprobaciones;

    @Mock
    private TransactionalOperator transaccion;

    private CambiosDelGrupoAdapter puente;

    @BeforeEach
    void escenario() {
        when(transaccion.transactional(any(Mono.class))).thenAnswer(invocacion -> invocacion.getArgument(0));
        when(transacciones.update(eq(USUARIO), any(), any())).thenReturn(Mono.empty());
        when(aprobaciones.rejectBatch(eq(USUARIO), any())).thenReturn(Mono.empty());
        when(aprobaciones.approveBatch(eq(USUARIO), any()))
                .thenReturn(Mono.just(new PendingBatchApproval(List.of(), List.of())));
        puente = new CambiosDelGrupoAdapter(transacciones, aprobaciones, transaccion);
    }

    private static PendingCorrection soloLaCategoria(UUID id) {
        return new PendingCorrection(id, null, CATEGORIA, null, null, null, null);
    }

    private static GroupChanges soloCorrecciones(PendingCorrection... correcciones) {
        return new GroupChanges(List.of(correcciones), List.of(), List.of());
    }

    @Test
    void elComandoLlevaTodosLosCamposDeLaCorreccionYNullEnTipoDestinoYMontoDestino() {
        ArgumentCaptor<UpdateTransactionCommand> comando = ArgumentCaptor.forClass(UpdateTransactionCommand.class);

        StepVerifier.create(puente.apply(USUARIO, soloCorrecciones(new PendingCorrection(PRIMERO, CUENTA, CATEGORIA,
                new BigDecimal("5000.50"), "Pan", "2026-10-05T12:00-05:00", 3)))).expectNextCount(1).verifyComplete();

        verify(transacciones).update(eq(USUARIO), eq(PRIMERO), comando.capture());
        assertThat(comando.getValue()).isEqualTo(new UpdateTransactionCommand(null, CUENTA.toString(), null,
                CATEGORIA.toString(), new BigDecimal("5000.50"), "Pan", "2026-10-05T12:00-05:00", null, 3));
    }

    @Test
    void unCampoSinCorregirViajaNullParaQueElCoreNoLoCambie() {
        ArgumentCaptor<UpdateTransactionCommand> comando = ArgumentCaptor.forClass(UpdateTransactionCommand.class);

        StepVerifier.create(puente.apply(USUARIO, soloCorrecciones(soloLaCategoria(PRIMERO))))
                .expectNextCount(1).verifyComplete();

        verify(transacciones).update(eq(USUARIO), eq(PRIMERO), comando.capture());
        assertThat(comando.getValue()).isEqualTo(new UpdateTransactionCommand(null, null, null, CATEGORIA.toString(),
                null, null, null, null, null));
    }

    @Test
    void lasLlamadasVanEnOrdenYTodasDentroDeLaTransaccion() {
        StepVerifier.create(puente.apply(USUARIO,
                soloCorrecciones(soloLaCategoria(TERCERO), soloLaCategoria(PRIMERO), soloLaCategoria(SEGUNDO))))
                .expectNextCount(1).verifyComplete();

        InOrder orden = inOrder(transacciones);
        orden.verify(transacciones).update(eq(USUARIO), eq(TERCERO), any());
        orden.verify(transacciones).update(eq(USUARIO), eq(PRIMERO), any());
        orden.verify(transacciones).update(eq(USUARIO), eq(SEGUNDO), any());
        verify(transaccion).transactional(any(Mono.class));
    }

    @Test
    void elRechazoDeLaSegundaSaleConSuPosicionYLaTerceraNoSeLlama() {
        DomainException rechazo = new DomainException(ErrorCategory.INVALID_INPUT, ErrorCodes.VALIDATION_ERROR,
                "error.cuotas.tarjeta-sin-dias", "plannedInstallmentCount");
        when(transacciones.update(eq(USUARIO), eq(SEGUNDO), any())).thenReturn(Mono.error(rechazo));

        StepVerifier.create(puente.apply(USUARIO, new GroupChanges(
                List.of(soloLaCategoria(PRIMERO), soloLaCategoria(SEGUNDO), soloLaCategoria(TERCERO)),
                List.of(PRIMERO), List.of(SEGUNDO))))
                .expectErrorSatisfies(error -> {
                    assertThat(error).isInstanceOf(CorreccionRechazadaException.class);
                    CorreccionRechazadaException rechazada = (CorreccionRechazadaException) error;
                    assertThat(rechazada.posicion()).isEqualTo(1);
                    assertThat(rechazada.causa()).isSameAs(rechazo);
                })
                .verify();

        verify(transacciones).update(eq(USUARIO), eq(PRIMERO), any());
        verify(transacciones, never()).update(eq(USUARIO), eq(TERCERO), any());
        verify(aprobaciones, never()).rejectBatch(any(), any());
        verify(aprobaciones, never()).approveBatch(any(), any());
    }

    @Test
    void unErrorQueNoEsDeDominioSaleTalCualYSinPosicion() {
        IllegalStateException roto = new IllegalStateException("roto");
        when(transacciones.update(eq(USUARIO), eq(PRIMERO), any())).thenReturn(Mono.error(roto));

        StepVerifier.create(puente.apply(USUARIO, soloCorrecciones(soloLaCategoria(PRIMERO))))
                .expectErrorMatches(e -> e == roto).verify();
    }

    @Test
    void sinCambiosNoLlamaAlCoreYNoFallaNada() {
        StepVerifier.create(puente.apply(USUARIO, new GroupChanges(List.of(), List.of(), List.of())))
                .expectNext(new GroupOutcome(List.of())).verifyComplete();

        verifyNoInteractions(transaccion);
        verify(transacciones, never()).update(any(), any(), any());
        verify(aprobaciones, never()).rejectBatch(any(), any());
        verify(aprobaciones, never()).approveBatch(any(), any());
    }

    @Test
    void corrigeDescartaYConfirmaEnEseOrden() {
        StepVerifier.create(puente.apply(USUARIO, new GroupChanges(List.of(soloLaCategoria(PRIMERO)),
                List.of(SEGUNDO), List.of(PRIMERO, TERCERO)))).expectNext(new GroupOutcome(List.of()))
                .verifyComplete();

        InOrder orden = inOrder(transacciones, aprobaciones);
        orden.verify(transacciones).update(eq(USUARIO), eq(PRIMERO), any());
        orden.verify(aprobaciones).rejectBatch(USUARIO, List.of(SEGUNDO));
        orden.verify(aprobaciones).approveBatch(USUARIO, List.of(PRIMERO, TERCERO));
        verify(transaccion).transactional(any(Mono.class));
    }

    @Test
    void losPatchYElDescarteVanDentroDeLaTransaccionYApproveBatchDespuesDeQueTermina() {
        AtomicBoolean dentro = new AtomicBoolean();
        when(transaccion.transactional(any(Mono.class))).thenAnswer(invocacion -> ((Mono<?>) invocacion.getArgument(0))
                .doOnSubscribe(s -> dentro.set(true)).doOnTerminate(() -> dentro.set(false)));
        List<String> pasos = new ArrayList<>();
        when(transacciones.update(eq(USUARIO), any(), any())).thenAnswer(invocacion -> {
            pasos.add("update dentro=" + dentro.get());
            return Mono.empty();
        });
        when(aprobaciones.rejectBatch(eq(USUARIO), any())).thenAnswer(invocacion -> {
            pasos.add("rejectBatch dentro=" + dentro.get());
            return Mono.empty();
        });
        when(aprobaciones.approveBatch(eq(USUARIO), any())).thenAnswer(invocacion -> {
            pasos.add("approveBatch dentro=" + dentro.get());
            return Mono.just(new PendingBatchApproval(List.of(), List.of()));
        });

        StepVerifier.create(puente.apply(USUARIO, new GroupChanges(List.of(soloLaCategoria(PRIMERO)),
                List.of(SEGUNDO), List.of(TERCERO)))).expectNext(new GroupOutcome(List.of())).verifyComplete();

        assertThat(pasos).containsExactly("update dentro=true", "rejectBatch dentro=true", "approveBatch dentro=false");
    }

    @Test
    void sinDescartesNoLlamaRejectBatch() {
        StepVerifier.create(puente.apply(USUARIO, new GroupChanges(List.of(), List.of(), List.of(PRIMERO))))
                .expectNext(new GroupOutcome(List.of())).verifyComplete();

        verifyNoInteractions(transaccion);
        verify(aprobaciones, never()).rejectBatch(any(), any());
        verify(aprobaciones).approveBatch(USUARIO, List.of(PRIMERO));
    }

    @Test
    void sinConfirmacionesNoLlamaApproveBatchYDevuelveFailedVacio() {
        StepVerifier.create(puente.apply(USUARIO, new GroupChanges(List.of(), List.of(PRIMERO), List.of())))
                .expectNext(new GroupOutcome(List.of())).verifyComplete();

        verify(transaccion).transactional(any(Mono.class));
        verify(aprobaciones).rejectBatch(USUARIO, List.of(PRIMERO));
        verify(aprobaciones, never()).approveBatch(any(), any());
    }

    @Test
    void loQueApproveBatchNoApruebaLlegaComoFailedConLosMismosErrores() {
        DomainError sinSaldo = DomainError.of(ErrorCodes.INSUFFICIENT_FUNDS.getCode(),
                "error.cuenta.saldo-insuficiente", "amount");
        DomainError cuentaInactiva = DomainError.of(ErrorCodes.INVALID_STATE.getCode(),
                "error.cuenta.inactiva", "accountId");
        DomainError categoriaBorrada = DomainError.of(ErrorCodes.INVALID_STATE.getCode(),
                "error.categoria.borrada", "categoryId");
        when(aprobaciones.approveBatch(eq(USUARIO), any())).thenReturn(Mono.just(new PendingBatchApproval(List.of(),
                List.of(new FailedApproval(PRIMERO, List.of(sinSaldo)),
                        new FailedApproval(SEGUNDO, List.of(cuentaInactiva)),
                        new FailedApproval(TERCERO, List.of(categoriaBorrada))))));

        StepVerifier.create(puente.apply(USUARIO,
                new GroupChanges(List.of(), List.of(), List.of(PRIMERO, SEGUNDO, TERCERO))))
                .expectNext(new GroupOutcome(List.of(new FailedConfirmation(PRIMERO, List.of(sinSaldo)),
                        new FailedConfirmation(SEGUNDO, List.of(cuentaInactiva)),
                        new FailedConfirmation(TERCERO, List.of(categoriaBorrada)))))
                .verifyComplete();
    }

    @Test
    void unRechazoDeRejectBatchSaleComoDescarteRechazadoYNoConfirma() {
        DomainException rechazo = new DomainException(ErrorCategory.CONFLICT, ErrorCodes.INVALID_STATE,
                "error.movimiento.ya-confirmado", "ids[0]");
        when(aprobaciones.rejectBatch(eq(USUARIO), any())).thenReturn(Mono.error(rechazo));

        StepVerifier.create(puente.apply(USUARIO, new GroupChanges(List.of(soloLaCategoria(PRIMERO)),
                List.of(SEGUNDO), List.of(PRIMERO))))
                .expectErrorSatisfies(error -> {
                    assertThat(error).isInstanceOf(DescarteRechazadoException.class);
                    assertThat(((DescarteRechazadoException) error).causa()).isSameAs(rechazo);
                })
                .verify();

        verify(aprobaciones, never()).approveBatch(any(), any());
    }

    @Test
    void unErrorQueNoEsDeDominioEnApproveBatchSaleTalCual() {
        IllegalStateException roto = new IllegalStateException("roto");
        when(aprobaciones.approveBatch(eq(USUARIO), any())).thenReturn(Mono.error(roto));

        StepVerifier.create(puente.apply(USUARIO, new GroupChanges(List.of(), List.of(), List.of(PRIMERO))))
                .expectErrorMatches(e -> e == roto).verify();
    }
}
