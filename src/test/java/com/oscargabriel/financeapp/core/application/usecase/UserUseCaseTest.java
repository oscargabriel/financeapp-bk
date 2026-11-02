package com.oscargabriel.financeapp.core.application.usecase;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.anyString;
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
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.mockito.Captor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.oscargabriel.financeapp.compartido.domain.exceptions.DomainException;
import com.oscargabriel.financeapp.compartido.domain.exceptions.ErrorCategory;
import com.oscargabriel.financeapp.compartido.domain.exceptions.ErrorCodes;
import com.oscargabriel.financeapp.compartido.support.RelojFijo;
import com.oscargabriel.financeapp.core.domain.model.ChangePasswordCommand;
import com.oscargabriel.financeapp.core.domain.model.ExchangeRate;
import com.oscargabriel.financeapp.core.domain.model.FirstPasswordCommand;
import com.oscargabriel.financeapp.core.domain.model.GoogleIdentity;
import com.oscargabriel.financeapp.compartido.domain.model.DateFormat;
import com.oscargabriel.financeapp.core.domain.model.Language;
import com.oscargabriel.financeapp.compartido.domain.model.NumberFormat;
import com.oscargabriel.financeapp.core.domain.model.Plan;
import com.oscargabriel.financeapp.core.domain.model.ProfileChanges;
import com.oscargabriel.financeapp.core.domain.model.ProfileWithPlan;
import com.oscargabriel.financeapp.core.domain.model.SavedProfile;
import com.oscargabriel.financeapp.core.domain.model.UpdateUserProfileCommand;
import com.oscargabriel.financeapp.core.domain.model.UserProfile;
import com.oscargabriel.financeapp.core.domain.port.in.ResolveExchangeRatePort;
import com.oscargabriel.financeapp.core.domain.port.in.ResolvePlanPort;
import com.oscargabriel.financeapp.core.domain.port.out.CurrencyQueryPort;
import com.oscargabriel.financeapp.core.domain.port.out.GoogleIdTokenVerifierPort;
import com.oscargabriel.financeapp.core.domain.port.out.PasswordHasherPort;
import com.oscargabriel.financeapp.core.domain.port.out.TelegramUnlinkPort;
import com.oscargabriel.financeapp.core.domain.port.out.UserRepositoryPort;
import com.oscargabriel.financeapp.core.support.GoogleMother;
import com.oscargabriel.financeapp.core.support.UserMother;

import reactor.core.publisher.Mono;
import reactor.test.StepVerifier;

@ExtendWith(MockitoExtension.class)
class UserUseCaseTest {

    private static final Clock RELOJ = Clock.fixed(RelojFijo.AHORA, ZoneOffset.UTC);

    private static final long CHAT = 777001L;

    @Mock
    private UserRepositoryPort usuarios;

    @Mock
    private PasswordHasherPort hasher;

    @Mock
    private GoogleIdTokenVerifierPort google;

    @Mock
    private CurrencyQueryPort monedas;

    @Mock
    private ResolveExchangeRatePort tasas;

    @Mock
    private TelegramUnlinkPort telegram;

    @Mock
    private ResolvePlanPort planes;

    @Captor
    private ArgumentCaptor<ProfileChanges> perfilGuardado;

    @BeforeEach
    void elPlanDelUsuario() {
        lenient().when(planes.effective(UserMother.ID)).thenReturn(Mono.just(Plan.PAID));
    }

    @Nested
    class Leer {

        @Test
        void devuelveElPerfilDelUsuarioDelToken() {
            when(usuarios.findActiveProfile(UserMother.ID)).thenReturn(Mono.just(UserMother.unPerfil()));

            StepVerifier.create(useCase().get(UserMother.ID))
                    .expectNext(conPlan())
                    .verifyComplete();
        }

        @Test
        void traeElPlanEfectivoDelUsuario() {
            when(usuarios.findActiveProfile(UserMother.ID)).thenReturn(Mono.just(UserMother.unPerfil()));
            when(planes.effective(UserMother.ID)).thenReturn(Mono.just(Plan.FREE));

            StepVerifier.create(useCase().get(UserMother.ID))
                    .expectNext(new ProfileWithPlan(UserMother.unPerfil(), Plan.FREE))
                    .verifyComplete();
        }

        /** El token sigue vigente aunque el usuario se desactive: la identidad ya no vale, no falta un recurso. */
        @Test
        void unUsuarioInactivoOBorradoEsUn401() {
            when(usuarios.findActiveProfile(UserMother.ID)).thenReturn(Mono.empty());

            StepVerifier.create(useCase().get(UserMother.ID))
                    .verifyErrorSatisfies(error -> esperaError(error, ErrorCategory.UNAUTHENTICATED, ErrorCodes.UNAUTHENTICATED, "authorization"));
            verifyNoInteractions(planes);
        }
    }

    @Nested
    class Actualizar {

        private static final String CORREO_NUEVO = "nuevo@correo.com";

        private static final LocalDate HOY = LocalDate.now(RELOJ);

