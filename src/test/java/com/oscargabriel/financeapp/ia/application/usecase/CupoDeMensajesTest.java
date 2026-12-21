package com.oscargabriel.financeapp.ia.application.usecase;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.lang.reflect.Modifier;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import com.oscargabriel.financeapp.compartido.domain.exceptions.DemasiadasPeticionesException;
import com.oscargabriel.financeapp.ia.application.config.CupoDeMensajesProperties;

class CupoDeMensajesTest {

    private static final Instant INICIO = Instant.parse("2026-11-18T12:00:00Z");
    private static final UUID USUARIO = UUID.fromString("00000000-0000-0000-0000-000000000001");
    private static final UUID OTRO = UUID.fromString("00000000-0000-0000-0000-000000000002");
    private static final UUID NUEVO = UUID.fromString("00000000-0000-0000-0000-000000000003");

    private final Clock reloj = mock(Clock.class);
    private final CupoDeMensajes cupo = cupo(10, 200);

    @BeforeEach
    void iniciaElReloj() {
        ahora(INICIO);
    }

    @Test
    void admiteDiezYRechazaElUndecimoEnElMismoMinuto() {
        admitir(cupo, 10);

        rechazaDurante(cupo, Duration.ofMinutes(1));
    }

    @Test
    void rechazaElMensaje201AunqueElMinutoEsteLibre() {
        for (int minuto = 0; minuto < 20; minuto++) {
            ahora(INICIO.plus(Duration.ofMinutes(minuto)));
            admitir(cupo, 10);
        }
        ahora(INICIO.plus(Duration.ofMinutes(20)));

        rechazaDurante(cupo, Duration.ofHours(24).minusMinutes(20));
    }

    @Test
    void liberaLaPlazaJustoAlCumplirUnMinuto() {
        admitir(cupo, 10);
        var vence = INICIO.plusSeconds(60);
        ahora(vence.minusNanos(1));
        rechazaDurante(cupo, Duration.ofNanos(1));

        ahora(vence);
        cupo.admitir(USUARIO);
    }

    @Test
    void liberaLaPlazaJustoAlCumplirVeinticuatroHoras() {
        var cupoDiario = cupo(10, 1);
        cupoDiario.admitir(USUARIO);
        var vence = INICIO.plus(Duration.ofHours(24));
        ahora(vence.minusNanos(1));
        rechazaDurante(cupoDiario, Duration.ofNanos(1));

        ahora(vence);
        cupoDiario.admitir(USUARIO);
    }

    @Test
    void esperaElPlazoDelDiaSiEsMayorQueElDelMinuto() {
        var cupoCompartido = cupo(2, 3);
        cupoCompartido.admitir(USUARIO);
        var agotado = INICIO.plus(Duration.ofHours(24)).minusMillis(12_300);
        ahora(agotado.minusSeconds(58));
        admitir(cupoCompartido, 2);
        ahora(agotado);

        rechazaDurante(cupoCompartido, Duration.ofMillis(12_300));
    }

    @Test
    void esperaElPlazoDelMinutoSiEsMayorQueElDelDia() {
        var cupoCompartido = cupo(2, 3);
        cupoCompartido.admitir(USUARIO);
        ahora(INICIO.plus(Duration.ofHours(24)).minusSeconds(30));
        admitir(cupoCompartido, 2);

        rechazaDurante(cupoCompartido, Duration.ofMinutes(1));
    }

    @Test
    void losRechazosNoAmplianLaEspera() {
        admitir(cupo, 10);
        rechazaDurante(cupo, Duration.ofMinutes(1));
        ahora(INICIO.plusSeconds(30));
        rechazaDurante(cupo, Duration.ofSeconds(30));

        ahora(INICIO.plusSeconds(60));
        admitir(cupo, 10);
    }

    @Test
    void otroUsuarioConCupoPuedeEnviarAunqueElPrimeroEsteBloqueado() {
        var cupoDiario = cupo(1, 1);
        cupoDiario.admitir(USUARIO);
        rechazaDurante(cupoDiario, Duration.ofHours(24));

        cupoDiario.admitir(OTRO);
    }

    @Test
    void eliminaAQuienLlevaUnDiaInactivoCuandoEnviaOtroUsuario() {
        cupo.admitir(USUARIO);
        ahora(INICIO.plusSeconds(1));
        cupo.admitir(OTRO);

        ahora(INICIO.plus(Duration.ofHours(24)));
        cupo.admitir(NUEVO);

        var historiales = (Map<?, ?>) ReflectionTestUtils.getField(cupo, "historiales");
        assertThat(historiales).hasSize(2);
        assertThat(historiales.containsKey(OTRO)).isTrue();
        assertThat(historiales.containsKey(NUEVO)).isTrue();
    }

