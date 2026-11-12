package com.oscargabriel.financeapp.core.application.usecase;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.function.IntFunction;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import com.oscargabriel.financeapp.compartido.support.RelojFijo;
import com.oscargabriel.financeapp.core.application.config.IntentosDeLoginProperties;

class IntentosDeLoginTest {

    private static final Duration VENTANA = Duration.ofMinutes(15);
    private static final String IP = "203.0.113.7";
    private static final String CORREO = "ana@correo.com";

    private Reloj reloj;
    private IntentosDeLogin intentos;

    @BeforeEach
    void setUp() {
        reloj = new Reloj(RelojFijo.AHORA);
        intentos = new IntentosDeLogin(reloj, new IntentosDeLoginProperties(3, VENTANA, 4));
    }

    @Test
    void reservarHastaElMaximoDejaSeguir() {
        for (int i = 0; i < 3; i++) {
            assertThat(intentos.reservar(CORREO, IP).espera()).isEqualTo(Duration.ZERO);
        }
    }

    @Test
    void reservarEntregaElInstanteDelIntentoReservado() {
        assertThat(intentos.reservar(CORREO, IP).intento()).isEqualTo(RelojFijo.AHORA);
        reloj.avanzar(Duration.ofMinutes(1));
        assertThat(intentos.reservar(CORREO, IP).intento()).isEqualTo(RelojFijo.AHORA.plus(Duration.ofMinutes(1)));
    }

    @Test
    void bloqueadoNoReservaNingunIntento() {
        reservarVeces(CORREO, IP, 3);

        IntentosDeLogin.Reserva bloqueada = intentos.reservar(CORREO, IP);

        assertThat(bloqueada.espera()).isEqualTo(VENTANA);
        assertThat(bloqueada.intento()).isNull();
    }

    @Test
    void elSiguienteDespuesDelMaximoDevuelveLoQueFalta() {
        reservarVeces(CORREO, IP, 3);

        assertThat(intentos.reservar(CORREO, IP).espera()).isEqualTo(VENTANA);
    }

    @Test
    void bloqueadoNoReservaNiAlargaLaEsperaQueBajaConElReloj() {
        reservarVeces(CORREO, IP, 3);
        reloj.avanzar(Duration.ofMinutes(5));

        assertThat(intentos.reservar(CORREO, IP).espera()).isEqualTo(Duration.ofMinutes(10));
        reloj.avanzar(Duration.ofMinutes(4));
        assertThat(intentos.reservar(CORREO, IP).espera()).isEqualTo(Duration.ofMinutes(6));
    }

    @Test
    void elBloqueoSeCuentaDesdeElUltimoFalloContadoYNoDesdeElPrimero() {
        intentos.reservar(CORREO, IP);
        reloj.avanzar(Duration.ofMinutes(10));
        reservarVeces(CORREO, IP, 2);
        reloj.avanzar(Duration.ofMinutes(10));

        assertThat(intentos.reservar(CORREO, IP).espera()).isEqualTo(Duration.ofMinutes(5));
    }

    @Test
    void aUltimoMasVentanaVuelveADejarYElConteoEmpiezaDeCero() {
        reservarVeces(CORREO, IP, 3);
        reloj.avanzar(VENTANA);

        reservarVeces(CORREO, IP, 3);
        assertThat(intentos.reservar(CORREO, IP).espera()).isEqualTo(VENTANA);
    }

    @Test
    void unSegundoAntesDeVencerSigueBloqueado() {
        reservarVeces(CORREO, IP, 3);
        reloj.avanzar(VENTANA.minusSeconds(1));

        assertThat(intentos.reservar(CORREO, IP).espera()).isEqualTo(Duration.ofSeconds(1));
    }

    @Test
    void elAciertoBorraLaEntrada() {
        reservarVeces(CORREO, IP, 2);

        intentos.acierto(CORREO, IP);

        assertThat(intentos.tamano()).isZero();
        reservarVeces(CORREO, IP, 3);
        assertThat(intentos.reservar(CORREO, IP).espera()).isEqualTo(VENTANA);
    }

    @Test
    void elAciertoDeUnParDesconocidoNoHaceNada() {
        intentos.acierto(CORREO, IP);

        assertThat(intentos.tamano()).isZero();
    }

    @Test
    void devolverLiberaElCupoDeUnBloqueo() {
        reservarVeces(CORREO, IP, 2);
        Instant tercero = intentos.reservar(CORREO, IP).intento();

        intentos.devolver(CORREO, IP, tercero);

        assertThat(intentos.reservar(CORREO, IP).espera()).isEqualTo(Duration.ZERO);
        assertThat(intentos.reservar(CORREO, IP).espera()).isGreaterThan(Duration.ZERO);
    }