        @Test
        void aplicaLosCamposRecortadosYConservaElResto() {
            actualizacionPosible();

            StepVerifier.create(useCase().update(UserMother.ID,
                            parche(" Ana Maria ", null, null, " +573109876543 ", " Europe/Madrid ", null)))
                    .expectNextCount(1)
                    .verifyComplete();

            assertThat(guardado()).isEqualTo(new ProfileChanges(null, "Ana Maria", false, null, true, "+573109876543", null,
                    "Europe/Madrid", null, null, null));
            verifyNoInteractions(hasher);
        }

        /** Lo decide el UPDATE: el parche no lo cambia, y si el phone cambia la base desvincula el chat (FIN-60). */
        @Test
        void conservaTelegramLinkedDelPerfilActualYEmiteElDeLaBase() {
            when(usuarios.findActiveProfile(UserMother.ID)).thenReturn(Mono.just(UserMother.unPerfilConTelegram()));
            when(usuarios.updateProfile(any(), any())).thenReturn(Mono.just(new SavedProfile(UserMother.unPerfil(), null)));

            StepVerifier.create(useCase().update(UserMother.ID, parche(null, null, null, "+573109876543", null, null)))
                    .assertNext(perfil -> assertThat(perfil.profile().telegramLinked()).isFalse())
                    .verifyComplete();
        }

        /** El chat que el UPDATE desvinculo recibe el aviso (FIN-148). */
        @Test
        void emiteElPlanEfectivoDespuesDeGuardar() {
            actualizacionPosible();
            when(planes.effective(UserMother.ID)).thenReturn(Mono.just(Plan.FREE));

            StepVerifier.create(useCase().update(UserMother.ID, parche("Luisa", null, null, null, null, null)))
                    .assertNext(perfil -> assertThat(perfil.plan()).isEqualTo(Plan.FREE))
                    .verifyComplete();
        }

        @Test
        void cambiarElCelularAvisaConElChatAnterior() {
            when(usuarios.findActiveProfile(UserMother.ID)).thenReturn(Mono.just(UserMother.unPerfilConTelegram()));
            when(usuarios.updateProfile(any(), any())).thenReturn(Mono.just(new SavedProfile(UserMother.unPerfil(), CHAT)));
            when(telegram.unlinked(UserMother.ID, CHAT, Language.ES)).thenReturn(Mono.empty());

            StepVerifier.create(useCase().update(UserMother.ID, parche(null, null, null, "+573109876543", null, null)))
                    .expectNext(conPlan())
                    .verifyComplete();

            verify(telegram).unlinked(UserMother.ID, CHAT, Language.ES);
        }

        @Test
        void cambiarElCelularYElIdiomaEnElMismoParcheAvisaEnElIdiomaNuevo() {
            when(usuarios.findActiveProfile(UserMother.ID)).thenReturn(Mono.just(UserMother.unPerfilConTelegram()));
            when(usuarios.updateProfile(any(), any()))
                    .thenReturn(Mono.just(new SavedProfile(UserMother.unPerfilEnIngles(), CHAT)));
            when(telegram.unlinked(UserMother.ID, CHAT, Language.EN)).thenReturn(Mono.empty());

            StepVerifier.create(useCase().update(UserMother.ID,
                            new UpdateUserProfileCommand(null, null, null, "+573109876543", null, null, "en", null, null, null)))
                    .expectNextCount(1)
                    .verifyComplete();

            verify(telegram).unlinked(UserMother.ID, CHAT, Language.EN);
        }

        @Test
        void unParcheSinChatDesvinculadoNoAvisa() {
            actualizacionPosible();

            StepVerifier.create(useCase().update(UserMother.ID, parche("Luisa", null, null, null, null, null)))
                    .expectNextCount(1)
                    .verifyComplete();

            verifyNoInteractions(telegram);
        }

        @Test
        void unAvisoFallidoNoCambiaElPerfilDevuelto() {
            when(usuarios.findActiveProfile(UserMother.ID)).thenReturn(Mono.just(UserMother.unPerfilConTelegram()));
            when(usuarios.updateProfile(any(), any())).thenReturn(Mono.just(new SavedProfile(UserMother.unPerfil(), CHAT)));
            when(telegram.unlinked(UserMother.ID, CHAT, Language.ES)).thenReturn(Mono.error(new IllegalStateException("telegram")));

            StepVerifier.create(useCase().update(UserMother.ID, parche(null, null, null, "+573109876543", null, null)))
                    .expectNext(conPlan())
                    .verifyComplete();
        }

        @Test
        void elApellidoYElCelularEnBlancoSeBorran() {
            actualizacionPosible();
            when(usuarios.findActiveProfile(UserMother.ID)).thenReturn(Mono.just(unPerfilConApellido()));

            StepVerifier.create(useCase().update(UserMother.ID, parche(null, "  ", null, "", null, null)))
                    .expectNextCount(1)
                    .verifyComplete();

            ProfileChanges cambios = guardado();
            assertThat(cambios.lastNameChanged()).isTrue();
            assertThat(cambios.lastName()).isNull();
            assertThat(cambios.phoneChanged()).isTrue();
            assertThat(cambios.phone()).isNull();
            assertThat(cambios.firstName()).isNull();
        }