    @Test
    void elRelojNoRetrocedeTrasUnRechazoQueLimpioUnHistorial() {
        var cupoDiario = cupo(10, 1);
        cupoDiario.admitir(OTRO);
        ahora(INICIO.plus(Duration.ofHours(1)));
        cupoDiario.admitir(USUARIO);
        ahora(INICIO.plus(Duration.ofHours(24)));
        rechazaDurante(cupoDiario, Duration.ofHours(1));

        ahora(INICIO.plus(Duration.ofHours(2)));
        rechazaDurante(cupoDiario, Duration.ofHours(1));
        cupoDiario.admitir(OTRO);

        ahora(INICIO.plus(Duration.ofHours(26)));
        assertThatExceptionOfType(DemasiadasPeticionesException.class).isThrownBy(() -> cupoDiario.admitir(OTRO))
                .satisfies(error -> assertThat(error.getEspera()).isEqualTo(Duration.ofHours(22)));
    }

    @Test
    void unaSolaPeticionConcurrenteTomaLaUltimaPlaza() throws Exception {
        admitir(cupo, 9);
        var salida = new CyclicBarrier(2);
        Callable<Boolean> intento = () -> {
            salida.await(5, TimeUnit.SECONDS);
            try {
                cupo.admitir(USUARIO);
                return true;
            } catch (DemasiadasPeticionesException e) {
                assertThat(e.getEspera()).isEqualTo(Duration.ofMinutes(1));
                return false;
            }
        };

        try (var ejecutor = Executors.newVirtualThreadPerTaskExecutor()) {
            var primero = ejecutor.submit(intento);
            var segundo = ejecutor.submit(intento);

            assertThat(List.of(primero.get(5, TimeUnit.SECONDS), segundo.get(5, TimeUnit.SECONDS)))
                    .containsExactlyInAnyOrder(true, false);
        }
    }

    @Test
    void elMapaNoSuperaElTopeConfigurado() {
        var cupoAcotado = cupo(10, 200, 2);
        cupoAcotado.admitir(USUARIO);
        ahora(INICIO.plusSeconds(1));
        cupoAcotado.admitir(OTRO);
        ahora(INICIO.plusSeconds(2));
        cupoAcotado.admitir(USUARIO);
        ahora(INICIO.plusSeconds(3));

        cupoAcotado.admitir(NUEVO);

        var historiales = (Map<?, ?>) ReflectionTestUtils.getField(cupoAcotado, "historiales");
        assertThat(historiales).hasSize(2);
        assertThat(historiales.containsKey(USUARIO)).isTrue();
        assertThat(historiales.containsKey(NUEVO)).isTrue();
        assertThat(historiales.containsKey(OTRO)).isFalse();
    }

    @Test
    void purgaLasEntradasVencidasAntesDeDesalojarVigentes() {
        var cupoAcotado = cupo(10, 200, 2);
        cupoAcotado.admitir(USUARIO);
        ahora(INICIO.plus(Duration.ofHours(1)));
        cupoAcotado.admitir(OTRO);

        ahora(INICIO.plus(Duration.ofHours(24)));
        cupoAcotado.admitir(NUEVO);

        var historiales = (Map<?, ?>) ReflectionTestUtils.getField(cupoAcotado, "historiales");
        assertThat(historiales).hasSize(2);
        assertThat(historiales.containsKey(OTRO)).isTrue();
        assertThat(historiales.containsKey(NUEVO)).isTrue();
        assertThat(historiales.containsKey(USUARIO)).isFalse();
    }

    @Test
    void usuariosDistintosNoCompitenPorUnCandadoGlobal() throws Exception {
        assertThat(Modifier.isSynchronized(CupoDeMensajes.class.getDeclaredMethod("admitir", UUID.class).getModifiers()))
                .isFalse();

        var usuarios = List.of(
                UUID.fromString("00000000-0000-0000-0000-000000000011"),
                UUID.fromString("00000000-0000-0000-0000-000000000012"),
                UUID.fromString("00000000-0000-0000-0000-000000000013"),
                UUID.fromString("00000000-0000-0000-0000-000000000014"));
        int mensajesPorUsuario = 5;
        var salida = new CyclicBarrier(usuarios.size() * mensajesPorUsuario);
        try (var ejecutor = Executors.newVirtualThreadPerTaskExecutor()) {
            var futuros = usuarios.stream()
                    .flatMap(id -> java.util.stream.IntStream.range(0, mensajesPorUsuario).mapToObj(i -> ejecutor.submit(() -> {
                        salida.await(5, TimeUnit.SECONDS);
                        cupo.admitir(id);
                        return null;
                    })))
                    .toList();
            for (var futuro : futuros) {
                futuro.get(5, TimeUnit.SECONDS);
            }
        }

        @SuppressWarnings("unchecked")
        var historiales = (Map<UUID, List<Instant>>) ReflectionTestUtils.getField(cupo, "historiales");
        assertThat(historiales).hasSize(usuarios.size());
        for (UUID id : usuarios) {
            assertThat(historiales.get(id)).hasSize(mensajesPorUsuario);
        }
    }

