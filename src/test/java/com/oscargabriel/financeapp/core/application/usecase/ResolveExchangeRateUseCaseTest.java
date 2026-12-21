package com.oscargabriel.financeapp.core.application.usecase;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicBoolean;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.oscargabriel.financeapp.compartido.support.TextoEnEspanol;
import com.oscargabriel.financeapp.compartido.domain.exceptions.DomainException;
import com.oscargabriel.financeapp.compartido.domain.exceptions.ErrorCategory;
import com.oscargabriel.financeapp.compartido.domain.exceptions.ErrorCodes;
import com.oscargabriel.financeapp.core.application.config.TasasProperties;
import com.oscargabriel.financeapp.compartido.domain.exceptions.DomainError;
import com.oscargabriel.financeapp.core.domain.model.Currency;
import com.oscargabriel.financeapp.core.domain.model.UsdRate;
import com.oscargabriel.financeapp.core.domain.port.out.CurrencyQueryPort;
import com.oscargabriel.financeapp.core.domain.port.out.ExchangeRateProviderPort;
import com.oscargabriel.financeapp.core.domain.port.out.ExchangeRateRepositoryPort;
import com.oscargabriel.financeapp.core.support.CurrencyMother;

import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;
import reactor.core.publisher.Sinks;
import reactor.test.StepVerifier;

@ExtendWith(MockitoExtension.class)
class ResolveExchangeRateUseCaseTest {

    /** 10:00 en Bogota: hoy es el 10 de octubre en la zona de la app. */
    private static final Clock RELOJ = Clock.fixed(Instant.parse("2026-10-10T15:00:00Z"), ZoneId.of("America/Bogota"));
    private static final LocalDate HOY = LocalDate.of(2026, 10, 10);

    @Mock
    private ExchangeRateRepositoryPort tasas;
    @Mock
    private ExchangeRateProviderPort proveedor;
    @Mock
    private CurrencyQueryPort monedas;

    private ResolveExchangeRateUseCase casoDeUso;

    @BeforeEach
    void setUp() {
        casoDeUso = new ResolveExchangeRateUseCase(tasas, proveedor, monedas,
                new ConsultasAlProveedor(RELOJ, new TasasProperties(Duration.ofHours(1))), RELOJ);
        lenient().when(monedas.exists(anyString())).thenReturn(Mono.just(true));
    }

    private static UsdRate usdA(String moneda, String tasa, LocalDate fecha) {
        return new UsdRate(moneda, new BigDecimal(tasa), fecha);
    }

    private static Currency moneda(String codigo) {
        return new Currency(codigo, codigo, codigo, 2);
    }

    private static void esError(Throwable error, ErrorCategory categoria, ErrorCodes codigo, String campo) {
        DomainException bre = (DomainException) error;
        assertThat(bre.getCategory()).isEqualTo(categoria);
        assertThat(bre.getErrors()).singleElement().satisfies(detalle -> {
            assertThat(detalle.code()).isEqualTo(codigo.getCode());
            assertThat(detalle.field()).isEqualTo(campo);
        });
    }

    @Test
    void elMismoParValeUnoSinBuscarTasasNiConsultarAlProveedor() {
        StepVerifier.create(casoDeUso.resolve("COP", "COP", LocalDate.of(2026, 1, 15)))
                .assertNext(tasa -> {
                    assertThat(tasa.rate()).isEqualByComparingTo("1");
                    assertThat(tasa.rateDate()).isEqualTo(LocalDate.of(2026, 1, 15));
                })
                .verifyComplete();

        verifyNoInteractions(tasas, proveedor);
    }

    @Test
    void cruzaLasPatasGuardadasDeHoySinConsultarAlProveedor() {
        when(tasas.findLatestFromUsd("EUR", HOY)).thenReturn(Mono.just(usdA("EUR", "0.8", HOY)));
        when(tasas.findLatestFromUsd("COP", HOY)).thenReturn(Mono.just(usdA("COP", "4100", HOY)));

        StepVerifier.create(casoDeUso.resolve("EUR", "COP", HOY))
                .assertNext(tasa -> {
                    assertThat(tasa.rate()).isEqualByComparingTo("5125");
                    assertThat(tasa.rateDate()).isEqualTo(HOY);
                })
                .verifyComplete();

        verifyNoInteractions(proveedor);
    }