        @Test
        void borrarElApellidoNoLlevaLosDemasCampos() {
            actualizacionPosible();
            when(usuarios.findActiveProfile(UserMother.ID)).thenReturn(Mono.just(unPerfilConApellido()));

            StepVerifier.create(useCase().update(UserMother.ID, parche(null, " ", null, null, null, null)))
                    .expectNextCount(1)
                    .verifyComplete();

            assertThat(guardado()).isEqualTo(new ProfileChanges(null, null, true, null, false, null, null, null, null, null, null));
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
        void emiteElPerfilQueQuedoGuardado() {
            actualizacionPosible();
            UserProfile quedo = new UserProfile(UserMother.ID, UserMother.EMAIL, "Luisa", null, "+573001234567", "COP", "America/Bogota", Language.ES,
                    DateFormat.DMY, NumberFormat.DOT_COMMA, true, false, false);
            when(usuarios.updateProfile(any(), any())).thenReturn(Mono.just(new SavedProfile(quedo, null)));

            StepVerifier.create(useCase().update(UserMother.ID, parche("Luisa", null, null, null, null, null)))
                    .assertNext(perfil -> assertThat(perfil.profile().firstName()).isEqualTo("Luisa"))
                    .verifyComplete();
        }

        @Test
        void cambiaElCorreoNormalizadoConLaClaveCorrecta() {
            actualizacionPosible();
            claveCorrecta();

            StepVerifier.create(useCase().update(UserMother.ID,
                            parche(null, null, " Nuevo@Correo.COM ", null, null, UserMother.PASSWORD)))
                    .expectNextCount(1)
                    .verifyComplete();

            assertThat(guardado().email()).isEqualTo(CORREO_NUEVO);
            verify(usuarios).existsByEmailForOtherUser(CORREO_NUEVO, UserMother.ID);
        }

        @Test
        void cambiarElCorreoSinLaClaveEsUnErrorDeValidacion() {
            actualizacionPosible();

            StepVerifier.create(useCase().update(UserMother.ID, parche(null, null, CORREO_NUEVO, null, null, "  ")))
                    .verifyErrorSatisfies(error -> esperaError(error, ErrorCategory.INVALID_INPUT, ErrorCodes.VALIDATION_ERROR, "currentPassword"));

            verify(usuarios, never()).updateProfile(any(), any());
        }

        /** La clave se verifica antes que la unicidad: sin ella no se puede averiguar que correos existen. */
        @Test
        void conLaClaveEquivocadaNoCambiaNadaNiConsultaElCorreo() {
            actualizacionPosible();
            when(hasher.matches("noEsLaClave", UserMother.HASH)).thenReturn(false);

            StepVerifier.create(useCase().update(UserMother.ID, parche(null, null, CORREO_NUEVO, null, null, "noEsLaClave")))
                    .verifyErrorSatisfies(error -> esperaError(error, ErrorCategory.INVALID_INPUT, ErrorCodes.INVALID_CREDENTIALS, "currentPassword"));

            verify(usuarios, never()).existsByEmailForOtherUser(anyString(), any());
            verify(usuarios, never()).updateProfile(any(), any());
        }

        /** FIN-53: sin contrasena no hay contra que comparar; el usuario la define primero. */
        @Test
        void cambiarElCorreoSinTenerContrasenaEsUn409() {
            actualizacionDeGoogle();

            StepVerifier.create(useCase().update(UserMother.ID, parche(null, null, CORREO_NUEVO, null, null, "cualquierClave1")))
                    .verifyErrorSatisfies(error -> esperaError(error, ErrorCategory.CONFLICT, ErrorCodes.INVALID_STATE, "currentPassword"));

            verifyNoInteractions(hasher);
            verify(usuarios, never()).existsByEmailForOtherUser(anyString(), any());
            verify(usuarios, never()).updateProfile(any(), any());
        }

        /** El estado va antes que la presencia de la clave: no se le pide una que no tiene (decision 5). */
        @Test
        void cambiarElCorreoSinTenerContrasenaNiMandarlaEsUn409() {
            actualizacionDeGoogle();

            StepVerifier.create(useCase().update(UserMother.ID, parche(null, null, CORREO_NUEVO, null, null, null)))
                    .verifyErrorSatisfies(error -> esperaError(error, ErrorCategory.CONFLICT, ErrorCodes.INVALID_STATE, "currentPassword"));

            verify(usuarios, never()).updateProfile(any(), any());
        }

        @Test
        void sinContrasenaSeModificaLoQueNoEsElCorreo() {
            actualizacionDeGoogle();

            StepVerifier.create(useCase().update(UserMother.ID, parche("Ana Maria", null, UserMother.EMAIL, null, null, null)))
                    .expectNextCount(1)
                    .verifyComplete();

            assertThat(guardado().firstName()).isEqualTo("Ana Maria");
            verify(usuarios, never()).findActiveCredentials(any());
        }

        @Test
        void elMismoCorreoEnOtraCajaNoExigeLaClave() {
            actualizacionPosible();

            StepVerifier.create(useCase().update(UserMother.ID, parche(null, null, " ANA@ejemplo.com ", null, null, null)))
                    .expectNextCount(1)
                    .verifyComplete();

            assertThat(guardado().email()).isNull();
            verifyNoInteractions(hasher);
        }

        /** Sin cambio de correo la clave enviada se ignora: verificarla haria del PATCH un oraculo. */
        @Test
        void laClaveSinCambioDeCorreoNoSeVerifica() {
            actualizacionPosible();

            StepVerifier.create(useCase().update(UserMother.ID, parche("Luisa", null, null, null, null, "cualquiera")))
                    .expectNextCount(1)
                    .verifyComplete();

            verifyNoInteractions(hasher);
        }

        @Test
        void elCorreoDeOtroUsuarioEsUnConflicto() {
            actualizacionPosible();
            claveCorrecta();
            when(usuarios.existsByEmailForOtherUser(CORREO_NUEVO, UserMother.ID)).thenReturn(Mono.just(true));

            StepVerifier.create(useCase().update(UserMother.ID,
                            parche(null, null, CORREO_NUEVO, null, null, UserMother.PASSWORD)))
                    .verifyErrorSatisfies(error -> esperaError(error, ErrorCategory.CONFLICT, ErrorCodes.DUPLICATE_RESOURCE, "email"));

            verify(usuarios, never()).updateProfile(any(), any());
        }

        @Test
        void unUsuarioInactivoEsUn401() {
            when(usuarios.findActiveProfile(UserMother.ID)).thenReturn(Mono.empty());

            StepVerifier.create(useCase().update(UserMother.ID, parche("Luisa", null, null, null, null, null)))
                    .verifyErrorSatisfies(error -> esperaError(error, ErrorCategory.UNAUTHENTICATED, ErrorCodes.UNAUTHENTICATED, "authorization"));

            verify(usuarios, never()).updateProfile(any(), any());
        }

        @Test
        void cambiaLaMonedaNormalizadaTrasAsegurarSuTasaDeHoy() {
            actualizacionPosible();
            monedaActiva("EUR");
            conTasa("EUR");

            StepVerifier.create(useCase().update(UserMother.ID, moneda(" eur ", null, null)))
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

            StepVerifier.create(useCase().update(UserMother.ID, moneda("usd", null, null)))
                    .expectNextCount(1)
                    .verifyComplete();

            assertThat(guardado().baseCurrencyCode()).isEqualTo("USD");
        }

        @Test
        void laMismaMonedaEnOtraCajaNoConsultaElCatalogoNiLasTasas() {
            actualizacionPosible();

            StepVerifier.create(useCase().update(UserMother.ID, moneda(" cop ", null, null)))
                    .expectNextCount(1)
                    .verifyComplete();

            assertThat(guardado().baseCurrencyCode()).isNull();
            verifyNoInteractions(monedas, tasas);
        }

        @Test
        void unaMonedaInactivaOInexistenteEsUn400SinBuscarTasa() {
            actualizacionPosible();
            when(monedas.exists("XTS")).thenReturn(Mono.just(false));

            StepVerifier.create(useCase().update(UserMother.ID,
                            new UpdateUserProfileCommand("Otro", null, null, null, null, "XTS", null, null, null, null)))
                    .verifyErrorSatisfies(error -> esperaError(error, ErrorCategory.INVALID_INPUT, ErrorCodes.VALIDATION_ERROR, "baseCurrencyCode"));

            verifyNoInteractions(tasas);
            verify(usuarios, never()).updateProfile(any(), any());
        }

        @Test
        void sinNingunaTasaDeLaMonedaEsUn502SinGuardarNada() {
            actualizacionPosible();
            monedaActiva("MXN");
            when(tasas.resolve("USD", "MXN", HOY)).thenReturn(Mono.error(new DomainException(ErrorCategory.NOT_FOUND,
                    ErrorCodes.NOT_FOUND, "No hay ninguna tasa de cambio de USD a MXN", "date")));

            StepVerifier.create(useCase().update(UserMother.ID,
                            new UpdateUserProfileCommand("Otro", null, null, null, null, "MXN", null, null, null, null)))
                    .verifyErrorSatisfies(error -> {
                        esperaError(error, ErrorCategory.UPSTREAM_FAILURE, ErrorCodes.EXTERNAL_SERVICE_ERROR, "server");
                        assertThat(error.getMessage()).doesNotContainIgnoringCase("proveedor");
                    });

            verify(usuarios, never()).updateProfile(any(), any());
        }

        /** La moneda se valida antes que la clave: los dos son 400, y el del catalogo no consulta nada sensible. */
        @Test
        void laMonedaInactivaSaleAntesQueLaClaveEquivocada() {
            actualizacionPosible();
            when(monedas.exists("XTS")).thenReturn(Mono.just(false));

            StepVerifier.create(useCase().update(UserMother.ID, moneda("XTS", CORREO_NUEVO, "noEsLaClave")))
                    .verifyErrorSatisfies(error -> esperaError(error, ErrorCategory.INVALID_INPUT, ErrorCodes.VALIDATION_ERROR, "baseCurrencyCode"));

            verifyNoInteractions(hasher);
            verify(usuarios, never()).findActiveCredentials(any());
        }

        /** La tasa va al final: puede salir al proveedor, y un parche rechazado no debe gastar esa consulta. */
        @Test
        void conLaClaveEquivocadaNoSeBuscaLaTasa() {
            actualizacionPosible();
            monedaActiva("MXN");
            when(hasher.matches("noEsLaClave", UserMother.HASH)).thenReturn(false);

            StepVerifier.create(useCase().update(UserMother.ID, moneda("MXN", CORREO_NUEVO, "noEsLaClave")))
                    .verifyErrorSatisfies(error -> esperaError(error, ErrorCategory.INVALID_INPUT, ErrorCodes.INVALID_CREDENTIALS, "currentPassword"));

            verifyNoInteractions(tasas);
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
            lenient().when(usuarios.findActiveCredentials(UserMother.ID)).thenReturn(Mono.just(UserMother.credenciales()));
            lenient().when(usuarios.existsByEmailForOtherUser(anyString(), any())).thenReturn(Mono.just(false));
            lenient().when(usuarios.updateProfile(any(), any())).thenReturn(Mono.just(new SavedProfile(UserMother.unPerfil(), null)));
        }

        /** Un usuario registrado con Google, sin contrasena (FIN-53). */
        private void actualizacionDeGoogle() {
            actualizacionPosible();
            lenient().when(usuarios.findActiveProfile(UserMother.ID)).thenReturn(Mono.just(UserMother.unPerfilDeGoogle()));
            lenient().when(usuarios.findActiveCredentials(UserMother.ID))
                    .thenReturn(Mono.just(UserMother.credencialesDeGoogle()));
        }

        private void claveCorrecta() {
            lenient().when(hasher.matches(UserMother.PASSWORD, UserMother.HASH)).thenReturn(true);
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

            StepVerifier.create(useCase().update(UserMother.ID, parche("Otro", null, null, null, null, null)))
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

            assertThat(guardado()).isEqualTo(new ProfileChanges(null, null, false, null, false, null, null, null, null, DateFormat.ISO, null));
        }

        @Test
        void soloElFormatoDeNumerosLoGuardaYConservaElRestoDelPerfil() {
            actualizacionPosible();
            when(usuarios.findActiveProfile(UserMother.ID)).thenReturn(Mono.just(UserMother.unPerfilConFormatos()));

            StepVerifier.create(useCase().update(UserMother.ID, formatos(null, "Dot-Comma")))
                    .expectNextCount(1)
                    .verifyComplete();

            assertThat(guardado()).isEqualTo(new ProfileChanges(null, null, false, null, false, null, null, null, null, null, NumberFormat.DOT_COMMA));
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

            StepVerifier.create(useCase().update(UserMother.ID,
                            new UpdateUserProfileCommand(null, null, null, null, null, "XTS", "en", null, null, null)))
                    .verifyErrorSatisfies(error -> esperaError(error, ErrorCategory.INVALID_INPUT,
                            ErrorCodes.VALIDATION_ERROR, "baseCurrencyCode"));

            verify(usuarios, never()).updateProfile(any(), any());
        }

        private static UpdateUserProfileCommand idioma(String language) {
            return new UpdateUserProfileCommand(null, null, null, null, null, null, language, null, null, null);
        }

        private static UpdateUserProfileCommand formatos(String dateFormat, String numberFormat) {
            return new UpdateUserProfileCommand(null, null, null, null, null, null, null, dateFormat, numberFormat, null);
        }

        /** Como unPerfil(), con apellido: el que un parche puede borrar. */
        private static UserProfile unPerfilConApellido() {
            return new UserProfile(UserMother.ID, UserMother.EMAIL, "Ana", "Perez", "+573001234567", "COP", "America/Bogota", Language.ES,
                    DateFormat.DMY, NumberFormat.DOT_COMMA, true, false, false);
        }

        private ProfileChanges guardado() {
            verify(usuarios).updateProfile(eq(UserMother.ID), perfilGuardado.capture());
            return perfilGuardado.getValue();
        }

        private static UpdateUserProfileCommand parche(String firstName, String lastName, String email, String phone,
                String timezone, String currentPassword) {
            return new UpdateUserProfileCommand(firstName, lastName, email, phone, timezone, null, null, null, null, currentPassword);
        }

        private static UpdateUserProfileCommand moneda(String baseCurrencyCode, String email, String currentPassword) {
            return new UpdateUserProfileCommand(null, null, email, null, null, baseCurrencyCode, null, null, null, currentPassword);
        }
    }

