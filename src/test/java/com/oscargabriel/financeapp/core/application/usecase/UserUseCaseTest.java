package com.oscargabriel.financeapp.core.application.usecase;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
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
import com.oscargabriel.financeapp.core.application.config.EnlaceDeTelegramProperties;
import com.oscargabriel.financeapp.core.domain.model.ChangePasswordCommand;
import com.oscargabriel.financeapp.core.domain.model.FirstPasswordCommand;
import com.oscargabriel.financeapp.core.domain.model.GoogleIdentity;
import com.oscargabriel.financeapp.compartido.domain.model.DateFormat;
import com.oscargabriel.financeapp.core.domain.model.Language;
import com.oscargabriel.financeapp.compartido.domain.model.NumberFormat;
import com.oscargabriel.financeapp.compartido.domain.model.Sha256;
import com.oscargabriel.financeapp.core.domain.model.Plan;
import com.oscargabriel.financeapp.core.domain.model.ProfileChanges;
import com.oscargabriel.financeapp.core.domain.model.ProfileWithPlan;
import com.oscargabriel.financeapp.core.domain.model.SavedProfile;
import com.oscargabriel.financeapp.core.domain.model.TelegramLink;
import com.oscargabriel.financeapp.core.domain.model.UpdateUserProfileCommand;
import com.oscargabriel.financeapp.core.domain.model.UserProfile;
import com.oscargabriel.financeapp.core.domain.port.in.ResolvePlanPort;
import com.oscargabriel.financeapp.core.domain.port.out.GoogleIdTokenVerifierPort;
import com.oscargabriel.financeapp.core.domain.port.out.PasswordHasherPort;
import com.oscargabriel.financeapp.core.domain.port.out.RefreshTokenGeneratorPort;
import com.oscargabriel.financeapp.core.domain.port.out.RegistrationAllowlistPort;
import com.oscargabriel.financeapp.core.domain.port.out.TelegramLinkRequestPort;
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
    private TelegramUnlinkPort telegram;

    @Mock
    private ResolvePlanPort planes;

    @Mock
    private RefreshTokenGeneratorPort generador;

    @Mock
    private TelegramLinkRequestPort pedidos;

    @Mock
    private RegistrationAllowlistPort admitidos;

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
        void cambiarElCelularAvisaEnElIdiomaGuardado() {
            when(usuarios.findActiveProfile(UserMother.ID)).thenReturn(Mono.just(unPerfilEnInglesConTelegram()));
            when(usuarios.updateProfile(any(), any()))
                    .thenReturn(Mono.just(new SavedProfile(UserMother.unPerfilEnIngles(), CHAT)));
            when(telegram.unlinked(UserMother.ID, CHAT, Language.EN)).thenReturn(Mono.empty());

            StepVerifier.create(useCase().update(UserMother.ID, parche(null, null, null, "+573109876543", null, null)))
                    .expectNextCount(1)
                    .verifyComplete();

            verify(telegram).unlinked(UserMother.ID, CHAT, Language.EN);
        }

        /** Las preferencias ya no son del perfil (FIN-255): lo guardado nunca las lleva, ni siquiera el idioma. */
        @Test
        void unaPreferenciaYaNoLlegaAlPerfil() {
            actualizacionPosible();

            StepVerifier.create(useCase().update(UserMother.ID, parche("Otro", null, null, null, null, null)))
                    .expectNextCount(1)
                    .verifyComplete();

            ProfileChanges cambios = guardado();
            assertThat(cambios.baseCurrencyCode()).isNull();
            assertThat(cambios.language()).isNull();
            assertThat(cambios.dateFormat()).isNull();
            assertThat(cambios.numberFormat()).isNull();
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
            when(hasher.matches("noEsLaClave", UserMother.HASH)).thenReturn(Mono.just(false));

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
            lenient().when(hasher.matches(UserMother.PASSWORD, UserMother.HASH)).thenReturn(Mono.just(true));
        }

        /** Como unPerfilEnIngles(), con el chat de Telegram vinculado. */
        private static UserProfile unPerfilEnInglesConTelegram() {
            return new UserProfile(UserMother.ID, UserMother.EMAIL, "Ana", null, "+573001234567", "COP", "America/Bogota", Language.EN,
                    DateFormat.DMY, NumberFormat.DOT_COMMA, true, false, true);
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
            return new UpdateUserProfileCommand(firstName, lastName, email, phone, timezone, currentPassword);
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
    class PedirElEnlaceDeTelegram {

        private static final String TOKEN = "tokenDelEnlace_0123456789-abcdefghijklmnopqrst";
        private static final String HASH_DEL_TOKEN = Sha256.hex(TOKEN);

        @Test
        void guardaElPedidoConElSha256DelTokenQueCalculaElBotYDevuelveElEnlaceConElToken() {
            when(planes.effective(UserMother.ID)).thenReturn(Mono.just(Plan.COURTESY));
            when(usuarios.findActiveProfile(UserMother.ID)).thenReturn(Mono.just(UserMother.unPerfil()));
            when(admitidos.isPhoneAllowed("+573001234567")).thenReturn(Mono.just(true));
            when(generador.generar()).thenReturn(Mono.just(TOKEN));
            Instant vence = RelojFijo.AHORA.plus(Duration.ofMinutes(10));
            when(pedidos.save(UserMother.ID, HASH_DEL_TOKEN, vence)).thenReturn(Mono.empty());

            StepVerifier.create(useCase().requestTelegramLink(UserMother.ID))
                    .expectNext(new TelegramLink("https://t.me/financeapp_bot?start=" + TOKEN, vence))
                    .verifyComplete();

            verify(pedidos).save(UserMother.ID, HASH_DEL_TOKEN, vence);
        }

        @Test
        void unUsuarioGratisRecibeElPermisoDelPlanSinConsultarElPerfil() {
            when(planes.effective(UserMother.ID)).thenReturn(Mono.just(Plan.FREE));

            StepVerifier.create(useCase().requestTelegramLink(UserMother.ID))
                    .expectErrorSatisfies(error -> esperaError(error, ErrorCategory.FORBIDDEN,
                            ErrorCodes.FULL_ACCESS_REQUIRED, "plan"))
                    .verify();

            verifyNoInteractions(admitidos, generador, pedidos);
            verify(usuarios, never()).findActiveProfile(any());
        }

        @Test
        void sinCelularEsUn409ENphoneYNoGuardaNada() {
            when(planes.effective(UserMother.ID)).thenReturn(Mono.just(Plan.COURTESY));
            when(usuarios.findActiveProfile(UserMother.ID)).thenReturn(Mono.just(UserMother.unPerfilSinCelular()));

            StepVerifier.create(useCase().requestTelegramLink(UserMother.ID))
                    .expectErrorSatisfies(error -> esperaError(error, ErrorCategory.CONFLICT,
                            ErrorCodes.INVALID_STATE, "phone"))
                    .verify();

            verifyNoInteractions(admitidos, generador, pedidos);
        }

        @Test
        void unCelularSinAdmitirEsUn409ENphoneYNoGuardaNada() {
            when(planes.effective(UserMother.ID)).thenReturn(Mono.just(Plan.COURTESY));
            when(usuarios.findActiveProfile(UserMother.ID)).thenReturn(Mono.just(UserMother.unPerfil()));
            when(admitidos.isPhoneAllowed("+573001234567")).thenReturn(Mono.just(false));

            StepVerifier.create(useCase().requestTelegramLink(UserMother.ID))
                    .expectErrorSatisfies(error -> {
                        esperaError(error, ErrorCategory.CONFLICT, ErrorCodes.INVALID_STATE, "phone");
                        assertThat(((DomainException) error).getErrors().getFirst().clave())
                                .isEqualTo("error.usuario.telegram-sin-celular-admitido");
                    })
                    .verify();

            verifyNoInteractions(generador, pedidos);
        }

        @Test
        void unUsuarioQueYaNoEstaActivoEsUn401() {
            when(planes.effective(UserMother.ID)).thenReturn(Mono.just(Plan.COURTESY));
            when(usuarios.findActiveProfile(UserMother.ID)).thenReturn(Mono.empty());

            StepVerifier.create(useCase().requestTelegramLink(UserMother.ID))
                    .expectErrorSatisfies(error -> esperaError(error, ErrorCategory.UNAUTHENTICATED,
                            ErrorCodes.UNAUTHENTICATED, "authorization"))
                    .verify();

            verifyNoInteractions(admitidos, generador, pedidos);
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
            when(hasher.matches(UserMother.PASSWORD, UserMother.HASH)).thenReturn(Mono.just(true));
            when(hasher.hash(NUEVA)).thenReturn(Mono.just(HASH_NUEVO));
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
            when(hasher.matches("noEsLaClave", UserMother.HASH)).thenReturn(Mono.just(false));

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
            when(hasher.hash(NUEVA)).thenReturn(Mono.just(HASH_NUEVO));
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
            when(hasher.hash(NUEVA)).thenReturn(Mono.just(HASH_NUEVO));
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
            when(hasher.hash(NUEVA)).thenReturn(Mono.just(HASH_NUEVO));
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
        return new UserUseCase(usuarios, hasher, google, telegram, planes, RELOJ, generador, pedidos, admitidos,
                new EnlaceDeTelegramProperties("financeapp_bot", Duration.ofMinutes(10)));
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
