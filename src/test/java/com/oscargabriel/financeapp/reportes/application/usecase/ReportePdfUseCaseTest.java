package com.oscargabriel.financeapp.reportes.application.usecase;

import static com.oscargabriel.financeapp.reportes.support.ResumenMother.DESDE;
import static com.oscargabriel.financeapp.reportes.support.ResumenMother.HASTA;
import static com.oscargabriel.financeapp.reportes.support.ResumenMother.datosDelMes;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.Locale;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.oscargabriel.financeapp.compartido.domain.exceptions.DomainException;
import com.oscargabriel.financeapp.compartido.domain.model.DateFormat;
import com.oscargabriel.financeapp.compartido.domain.model.NumberFormat;
import com.oscargabriel.financeapp.compartido.domain.exceptions.ErrorCategory;
import com.oscargabriel.financeapp.compartido.domain.exceptions.ErrorCodes;
import com.oscargabriel.financeapp.compartido.support.TextosReales;
import com.oscargabriel.financeapp.reportes.domain.model.DatosDelResumen;
import com.oscargabriel.financeapp.reportes.domain.model.MovimientosDelResumen;
import com.oscargabriel.financeapp.reportes.domain.model.PreferenciasDelResumen;
import com.oscargabriel.financeapp.reportes.domain.model.VistaDelResumen;
import com.oscargabriel.financeapp.reportes.domain.port.out.DatosDelResumenPort;
import com.oscargabriel.financeapp.reportes.domain.port.out.GeneradorDePdfPort;

import reactor.core.publisher.Mono;
import reactor.core.scheduler.Schedulers;
import reactor.test.StepVerifier;

@ExtendWith(MockitoExtension.class)
class ReportePdfUseCaseTest {

    private static final UUID USUARIO = UUID.fromString("10000000-0000-7000-8000-000000000001");
    private static final Instant AHORA = Instant.parse("2026-10-15T15:00:00Z");
    private static final byte[] PDF = {'%', 'P', 'D', 'F', 1, 2, 3};

    @Mock
    private DatosDelResumenPort datos;

    @Mock
    private GeneradorDePdfPort generador;

    private ReportePdfUseCase casoDeUso;

    @BeforeEach
    void setUp() {
        casoDeUso = casoDeUsoCon(AHORA);
    }

    private ReportePdfUseCase casoDeUsoCon(Instant instante) {
        return new ReportePdfUseCase(datos, generador, TextosReales.puerto(), Clock.fixed(instante, ZoneOffset.UTC));
    }

    @Test
    void unRangoInvertidoSaleComoErrorEnFromSinConsultarNiGenerar() {
        StepVerifier.create(casoDeUso.resumen(USUARIO, HASTA, DESDE, Locale.of("es")))
                .expectErrorSatisfies(e -> {
                    assertThat(e).isInstanceOf(DomainException.class);
                    DomainException domain = (DomainException) e;
                    assertThat(domain.getCategory()).isEqualTo(ErrorCategory.INVALID_INPUT);
                    assertThat(domain.getErrors())
                            .extracting(err -> err.field(), err -> err.code(), err -> err.clave())
                            .containsExactly(tuple("from", ErrorCodes.VALIDATION_ERROR.getCode(),
                                    "error.reporte.fecha-inicial-posterior"));
                })
                .verify();

        verifyNoInteractions(datos, generador);
    }

    @Test
    void generaElPdfConElNombreEnEspanolYElContenidoTalCual() {
        dadoDatos(datosDelMes());
        when(generador.resumen(any())).thenReturn(PDF);

        StepVerifier.create(casoDeUso.resumen(USUARIO, DESDE, HASTA, Locale.of("es")))
                .assertNext(pdf -> {
                    assertThat(pdf.nombreDeArchivo()).isEqualTo("resumen-2026-10-01-2026-10-31.pdf");
                    assertThat(pdf.contenido()).isSameAs(PDF);
                })
                .verifyComplete();
    }