    @Nested
    class DesvincularTelegram {

        @Test
        void desvincularAvisaConElChatQueSeLimpio() {
            when(usuarios.unlinkTelegram(UserMother.ID, true)).thenReturn(Mono.just(new SavedProfile(UserMother.unPerfil(), CHAT)));
            when(telegram.unlinked(UserMother.ID, CHAT, Language.ES)).thenReturn(Mono.empty());

            StepVerifier.create(useCase().unlinkTelegram(UserMother.ID, true))
                    .expectNext(conPlan())
                    .verifyComplete();

            verify(telegram).unlinked(UserMother.ID, CHAT, Language.ES);
        }

        @Test
        void desvincularEmiteElPlanEfectivo() {
            when(usuarios.unlinkTelegram(UserMother.ID, false)).thenReturn(Mono.just(new SavedProfile(UserMother.unPerfil(), null)));
            when(planes.effective(UserMother.ID)).thenReturn(Mono.just(Plan.FREE));

            StepVerifier.create(useCase().unlinkTelegram(UserMother.ID, false))
                    .expectNext(new ProfileWithPlan(UserMother.unPerfil(), Plan.FREE))
                    .verifyComplete();
        }

        /** FIN-171: liberar el numero no exige acceso total, aunque el chat siga vinculado a un usuario gratis. */
        @Test
        void unUsuarioGratisConChatVinculadoDesvinculaYAvisaSinError() {
            when(usuarios.unlinkTelegram(UserMother.ID, true)).thenReturn(Mono.just(new SavedProfile(UserMother.unPerfil(), CHAT)));
            when(telegram.unlinked(UserMother.ID, CHAT, Language.ES)).thenReturn(Mono.empty());
            when(planes.effective(UserMother.ID)).thenReturn(Mono.just(Plan.FREE));

            StepVerifier.create(useCase().unlinkTelegram(UserMother.ID, true))
                    .expectNext(new ProfileWithPlan(UserMother.unPerfil(), Plan.FREE))
                    .verifyComplete();

            verify(telegram).unlinked(UserMother.ID, CHAT, Language.ES);
        }