    @Test
    void unaFechaPasadaUsaLaFilaAnteriorSinConsultarAlProveedor() {
        LocalDate hace10 = HOY.minusDays(10);
        when(tasas.findLatestFromUsd("COP", hace10)).thenReturn(Mono.just(usdA("COP", "3900", HOY.minusDays(30))));

        StepVerifier.create(casoDeUso.resolve("USD", "COP", hace10))
                .assertNext(tasa -> {
                    assertThat(tasa.rate()).isEqualByComparingTo("3900");
                    assertThat(tasa.rateDate()).isEqualTo(HOY.minusDays(30));
                    assertThat(tasa.date()).isEqualTo(hace10);
                })
                .verifyComplete();

        verifyNoInteractions(proveedor);
    }

    @Test
    void sinLaPataDeHoyConsultaUnaVezYGuardaSoloLasMonedasActivasDistintasDeUsd() {
        when(tasas.findLatestFromUsd("COP", HOY)).thenReturn(Mono.just(usdA("COP", "4100", HOY)));
        when(tasas.findLatestFromUsd("EUR", HOY))
                .thenReturn(Mono.just(usdA("EUR", "0.79", HOY.minusDays(1))), Mono.just(usdA("EUR", "0.8", HOY)));
        when(proveedor.latestFromUsd()).thenReturn(Mono.just(Map.of(
                "USD", BigDecimal.ONE, "EUR", new BigDecimal("0.8"), "COP", new BigDecimal("4000"),
                "JPY", new BigDecimal("150"))));
        when(monedas.findActive()).thenReturn(Flux.just(CurrencyMother.cop(), CurrencyMother.usd(), moneda("EUR")));
        when(tasas.saveFromUsd(any(), any())).thenReturn(Mono.empty());

        StepVerifier.create(casoDeUso.resolve("EUR", "COP", HOY))
                .assertNext(tasa -> assertThat(tasa.rate()).isEqualByComparingTo("5125"))
                .verifyComplete();

        verify(proveedor, times(1)).latestFromUsd();
        verify(tasas).saveFromUsd(HOY, Map.of("EUR", new BigDecimal("0.8"), "COP", new BigDecimal("4000")));
    }

    @Test
    void conTodasLasPatasDeHoyNoConsultaAlProveedor() {
        when(tasas.findLatestFromUsd("COP", HOY)).thenReturn(Mono.just(usdA("COP", "4100", HOY)));

        StepVerifier.create(casoDeUso.resolve("COP", "USD", HOY))
                .assertNext(tasa -> assertThat(tasa.rate()).isEqualTo(new BigDecimal("0.0002439024")))
                .verifyComplete();

        verifyNoInteractions(proveedor);
    }

    @Test
    void unaFechaFuturaConsultaAlProveedorYUsaLaTasaDeHoy() {
        LocalDate manana = HOY.plusDays(1);
        when(tasas.findLatestFromUsd("COP", HOY)).thenReturn(Mono.just(usdA("COP", "4050", HOY.minusDays(1))));
        when(tasas.findLatestFromUsd("COP", manana)).thenReturn(Mono.just(usdA("COP", "4000", HOY)));
        when(proveedor.latestFromUsd()).thenReturn(Mono.just(Map.of("COP", new BigDecimal("4000"))));
        when(monedas.findActive()).thenReturn(Flux.just(CurrencyMother.cop()));
        when(tasas.saveFromUsd(any(), any())).thenReturn(Mono.empty());

        StepVerifier.create(casoDeUso.resolve("USD", "COP", manana))
                .assertNext(tasa -> {
                    assertThat(tasa.rate()).isEqualByComparingTo("4000");
                    assertThat(tasa.rateDate()).isEqualTo(HOY);
                })
                .verifyComplete();

        verify(tasas).saveFromUsd(HOY, Map.of("COP", new BigDecimal("4000")));
    }

