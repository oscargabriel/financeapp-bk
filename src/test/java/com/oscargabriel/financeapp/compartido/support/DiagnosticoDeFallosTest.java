package com.oscargabriel.financeapp.compartido.support;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.concurrent.TimeoutException;

import org.junit.jupiter.api.Test;
import org.opentest4j.TestAbortedException;

class DiagnosticoDeFallosTest {

    private final VigiaDePausas vigia = new VigiaDePausas();
    private final DiagnosticoDeFallos diagnostico = new DiagnosticoDeFallos(vigia);

    @Test
    void unFalloComunSaleEnvueltoConLosTiemposYSinVolcado() {
        IllegalArgumentException original = new IllegalArgumentException("boom");
        diagnostico.beforeTestExecution(null);
        vigia.anotar(7_000_000_000L);

        assertThatThrownBy(() -> diagnostico.handleTestExecutionException(null, original))
                .isInstanceOf(AssertionError.class)
                .hasCause(original)
                .message()
                .containsPattern("duracion=\\d+ ms")
                .contains("vigia=7000 ms")
                .doesNotContain("Volcado de hilos");
    }

    @Test
    void unTimeoutEnLaCadenaAgregaElVolcadoDeHilos() {
        IllegalStateException original = new IllegalStateException("Timeout on blocking read", new TimeoutException());
        diagnostico.beforeTestExecution(null);

        assertThatThrownBy(() -> diagnostico.handleTestExecutionException(null, original))
                .isInstanceOf(AssertionError.class)
                .hasCause(original)
                .message()
                .contains("Volcado de hilos")
                .contains(Thread.currentThread().getName());
    }

    @Test
    void unTestAbortadoSeRelanzaIntacto() {
        TestAbortedException abortado = new TestAbortedException("assumeTrue");

        assertThatThrownBy(() -> diagnostico.handleTestExecutionException(null, abortado))
                .isSameAs(abortado);
        assertThat(abortado).hasNoCause();
    }
}