        @Test
        void desvincularSinChatNoAvisa() {
            when(usuarios.unlinkTelegram(UserMother.ID, false)).thenReturn(Mono.just(new SavedProfile(UserMother.unPerfil(), null)));

            StepVerifier.create(useCase().unlinkTelegram(UserMother.ID, false))
                    .expectNext(conPlan())
                    .verifyComplete();

            verifyNoInteractions(telegram);
        }

        @Test
        void desvincularConUsuarioInactivoEs401() {
            when(usuarios.unlinkTelegram(UserMother.ID, false)).thenReturn(Mono.empty());

            StepVerifier.create(useCase().unlinkTelegram(UserMother.ID, false))
                    .verifyErrorSatisfies(error -> esperaError(error, ErrorCategory.UNAUTHENTICATED, ErrorCodes.UNAUTHENTICATED, "authorization"));
            verifyNoInteractions(telegram, planes);
        }

        @Test
        void unAvisoFallidoNoCambiaElPerfilDevuelto() {
            when(usuarios.unlinkTelegram(UserMother.ID, false)).thenReturn(Mono.just(new SavedProfile(UserMother.unPerfil(), CHAT)));
            when(telegram.unlinked(UserMother.ID, CHAT, Language.ES)).thenReturn(Mono.error(new IllegalStateException("telegram")));

            StepVerifier.create(useCase().unlinkTelegram(UserMother.ID, false))
                    .expectNext(conPlan())
                    .verifyComplete();
        }
    }