    @Test
    void conElProveedorCaidoUsaLaTasaAnteriorSinGuardar() {
        when(tasas.findLatestFromUsd("COP", HOY)).thenReturn(Mono.just(usdA("COP", "4050", HOY.minusDays(1))));
        when(proveedor.latestFromUsd()).thenReturn(Mono.error(new TimeoutException()));

        StepVerifier.create(casoDeUso.resolve("USD", "COP", HOY))
                .assertNext(tasa -> {
                    assertThat(tasa.rate()).isEqualByComparingTo("4050");
                    assertThat(tasa.rateDate()).isEqualTo(HOY.minusDays(1));
                })
                .verifyComplete();

        verify(tasas, never()).saveFromUsd(any(), any());
    }

    @Test
    void conElProveedorCaidoYSinNingunaTasaDelParResponde404EnLaFecha() {
        when(tasas.findLatestFromUsd("COP", HOY)).thenReturn(Mono.empty());
        when(proveedor.latestFromUsd()).thenReturn(Mono.error(new IllegalStateException("caido")));

        StepVerifier.create(casoDeUso.resolve("USD", "COP", HOY))
                .expectErrorSatisfies(error -> {
                    esError(error, ErrorCategory.NOT_FOUND, ErrorCodes.NOT_FOUND, "date");
                    assertThat(((DomainException) error).getErrors())
                            .extracting(TextoEnEspanol::es)
                            .noneMatch(descripcion -> descripcion.contains("caido"));
                })
                .verify();
    }

    @Test
    void refrescarHoySinLaFilaDeHoyConsultaUnaVezYGuarda() {
        when(tasas.findLatestFromUsd("COP", HOY)).thenReturn(Mono.just(usdA("COP", "4050", HOY.minusDays(1))));
        when(proveedor.latestFromUsd()).thenReturn(Mono.just(Map.of("COP", new BigDecimal("4100"))));
        when(monedas.findActive()).thenReturn(Flux.just(CurrencyMother.cop()));
        when(tasas.saveFromUsd(any(), any())).thenReturn(Mono.empty());

        StepVerifier.create(casoDeUso.refreshToday(Set.of("COP", "USD"))).verifyComplete();

        verify(proveedor, times(1)).latestFromUsd();
        verify(tasas).saveFromUsd(HOY, Map.of("COP", new BigDecimal("4100")));
    }

    @Test
    void refrescarHoyConLaFilaDeHoyNoConsultaAlProveedor() {
        when(tasas.findLatestFromUsd("COP", HOY)).thenReturn(Mono.just(usdA("COP", "4100", HOY)));

        StepVerifier.create(casoDeUso.refreshToday(Set.of("COP"))).verifyComplete();

        verifyNoInteractions(proveedor);
    }

    @Test
    void refrescarHoySoloConDolaresNoBuscaNada() {
        StepVerifier.create(casoDeUso.refreshToday(Set.of("USD"))).verifyComplete();

        verifyNoInteractions(tasas, proveedor);
    }

    @Test
    void refrescarHoyConElProveedorCaidoCompletaSinGuardar() {
        when(tasas.findLatestFromUsd("COP", HOY)).thenReturn(Mono.empty());
        when(proveedor.latestFromUsd()).thenReturn(Mono.error(new TimeoutException()));

        StepVerifier.create(casoDeUso.refreshToday(Set.of("COP"))).verifyComplete();

        verify(tasas, never()).saveFromUsd(any(), any());
    }

    /** El reloj no avanza: la segunda resolucion cae dentro del intervalo de reintento (FA-121). */
    @Test
    void trasUnFalloDelProveedorLaSiguienteResolucionNoLoConsultaYUsaLaTasaAnterior() {
        when(tasas.findLatestFromUsd("COP", HOY)).thenReturn(Mono.just(usdA("COP", "4050", HOY.minusDays(1))));
        when(proveedor.latestFromUsd()).thenReturn(Mono.error(new TimeoutException()));

        StepVerifier.create(casoDeUso.resolve("USD", "COP", HOY)).expectNextCount(1).verifyComplete();
        StepVerifier.create(casoDeUso.resolve("USD", "COP", HOY))
                .assertNext(tasa -> {
                    assertThat(tasa.rate()).isEqualByComparingTo("4050");
                    assertThat(tasa.rateDate()).isEqualTo(HOY.minusDays(1));
                })
                .verifyComplete();

        verify(proveedor, times(1)).latestFromUsd();
    }

