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
import static org.mockito.Mockito.when;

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
import com.oscargabriel.financeapp.reportes.domain.model.VistaDelResumen;
import com.oscargabriel.financeapp.reportes.domain.port.out.DatosDelResumenPort;
import com.oscargabriel.financeapp.reportes.domain.port.out.GeneradorDePdfPort;

import reactor.core.publisher.Mono;
import reactor.core.scheduler.Schedulers;
import reactor.test.StepVerifier;

@ExtendWith(MockitoExtension.class)
class ReportePdfUseCaseTest {

    private static final UUID USUARIO = UUID.fromString("10000000-0000-7000-8000-000000000001");
    private static final byte[] PDF = {'%', 'P', 'D', 'F', 1, 2, 3};

    @Mock
    private DatosDelResumenPort datos;

    @Mock
    private GeneradorDePdfPort generador;

    private ReportePdfUseCase casoDeUso;

    @BeforeEach
    void setUp() {
        casoDeUso = new ReportePdfUseCase(datos, generador, TextosReales.puerto());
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
        when(datos.datos(USUARIO, DESDE, HASTA)).thenReturn(Mono.just(datosDelMes()));
        when(generador.resumen(any())).thenReturn(Mono.just(PDF));

        StepVerifier.create(casoDeUso.resumen(USUARIO, DESDE, HASTA, Locale.of("es")))
                .assertNext(pdf -> {
                    assertThat(pdf.nombreDeArchivo()).isEqualTo("resumen-2026-10-01-2026-10-31.pdf");
                    assertThat(pdf.contenido()).isSameAs(PDF);
                })
                .verifyComplete();
    }

    @Test
    void elNombreDelArchivoEnInglesEmpiezaPorSummary() {
        when(datos.datos(USUARIO, DESDE, HASTA)).thenReturn(Mono.just(datosDelMes()));
        when(generador.resumen(any())).thenReturn(Mono.just(PDF));

        StepVerifier.create(casoDeUso.resumen(USUARIO, DESDE, HASTA, Locale.of("en")))
                .assertNext(pdf -> assertThat(pdf.nombreDeArchivo()).isEqualTo("summary-2026-10-01-2026-10-31.pdf"))
                .verifyComplete();
    }

    @Test
    void enInglesConFormatosCruzados() {
        when(datos.datos(USUARIO, DESDE, HASTA))
                .thenReturn(Mono.just(datosDelMes(DateFormat.DMY, NumberFormat.DOT_COMMA)));
        when(generador.resumen(any())).thenReturn(Mono.just(PDF));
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
        when(datos.datos(USUARIO, DESDE, HASTA)).thenReturn(
                Mono.just(datosDelMes(DateFormat.DMY, NumberFormat.DOT_COMMA)),
                Mono.just(datosDelMes(DateFormat.ISO, NumberFormat.DOT_COMMA)));
        when(generador.resumen(any())).thenReturn(Mono.just(PDF));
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
        when(datos.datos(USUARIO, DESDE, HASTA)).thenReturn(
                Mono.just(datosDelMes(DateFormat.DMY_TEXT, NumberFormat.DOT_COMMA)).publishOn(Schedulers.parallel()));
        when(generador.resumen(any())).thenReturn(Mono.just(PDF));
        ArgumentCaptor<VistaDelResumen> vista = ArgumentCaptor.forClass(VistaDelResumen.class);

        StepVerifier.create(casoDeUso.resumen(USUARIO, DESDE, HASTA, Locale.of("es"))).expectNextCount(1)
                .verifyComplete();

        verify(generador).resumen(vista.capture());
        assertThat(vista.getValue().rango()).isEqualTo("01/oct/2026 – 31/oct/2026");
    }

    @Test
    void elGeneradorRecibeLaVistaDelResumenEnElIdiomaPedido() {
        when(datos.datos(USUARIO, DESDE, HASTA))
                .thenReturn(Mono.just(datosDelMes(DateFormat.MDY, NumberFormat.COMMA_DOT)));
        when(generador.resumen(any())).thenReturn(Mono.just(PDF));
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
}