    @Nested
    class CambiarContrasena {

        private static final String NUEVA = "otraClaveLarga";

        private static final String HASH_NUEVO = "$2a$10$otroHashQueNoEsReal";

        /** La nueva se guarda como el hash que produjo el hasher, nunca en claro. */
        @Test
        void guardaElHashDeLaNuevaSiLaActualCoincide() {
            when(usuarios.findActiveCredentials(UserMother.ID)).thenReturn(Mono.just(UserMother.credenciales()));
            when(hasher.matches(UserMother.PASSWORD, UserMother.HASH)).thenReturn(true);
            when(hasher.hash(NUEVA)).thenReturn(HASH_NUEVO);
            when(usuarios.updatePassword(UserMother.ID, HASH_NUEVO)).thenReturn(Mono.empty());

            StepVerifier.create(useCase().changePassword(UserMother.ID,
                            new ChangePasswordCommand(UserMother.PASSWORD, NUEVA)))
                    .verifyComplete();

            verify(usuarios).updatePassword(UserMother.ID, HASH_NUEVO);
            verify(usuarios, never()).updatePassword(UserMother.ID, NUEVA);
        }

        @Test
        void conLaActualEquivocadaNoCambiaNada() {
            when(usuarios.findActiveCredentials(UserMother.ID)).thenReturn(Mono.just(UserMother.credenciales()));
            when(hasher.matches("noEsLaClave", UserMother.HASH)).thenReturn(false);

            StepVerifier.create(useCase().changePassword(UserMother.ID, new ChangePasswordCommand("noEsLaClave", NUEVA)))
                    .verifyErrorSatisfies(error -> esperaError(error, ErrorCategory.INVALID_INPUT, ErrorCodes.INVALID_CREDENTIALS, "currentPassword"));

            verify(hasher, never()).hash(anyString());
            verify(usuarios, never()).updatePassword(any(), anyString());
        }

