package com.oscargabriel.financeapp.core.application.usecase;

import static com.oscargabriel.financeapp.core.support.UserMother.unPerfil;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Instant;
import java.time.YearMonth;
import java.time.ZoneId;
import java.time.ZoneOffset;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Captor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.oscargabriel.financeapp.compartido.domain.exceptions.DomainError;
import com.oscargabriel.financeapp.compartido.domain.exceptions.DomainException;
import com.oscargabriel.financeapp.compartido.domain.exceptions.ErrorCategory;
import com.oscargabriel.financeapp.compartido.domain.exceptions.ErrorCodes;
import com.oscargabriel.financeapp.compartido.domain.model.PreferenciasDeLaPeticion;
import com.oscargabriel.financeapp.core.domain.model.MonthRange;
import com.oscargabriel.financeapp.core.domain.port.out.MonthlySpendingQueryPort;
import com.oscargabriel.financeapp.core.domain.port.out.UserRepositoryPort;
import com.oscargabriel.financeapp.core.support.MonthlySpendingMother;

import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;
import reactor.test.StepVerifier;

@ExtendWith(MockitoExtension.class)
class GetMonthlySpendingUseCaseTest {

    /** 15 de septiembre de 2026, 10:00 en Bogota: el mes actual del caso de uso es 2026-09. */
    private static final Clock RELOJ = Clock.fixed(
            Instant.parse("2026-09-15T15:00:00Z"), ZoneId.of("America/Bogota"));

    @Mock
    private MonthlySpendingQueryPort query;

    @Mock
    private UserRepositoryPort usuarios;

    @Mock
    private SeriesAlDia alDia;

    @BeforeEach
    void seriesAlDia() {
        lenient().when(alDia.ponerAlDia(any())).thenReturn(Mono.empty());
        lenient().when(usuarios.findActiveProfile(any())).thenReturn(Mono.just(unPerfil()));
    }

    @Captor
    private ArgumentCaptor<MonthRange> rangoCapturado;

    @Test
    void consultaLosDoceMesesQueTerminanEnElMesActualCuandoNoLleganExtremos() {
        when(query.findByUserAndRange(eq(MonthlySpendingMother.USER_ID), any())).thenReturn(Flux.empty());

        StepVerifier.create(useCase().get(MonthlySpendingMother.USER_ID, null, null))
                .verifyComplete();

        org.mockito.Mockito.verify(query)
                .findByUserAndRange(eq(MonthlySpendingMother.USER_ID), rangoCapturado.capture());
        assertThat(rangoCapturado.getValue().from()).isEqualTo(YearMonth.of(2025, 10));
        assertThat(rangoCapturado.getValue().to()).isEqualTo(YearMonth.of(2026, 9));
    }

    @Test
    void consultaElRangoRecibidoCuandoLleganLosDosExtremos() {
        when(query.findByUserAndRange(eq(MonthlySpendingMother.USER_ID), any())).thenReturn(Flux.empty());

        StepVerifier.create(useCase().get(
                        MonthlySpendingMother.USER_ID, YearMonth.of(2026, 1), YearMonth.of(2026, 3)))
                .verifyComplete();

        org.mockito.Mockito.verify(query)
                .findByUserAndRange(eq(MonthlySpendingMother.USER_ID), rangoCapturado.capture());
        assertThat(rangoCapturado.getValue())
                .isEqualTo(new MonthRange(YearMonth.of(2026, 1), YearMonth.of(2026, 3)));
    }

    @Test
    void emiteLosMesesEnElOrdenQueEntregaLaVista() {
        when(query.findByUserAndRange(eq(MonthlySpendingMother.USER_ID), any())).thenReturn(
                Flux.just(
                        MonthlySpendingMother.unMesConMeta(YearMonth.of(2026, 9)),
                        MonthlySpendingMother.unMesSinMeta(YearMonth.of(2026, 8))));

        StepVerifier.create(useCase().get(MonthlySpendingMother.USER_ID, null, null))
                .assertNext(mes -> assertThat(mes.periodMonth()).isEqualTo(YearMonth.of(2026, 9)))
                .assertNext(mes -> assertThat(mes.periodMonth()).isEqualTo(YearMonth.of(2026, 8)))
                .verifyComplete();
    }

    @Test
    void emiteBadRequestCuandoElInicioEsPosteriorAlFin() {
        StepVerifier.create(useCase().get(
                        MonthlySpendingMother.USER_ID, YearMonth.of(2026, 5), YearMonth.of(2026, 1)))
                .verifyErrorSatisfies(error -> {
                    assertThat(error).isInstanceOf(DomainException.class);
                    DomainException bre = (DomainException) error;
                    assertThat(bre.getCategory()).isEqualTo(ErrorCategory.INVALID_INPUT);
                    assertThat(bre.getErrors())
                            .singleElement()
                            .satisfies(detalle -> {
                                assertThat(detalle.code()).isEqualTo(ErrorCodes.VALIDATION_ERROR.getCode());
                                assertThat(detalle.field()).isEqualTo("from");
                            });
                });
    }

