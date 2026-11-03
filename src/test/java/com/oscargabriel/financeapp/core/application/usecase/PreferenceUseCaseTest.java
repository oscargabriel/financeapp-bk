package com.oscargabriel.financeapp.core.application.usecase;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneOffset;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Captor;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.oscargabriel.financeapp.compartido.domain.exceptions.DomainException;
import com.oscargabriel.financeapp.compartido.domain.exceptions.ErrorCategory;
import com.oscargabriel.financeapp.compartido.domain.exceptions.ErrorCodes;
import com.oscargabriel.financeapp.compartido.domain.model.DateFormat;
import com.oscargabriel.financeapp.compartido.domain.model.NumberFormat;
import com.oscargabriel.financeapp.compartido.support.RelojFijo;
import com.oscargabriel.financeapp.core.domain.model.ExchangeRate;
import com.oscargabriel.financeapp.core.domain.model.Language;
import com.oscargabriel.financeapp.core.domain.model.Plan;
import com.oscargabriel.financeapp.core.domain.model.ProfileChanges;
import com.oscargabriel.financeapp.core.domain.model.ProfileWithPlan;
import com.oscargabriel.financeapp.core.domain.model.SavedProfile;
import com.oscargabriel.financeapp.core.domain.model.UpdatePreferencesCommand;
import com.oscargabriel.financeapp.core.domain.model.UserProfile;
import com.oscargabriel.financeapp.core.domain.port.in.ResolveExchangeRatePort;
import com.oscargabriel.financeapp.core.domain.port.in.ResolvePlanPort;
import com.oscargabriel.financeapp.core.domain.port.out.CurrencyQueryPort;
import com.oscargabriel.financeapp.core.domain.port.out.UserRepositoryPort;
import com.oscargabriel.financeapp.core.support.UserMother;

import reactor.core.publisher.Mono;
import reactor.test.StepVerifier;

@ExtendWith(MockitoExtension.class)
class PreferenceUseCaseTest {

    private static final Clock RELOJ = Clock.fixed(RelojFijo.AHORA, ZoneOffset.UTC);

    private static final LocalDate HOY = LocalDate.now(RELOJ);

    @Mock
    private UserRepositoryPort usuarios;

    @Mock
    private CurrencyQueryPort monedas;

    @Mock
    private ResolveExchangeRatePort tasas;

    @Mock
    private ResolvePlanPort planes;

    @Captor
    private ArgumentCaptor<ProfileChanges> perfilGuardado;

    @BeforeEach
    void elPlanDelUsuario() {
        lenient().when(planes.effective(UserMother.ID)).thenReturn(Mono.just(Plan.PAID));
    }

    /** Dos parches de campos distintos sobre la misma lectura: cada uno lleva solo su campo (FIN-240). */
    @Test
    void dosParchesDesdeLaMismaLecturaSoloLlevanSuFormato() {
        actualizacionPosible();

        StepVerifier.create(useCase().update(UserMother.ID, formatos("iso", null)))
                .expectNextCount(1)
                .verifyComplete();
        StepVerifier.create(useCase().update(UserMother.ID, formatos(null, "comma-dot")))
                .expectNextCount(1)
                .verifyComplete();

        verify(usuarios, times(2)).updateProfile(eq(UserMother.ID), perfilGuardado.capture());
        assertThat(perfilGuardado.getAllValues()).containsExactly(
                new ProfileChanges(null, null, false, null, false, null, null, null, null, DateFormat.ISO, null),
                new ProfileChanges(null, null, false, null, false, null, null, null, null, null, NumberFormat.COMMA_DOT));
    }

    @Test
    void unUsuarioNoActivoEsUn401() {
        when(usuarios.findActiveProfile(UserMother.ID)).thenReturn(Mono.empty());

        StepVerifier.create(useCase().update(UserMother.ID, idioma("en")))
                .verifyErrorSatisfies(error -> esperaError(error, ErrorCategory.UNAUTHENTICATED,
                        ErrorCodes.UNAUTHENTICATED, "authorization"));

        verify(usuarios, never()).updateProfile(any(), any());
        verifyNoInteractions(planes);
    }