        /** FIN-53: un error propio, distinto de la clave equivocada, y sin cerrar sesiones. */
        @Test
        void sinContrasenaEsUn409YNoCambiaNada() {
            when(usuarios.findActiveCredentials(UserMother.ID)).thenReturn(Mono.just(UserMother.credencialesDeGoogle()));

            StepVerifier.create(useCase().changePassword(UserMother.ID,
                            new ChangePasswordCommand("cualquierClave1", NUEVA)))
                    .verifyErrorSatisfies(error -> esperaError(error, ErrorCategory.CONFLICT, ErrorCodes.INVALID_STATE, "currentPassword"));

            verify(hasher, never()).matches(anyString(), anyString());
            verify(usuarios, never()).updatePassword(any(), anyString());
        }

        @Test
        void unUsuarioInactivoEsUn401() {
            when(usuarios.findActiveCredentials(UserMother.ID)).thenReturn(Mono.empty());

            StepVerifier.create(useCase().changePassword(UserMother.ID,
                            new ChangePasswordCommand(UserMother.PASSWORD, NUEVA)))
                    .verifyErrorSatisfies(error -> esperaError(error, ErrorCategory.UNAUTHENTICATED, ErrorCodes.UNAUTHENTICATED, "authorization"));

            verify(usuarios, never()).updatePassword(any(), anyString());
        }
    }

    @Nested
    class DefinirPrimeraContrasena {

        private static final String NUEVA = "primeraClaveLarga";

        private static final String HASH_NUEVO = "$2a$10$primerHashQueNoEsReal";

        private static final FirstPasswordCommand DEFINICION = new FirstPasswordCommand(GoogleMother.ID_TOKEN, NUEVA);

        /** La contrasena se guarda como el hash que produjo el hasher, atada a la cuenta Google del token. */
        @Test
        void defineLaPrimeraConElHashYLaCuentaDeGoogle() {
            sinContrasena();
            when(google.verificar(GoogleMother.ID_TOKEN)).thenReturn(Mono.just(GoogleMother.unaIdentidad()));
            when(hasher.hash(NUEVA)).thenReturn(HASH_NUEVO);
            when(usuarios.setFirstPassword(UserMother.ID, GoogleMother.SUB, HASH_NUEVO)).thenReturn(Mono.just(true));

            StepVerifier.create(useCase().setFirstPassword(UserMother.ID, DEFINICION))
                    .verifyComplete();

            verify(usuarios).setFirstPassword(UserMother.ID, GoogleMother.SUB, HASH_NUEVO);
        }

        @Test
        void unUsuarioInactivoEsUn401() {
            when(usuarios.findActiveCredentials(UserMother.ID)).thenReturn(Mono.empty());

            StepVerifier.create(useCase().setFirstPassword(UserMother.ID, DEFINICION))
                    .verifyErrorSatisfies(error -> esperaError(error, ErrorCategory.UNAUTHENTICATED, ErrorCodes.UNAUTHENTICATED, "authorization"));

            verifyNoInteractions(google);
        }

        /** El estado va antes que Google: no se verifica un token para algo que se va a rechazar (decision 5). */
        @Test
        void conContrasenaEsUn409SinLlamarAGoogle() {
            when(usuarios.findActiveCredentials(UserMother.ID)).thenReturn(Mono.just(UserMother.credenciales()));

            StepVerifier.create(useCase().setFirstPassword(UserMother.ID, DEFINICION))
                    .verifyErrorSatisfies(error -> esperaError(error, ErrorCategory.CONFLICT, ErrorCodes.INVALID_STATE, "newPassword"));

            verifyNoInteractions(google, hasher);
        }

        @Test
        void unTokenInvalidoEsUn400EnIdToken() {
            sinContrasena();
            when(google.verificar(GoogleMother.ID_TOKEN)).thenReturn(Mono.empty());

            StepVerifier.create(useCase().setFirstPassword(UserMother.ID, DEFINICION))
                    .verifyErrorSatisfies(error -> esperaError(error, ErrorCategory.INVALID_INPUT, ErrorCodes.INVALID_CREDENTIALS, "idToken"));

            nadaSeGuardo();
        }

        /** El 502 lo arma el adapter: el caso de uso lo deja pasar tal cual. */
        @Test
        void googleNoDisponiblePasaTalCual() {
            DomainException noDisponible = new DomainException(ErrorCategory.UPSTREAM_FAILURE,
                    ErrorCodes.EXTERNAL_SERVICE_ERROR, "El servicio de Google no esta disponible", "idToken");
            sinContrasena();
            when(google.verificar(GoogleMother.ID_TOKEN)).thenReturn(Mono.error(noDisponible));

            StepVerifier.create(useCase().setFirstPassword(UserMother.ID, DEFINICION))
                    .verifyErrorSatisfies(error -> assertThat(error).isSameAs(noDisponible));

            nadaSeGuardo();
        }

