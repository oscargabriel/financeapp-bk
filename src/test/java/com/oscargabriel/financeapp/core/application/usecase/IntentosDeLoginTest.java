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
        intentos = new IntentosDeLogin(reloj, new IntentosDeLoginProperties(3, VENTANA, 4, 30, VENTANA));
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
        reservarVeces(CORREO, IP, 1);
        Instant segundo = intentos.reservar(CORREO, IP).intento();

        intentos.acierto(CORREO, IP, segundo);

        assertThat(intentos.tamano()).isZero();
        reservarVeces(CORREO, IP, 3);
        assertThat(intentos.reservar(CORREO, IP).espera()).isEqualTo(VENTANA);
    }

    @Test
    void elAciertoDeUnParDesconocidoNoHaceNada() {
        intentos.acierto(CORREO, IP, RelojFijo.AHORA);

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
        intentos.acierto(CORREO, IP, viejo);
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

        @Test
        void altasYActualizacionesConcurrentesEnElTopeNuncaSuperanElTope() throws Exception {
            int maxEntradas = 4;
            IntentosDeLogin acotado = new IntentosDeLogin(
                    reloj,
                    new IntentosDeLoginProperties(100_000, VENTANA, maxEntradas, 100_000, VENTANA));
            for (int i = 0; i < maxEntradas; i++) {
                acotado.reservar("fijo" + i + "@correo.com", "198.51.100." + i);
            }

            enParalelo(8, hilo -> {
                for (int i = 0; i < 500; i++) {
                    if (hilo < 4) {
                        int clave = (hilo + i) % maxEntradas;
                        acotado.reservar("fijo" + clave + "@correo.com", "198.51.100." + clave);
                    } else {
                        acotado.reservar("nuevo-" + hilo + "-" + i + "@correo.com", "203.0.113." + (hilo * 1000 + i));
                    }
                    assertThat(acotado.tamano()).isLessThanOrEqualTo(maxEntradas);
                    assertThat(acotado.tamanoIps()).isLessThanOrEqualTo(maxEntradas);
                }
                return Duration.ZERO;
            });

            assertThat(acotado.tamano()).isLessThanOrEqualTo(maxEntradas);
            assertThat(acotado.tamanoIps()).isLessThanOrEqualTo(maxEntradas);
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

    @Nested
    class LimitePorIp {

        private static final Duration VENTANA_IP = Duration.ofMinutes(20);
        private IntentosDeLogin intentosIp;

        @BeforeEach
        void preparar() {
            intentosIp = new IntentosDeLogin(reloj, new IntentosDeLoginProperties(3, VENTANA, 4, 5, VENTANA_IP));
        }

        @Test
        void bloqueaLaIpAlAcumularFallosConCorreosDistintos() {
            for (int i = 1; i <= 5; i++) {
                assertThat(intentosIp.reservar("u" + i + "@correo.com", IP).espera()).isEqualTo(Duration.ZERO);
            }

            IntentosDeLogin.Reserva bloqueada = intentosIp.reservar("u6@correo.com", IP);

            assertThat(bloqueada.espera()).isEqualTo(VENTANA_IP);
            assertThat(bloqueada.intento()).isNull();
        }

        @Test
        void elLimiteDelParActuaAntesQueElDeLaIpSinBloquearOtrosCorreos() {
            for (int i = 0; i < 3; i++) {
                assertThat(intentosIp.reservar(CORREO, IP).espera()).isEqualTo(Duration.ZERO);
            }
            // Rechazado por el par: no consume cupo de la IP ni alarga nada.
            assertThat(intentosIp.reservar(CORREO, IP).espera()).isEqualTo(VENTANA);
            assertThat(intentosIp.reservar(CORREO, IP).espera()).isEqualTo(VENTANA);

            // Otros correos desde la misma IP todavia tienen los 2 fallos restantes hasta 5.
            assertThat(intentosIp.reservar("otro1@correo.com", IP).espera()).isEqualTo(Duration.ZERO);
            assertThat(intentosIp.reservar("otro2@correo.com", IP).espera()).isEqualTo(Duration.ZERO);
            assertThat(intentosIp.reservar("otro3@correo.com", IP).espera()).isEqualTo(VENTANA_IP);
        }

        @Test
        void conIpBloqueadaNoEnsuciaParesConCorreosNuevosYDevuelveLaMayorEspera() {
            for (int i = 1; i <= 3; i++) {
                intentosIp.reservar("p" + i + "@correo.com", IP);
            }
            // Dos fallos mas de p1 bloquean p1 (espera VENTANA = 15m) y llenan la IP (5 fallos, espera VENTANA_IP = 20m).
            intentosIp.reservar("p1@correo.com", IP);
            intentosIp.reservar("p1@correo.com", IP);
            int paresAntes = intentosIp.tamano();

            IntentosDeLogin.Reserva nuevoCorreo = intentosIp.reservar("atacante@correo.com", IP);
            assertThat(nuevoCorreo.espera()).isEqualTo(VENTANA_IP);
            assertThat(nuevoCorreo.intento()).isNull();
            assertThat(intentosIp.tamano()).isEqualTo(paresAntes);

            // Si la ventana del par supera a la restante de la IP, devuelve el maximo entre ambas.
            IntentosDeLogin ventanaParMayor = new IntentosDeLogin(
                    reloj, new IntentosDeLoginProperties(3, Duration.ofMinutes(30), 4, 5, Duration.ofMinutes(10)));
            for (int i = 1; i <= 3; i++) {
                ventanaParMayor.reservar(CORREO, IP);
            }
            ventanaParMayor.reservar("a@correo.com", IP);
            ventanaParMayor.reservar("b@correo.com", IP);
            assertThat(ventanaParMayor.reservar(CORREO, IP).espera()).isEqualTo(Duration.ofMinutes(30));
        }

        @Test
        void aciertoBorraElParPeroConservaLosFallosDeLaIp() {
            for (int i = 1; i <= 4; i++) {
                intentosIp.reservar("f" + i + "@correo.com", IP);
            }
            Instant intentoBueno = intentosIp.reservar(CORREO, IP).intento();
            intentosIp.acierto(CORREO, IP, intentoBueno);

            // El acierto borro el par y devolvio su intento de la IP (siguen 4 fallos previos).
            assertThat(intentosIp.reservar("f5@correo.com", IP).espera()).isEqualTo(Duration.ZERO);
            assertThat(intentosIp.reservar("f6@correo.com", IP).espera()).isEqualTo(VENTANA_IP);
        }

        @Test
        void multiplesLoginsCorrectosDesdeLaMismaIpNuncaBloquean() {
            for (int i = 1; i <= 10; i++) {
                IntentosDeLogin.Reserva reserva = intentosIp.reservar("sano" + i + "@correo.com", IP);
                assertThat(reserva.espera()).isEqualTo(Duration.ZERO);
                intentosIp.acierto("sano" + i + "@correo.com", IP, reserva.intento());
            }

            assertThat(intentosIp.tamanoIps()).isZero();
            assertThat(intentosIp.tamano()).isZero();
        }

        @Test
        void devolverLiberaElCupoEnAmbosConteos() {
            for (int i = 1; i <= 4; i++) {
                intentosIp.reservar("f" + i + "@correo.com", IP);
            }
            Instant devuelto = intentosIp.reservar(CORREO, IP).intento();

            intentosIp.devolver(CORREO, IP, devuelto);

            assertThat(intentosIp.reservar("f5@correo.com", IP).espera()).isEqualTo(Duration.ZERO);
            assertThat(intentosIp.reservar("f6@correo.com", IP).espera()).isEqualTo(VENTANA_IP);
        }

        @Test
        void bloqueoPorIpVenceSinAlargarAlInsistir() {
            for (int i = 1; i <= 5; i++) {
                intentosIp.reservar("f" + i + "@correo.com", IP);
            }
            reloj.avanzar(Duration.ofMinutes(5));
            assertThat(intentosIp.reservar("insiste1@correo.com", IP).espera()).isEqualTo(Duration.ofMinutes(15));

            reloj.avanzar(Duration.ofMinutes(14));
            assertThat(intentosIp.reservar("insiste2@correo.com", IP).espera()).isEqualTo(Duration.ofMinutes(1));

            reloj.avanzar(Duration.ofMinutes(1));
            assertThat(intentosIp.reservar("nuevo@correo.com", IP).espera()).isEqualTo(Duration.ZERO);
        }

        @Test
        void concurrenciaSimultaneaDesdeLaMismaIpSoloPermiteElMaximo() throws Exception {
            IntentosDeLogin conTopeAmplio = new IntentosDeLogin(
                    reloj, new IntentosDeLoginProperties(3, VENTANA, 20, 5, VENTANA_IP));
            ExecutorService pool = Executors.newFixedThreadPool(16);
            try {
                CountDownLatch salida = new CountDownLatch(1);
                List<Future<IntentosDeLogin.Reserva>> futuros = new ArrayList<>();
                for (int i = 0; i < 16; i++) {
                    String correo = "hilo" + i + "@correo.com";
                    futuros.add(pool.submit(() -> {
                        salida.await();
                        return conTopeAmplio.reservar(correo, IP);
                    }));
                }
                salida.countDown();
                List<IntentosDeLogin.Reserva> reservas = new ArrayList<>();
                for (Future<IntentosDeLogin.Reserva> futuro : futuros) {
                    reservas.add(futuro.get());
                }

                assertThat(reservas).filteredOn(r -> r.espera().isZero()).hasSize(5);
                assertThat(reservas).filteredOn(r -> !r.espera().isZero()).hasSize(11);
                // Con maxEntradas > hilos, si el rollback en pares faltara quedarian hasta 16 entradas.
                assertThat(conTopeAmplio.tamano()).isLessThanOrEqualTo(5);
            } finally {
                pool.shutdownNow();
            }
        }

        @Test
        void enElTopeDeIpsSeDescartanPrimeroLasVencidas() {
            intentosIp.reservar(CORREO, "198.51.100.1");
            reloj.avanzar(Duration.ofMinutes(15));
            for (int i = 1; i <= 5; i++) {
                intentosIp.reservar("v" + i + "@correo.com", "198.51.100.2");
            }
            intentosIp.reservar(CORREO, "198.51.100.3");
            intentosIp.reservar(CORREO, "198.51.100.4");
            reloj.avanzar(Duration.ofMinutes(6));

            intentosIp.reservar(CORREO, "198.51.100.5");

            assertThat(intentosIp.tamanoIps()).isEqualTo(4);
            assertThat(intentosIp.reservar("otro@correo.com", "198.51.100.2").espera()).isGreaterThan(Duration.ZERO);
        }

        @Test
        void enElTopeDeIpsSinVencidasSeDescartaLaMasAntigua() {
            for (int ip = 1; ip <= 4; ip++) {
                for (int i = 1; i <= 5; i++) {
                    intentosIp.reservar("u" + i + "@correo.com", "198.51.100." + ip);
                }
                reloj.avanzar(Duration.ofSeconds(1));
            }

            intentosIp.reservar(CORREO, "198.51.100.5");

            assertThat(intentosIp.tamanoIps()).isEqualTo(4);
            for (int ip = 2; ip <= 4; ip++) {
                assertThat(intentosIp.reservar("otro@correo.com", "198.51.100." + ip).espera())
                        .isGreaterThan(Duration.ZERO);
            }
            assertThat(intentosIp.reservar("otro@correo.com", "198.51.100.1").espera()).isEqualTo(Duration.ZERO);
            assertThat(intentosIp.tamanoIps()).isEqualTo(4);
        }

        @Test
        void dosCabecerasGigantesQueDifierenAlFinalNoCompartenConteoIp() {
            String base = "198.51.100.".repeat(10_000);
            for (int i = 1; i <= 5; i++) {
                intentosIp.reservar("u" + i + "@correo.com", base + "1");
            }

            assertThat(intentosIp.reservar("otro@correo.com", base + "1").espera()).isGreaterThan(Duration.ZERO);
            assertThat(intentosIp.reservar("otro@correo.com", base + "2").espera()).isEqualTo(Duration.ZERO);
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