    @Test
    void trasUnaRespuestaSinLaMonedaPedidaLaSiguienteResolucionNoConsultaAlProveedor() {
        when(tasas.findLatestFromUsd("VES", HOY)).thenReturn(Mono.just(usdA("VES", "190", HOY.minusDays(1))));
        when(proveedor.latestFromUsd()).thenReturn(Mono.just(Map.of("COP", new BigDecimal("4100"))));
        when(monedas.findActive()).thenReturn(Flux.just(CurrencyMother.cop(), moneda("VES")));
        when(tasas.saveFromUsd(any(), any())).thenReturn(Mono.empty());

        StepVerifier.create(casoDeUso.resolve("USD", "VES", HOY)).expectNextCount(1).verifyComplete();
        StepVerifier.create(casoDeUso.resolve("USD", "VES", HOY))
                .assertNext(tasa -> {
                    assertThat(tasa.rate()).isEqualByComparingTo("190");
                    assertThat(tasa.rateDate()).isEqualTo(HOY.minusDays(1));
                })
                .verifyComplete();

        verify(proveedor, times(1)).latestFromUsd();
    }

    @Test
    void refrescarHoyTrasUnFalloDelProveedorNoLoConsulta() {
        when(tasas.findLatestFromUsd("COP", HOY)).thenReturn(Mono.empty());
        when(proveedor.latestFromUsd()).thenReturn(Mono.error(new TimeoutException()));

        StepVerifier.create(casoDeUso.refreshToday(Set.of("COP"))).verifyComplete();
        StepVerifier.create(casoDeUso.refreshToday(Set.of("COP"))).verifyComplete();

        verify(proveedor, times(1)).latestFromUsd();
    }

    @Test
    void unErrorAlGuardarLasTasasNoBloqueaLaSiguienteConsulta() {
        when(tasas.findLatestFromUsd("COP", HOY)).thenReturn(Mono.just(usdA("COP", "4050", HOY.minusDays(1))));
        when(proveedor.latestFromUsd()).thenReturn(Mono.just(Map.of("COP", new BigDecimal("4100"))));
        when(monedas.findActive()).thenReturn(Flux.just(CurrencyMother.cop()));
        when(tasas.saveFromUsd(any(), any()))
                .thenReturn(Mono.error(new IllegalStateException("base caida")), Mono.empty());

        StepVerifier.create(casoDeUso.resolve("USD", "COP", HOY)).expectError(IllegalStateException.class).verify();
        StepVerifier.create(casoDeUso.resolve("USD", "COP", HOY)).expectNextCount(1).verifyComplete();

        verify(proveedor, times(2)).latestFromUsd();
    }

    /** El repositorio da la mas antigua cuando no hay anterior (FA-122): la fecha de la tasa queda despues. */
    @Test
    void unaFechaAnteriorATodasLasTasasUsaLaMasAntiguaSinConsultarAlProveedor() {
        LocalDate antigua = LocalDate.of(2000, 1, 1);
        when(tasas.findLatestFromUsd("COP", antigua)).thenReturn(Mono.just(usdA("COP", "3900", HOY.minusDays(45))));

        StepVerifier.create(casoDeUso.resolve("USD", "COP", antigua))
                .assertNext(tasa -> {
                    assertThat(tasa.rate()).isEqualByComparingTo("3900");
                    assertThat(tasa.date()).isEqualTo(antigua);
                    assertThat(tasa.rateDate()).isEqualTo(HOY.minusDays(45));
                })
                .verifyComplete();

        verifyNoInteractions(proveedor);
    }

