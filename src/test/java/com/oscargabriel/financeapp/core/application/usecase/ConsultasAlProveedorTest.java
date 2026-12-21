package com.oscargabriel.financeapp.core.application.usecase;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Supplier;

import org.junit.jupiter.api.Test;

import com.oscargabriel.financeapp.core.application.config.TasasProperties;

import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;
import reactor.core.publisher.Sinks;
import reactor.test.StepVerifier;

class ConsultasAlProveedorTest {

    private static final ZoneId BOGOTA = ZoneId.of("America/Bogota");
    private static final Duration UNA_HORA = Duration.ofHours(1);

    /** 10:00 del 10 de octubre en Bogota. */
    private final RelojMovible reloj = new RelojMovible(Instant.parse("2026-10-10T15:00:00Z"));
    private final ConsultasAlProveedor consultas = new ConsultasAlProveedor(reloj, new TasasProperties(UNA_HORA));

    @Test
    void sinIntentosSePuedeConsultar() {
        assertThat(consultas.sePuedeConsultar()).isTrue();
    }

    @Test
    void trasUnExitoNoSeConsultaElRestoDelDia() {
        consultas.anotarExito();
        reloj.avanzar(Duration.ofHours(13).plusMinutes(59));

        assertThat(consultas.sePuedeConsultar()).isFalse();
    }

    @Test
    void trasUnExitoSeConsultaAlDiaSiguiente() {
        consultas.anotarExito();
        reloj.avanzar(Duration.ofHours(14));

        assertThat(consultas.sePuedeConsultar()).isTrue();
    }

    @Test
    void trasUnFalloNoSeConsultaDentroDelIntervalo() {
        consultas.anotarFallo();
        reloj.avanzar(Duration.ofMinutes(59));

        assertThat(consultas.sePuedeConsultar()).isFalse();
    }

    @Test
    void trasUnFalloSeConsultaAlCumplirseElIntervalo() {
        consultas.anotarFallo();
        reloj.avanzar(UNA_HORA);

        assertThat(consultas.sePuedeConsultar()).isTrue();
    }

    @Test
    void unFalloDespuesDeUnExitoDeAyerSigueBloqueandoElIntervalo() {
        consultas.anotarExito();
        reloj.avanzar(Duration.ofDays(1));
        consultas.anotarFallo();
        reloj.avanzar(Duration.ofMinutes(30));

        assertThat(consultas.sePuedeConsultar()).isFalse();
    }

    /** A las 19:30 en Bogota ya es el dia siguiente en UTC: el corte lo pone la zona de la app. */
    @Test
    void elCambioDeDiaSeMideEnLaZonaDelReloj() {
        consultas.anotarExito();
        reloj.avanzar(Duration.ofHours(9).plusMinutes(30));

        assertThat(consultas.sePuedeConsultar()).isFalse();
    }

    @Test
    void llamadasConcurrentesCompartenUnaUnicaEjecucionEnVuelo() {
        AtomicInteger ejecuciones = new AtomicInteger();
        Sinks.One<Void> pendiente = Sinks.one();
        Supplier<Mono<Void>> consulta = () -> {
            ejecuciones.incrementAndGet();
            return pendiente.asMono();
        };

        StepVerifier.create(Flux.merge(
                        consultas.ejecutarSiPuede(consulta),
                        consultas.ejecutarSiPuede(consulta)))
                .expectSubscription()
                .then(() -> {
                    assertThat(ejecuciones.get()).isEqualTo(1);
                    pendiente.tryEmitEmpty();
                })
                .verifyComplete();

        assertThat(ejecuciones.get()).isEqualTo(1);
    }

    @Test
    void alCompletarLiberaElVueloParaUnaNuevaConsulta() {
        AtomicInteger ejecuciones = new AtomicInteger();
        Supplier<Mono<Void>> consulta = () -> {
            ejecuciones.incrementAndGet();
            return Mono.empty();
        };

        StepVerifier.create(consultas.ejecutarSiPuede(consulta)
                        .then(consultas.ejecutarSiPuede(consulta)))
                .verifyComplete();

        assertThat(ejecuciones.get()).isEqualTo(2);
    }

    @Test
    void alFallarLiberaElVueloYPermiteUnNuevoIntento() {
        AtomicInteger ejecuciones = new AtomicInteger();
        Supplier<Mono<Void>> consulta = () -> Mono.defer(() -> {
            if (ejecuciones.incrementAndGet() == 1) {
                return Mono.error(new IllegalStateException("fallo"));
            }
            return Mono.empty();
        });

        StepVerifier.create(consultas.ejecutarSiPuede(consulta)
                        .onErrorResume(e -> consultas.ejecutarSiPuede(consulta)))
                .verifyComplete();

        assertThat(ejecuciones.get()).isEqualTo(2);
    }

    @Test
    void siNoSePuedeConsultarRetornaVacioSinInvocarElSupplier() {
        AtomicInteger ejecuciones = new AtomicInteger();
        consultas.anotarExito();

        StepVerifier.create(consultas.ejecutarSiPuede(() -> {
                    ejecuciones.incrementAndGet();
                    return Mono.empty();
                }))
                .verifyComplete();

        assertThat(ejecuciones.get()).isZero();
    }

    private static final class RelojMovible extends Clock {

        private Instant ahora;

        RelojMovible(Instant inicio) {
            this.ahora = inicio;
        }

        void avanzar(Duration cuanto) {
            ahora = ahora.plus(cuanto);
        }

        @Override
        public Instant instant() {
            return ahora;
        }

        @Override
        public ZoneId getZone() {
            return BOGOTA;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            throw new UnsupportedOperationException();
        }
    }
}