    @Test
    void noConsultaLaVistaCuandoElRangoEsInvalido() {
        StepVerifier.create(useCase().get(
                        MonthlySpendingMother.USER_ID, YearMonth.of(2026, 5), YearMonth.of(2026, 1)))
                .verifyError(DomainException.class);

        org.mockito.Mockito.verifyNoInteractions(query, alDia);
    }

    /** El gasto incluye las ocurrencias atrasadas de las series sin fin: se lee despues de crearlas (FA-107). */
    @Test
    void poneAlDiaLasSeriesAntesDeConsultarLaVista() {
        when(alDia.ponerAlDia(MonthlySpendingMother.USER_ID)).thenReturn(Mono.error(new IllegalStateException("sin base")));

        StepVerifier.create(useCase().get(MonthlySpendingMother.USER_ID, null, null))
                .verifyError(IllegalStateException.class);

        org.mockito.Mockito.verifyNoInteractions(query);
    }

    @Test
    void rechazaFromAnteriorAlMinimoSinConsultarNiActualizarSeries() {
        verificaError(useCase().get(MonthlySpendingMother.USER_ID, YearMonth.of(1999, 12), YearMonth.of(2026, 9)),
                "from", "error.rango.mes-inicial-minimo");

        verifyNoInteractions(usuarios, query, alDia);
    }

    @Test
    void rechazaToAnteriorAlMinimoCuandoFromEsNuloSinConsultarNiActualizarSeries() {
        verificaError(useCase().get(MonthlySpendingMother.USER_ID, null, YearMonth.of(1999, 12)),
                "to", "error.rango.mes-final-minimo");

        verifyNoInteractions(usuarios, query, alDia);
    }

    @Test
    void rechazaToPosteriorAlMaximoSinConsultarNiActualizarSeries() {
        verificaError(useCase().get(MonthlySpendingMother.USER_ID, YearMonth.of(2026, 9), YearMonth.of(2027, 10)),
                "to", "error.rango.mes-final-maximo");

        verifyNoInteractions(query, alDia);
    }

    @Test
    void enElBordeDeCambioDeMesUsaLaZonaDelUsuarioParaCalcularElMaximo() {
        GetMonthlySpendingUseCase enBordeUtc = useCase(
                Clock.fixed(Instant.parse("2026-10-01T04:30:00Z"), ZoneOffset.UTC));

        verificaError(enBordeUtc.get(MonthlySpendingMother.USER_ID, YearMonth.of(2026, 9), YearMonth.of(2027, 10)),
                "to", "error.rango.mes-final-maximo");

        verifyNoInteractions(query, alDia);
    }

    @Test
    void acotaElInicioAlMinimoCuandoSoloLlegaToCercano() {
        when(query.findByUserAndRange(eq(MonthlySpendingMother.USER_ID), any())).thenReturn(Flux.empty());

        StepVerifier.create(useCase().get(MonthlySpendingMother.USER_ID, null, YearMonth.of(2000, 5)))
                .verifyComplete();

        org.mockito.Mockito.verify(query)
                .findByUserAndRange(eq(MonthlySpendingMother.USER_ID), rangoCapturado.capture());
        assertThat(rangoCapturado.getValue())
                .isEqualTo(new MonthRange(YearMonth.of(2000, 1), YearMonth.of(2000, 5)));
    }

    @Test
    void aceptaLosExtremosDelRangoAbsolutoEnLaZonaDelUsuario() {
        GetMonthlySpendingUseCase enBordeUtc = useCase(
                Clock.fixed(Instant.parse("2026-10-01T04:30:00Z"), ZoneOffset.UTC));
        YearMonth minimo = YearMonth.of(2000, 1);
        YearMonth maximo = YearMonth.of(2027, 9);
        when(query.findByUserAndRange(eq(MonthlySpendingMother.USER_ID), any())).thenReturn(Flux.empty());

        StepVerifier.create(enBordeUtc.get(MonthlySpendingMother.USER_ID, minimo, maximo)
                .contextWrite(new PreferenciasDeLaPeticion(
                        MonthlySpendingMother.USER_ID, ZoneId.of("America/Bogota"), "COP")::enContexto))
                .verifyComplete();

        org.mockito.Mockito.verify(query)
                .findByUserAndRange(eq(MonthlySpendingMother.USER_ID), rangoCapturado.capture());
        assertThat(rangoCapturado.getValue()).isEqualTo(new MonthRange(minimo, maximo));
    }

    private static void verificaError(Flux<?> resultado, String campo, String clave) {
        StepVerifier.create(resultado)
                .expectErrorSatisfies(error -> {
                    DomainException bre = (DomainException) error;
                    assertThat(bre.getCategory()).isEqualTo(ErrorCategory.INVALID_INPUT);
                    assertThat(bre.getErrors())
                            .extracting(DomainError::field, DomainError::code, DomainError::clave)
                            .containsExactly(tuple(campo, ErrorCodes.VALIDATION_ERROR.getCode(), clave));
                })
                .verify();
    }

    private GetMonthlySpendingUseCase useCase() {
        return useCase(RELOJ);
    }

    private GetMonthlySpendingUseCase useCase(Clock clock) {
        return new GetMonthlySpendingUseCase(query, usuarios, clock, alDia);
    }
}