    @Test
    void emiteElPlanEfectivoDespuesDeGuardar() {
        actualizacionPosible();
        UserProfile quedo = new UserProfile(UserMother.ID, UserMother.EMAIL, "Ana", null, "+573001234567", "COP",
                "America/Bogota", Language.ES, DateFormat.ISO, NumberFormat.DOT_COMMA, true, false, false);
        when(usuarios.updateProfile(any(), any())).thenReturn(Mono.just(new SavedProfile(quedo, null)));
        when(planes.effective(UserMother.ID)).thenReturn(Mono.just(Plan.FREE));

        StepVerifier.create(useCase().update(UserMother.ID, formatos("iso", null)))
                .expectNext(new ProfileWithPlan(quedo, Plan.FREE))
                .verifyComplete();

        InOrder orden = inOrder(usuarios, planes);
        orden.verify(usuarios).updateProfile(eq(UserMother.ID), any());
        orden.verify(planes).effective(UserMother.ID);
    }

    /** Una preferencia no toca el perfil: la sentencia no escribe nombre, celular, correo ni zona. */
    @Test
    void conservaLosCamposDelPerfil() {
        actualizacionPosible();
        when(usuarios.findActiveProfile(UserMother.ID)).thenReturn(Mono.just(unPerfilConApellido()));

        StepVerifier.create(useCase().update(UserMother.ID, idioma("en")))
                .expectNextCount(1)
                .verifyComplete();

        assertThat(guardado()).isEqualTo(
                new ProfileChanges(null, null, false, null, false, null, null, null, Language.EN, null, null));
    }

    @Test
    void cambiaLaMonedaNormalizadaTrasAsegurarSuTasaDeHoy() {
        actualizacionPosible();
        monedaActiva("EUR");
        conTasa("EUR");

        StepVerifier.create(useCase().update(UserMother.ID, moneda(" eur ")))
                .expectNextCount(1)
                .verifyComplete();

        assertThat(guardado().baseCurrencyCode()).isEqualTo("EUR");
        verify(tasas).resolve("USD", "EUR", HOY);
    }

    /** USD→USD vale 1: resolve lo responde sin buscar tasas (tasas-de-cambio, «Mismo par»). */
    @Test
    void cambiarADolaresTambienPasaPorLaResolucion() {
        actualizacionPosible();
        monedaActiva("USD");
        when(tasas.resolve("USD", "USD", HOY)).thenReturn(Mono.just(ExchangeRate.mismoPar("USD", HOY)));

        StepVerifier.create(useCase().update(UserMother.ID, moneda("usd")))
                .expectNextCount(1)
                .verifyComplete();

        assertThat(guardado().baseCurrencyCode()).isEqualTo("USD");
    }

    @Test
    void laMismaMonedaEnOtraCajaNoConsultaElCatalogoNiLasTasas() {
        actualizacionPosible();

        StepVerifier.create(useCase().update(UserMother.ID, moneda(" cop ")))
                .expectNextCount(1)
                .verifyComplete();

        assertThat(guardado().baseCurrencyCode()).isNull();
        verifyNoInteractions(monedas, tasas);
    }

    @Test
    void unaMonedaInactivaOInexistenteEsUn400SinBuscarTasa() {
        actualizacionPosible();
        when(monedas.exists("XTS")).thenReturn(Mono.just(false));

        StepVerifier.create(useCase().update(UserMother.ID, moneda("XTS")))
                .verifyErrorSatisfies(error -> esperaError(error, ErrorCategory.INVALID_INPUT,
                        ErrorCodes.VALIDATION_ERROR, "baseCurrencyCode"));

        verifyNoInteractions(tasas);
        verify(usuarios, never()).updateProfile(any(), any());
    }