    @Test
    void devolverQuitaSoloElIntentoPedido() {
        intentos.reservar(CORREO, IP);
        reloj.avanzar(Duration.ofMinutes(1));
        intentos.reservar(CORREO, IP);
        reloj.avanzar(Duration.ofMinutes(1));
        Instant tercero = intentos.reservar(CORREO, IP).intento();

        intentos.devolver(CORREO, IP, tercero);

        // A los 16 minutos vencieron el primero y el segundo; si hubiera quitado el primero, el tercero seguiria contando.
        reloj.avanzar(Duration.ofMinutes(14));
        reservarVeces(CORREO, IP, 3);
        assertThat(intentos.reservar(CORREO, IP).espera()).isGreaterThan(Duration.ZERO);
    }

    /** FIN-291, revision: con dos peticiones del par en vuelo, quitar el ultimo borraria el de la otra. */
    @Test
    void devolverElPrimeroDeDosIntentosDejaElSegundo() {
        Instant primero = intentos.reservar(CORREO, IP).intento();
        reloj.avanzar(Duration.ofMinutes(1));
        intentos.reservar(CORREO, IP);

        intentos.devolver(CORREO, IP, primero);

        // El primero habria vencido a los 15 minutos y el segundo sigue contando hasta el 16: queda 1 intento.
        reloj.avanzar(Duration.ofSeconds(14 * 60 + 30));
        reservarVeces(CORREO, IP, 2);
        assertThat(intentos.reservar(CORREO, IP).espera()).isGreaterThan(Duration.ZERO);
    }

    /** El par se borro con un acierto y empezo otro conteo: el intento viejo ya no esta y no se toca el nuevo. */
    @Test
    void devolverUnIntentoDeUnaEntradaYaBorradaNoQuitaElNuevo() {
        Instant viejo = intentos.reservar(CORREO, IP).intento();
        intentos.acierto(CORREO, IP);
        reloj.avanzar(Duration.ofMinutes(1));
        intentos.reservar(CORREO, IP);

        intentos.devolver(CORREO, IP, viejo);

        assertThat(intentos.tamano()).isEqualTo(1);
        reservarVeces(CORREO, IP, 2);
        assertThat(intentos.reservar(CORREO, IP).espera()).isGreaterThan(Duration.ZERO);
    }

    @Test
    void devolverDosVecesElMismoIntentoSoloQuitaUno() {
        intentos.reservar(CORREO, IP);
        reloj.avanzar(Duration.ofMinutes(1));
        Instant segundo = intentos.reservar(CORREO, IP).intento();
        reloj.avanzar(Duration.ofMinutes(1));
        intentos.reservar(CORREO, IP);

        intentos.devolver(CORREO, IP, segundo);
        intentos.devolver(CORREO, IP, segundo);

        reservarVeces(CORREO, IP, 1);
        assertThat(intentos.reservar(CORREO, IP).espera()).isGreaterThan(Duration.ZERO);
    }

    @Test
    void dosReservasEnElMismoInstanteSeDevuelvenUnaPorUna() {
        Instant instante = intentos.reservar(CORREO, IP).intento();
        intentos.reservar(CORREO, IP);
        intentos.reservar(CORREO, IP);

        intentos.devolver(CORREO, IP, instante);

        reservarVeces(CORREO, IP, 1);
        assertThat(intentos.reservar(CORREO, IP).espera()).isGreaterThan(Duration.ZERO);
    }

    @Test
    void devolverElUnicoIntentoQuitaLaEntrada() {
        Instant unico = intentos.reservar(CORREO, IP).intento();

        intentos.devolver(CORREO, IP, unico);

        assertThat(intentos.tamano()).isZero();
    }

    @Test
    void devolverUnParDesconocidoNoHaceNada() {
        intentos.devolver(CORREO, IP, RelojFijo.AHORA);

        assertThat(intentos.tamano()).isZero();
    }

    @Test
    void unIntentoDeMasDeUnaVentanaDejaDeContar() {
        reservarVeces(CORREO, IP, 2);
        reloj.avanzar(VENTANA.plusSeconds(1));

        reservarVeces(CORREO, IP, 3);
        assertThat(intentos.reservar(CORREO, IP).espera()).isGreaterThan(Duration.ZERO);
    }

    @Test
    void otraIpNoComparteConteo() {
        reservarVeces(CORREO, IP, 3);

        assertThat(intentos.reservar(CORREO, "198.51.100.9").espera()).isEqualTo(Duration.ZERO);
    }

    @Test
    void otroCorreoNoComparteConteo() {
        reservarVeces(CORREO, IP, 3);

        assertThat(intentos.reservar("luis@correo.com", IP).espera()).isEqualTo(Duration.ZERO);
    }

    @Test
    void dosTextosDistintosDelCorreoSonDosPares() {
        reservarVeces("Ana@correo.com", IP, 3);

        assertThat(intentos.reservar("ana@correo.com", IP).espera()).isEqualTo(Duration.ZERO);
        assertThat(intentos.reservar(" Ana@correo.com", IP).espera()).isEqualTo(Duration.ZERO);
    }

