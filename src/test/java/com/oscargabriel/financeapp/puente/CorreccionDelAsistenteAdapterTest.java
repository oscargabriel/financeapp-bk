package com.oscargabriel.financeapp.puente;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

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

import com.oscargabriel.financeapp.compartido.domain.exceptions.DomainException;
import com.oscargabriel.financeapp.compartido.domain.exceptions.ErrorCategory;
import com.oscargabriel.financeapp.compartido.domain.exceptions.ErrorCodes;
import com.oscargabriel.financeapp.core.domain.model.UpdateTransactionCommand;
import com.oscargabriel.financeapp.core.domain.port.in.TransactionPort;
import com.oscargabriel.financeapp.ia.domain.exceptions.CorreccionRechazadaException;
import com.oscargabriel.financeapp.ia.domain.model.PendingCorrection;

import reactor.core.publisher.Mono;
import reactor.test.StepVerifier;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class CorreccionDelAsistenteAdapterTest {

    private static final UUID USUARIO = UUID.fromString("00000000-0000-7000-8000-000000000001");
    private static final UUID CUENTA = UUID.fromString("10000000-0000-7000-8000-000000000001");
    private static final UUID CATEGORIA = UUID.fromString("20000000-0000-7000-8000-000000000001");
    private static final UUID PRIMERO = UUID.fromString("30000000-0000-7000-8000-0000000000a1");
    private static final UUID SEGUNDO = UUID.fromString("30000000-0000-7000-8000-0000000000a2");
    private static final UUID TERCERO = UUID.fromString("30000000-0000-7000-8000-0000000000a3");

    @Mock
    private TransactionPort transacciones;

    @Mock
    private TransactionalOperator transaccion;

    private CorreccionDelAsistenteAdapter puente;

    @BeforeEach
    void escenario() {
        when(transaccion.transactional(any(Mono.class))).thenAnswer(invocacion -> invocacion.getArgument(0));
        when(transacciones.update(eq(USUARIO), any(), any())).thenReturn(Mono.empty());
        puente = new CorreccionDelAsistenteAdapter(transacciones, transaccion);
    }

    private static PendingCorrection soloLaCategoria(UUID id) {
        return new PendingCorrection(id, null, CATEGORIA, null, null, null, null);
    }

    @Test
    void elComandoLlevaTodosLosCamposDeLaCorreccionYNullEnTipoDestinoYMontoDestino() {
        ArgumentCaptor<UpdateTransactionCommand> comando = ArgumentCaptor.forClass(UpdateTransactionCommand.class);

        StepVerifier.create(puente.correct(USUARIO, List.of(new PendingCorrection(PRIMERO, CUENTA, CATEGORIA,
                new BigDecimal("5000.50"), "Pan", "2026-10-05T12:00-05:00", 3)))).verifyComplete();

        verify(transacciones).update(eq(USUARIO), eq(PRIMERO), comando.capture());
        assertThat(comando.getValue()).isEqualTo(new UpdateTransactionCommand(null, CUENTA.toString(), null,
                CATEGORIA.toString(), new BigDecimal("5000.50"), "Pan", "2026-10-05T12:00-05:00", null, 3));
    }

    @Test
    void unCampoSinCorregirViajaNullParaQueElCoreNoLoCambie() {
        ArgumentCaptor<UpdateTransactionCommand> comando = ArgumentCaptor.forClass(UpdateTransactionCommand.class);

        StepVerifier.create(puente.correct(USUARIO, List.of(soloLaCategoria(PRIMERO)))).verifyComplete();

        verify(transacciones).update(eq(USUARIO), eq(PRIMERO), comando.capture());
        assertThat(comando.getValue()).isEqualTo(new UpdateTransactionCommand(null, null, null, CATEGORIA.toString(),
                null, null, null, null, null));
    }

    @Test
    void lasLlamadasVanEnOrdenYTodasDentroDeLaTransaccion() {
        StepVerifier.create(puente.correct(USUARIO,
                List.of(soloLaCategoria(TERCERO), soloLaCategoria(PRIMERO), soloLaCategoria(SEGUNDO))))
                .verifyComplete();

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

        StepVerifier.create(puente.correct(USUARIO,
                List.of(soloLaCategoria(PRIMERO), soloLaCategoria(SEGUNDO), soloLaCategoria(TERCERO))))
                .expectErrorSatisfies(error -> {
                    assertThat(error).isInstanceOf(CorreccionRechazadaException.class);
                    CorreccionRechazadaException rechazada = (CorreccionRechazadaException) error;
                    assertThat(rechazada.posicion()).isEqualTo(1);
                    assertThat(rechazada.causa()).isSameAs(rechazo);
                })
                .verify();

        verify(transacciones).update(eq(USUARIO), eq(PRIMERO), any());
        verify(transacciones, never()).update(eq(USUARIO), eq(TERCERO), any());
    }

    @Test
    void unErrorQueNoEsDeDominioSaleTalCualYSinPosicion() {
        IllegalStateException roto = new IllegalStateException("roto");
        when(transacciones.update(eq(USUARIO), eq(PRIMERO), any())).thenReturn(Mono.error(roto));

        StepVerifier.create(puente.correct(USUARIO, List.of(soloLaCategoria(PRIMERO)))).expectErrorMatches(e -> e == roto)
                .verify();
    }

    @Test
    void sinCorreccionesNoLlamaAlCore() {
        StepVerifier.create(puente.correct(USUARIO, List.of())).verifyComplete();

        verify(transacciones, never()).update(any(), any(), any());
    }
}
