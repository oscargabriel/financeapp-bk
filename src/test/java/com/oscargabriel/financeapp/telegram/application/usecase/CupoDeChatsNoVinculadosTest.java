package com.oscargabriel.financeapp.telegram.application.usecase;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.IntStream;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

class CupoDeChatsNoVinculadosTest {

    private static final Instant INICIO = Instant.parse("2026-12-19T12:00:00Z");
    private static final long CHAT = 777001L;
    private static final long OTRO_CHAT = 777002L;

    private final Clock reloj = mock(Clock.class);
    private final CupoDeChatsNoVinculados cupo = new CupoDeChatsNoVinculados(reloj);

    @BeforeEach
    void iniciaElReloj() {
        ahora(INICIO);
    }

    @Test
    void admiteHastaCincoEnUnMinutoYBloqueaElSexto() {
        for (int i = 0; i < 5; i++) {
            assertThat(cupo.estaLimitado(CHAT)).isFalse();
            assertThat(cupo.admitir(CHAT)).isTrue();
        }

        assertThat(cupo.estaLimitado(CHAT)).isTrue();
        assertThat(cupo.admitir(CHAT)).isFalse();
    }

    @Test
    void liberaLaPlazaJustoAlCumplirUnMinuto() {
        for (int i = 0; i < 5; i++) {
            assertThat(cupo.admitir(CHAT)).isTrue();
        }
        Instant vence = INICIO.plus(Duration.ofMinutes(1));
        ahora(vence.minusNanos(1));
        assertThat(cupo.estaLimitado(CHAT)).isTrue();
        assertThat(cupo.admitir(CHAT)).isFalse();

        ahora(vence);
        assertThat(cupo.estaLimitado(CHAT)).isFalse();
        assertThat(cupo.admitir(CHAT)).isTrue();
    }

    @Test
    void limpiarReseteaElCupoDeUnChatSinAfectarAOtros() {
        for (int i = 0; i < 5; i++) {
            assertThat(cupo.admitir(CHAT)).isTrue();
            assertThat(cupo.admitir(OTRO_CHAT)).isTrue();
        }
        assertThat(cupo.estaLimitado(CHAT)).isTrue();
        assertThat(cupo.estaLimitado(OTRO_CHAT)).isTrue();

        cupo.limpiar(CHAT);

        assertThat(cupo.estaLimitado(CHAT)).isFalse();
        assertThat(cupo.admitir(CHAT)).isTrue();
        assertThat(cupo.estaLimitado(OTRO_CHAT)).isTrue();
    }

    @Test
    void reiniciarVaciaTodosLosHistoriales() {
        for (int i = 0; i < 5; i++) {
            assertThat(cupo.admitir(CHAT)).isTrue();
        }
        assertThat(cupo.estaLimitado(CHAT)).isTrue();

        cupo.reiniciar();

        assertThat(cupo.estaLimitado(CHAT)).isFalse();
        assertThat(cupo.admitir(CHAT)).isTrue();
    }

    @Test
    void acotaElMapaAMilEntradasDesalojandoPrimeroVencidasYLuegoLaMasAntigua() {
        // 1000 chats: el 1 es mas antiguo (INICIO), el 2..1000 en INICIO + 10s
        assertThat(cupo.admitir(1L)).isTrue();
        ahora(INICIO.plusSeconds(10));
        for (long id = 2; id <= 1000; id++) {
            assertThat(cupo.admitir(id)).isTrue();
        }

        // A los 60s solo el chat 1 vencio; los 2..1000 siguen vigentes
        ahora(INICIO.plusSeconds(60));
        assertThat(cupo.admitir(1001L)).isTrue();

        var historiales = (Map<?, ?>) ReflectionTestUtils.getField(cupo, "historiales");
        assertThat(historiales).hasSize(1000);
        assertThat(historiales.containsKey(1L)).isFalse();
        assertThat(historiales.containsKey(2L)).isTrue();
        assertThat(historiales.containsKey(1001L)).isTrue();

        // Con los 1000 vigentes (chat 2 en INICIO+10s, el resto igual o posterior), entra el 1002 en INICIO+70s? No, en +61s todos siguen vigentes
        // Refrescamos el chat 2 para que el mas antiguo pase a ser el chat 3
        ahora(INICIO.plusSeconds(61));
        assertThat(cupo.admitir(2L)).isTrue();
        assertThat(cupo.admitir(1002L)).isTrue();

        assertThat(historiales).hasSize(1000);
        assertThat(historiales.containsKey(2L)).isTrue();
        assertThat(historiales.containsKey(3L)).isFalse();
        assertThat(historiales.containsKey(1002L)).isTrue();
    }

    @Test
    void unaSolaRafagaConcurrenteAdmiteExactamenteCincoPorChat() throws Exception {
        int hilos = 10;
        var salida = new CyclicBarrier(hilos);
        var admitidos = new AtomicInteger();
        var rechazados = new AtomicInteger();
        Callable<Void> intento = () -> {
            salida.await(5, TimeUnit.SECONDS);
            if (cupo.admitir(CHAT)) {
                admitidos.incrementAndGet();
            } else {
                rechazados.incrementAndGet();
            }
            return null;
        };

        try (var ejecutor = Executors.newVirtualThreadPerTaskExecutor()) {
            List<java.util.concurrent.Future<Void>> futuros = IntStream.range(0, hilos)
                    .mapToObj(i -> ejecutor.submit(intento))
                    .toList();
            for (var futuro : futuros) {
                futuro.get(5, TimeUnit.SECONDS);
            }
        }

        assertThat(admitidos.get()).isEqualTo(5);
        assertThat(rechazados.get()).isEqualTo(5);
        assertThat(cupo.estaLimitado(CHAT)).isTrue();
    }

    private void ahora(Instant instante) {
        when(reloj.instant()).thenReturn(instante);
    }
}