    @Test
    void elNombreDelArchivoEnInglesEmpiezaPorSummary() {
        dadoDatos(datosDelMes());
        when(generador.resumen(any())).thenReturn(PDF);

        StepVerifier.create(casoDeUso.resumen(USUARIO, DESDE, HASTA, Locale.of("en")))
                .assertNext(pdf -> assertThat(pdf.nombreDeArchivo()).isEqualTo("summary-2026-10-01-2026-10-31.pdf"))
                .verifyComplete();
    }

    @Test
    void enInglesConFormatosCruzados() {
        dadoDatos(datosDelMes(DateFormat.DMY, NumberFormat.DOT_COMMA));
        when(generador.resumen(any())).thenReturn(PDF);
        ArgumentCaptor<VistaDelResumen> vista = ArgumentCaptor.forClass(VistaDelResumen.class);

        StepVerifier.create(casoDeUso.resumen(USUARIO, DESDE, HASTA, Locale.of("en")))
                .assertNext(pdf -> assertThat(pdf.nombreDeArchivo()).isEqualTo("summary-2026-10-01-2026-10-31.pdf"))
                .verifyComplete();

        verify(generador).resumen(vista.capture());
        assertThat(vista.getValue().titulo()).isEqualTo("General summary");
        assertThat(vista.getValue().ingresos()).isEqualTo("5.300.000 COP");
        assertThat(vista.getValue().rango()).isEqualTo("01/10/2026 – 31/10/2026");
    }

    @Test
    void cadaPeticionUsaLosFormatosQueTraenSusDatos() {
        DatosDelResumen primero = datosDelMes(DateFormat.DMY, NumberFormat.DOT_COMMA);
        DatosDelResumen segundo = datosDelMes(DateFormat.ISO, NumberFormat.DOT_COMMA);
        when(datos.preferencias(USUARIO)).thenReturn(
                Mono.just(new PreferenciasDelResumen(primero.zona(), primero.fechas(), primero.numeros())),
                Mono.just(new PreferenciasDelResumen(segundo.zona(), segundo.fechas(), segundo.numeros())));
        when(datos.movimientos(USUARIO, DESDE, HASTA)).thenReturn(
                Mono.just(new MovimientosDelResumen(primero.monedaBase(), primero.movimientos())),
                Mono.just(new MovimientosDelResumen(segundo.monedaBase(), segundo.movimientos())));
        when(generador.resumen(any())).thenReturn(PDF);
        ArgumentCaptor<VistaDelResumen> vista = ArgumentCaptor.forClass(VistaDelResumen.class);

        StepVerifier.create(casoDeUso.resumen(USUARIO, DESDE, HASTA, Locale.of("es"))).expectNextCount(1)
                .verifyComplete();
        StepVerifier.create(casoDeUso.resumen(USUARIO, DESDE, HASTA, Locale.of("es"))).expectNextCount(1)
                .verifyComplete();

        verify(generador, times(2)).resumen(vista.capture());
        assertThat(vista.getAllValues()).extracting(VistaDelResumen::rango)
                .containsExactly("01/10/2026 – 31/10/2026", "2026-10-01 – 2026-10-31");
    }

    @Test
    void conDmyTextEnUnHiloNoBloqueanteNoBloquea() {
        DatosDelResumen d = datosDelMes(DateFormat.DMY_TEXT, NumberFormat.DOT_COMMA);
        when(datos.preferencias(USUARIO))
                .thenReturn(Mono.just(new PreferenciasDelResumen(d.zona(), d.fechas(), d.numeros())));
        when(datos.movimientos(USUARIO, DESDE, HASTA)).thenReturn(
                Mono.just(new MovimientosDelResumen(d.monedaBase(), d.movimientos())).publishOn(Schedulers.parallel()));
        when(generador.resumen(any())).thenReturn(PDF);
        ArgumentCaptor<VistaDelResumen> vista = ArgumentCaptor.forClass(VistaDelResumen.class);

        StepVerifier.create(casoDeUso.resumen(USUARIO, DESDE, HASTA, Locale.of("es"))).expectNextCount(1)
                .verifyComplete();

        verify(generador).resumen(vista.capture());
        assertThat(vista.getValue().rango()).isEqualTo("01/oct/2026 – 31/oct/2026");
    }