    @Test
    void noConsultaLaTasaSiLaMonedaEstaInactiva() {
        actualizacionPosible();
        when(monedas.exists("XTS")).thenReturn(Mono.just(false));

        StepVerifier.create(useCase().update(UserMother.ID, new UpdatePreferencesCommand("en", "iso", null, "XTS")))
                .verifyErrorSatisfies(error -> esperaError(error, ErrorCategory.INVALID_INPUT,
                        ErrorCodes.VALIDATION_ERROR, "baseCurrencyCode"));

        verify(tasas, never()).resolve(any(), any(), any());
    }

    @Test
    void sinNingunaTasaDeLaMonedaEsUn502SinGuardarNada() {
        actualizacionPosible();
        monedaActiva("MXN");
        when(tasas.resolve("USD", "MXN", HOY)).thenReturn(Mono.error(new DomainException(ErrorCategory.NOT_FOUND,
                ErrorCodes.NOT_FOUND, "No hay ninguna tasa de cambio de USD a MXN", "date")));

        StepVerifier.create(useCase().update(UserMother.ID, moneda("MXN")))
                .verifyErrorSatisfies(error -> {
                    esperaError(error, ErrorCategory.UPSTREAM_FAILURE, ErrorCodes.EXTERNAL_SERVICE_ERROR, "server");
                    assertThat(error.getMessage()).doesNotContainIgnoringCase("proveedor");
                });

        verify(usuarios, never()).updateProfile(any(), any());
    }

    @Test
    void cambiarDeEsAEnGuardaElPerfilConEnYPideRenombrarLasDeRespaldo() {
        actualizacionPosible();

        StepVerifier.create(useCase().update(UserMother.ID, idioma("en")))
                .expectNextCount(1)
                .verifyComplete();

        assertThat(guardado().language()).isEqualTo(Language.EN);
    }

    @Test
    void elMismoIdiomaEnOtraCajaNoPideRenombrar() {
        actualizacionPosible();

        StepVerifier.create(useCase().update(UserMother.ID, idioma("Es")))
                .expectNextCount(1)
                .verifyComplete();

        assertThat(guardado().language()).isNull();
    }

    @Test
    void sinLanguageConservaElIdiomaYNoPideRenombrar() {
        actualizacionPosible();
        when(usuarios.findActiveProfile(UserMother.ID)).thenReturn(Mono.just(UserMother.unPerfilEnIngles()));

        StepVerifier.create(useCase().update(UserMother.ID, formatos("iso", null)))
                .expectNextCount(1)
                .verifyComplete();

        assertThat(guardado().language()).isNull();
    }

    @Test
    void soloElFormatoDeFechaLoGuardaYConservaElRestoDelPerfil() {
        actualizacionPosible();

        StepVerifier.create(useCase().update(UserMother.ID, formatos("ISO", null)))
                .expectNextCount(1)
                .verifyComplete();

        assertThat(guardado()).isEqualTo(
                new ProfileChanges(null, null, false, null, false, null, null, null, null, DateFormat.ISO, null));
    }

    @Test
    void soloElFormatoDeNumerosLoGuardaYConservaElRestoDelPerfil() {
        actualizacionPosible();
        when(usuarios.findActiveProfile(UserMother.ID)).thenReturn(Mono.just(UserMother.unPerfilConFormatos()));

        StepVerifier.create(useCase().update(UserMother.ID, formatos(null, "Dot-Comma")))
                .expectNextCount(1)
                .verifyComplete();

        assertThat(guardado()).isEqualTo(
                new ProfileChanges(null, null, false, null, false, null, null, null, null, null, NumberFormat.DOT_COMMA));
    }

    @Test
    void losFormatosSeGuardanEnMinusculas() {
        actualizacionPosible();

        StepVerifier.create(useCase().update(UserMother.ID, formatos("DMY-Text", "COMMA-DOT")))
                .expectNextCount(1)
                .verifyComplete();

        ProfileChanges cambios = guardado();
        assertThat(cambios.dateFormat().code()).isEqualTo("dmy-text");
        assertThat(cambios.numberFormat().code()).isEqualTo("comma-dot");
    }