    @Test
    void mantieneOrdenCronologicoConPeticionesConcurrentesDelMismoUsuario() throws Exception {
        var cupoAmplio = cupo(1_000, 1_000);
        var secuencia = new AtomicLong();
        when(reloj.instant()).thenAnswer(invocacion -> INICIO.plusMillis(secuencia.incrementAndGet()));

        int hilos = 8;
        int rondas = 100;
        var salida = new CyclicBarrier(hilos);
        try (var ejecutor = Executors.newVirtualThreadPerTaskExecutor()) {
            var futuros = java.util.stream.IntStream.range(0, hilos)
                    .mapToObj(h -> ejecutor.submit(() -> {
                        for (int r = 0; r < rondas; r++) {
                            salida.await(5, TimeUnit.SECONDS);
                            cupoAmplio.admitir(USUARIO);
                        }
                        return null;
                    }))
                    .toList();
            for (var futuro : futuros) {
                futuro.get(10, TimeUnit.SECONDS);
            }
        }

        @SuppressWarnings("unchecked")
        var historiales = (Map<UUID, List<Instant>>) ReflectionTestUtils.getField(cupoAmplio, "historiales");
        assertThat(historiales.get(USUARIO)).hasSize(hilos * rondas).isSorted();
    }

    @Test
    void mantieneVentanaYDesalojoConConcurrenciaDelMismoUsuario() throws Exception {
        var cupoAcotado = cupo(5, 10, 2);
        var secuencia = new AtomicLong();
        when(reloj.instant()).thenAnswer(invocacion -> INICIO.plusMillis(secuencia.incrementAndGet()));

        int hilos = 10;
        var salida = new CyclicBarrier(hilos);
        var admitidos = new AtomicInteger();
        var rechazados = new AtomicInteger();
        try (var ejecutor = Executors.newVirtualThreadPerTaskExecutor()) {
            var futuros = java.util.stream.IntStream.range(0, hilos)
                    .mapToObj(h -> ejecutor.submit(() -> {
                        salida.await(5, TimeUnit.SECONDS);
                        try {
                            cupoAcotado.admitir(USUARIO);
                            admitidos.incrementAndGet();
                        } catch (DemasiadasPeticionesException e) {
                            assertThat(e.getEspera()).isPositive();
                            rechazados.incrementAndGet();
                        }
                        return null;
                    }))
                    .toList();
            for (var futuro : futuros) {
                futuro.get(5, TimeUnit.SECONDS);
            }
        }

        assertThat(admitidos.get()).isEqualTo(5);
        assertThat(rechazados.get()).isEqualTo(5);

        @SuppressWarnings("unchecked")
        var historiales = (Map<UUID, List<Instant>>) ReflectionTestUtils.getField(cupoAcotado, "historiales");
        assertThat(historiales.get(USUARIO)).hasSize(5).isSorted();

        ahora(INICIO.plusSeconds(120));
        cupoAcotado.admitir(OTRO);
        cupoAcotado.admitir(NUEVO);
        assertThat(historiales).hasSize(2).containsKeys(OTRO, NUEVO);
    }

    private CupoDeMensajes cupo(int minuto, int dia) {
        return cupo(minuto, dia, 10_000);
    }

    private CupoDeMensajes cupo(int minuto, int dia, int maxEntradas) {
        return new CupoDeMensajes(reloj, new CupoDeMensajesProperties(minuto, dia, maxEntradas));
    }

    private void ahora(Instant instante) {
        when(reloj.instant()).thenReturn(instante);
    }

    private static void admitir(CupoDeMensajes cupo, int cantidad) {
        for (int i = 0; i < cantidad; i++) {
            cupo.admitir(USUARIO);
        }
    }

    private static void rechazaDurante(CupoDeMensajes cupo, Duration espera) {
        assertThatExceptionOfType(DemasiadasPeticionesException.class).isThrownBy(() -> cupo.admitir(USUARIO))
                .satisfies(error -> assertThat(error.getEspera()).isEqualTo(espera));
    }
}