    @Test
    void elGeneradorRecibeLaVistaDelResumenEnElIdiomaPedido() {
        dadoDatos(datosDelMes(DateFormat.MDY, NumberFormat.COMMA_DOT));
        when(generador.resumen(any())).thenReturn(PDF);
        ArgumentCaptor<VistaDelResumen> vista = ArgumentCaptor.forClass(VistaDelResumen.class);

        StepVerifier.create(casoDeUso.resumen(USUARIO, DESDE, HASTA, Locale.of("en"))).expectNextCount(1)
                .verifyComplete();

        verify(generador).resumen(vista.capture());
        assertThat(vista.getValue().titulo()).isEqualTo("General summary");
        assertThat(vista.getValue().ingresos()).isEqualTo("5,300,000 COP");
        assertThat(vista.getValue().gastos()).isEqualTo("1,241,500.75 COP");
        assertThat(vista.getValue().neto()).isEqualTo("4,058,499.25 COP");
        assertThat(vista.getValue().movimientos()).isEqualTo("3");
    }

    @Test
    void fechaInicialAnteriorAlMinimoSaleEnFromSinConsultarNada() {
        LocalDate desde = LocalDate.of(1999, 12, 31);

        StepVerifier.create(casoDeUso.resumen(USUARIO, desde, HASTA, Locale.of("es")))
                .expectErrorSatisfies(e -> {
                    assertThat(e).isInstanceOf(DomainException.class);
                    DomainException domain = (DomainException) e;
                    assertThat(domain.getCategory()).isEqualTo(ErrorCategory.INVALID_INPUT);
                    assertThat(domain.getErrors())
                            .extracting(err -> err.field(), err -> err.code(), err -> err.clave())
                            .containsExactly(tuple("from", ErrorCodes.VALIDATION_ERROR.getCode(),
                                    "error.reporte.fecha-inicial-minima"));
                    var error = domain.getErrors().get(0);
                    assertThat(TextosReales.puerto().texto(error.clave(), error.argumentos(), Locale.of("es")))
                            .isEqualTo("La fecha inicial (1999-12-31) no puede ser anterior a 2000-01-01");
                    assertThat(TextosReales.puerto().texto(error.clave(), error.argumentos(), Locale.of("en")))
                            .isEqualTo("Start date (1999-12-31) cannot be earlier than 2000-01-01");
                })
                .verify();

        verifyNoInteractions(datos, generador);
    }

    @Test
    void fechaFinalPosteriorAlMaximoSaleEnToSinConsultarMovimientosNiGenerarPdf() {
        DatosDelResumen d = datosDelMes();
        when(datos.preferencias(USUARIO))
                .thenReturn(Mono.just(new PreferenciasDelResumen(d.zona(), d.fechas(), d.numeros())));
        LocalDate hasta = LocalDate.of(2027, 10, 16);

        StepVerifier.create(casoDeUso.resumen(USUARIO, DESDE, hasta, Locale.of("es")))
                .expectErrorSatisfies(e -> {
                    assertThat(e).isInstanceOf(DomainException.class);
                    DomainException domain = (DomainException) e;
                    assertThat(domain.getCategory()).isEqualTo(ErrorCategory.INVALID_INPUT);
                    assertThat(domain.getErrors())
                            .extracting(err -> err.field(), err -> err.code(), err -> err.clave())
                            .containsExactly(tuple("to", ErrorCodes.VALIDATION_ERROR.getCode(),
                                    "error.reporte.fecha-final-maxima"));
                    var error = domain.getErrors().get(0);
                    assertThat(TextosReales.puerto().texto(error.clave(), error.argumentos(), Locale.of("es")))
                            .isEqualTo("La fecha final (2027-10-16) no puede ser posterior a 2027-10-15");
                    assertThat(TextosReales.puerto().texto(error.clave(), error.argumentos(), Locale.of("en")))
                            .isEqualTo("End date (2027-10-16) cannot be later than 2027-10-15");
                })
                .verify();

        verify(datos).preferencias(USUARIO);
        verifyNoMoreInteractions(datos);
        verifyNoInteractions(generador);
    }