    @Test
    void cambiarElIdiomaNoCambiaLosFormatos() {
        actualizacionPosible();
        when(usuarios.findActiveProfile(UserMother.ID)).thenReturn(Mono.just(UserMother.unPerfilConFormatos()));

        StepVerifier.create(useCase().update(UserMother.ID, idioma("en")))
                .expectNextCount(1)
                .verifyComplete();

        ProfileChanges cambios = guardado();
        assertThat(cambios.language()).isEqualTo(Language.EN);
        assertThat(cambios.dateFormat()).isNull();
        assertThat(cambios.numberFormat()).isNull();
    }

    @Test
    void cambiarUnFormatoNoRenombraLasCategorias() {
        actualizacionPosible();

        StepVerifier.create(useCase().update(UserMother.ID, formatos("mdy", "comma-dot")))
                .expectNextCount(1)
                .verifyComplete();

        assertThat(guardado().language()).isNull();
    }

    @Test
    void unErrorPrevioComoLaMonedaInactivaNoLlegaAGuardarElIdioma() {
        actualizacionPosible();
        when(monedas.exists("XTS")).thenReturn(Mono.just(false));

        StepVerifier.create(useCase().update(UserMother.ID, new UpdatePreferencesCommand("en", null, null, "XTS")))
                .verifyErrorSatisfies(error -> esperaError(error, ErrorCategory.INVALID_INPUT,
                        ErrorCodes.VALIDATION_ERROR, "baseCurrencyCode"));

        verify(usuarios, never()).updateProfile(any(), any());
    }

    private void monedaActiva(String codigo) {
        lenient().when(monedas.exists(codigo)).thenReturn(Mono.just(true));
    }

    private void conTasa(String codigo) {
        lenient().when(tasas.resolve("USD", codigo, HOY)).thenReturn(Mono.just(
                new ExchangeRate("USD", codigo, HOY, new BigDecimal("0.8"), HOY)));
    }

    private void actualizacionPosible() {
        lenient().when(usuarios.findActiveProfile(UserMother.ID)).thenReturn(Mono.just(UserMother.unPerfil()));
        lenient().when(usuarios.updateProfile(any(), any()))
                .thenReturn(Mono.just(new SavedProfile(UserMother.unPerfil(), null)));
    }

    private ProfileChanges guardado() {
        verify(usuarios).updateProfile(eq(UserMother.ID), perfilGuardado.capture());
        return perfilGuardado.getValue();
    }

    private static UpdatePreferencesCommand idioma(String language) {
        return new UpdatePreferencesCommand(language, null, null, null);
    }

    private static UpdatePreferencesCommand formatos(String dateFormat, String numberFormat) {
        return new UpdatePreferencesCommand(null, dateFormat, numberFormat, null);
    }

    private static UpdatePreferencesCommand moneda(String baseCurrencyCode) {
        return new UpdatePreferencesCommand(null, null, null, baseCurrencyCode);
    }

    /** Como unPerfil(), con apellido: un campo del perfil que una preferencia no debe tocar. */
    private static UserProfile unPerfilConApellido() {
        return new UserProfile(UserMother.ID, UserMother.EMAIL, "Ana", "Perez", "+573001234567", "COP",
                "America/Bogota", Language.ES, DateFormat.DMY, NumberFormat.DOT_COMMA, true, false, false);
    }

    private PreferenceUseCase useCase() {
        return new PreferenceUseCase(usuarios, monedas, tasas, planes, RELOJ);
    }

    private static void esperaError(Throwable error, ErrorCategory categoria, ErrorCodes codigo, String campo) {
        DomainException bre = (DomainException) error;
        assertThat(bre.getCategory()).isEqualTo(categoria);
        assertThat(bre.getErrors()).singleElement().satisfies(detalle -> {
            assertThat(detalle.code()).isEqualTo(codigo.getCode());
            assertThat(detalle.field()).isEqualTo(campo);
        });
    }
}
