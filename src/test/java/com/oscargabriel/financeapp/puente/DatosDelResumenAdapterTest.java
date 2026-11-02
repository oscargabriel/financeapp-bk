package com.oscargabriel.financeapp.puente;

import static com.oscargabriel.financeapp.core.support.ReportMother.AHORA;
import static com.oscargabriel.financeapp.core.support.ReportMother.DESDE;
import static com.oscargabriel.financeapp.core.support.ReportMother.HASTA;
import static com.oscargabriel.financeapp.core.support.ReportMother.MERCADO_ID;
import static com.oscargabriel.financeapp.core.support.ReportMother.SALARIO_ID;
import static com.oscargabriel.financeapp.core.support.ReportMother.USER_ID;
import static com.oscargabriel.financeapp.core.support.ReportMother.sinFiltros;
import static com.oscargabriel.financeapp.core.support.ReportMother.unGasto;
import static com.oscargabriel.financeapp.core.support.ReportMother.unGastoConvertido;
import static com.oscargabriel.financeapp.core.support.ReportMother.unIngreso;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.ZoneId;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.oscargabriel.financeapp.compartido.domain.model.DateFormat;
import com.oscargabriel.financeapp.compartido.domain.model.NumberFormat;
import com.oscargabriel.financeapp.core.domain.model.ReportedTransaction;
import com.oscargabriel.financeapp.core.domain.model.TransactionReport;
import com.oscargabriel.financeapp.core.domain.model.TransactionType;
import com.oscargabriel.financeapp.core.domain.port.in.TransactionReportPort;
import com.oscargabriel.financeapp.core.domain.model.UserProfile;
import com.oscargabriel.financeapp.core.domain.port.in.UserPort;
import com.oscargabriel.financeapp.core.support.UserMother;
import com.oscargabriel.financeapp.reportes.domain.model.MovimientoDelResumen;
import com.oscargabriel.financeapp.reportes.domain.model.TipoDelResumen;

import reactor.core.publisher.Mono;
import reactor.test.StepVerifier;

@ExtendWith(MockitoExtension.class)
class DatosDelResumenAdapterTest {

    @Mock
    private TransactionReportPort reportes;

    @Mock
    private UserPort usuarios;

    @InjectMocks
    private DatosDelResumenAdapter puente;

    @Test
    void pideSoloIngresosYGastosSinFiltrosParaElUsuarioRecibido() {
        dadoElReporte(List.of());

        StepVerifier.create(puente.datos(USER_ID, DESDE, HASTA)).expectNextCount(1).verifyComplete();

        verify(reportes).transactions(USER_ID, DESDE, HASTA, Set.of(), Set.of(),
                EnumSet.of(TransactionType.INCOME, TransactionType.EXPENSE));
        verify(usuarios).get(USER_ID);
    }

    @Test
    void unProgramadoNoLlega() {
        ReportedTransaction programado = unGasto(MERCADO_ID, "Mercado", "99000.0000", "2026-10-15T15:00:00Z");
        dadoElReporte(List.of(unGasto(MERCADO_ID, "Mercado", "10000.0000", "2026-09-10T15:00:00Z"), programado));

        StepVerifier.create(puente.datos(USER_ID, DESDE, HASTA))
                .assertNext(datos -> assertThat(datos.movimientos())
                        .extracting(MovimientoDelResumen::montoBase)
                        .containsExactly(new BigDecimal("10000.0000")))
                .verifyComplete();
    }

    @Test
    void traduceCadaCampoYLaZonaDelUsuario() {
        ReportedTransaction ingreso = unIngreso("5300000.0000", "2026-09-05T15:00:00Z");
        ReportedTransaction convertido = unGastoConvertido("2026-09-20T15:00:00Z");
        dadoElReporte(List.of(ingreso, convertido));

        StepVerifier.create(puente.datos(USER_ID, DESDE, HASTA))
                .assertNext(datos -> {
                    assertThat(datos.monedaBase()).isEqualTo("COP");
                    assertThat(datos.zona()).isEqualTo(ZoneId.of("America/Bogota"));
                    assertThat(datos.movimientos()).containsExactly(
                            new MovimientoDelResumen(Instant.parse("2026-09-20T15:00:00Z"), TipoDelResumen.GASTO,
                                    "Gasto convertido", MERCADO_ID, "Mercado", "Efectivo",
                                    new BigDecimal("41000.0000"), new BigDecimal("10.0000"), "USD"),
                            new MovimientoDelResumen(Instant.parse("2026-09-05T15:00:00Z"), TipoDelResumen.INGRESO,
                                    "Ingreso", SALARIO_ID, "Salario", "Efectivo", new BigDecimal("5300000.0000"),
                                    new BigDecimal("5300000.0000"), "COP"));
                })
                .verifyComplete();
    }

    @Test
    void traeLosFormatosDelPerfil() {
        dadoElReporte(List.of(), UserMother.unPerfilConFormatos());

        StepVerifier.create(puente.datos(USER_ID, DESDE, HASTA))
                .assertNext(datos -> {
                    assertThat(datos.fechas()).isEqualTo(DateFormat.ISO);
                    assertThat(datos.numeros()).isEqualTo(NumberFormat.COMMA_DOT);
                })
                .verifyComplete();
    }

    @Test
    void elErrorDelCoreSePropaga() {
        when(reportes.transactions(any(), any(), any(), any(), any(), any()))
                .thenReturn(Mono.error(new IllegalStateException("falla del core")));
        when(usuarios.get(USER_ID)).thenReturn(Mono.just(UserMother.conPlan(UserMother.unPerfil())));

        StepVerifier.create(puente.datos(USER_ID, DESDE, HASTA))
                .expectErrorMessage("falla del core")
                .verify();
    }

    private void dadoElReporte(List<ReportedTransaction> movimientos) {
        dadoElReporte(movimientos, UserMother.unPerfil());
    }

    private void dadoElReporte(List<ReportedTransaction> movimientos, UserProfile perfil) {
        TransactionReport reporte = TransactionReport.of("COP", sinFiltros(), movimientos, AHORA);
        when(reportes.transactions(any(UUID.class), any(), any(), any(), any(), any()))
                .thenReturn(Mono.just(reporte));
        when(usuarios.get(USER_ID)).thenReturn(Mono.just(UserMother.conPlan(perfil)));
    }
}