        /** Los bordes de la ventana de 5 minutos, antes y despues de ahora, se aceptan (decision 2). */
        @ParameterizedTest
        @ValueSource(longs = {-300, 0, 300})
        void aceptaUnTokenEmitidoDentroDeLaVentana(long segundos) {
            sinContrasena();
            when(google.verificar(GoogleMother.ID_TOKEN))
                    .thenReturn(Mono.just(GoogleMother.emitidaEn(RelojFijo.AHORA.plusSeconds(segundos))));
            when(hasher.hash(NUEVA)).thenReturn(HASH_NUEVO);
            when(usuarios.setFirstPassword(UserMother.ID, GoogleMother.SUB, HASH_NUEVO)).thenReturn(Mono.just(true));

            StepVerifier.create(useCase().setFirstPassword(UserMother.ID, DEFINICION))
                    .verifyComplete();
        }

        /**
         * Fuera de la ventana: viejo, o adelante. 3600 es el iat que Spring deduce (exp - 1 s) de un token
         * que no lo trae (decision 2).
         */
        @ParameterizedTest
        @ValueSource(longs = {-301, -600, 301, 3600})
        void rechazaUnTokenEmitidoFueraDeLaVentana(long segundos) {
            sinContrasena();
            when(google.verificar(GoogleMother.ID_TOKEN))
                    .thenReturn(Mono.just(GoogleMother.emitidaEn(RelojFijo.AHORA.plusSeconds(segundos))));

            StepVerifier.create(useCase().setFirstPassword(UserMother.ID, DEFINICION))
                    .verifyErrorSatisfies(error -> esperaError(error, ErrorCategory.INVALID_INPUT, ErrorCodes.INVALID_CREDENTIALS, "idToken"));

            nadaSeGuardo();
        }

        @Test
        void rechazaUnTokenSinEmision() {
            sinContrasena();
            when(google.verificar(GoogleMother.ID_TOKEN)).thenReturn(Mono.just(GoogleMother.emitidaEn(null)));

            StepVerifier.create(useCase().setFirstPassword(UserMother.ID, DEFINICION))
                    .verifyErrorSatisfies(error -> esperaError(error, ErrorCategory.INVALID_INPUT, ErrorCodes.INVALID_CREDENTIALS, "idToken"));

            nadaSeGuardo();
        }

        /** Valido y reciente, pero de otra cuenta Google: cuenta el sub, no el correo. */
        @Test
        void rechazaUnTokenDeOtraCuentaDeGoogle() {
            sinContrasena();
            GoogleIdentity otraCuenta = new GoogleIdentity("otro-sub", UserMother.EMAIL, "Ana", "Gomez", RelojFijo.AHORA);
            when(google.verificar(GoogleMother.ID_TOKEN)).thenReturn(Mono.just(otraCuenta));

            StepVerifier.create(useCase().setFirstPassword(UserMother.ID, DEFINICION))
                    .verifyErrorSatisfies(error -> esperaError(error, ErrorCategory.INVALID_INPUT, ErrorCodes.INVALID_CREDENTIALS, "idToken"));

            nadaSeGuardo();
        }

        /** Otra peticion la definio entre la lectura y la escritura: la escritura condicional no la pisa. */
        @Test
        void siLaEscrituraNoGuardaEsUn409() {
            sinContrasena();
            when(google.verificar(GoogleMother.ID_TOKEN)).thenReturn(Mono.just(GoogleMother.unaIdentidad()));
            when(hasher.hash(NUEVA)).thenReturn(HASH_NUEVO);
            when(usuarios.setFirstPassword(UserMother.ID, GoogleMother.SUB, HASH_NUEVO)).thenReturn(Mono.just(false));

            StepVerifier.create(useCase().setFirstPassword(UserMother.ID, DEFINICION))
                    .verifyErrorSatisfies(error -> esperaError(error, ErrorCategory.CONFLICT, ErrorCodes.INVALID_STATE, "newPassword"));
        }

        private void sinContrasena() {
            when(usuarios.findActiveCredentials(UserMother.ID)).thenReturn(Mono.just(UserMother.credencialesDeGoogle()));
        }

        private void nadaSeGuardo() {
            verify(hasher, never()).hash(anyString());
            verify(usuarios, never()).setFirstPassword(any(), anyString(), anyString());
        }
    }

    /** El perfil de UserMother con el plan que devuelve el mock de cada test (PAID por defecto). */
    private static ProfileWithPlan conPlan() {
        return new ProfileWithPlan(UserMother.unPerfil(), Plan.PAID);
    }

    private UserUseCase useCase() {
        return new UserUseCase(usuarios, hasher, google, monedas, tasas, telegram, planes, RELOJ);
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