    @Test
    void unParSinNingunaTasaResponde404SinConsultarAlProveedorEnUnaFechaPasada() {
        LocalDate antigua = LocalDate.of(2000, 1, 1);
        when(tasas.findLatestFromUsd("COP", antigua)).thenReturn(Mono.empty());

        StepVerifier.create(casoDeUso.resolve("USD", "COP", antigua))
                .expectErrorSatisfies(error -> esError(error, ErrorCategory.NOT_FOUND, ErrorCodes.NOT_FOUND, "date"))
                .verify();

        verifyNoInteractions(proveedor);
    }

    @Test
    void rechazaElOrigenQueNoEstaActivoEnElCatalogo() {
        when(monedas.exists("XTS")).thenReturn(Mono.just(false));

        StepVerifier.create(casoDeUso.resolve("XTS", "COP", HOY))
                .expectErrorSatisfies(error -> esError(error, ErrorCategory.INVALID_INPUT, ErrorCodes.VALIDATION_ERROR, "from"))
                .verify();

        verifyNoInteractions(tasas, proveedor);
    }

    @Test
    void rechazaElDestinoQueNoEstaActivoEnElCatalogo() {
        when(monedas.exists("XTS")).thenReturn(Mono.just(false));

        StepVerifier.create(casoDeUso.resolve("USD", "XTS", HOY))
                .expectErrorSatisfies(error -> esError(error, ErrorCategory.INVALID_INPUT, ErrorCodes.VALIDATION_ERROR, "to"))
                .verify();

        verifyNoInteractions(tasas, proveedor);
    }

    @Test
    void peticionesConcurrentesDisparanUnaSolaLlamadaAlProveedorYResuelvenConLaTasaGuardada() {
        AtomicBoolean guardada = new AtomicBoolean(false);
        Sinks.One<Map<String, BigDecimal>> pendiente = Sinks.one();
        when(tasas.findLatestFromUsd("COP", HOY)).thenAnswer(inv -> Mono.just(
                guardada.get() ? usdA("COP", "4100", HOY) : usdA("COP", "4050", HOY.minusDays(1))));
        when(proveedor.latestFromUsd()).thenReturn(pendiente.asMono());
        when(monedas.findActive()).thenReturn(Flux.just(CurrencyMother.cop()));
        when(tasas.saveFromUsd(any(), any())).thenAnswer(inv -> {
            guardada.set(true);
            return Mono.empty();
        });

        StepVerifier.create(Flux.merge(
                        casoDeUso.resolve("USD", "COP", HOY),
                        casoDeUso.resolve("USD", "COP", HOY)))
                .expectSubscription()
                .then(() -> {
                    verify(proveedor, times(1)).latestFromUsd();
                    pendiente.tryEmitValue(Map.of("COP", new BigDecimal("4100")));
                })
                .assertNext(tasa -> {
                    assertThat(tasa.rate()).isEqualByComparingTo("4100");
                    assertThat(tasa.rateDate()).isEqualTo(HOY);
                })
                .assertNext(tasa -> {
                    assertThat(tasa.rate()).isEqualByComparingTo("4100");
                    assertThat(tasa.rateDate()).isEqualTo(HOY);
                })
                .verifyComplete();

        verify(proveedor, times(1)).latestFromUsd();
        verify(tasas, times(1)).saveFromUsd(HOY, Map.of("COP", new BigDecimal("4100")));
    }

