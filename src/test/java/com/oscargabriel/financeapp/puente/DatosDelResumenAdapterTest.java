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
import static org.mockito.Mockito.verifyNoInteractions;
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
    void preferenciasTraeLaZonaYLosFormatosDelPerfilSinConsultarMovimientos() {
        when(usuarios.get(USER_ID)).thenReturn(Mono.just(UserMother.conPlan(UserMother.unPerfilConFormatos())));

        StepVerifier.create(puente.preferencias(USER_ID))
                .assertNext(pref -> {
                    assertThat(pref.zona()).isEqualTo(ZoneId.of("America/Bogota"));
                    assertThat(pref.fechas()).isEqualTo(DateFormat.ISO);
                    assertThat(pref.numeros()).isEqualTo(NumberFormat.COMMA_DOT);
                })
                .verifyComplete();

        verify(usuarios).get(USER_ID);
        verifyNoInteractions(reportes);
    }

    @Test
    void preferenciasPropagaElErrorDelCore() {
        when(usuarios.get(USER_ID)).thenReturn(Mono.error(new IllegalStateException("falla del usuario")));

        StepVerifier.create(puente.preferencias(USER_ID))
                .expectErrorMessage("falla del usuario")
                .verify();
    }

    @Test
    void movimientosPideSoloIngresosYGastosSinFiltrosParaElUsuarioRecibido() {
        dadoElReporte(List.of());

        StepVerifier.create(puente.movimientos(USER_ID, DESDE, HASTA)).expectNextCount(1).verifyComplete();

        verify(reportes).transactions(USER_ID, DESDE, HASTA, Set.of(), Set.of(),
                EnumSet.of(TransactionType.INCOME, TransactionType.EXPENSE));
        verifyNoInteractions(usuarios);
    }

    @Test
    void unProgramadoNoLlega() {
        ReportedTransaction programado = unGasto(MERCADO_ID, "Mercado", "99000.0000", "2026-10-15T15:00:00Z");
        dadoElReporte(List.of(unGasto(MERCADO_ID, "Mercado", "10000.0000", "2026-09-10T15:00:00Z"), programado));

        StepVerifier.create(puente.movimientos(USER_ID, DESDE, HASTA))
                .assertNext(movs -> assertThat(movs.movimientos())
                        .extracting(MovimientoDelResumen::montoBase)
                        .containsExactly(new BigDecimal("10000.0000")))
                .verifyComplete();
    }

    @Test
    void traduceCadaCampoYLaMonedaBase() {
        ReportedTransaction ingreso = unIngreso("5300000.0000", "2026-09-05T15:00:00Z");
        ReportedTransaction convertido = unGastoConvertido("2026-09-20T15:00:00Z");
        dadoElReporte(List.of(ingreso, convertido));

        StepVerifier.create(puente.movimientos(USER_ID, DESDE, HASTA))
                .assertNext(movs -> {
                    assertThat(movs.monedaBase()).isEqualTo("COP");
                    assertThat(movs.movimientos()).containsExactly(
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
    void movimientosPropagaElErrorDelCore() {
        when(reportes.transactions(any(), any(), any(), any(), any(), any()))
                .thenReturn(Mono.error(new IllegalStateException("falla del core")));

        StepVerifier.create(puente.movimientos(USER_ID, DESDE, HASTA))
                .expectErrorMessage("falla del core")
                .verify();
    }

    private void dadoElReporte(List<ReportedTransaction> movimientos) {
        TransactionReport reporte = TransactionReport.of("COP", sinFiltros(), movimientos, AHORA);
        when(reportes.transactions(any(UUID.class), any(), any(), any(), any(), any()))
                .thenReturn(Mono.just(reporte));
    }
}