    @Test
    void dosCorreosGigantesQueDifierenAlFinalNoComparten() {
        String base = "a".repeat(1_000_000);
        reservarVeces(base + "1", IP, 3);

        assertThat(intentos.reservar(base + "1", IP).espera()).isGreaterThan(Duration.ZERO);
        assertThat(intentos.reservar(base + "2", IP).espera()).isEqualTo(Duration.ZERO);
    }

    @Nested
    class ElTope {

        @Test
        void enElTopeSeDescartanPrimeroLosVencidos() {
            reservarVeces("c1@correo.com", IP, 1);
            reloj.avanzar(Duration.ofMinutes(10));
            reservarVeces("c2@correo.com", IP, 3);
            reservarVeces("c3@correo.com", IP, 1);
            reservarVeces("c4@correo.com", IP, 1);
            reloj.avanzar(Duration.ofMinutes(6));

            intentos.reservar("c5@correo.com", IP);

            assertThat(intentos.tamano()).isEqualTo(4);
            assertThat(intentos.reservar("c2@correo.com", IP).espera()).isGreaterThan(Duration.ZERO);
        }

        @Test
        void sinVencidosSeDescartaElDelIntentoMasAntiguo() {
            for (int i = 1; i <= 4; i++) {
                reservarVeces("c" + i + "@correo.com", IP, 3);
                reloj.avanzar(Duration.ofSeconds(1));
            }

            intentos.reservar("c5@correo.com", IP);

            assertThat(intentos.tamano()).isEqualTo(4);
            for (int i = 2; i <= 4; i++) {
                assertThat(intentos.reservar("c" + i + "@correo.com", IP).espera()).isGreaterThan(Duration.ZERO);
            }
            assertThat(intentos.reservar("c1@correo.com", IP).espera()).isEqualTo(Duration.ZERO);
            assertThat(intentos.tamano()).isEqualTo(4);
        }

        @Test
        void unParQueYaEstaNoDescartaNada() {
            for (int i = 1; i <= 4; i++) {
                reservarVeces("c" + i + "@correo.com", IP, 1);
            }

            intentos.reservar("c1@correo.com", IP);

            assertThat(intentos.tamano()).isEqualTo(4);
            reservarVeces("c2@correo.com", IP, 2);
            assertThat(intentos.reservar("c2@correo.com", IP).espera()).isGreaterThan(Duration.ZERO);
        }
    }

    @Nested
    class Concurrencia {

        @Test
        void conDieciseisHilosSobreElMismoParSoloElMaximoRecibePermiso() throws Exception {
            List<Duration> esperas = enParalelo(16, hilo -> intentos.reservar(CORREO, IP).espera());

            assertThat(esperas).filteredOn(Duration::isZero).hasSize(3);
            assertThat(esperas).filteredOn(Duration::isPositive).hasSize(13);
        }

        @Test
        void conParesDistintosEnParaleloElMapaNuncaPasaDelTope() throws Exception {
            enParalelo(16, hilo -> {
                for (int i = 0; i < 50; i++) {
                    intentos.reservar("c" + hilo + "-" + i + "@correo.com", IP);
                    assertThat(intentos.tamano()).isLessThanOrEqualTo(4);
                }
                return Duration.ZERO;
            });

            assertThat(intentos.tamano()).isLessThanOrEqualTo(4);
        }

        private List<Duration> enParalelo(int hilos, IntFunction<Duration> tarea) throws Exception {
            ExecutorService pool = Executors.newFixedThreadPool(hilos);
            try {
                CountDownLatch salida = new CountDownLatch(1);
                List<Future<Duration>> futuros = new ArrayList<>();
                for (int i = 0; i < hilos; i++) {
                    int hilo = i;
                    futuros.add(pool.submit(() -> {
                        salida.await();
                        return tarea.apply(hilo);
                    }));
                }
                salida.countDown();
                List<Duration> resultados = new ArrayList<>();
                for (Future<Duration> futuro : futuros) {
                    resultados.add(futuro.get());
                }
                return resultados;
            } finally {
                pool.shutdownNow();
            }
        }
    }

    private void reservarVeces(String correo, String ip, int veces) {
        for (int i = 0; i < veces; i++) {
            assertThat(intentos.reservar(correo, ip).espera()).isEqualTo(Duration.ZERO);
        }
    }

    /** Un reloj que avanza a mano: RelojFijo no se mueve y estos tests cuentan minutos. */
    private static final class Reloj extends Clock {

        private volatile Instant ahora;

        Reloj(Instant inicio) {
            this.ahora = inicio;
        }

        void avanzar(Duration tiempo) {
            ahora = ahora.plus(tiempo);
        }

        @Override
        public ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(ZoneId zona) {
            return this;
        }

        @Override
        public Instant instant() {
            return ahora;
        }
    }
}