    @Test
    void trasFalloDelProveedorEnLlamadasConcurrentesLiberaElVueloYReintentaCumplidoElIntervalo() {
        RelojMovible relojMovible = new RelojMovible(Instant.parse("2026-10-10T15:00:00Z"));
        ResolveExchangeRateUseCase usoConReloj = new ResolveExchangeRateUseCase(tasas, proveedor, monedas,
                new ConsultasAlProveedor(relojMovible, new TasasProperties(Duration.ofHours(1))), relojMovible);
        AtomicBoolean guardada = new AtomicBoolean(false);
        Sinks.One<Map<String, BigDecimal>> primerIntento = Sinks.one();
        when(tasas.findLatestFromUsd("COP", HOY)).thenAnswer(inv -> Mono.just(
                guardada.get() ? usdA("COP", "4100", HOY) : usdA("COP", "4050", HOY.minusDays(1))));
        when(proveedor.latestFromUsd()).thenReturn(
                primerIntento.asMono(),
                Mono.just(Map.of("COP", new BigDecimal("4100"))));
        lenient().when(monedas.findActive()).thenReturn(Flux.just(CurrencyMother.cop()));
        lenient().when(tasas.saveFromUsd(any(), any())).thenAnswer(inv -> {
            guardada.set(true);
            return Mono.empty();
        });

        StepVerifier.create(Flux.merge(
                        usoConReloj.resolve("USD", "COP", HOY),
                        usoConReloj.resolve("USD", "COP", HOY)))
                .expectSubscription()
                .then(() -> primerIntento.tryEmitError(new TimeoutException()))
                .assertNext(tasa -> {
                    assertThat(tasa.rate()).isEqualByComparingTo("4050");
                    assertThat(tasa.rateDate()).isEqualTo(HOY.minusDays(1));
                })
                .assertNext(tasa -> {
                    assertThat(tasa.rate()).isEqualByComparingTo("4050");
                    assertThat(tasa.rateDate()).isEqualTo(HOY.minusDays(1));
                })
                .verifyComplete();

        verify(proveedor, times(1)).latestFromUsd();
        verify(tasas, never()).saveFromUsd(any(), any());

        relojMovible.avanzar(Duration.ofMinutes(59));
        StepVerifier.create(usoConReloj.resolve("USD", "COP", HOY))
                .assertNext(tasa -> assertThat(tasa.rate()).isEqualByComparingTo("4050"))
                .verifyComplete();
        verify(proveedor, times(1)).latestFromUsd();

        relojMovible.avanzar(Duration.ofMinutes(1));
        StepVerifier.create(usoConReloj.resolve("USD", "COP", HOY))
                .assertNext(tasa -> {
                    assertThat(tasa.rate()).isEqualByComparingTo("4100");
                    assertThat(tasa.rateDate()).isEqualTo(HOY);
                })
                .verifyComplete();
        verify(proveedor, times(2)).latestFromUsd();
    }

    @Test
    void trasErrorAlGuardarEnLlamadasConcurrentesLiberaElVueloYPermiteReintentoInmediato() {
        AtomicBoolean guardada = new AtomicBoolean(false);
        Sinks.One<Void> primerGuardado = Sinks.one();
        when(tasas.findLatestFromUsd("COP", HOY)).thenAnswer(inv -> Mono.just(
                guardada.get() ? usdA("COP", "4100", HOY) : usdA("COP", "4050", HOY.minusDays(1))));
        when(proveedor.latestFromUsd()).thenReturn(Mono.just(Map.of("COP", new BigDecimal("4100"))));
        when(monedas.findActive()).thenReturn(Flux.just(CurrencyMother.cop()));
        when(tasas.saveFromUsd(any(), any()))
                .thenReturn(primerGuardado.asMono())
                .thenAnswer(inv -> {
                    guardada.set(true);
                    return Mono.empty();
                });

        StepVerifier.create(Flux.merge(
                        casoDeUso.resolve("USD", "COP", HOY),
                        casoDeUso.resolve("USD", "COP", HOY)))
                .expectSubscription()
                .then(() -> primerGuardado.tryEmitError(new IllegalStateException("base caida")))
                .expectError(IllegalStateException.class)
                .verify();

        verify(proveedor, times(1)).latestFromUsd();

        StepVerifier.create(casoDeUso.resolve("USD", "COP", HOY))
                .assertNext(tasa -> {
                    assertThat(tasa.rate()).isEqualByComparingTo("4100");
                    assertThat(tasa.rateDate()).isEqualTo(HOY);
                })
                .verifyComplete();

        verify(proveedor, times(2)).latestFromUsd();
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
            return RELOJ.getZone();
        }

        @Override
        public Clock withZone(ZoneId zone) {
            throw new UnsupportedOperationException();
        }
    }
}