    @Test
    void enElBordeDeCambioDeDiaUsaLaZonaDelUsuarioParaCalcularElMaximo() {
        DatosDelResumen d = datosDelMes();
        when(datos.preferencias(USUARIO))
                .thenReturn(Mono.just(new PreferenciasDelResumen(d.zona(), d.fechas(), d.numeros())));
        ReportePdfUseCase enBordeUtc = casoDeUsoCon(Instant.parse("2026-10-16T04:30:00Z"));
        LocalDate hasta = LocalDate.of(2027, 10, 16);

        StepVerifier.create(enBordeUtc.resumen(USUARIO, DESDE, hasta, Locale.of("es")))
                .expectErrorSatisfies(e -> {
                    assertThat(e).isInstanceOf(DomainException.class);
                    DomainException domain = (DomainException) e;
                    assertThat(domain.getErrors())
                            .extracting(err -> err.field(), err -> err.code(), err -> err.clave())
                            .containsExactly(tuple("to", ErrorCodes.VALIDATION_ERROR.getCode(),
                                    "error.reporte.fecha-final-maxima"));
                })
                .verify();

        verify(datos).preferencias(USUARIO);
        verifyNoMoreInteractions(datos);
        verifyNoInteractions(generador);
    }

    @Test
    void permiteLosExtremosDelRangoAbsolutoSinTopeDeAncho() {
        LocalDate minimo = LocalDate.of(2000, 1, 1);
        LocalDate maximo = LocalDate.of(2027, 10, 15);
        dadoDatos(datosDelMes(), minimo, maximo);
        when(generador.resumen(any())).thenReturn(PDF);

        StepVerifier.create(casoDeUso.resumen(USUARIO, minimo, maximo, Locale.of("es")))
                .assertNext(pdf -> {
                    assertThat(pdf.nombreDeArchivo()).isEqualTo("resumen-2000-01-01-2027-10-15.pdf");
                    assertThat(pdf.contenido()).isSameAs(PDF);
                })
                .verifyComplete();
    }

    @Test
    void ejecutaElArmadoYElRenderEnBoundedElasticDesdeSchedulersParallel() {
        DatosDelResumen d = datosDelMes();
        when(datos.preferencias(USUARIO))
                .thenReturn(Mono.just(new PreferenciasDelResumen(d.zona(), d.fechas(), d.numeros()))
                        .publishOn(Schedulers.parallel()));
        when(datos.movimientos(USUARIO, DESDE, HASTA))
                .thenReturn(Mono.just(new MovimientosDelResumen(d.monedaBase(), d.movimientos()))
                        .publishOn(Schedulers.parallel()));
        when(generador.resumen(any())).thenAnswer(inv -> {
            assertThat(Thread.currentThread().getName()).startsWith("boundedElastic-");
            return PDF;
        });

        StepVerifier.create(casoDeUso.resumen(USUARIO, DESDE, HASTA, Locale.of("es")))
                .assertNext(pdf -> assertThat(pdf.contenido()).isSameAs(PDF))
                .verifyComplete();
    }

    private void dadoDatos(DatosDelResumen d) {
        dadoDatos(d, DESDE, HASTA);
    }

    private void dadoDatos(DatosDelResumen d, LocalDate desde, LocalDate hasta) {
        when(datos.preferencias(USUARIO))
                .thenReturn(Mono.just(new PreferenciasDelResumen(d.zona(), d.fechas(), d.numeros())));
        when(datos.movimientos(USUARIO, desde, hasta))
                .thenReturn(Mono.just(new MovimientosDelResumen(d.monedaBase(), d.movimientos())));
    }
}
