package com.oscargabriel.financeapp.telegram.application.usecase;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.inOrder;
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
import java.time.ZoneOffset;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;
import org.slf4j.LoggerFactory;

import com.oscargabriel.financeapp.compartido.domain.exceptions.DemasiadasPeticionesException;
import com.oscargabriel.financeapp.compartido.domain.model.DateFormat;
import com.oscargabriel.financeapp.compartido.domain.model.NumberFormat;
import com.oscargabriel.financeapp.compartido.domain.port.out.TextoTraducidoPort;
import com.oscargabriel.financeapp.compartido.support.RelojFijo;
import com.oscargabriel.financeapp.compartido.support.TextosReales;
import com.oscargabriel.financeapp.telegram.domain.exceptions.GrupoYaNoPendienteException;
import com.oscargabriel.financeapp.telegram.domain.model.ArchivoDeTelegram;
import com.oscargabriel.financeapp.telegram.domain.model.EventoDeTelegram;
import com.oscargabriel.financeapp.telegram.domain.model.MensajeDeTelegram;
import com.oscargabriel.financeapp.telegram.domain.model.PedidoDeVinculacion;
import com.oscargabriel.financeapp.telegram.domain.model.RespuestaDelAsistente;
import com.oscargabriel.financeapp.telegram.domain.model.RespuestaDelBot;
import com.oscargabriel.financeapp.telegram.domain.model.TecladoDelBot;
import com.oscargabriel.financeapp.telegram.domain.port.in.ChatDesvinculadoPort;
import com.oscargabriel.financeapp.telegram.domain.port.out.AsistenteDelBotPort;
import com.oscargabriel.financeapp.telegram.domain.port.out.BotDeTelegramPort;
import com.oscargabriel.financeapp.telegram.domain.port.out.ChatsVinculadosPort;
import com.oscargabriel.financeapp.telegram.domain.port.out.GruposDelBotPort;
import com.oscargabriel.financeapp.telegram.domain.port.out.PlanDelBotPort;
import com.oscargabriel.financeapp.telegram.domain.port.out.UpdatesAtendidosPort;
import com.oscargabriel.financeapp.telegram.support.TelegramMother;

import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import reactor.core.publisher.Mono;
import reactor.test.StepVerifier;
import reactor.test.publisher.PublisherProbe;

@ExtendWith(MockitoExtension.class)
class AtenderUpdateUseCaseTest {

    private static final RespuestaDelBot SIN_VINCULAR = new RespuestaDelBot(
            "Este chat todavía no está vinculado a una cuenta de FinanceApp. Para vincularlo, pide el enlace desde"
                    + " tu perfil en la web.",
            TecladoDelBot.QUITAR);

    private static final RespuestaDelBot ENLACE_ACEPTADO = new RespuestaDelBot(
            "Comparte tu número con el botón de abajo para terminar de vincular este chat.",
            new TecladoDelBot.PedirContacto("Compartir mi número"));

    private static final RespuestaDelBot ENLACE_INVALIDO = new RespuestaDelBot(
            "Este enlace ya no sirve. Pide uno nuevo desde tu perfil en la web.", TecladoDelBot.QUITAR);

    private static final RespuestaDelBot NUMERO_DISTINTO = new RespuestaDelBot(
            "Ese número no es el celular de la cuenta que pidió el enlace. Revisa el celular de tu perfil y vuelve"
                    + " a compartirlo.",
            new TecladoDelBot.PedirContacto("Compartir mi número"));

    private static final RespuestaDelBot SOLO_PRIVADOS = new RespuestaDelBot(
            "Este bot solo atiende chats privados.", TecladoDelBot.NINGUNO);

    private static final RespuestaDelBot CONTACTO_AJENO = new RespuestaDelBot(
            "Solo puedo vincular este chat con tu propio número. Compártelo con el botón de abajo.",
            new TecladoDelBot.PedirContacto("Compartir mi número"));

    private static final RespuestaDelBot NO_VINCULADO = new RespuestaDelBot(
            "No pude vincular este chat con ese número.", TecladoDelBot.QUITAR);

    private static final RespuestaDelBot SIN_ACCESO_TOTAL = new RespuestaDelBot(
            "Telegram requiere acceso total.", TecladoDelBot.QUITAR);

    private static final RespuestaDelBot RECIEN_VINCULADO = new RespuestaDelBot(
            "Hola, Ana. Este chat quedó vinculado a tu cuenta de FinanceApp.", TecladoDelBot.QUITAR);

    private static final RespuestaDelBot YA_VINCULADO = new RespuestaDelBot(
            "Hola, Ana. Este chat ya está vinculado a tu cuenta de FinanceApp.", TecladoDelBot.NINGUNO);

    private static final RespuestaDelBot REINTENTAR = new RespuestaDelBot(
            "No pude procesar tu mensaje. Intenta de nuevo en un momento.", TecladoDelBot.NINGUNO);

    private static final RespuestaDelBot NO_ADMITIDO = new RespuestaDelBot(
            "Solo entiendo texto, notas de voz, audios y fotos.", TecladoDelBot.NINGUNO);

    private static final RespuestaDelBot ARCHIVO_NO_ADMITIDO = new RespuestaDelBot(
            "No pude leer ese archivo. Manda una foto o una nota de voz de hasta 5 MB.", TecladoDelBot.NINGUNO);

    private static final RespuestaDelBot TEXTO_DEMASIADO_LARGO = new RespuestaDelBot(
            "El mensaje es demasiado largo. Escribe hasta 1000 caracteres.", TecladoDelBot.NINGUNO);

    private static final RespuestaDelBot YA_NO_PENDIENTE = new RespuestaDelBot(
            "Esos movimientos ya no están pendientes.", TecladoDelBot.NINGUNO);

    private static final RespuestaDelBot NO_GUARDADO = new RespuestaDelBot(
            "No pude guardar los movimientos ahora. Intenta de nuevo o revísalos en Pendientes de la web.",
            TecladoDelBot.NINGUNO);

    private static final RespuestaDelBot DESCARTADOS = new RespuestaDelBot(
            "Descarté los movimientos. No se guardó nada.", TecladoDelBot.NINGUNO);

    private static final RespuestaDelBot CONFIRMAR_DESVINCULAR = new RespuestaDelBot(
            "¿Quieres desvincular este chat de tu cuenta de FinanceApp? Para volver a vincularlo tendrás que"
                    + " pedir el enlace desde tu perfil.",
            new TecladoDelBot.ConfirmarDesvinculacion("Desvincular", "Cancelar"));

    private static final RespuestaDelBot SIGUE_VINCULADO = new RespuestaDelBot(
            "Listo, este chat sigue vinculado a tu cuenta de FinanceApp.", TecladoDelBot.NINGUNO);

    private static final TextosDelBot ES = new TextosDelBot(TextosReales.puerto(), Locale.of("es"));

    private static final Instant AHORA = RelojFijo.AHORA;
    private static final long UPDATE = 10001L;
    private static final UUID ANA = TelegramMother.ana().id();
    private static final UUID CARLOS = UUID.fromString("10000000-0000-7000-8000-000000000007");
    private static final long CHAT_DE_CARLOS = 777030L;
    private static final UUID GRUPO = UUID.fromString("71000000-0000-7000-8000-000000000001");
    private static final byte[] BYTES = {1, 2, 3};

    @Mock
    private BotDeTelegramPort bot;

    @Mock
    private ChatsVinculadosPort chats;

    @Mock
    private UpdatesAtendidosPort updates;

    @Mock
    private AsistenteDelBotPort asistente;

    @Mock
    private GruposDelBotPort grupos;

    @Mock
    private ChatDesvinculadoPort desvinculado;

    @Mock
    private PlanDelBotPort planes;

    @Spy
    private TextoTraducidoPort textos = TextosReales.puerto();

    @Spy
    private CupoDeChatsNoVinculados cupoNoVinculados = new CupoDeChatsNoVinculados(Clock.fixed(AHORA, ZoneOffset.UTC));

    private AtenderUpdateUseCase useCase;

    private ListAppender<ILoggingEvent> logs;

    @BeforeEach
    void escenario() {
        cupoNoVinculados.reiniciar();
        useCase = new AtenderUpdateUseCase(bot, chats, updates, asistente, grupos, desvinculado, planes, textos,
                Clock.fixed(AHORA, ZoneOffset.UTC), cupoNoVinculados);
        lenient().when(chats.pedidoAbierto(anyLong(), any())).thenReturn(Mono.empty());
        logs = new ListAppender<>();
        logs.start();
        raiz().addAppender(logs);
        lenient().when(updates.primeraVez(anyLong())).thenReturn(Mono.just(true));
        lenient().when(planes.accesoTotal(any())).thenReturn(Mono.just(true));
    }

    @AfterEach
    void soltarLog() {
        raiz().detachAppender(logs);
    }

    private static Logger raiz() {
        return (Logger) LoggerFactory.getLogger(org.slf4j.Logger.ROOT_LOGGER_NAME);
    }

    private PublisherProbe<Void> envioPosible() {
        PublisherProbe<Void> envio = PublisherProbe.empty();
        when(bot.enviar(anyLong(), any())).thenReturn(envio.mono());
        return envio;
    }

    private void sinVincular() {
        when(chats.usuarioDelChat(TelegramMother.CHAT)).thenReturn(Mono.empty());
    }

    private void vinculado() {
        when(chats.usuarioDelChat(TelegramMother.CHAT)).thenReturn(Mono.just(TelegramMother.ana()));
    }

    private void conPedido(PedidoDeVinculacion pedido) {
        when(chats.pedidoAbierto(TelegramMother.CHAT, AHORA)).thenReturn(Mono.just(pedido));
    }

    private void gratis() {
        lenient().when(planes.accesoTotal(ANA)).thenReturn(Mono.just(false));
    }

    private void atiende(EventoDeTelegram evento) {
        StepVerifier.create(useCase.atender(UPDATE, evento)).verifyComplete();
    }

    @Nested
    class Vinculacion {

        @Test
        void unChatNoPrivadoRecibeQueSoloAtiendeChatsPrivadosSinConsultarLosChats() {
            PublisherProbe<Void> envio = envioPosible();

            atiende(TelegramMother.deGrupo(null));

            verify(bot).enviar(TelegramMother.GRUPO, SOLO_PRIVADOS);
            envio.assertWasSubscribed();
            verifyNoInteractions(chats);
        }

        /** En un grupo el chat es de todos sus miembros: vincularlo dejaria a cualquiera actuar como el usuario. */
        @Test
        void unContactoPropioDesdeUnGrupoNoVincula() {
            envioPosible();

            atiende(TelegramMother.deGrupo(TelegramMother.contactoPropio(TelegramMother.TELEFONO)));

            verify(bot).enviar(TelegramMother.GRUPO, SOLO_PRIVADOS);
            verifyNoInteractions(chats);
        }

        @ParameterizedTest
        @ValueSource(strings = {"/start", " /start "})
        void unStartSinParametroDeUnChatVinculadoRecibeElSaludoSinLlegarAlAsistente(String texto) {
            envioPosible();
            vinculado();

            atiende(TelegramMother.texto(texto));

            verify(bot).enviar(TelegramMother.CHAT, YA_VINCULADO);
            verify(chats, never()).abrirEnlace(anyString(), anyLong(), any());
            verifyNoInteractions(asistente);
        }

        @Test
        void unContactoEnUnChatVinculadoSinEnlaceNoCambiaLaVinculacion() {
            envioPosible();
            vinculado();

            atiende(TelegramMother.privado(TelegramMother.contactoPropio("+573009990002")));

            verify(bot).enviar(TelegramMother.CHAT, YA_VINCULADO);
            verify(chats, never()).vincular(any(), anyLong(), anyString(), any());
            verifyNoInteractions(asistente);
        }

        @Test
        void unTextoDeUnChatSinVincularSinEnlaceRecibeElTextoFijoSinBotonSinLlegarAlAsistente() {
            envioPosible();
            sinVincular();

            atiende(TelegramMother.texto("gaste 20 mil"));

            verify(bot).enviar(TelegramMother.CHAT, SIN_VINCULAR);
            verifyNoInteractions(asistente);
        }

        @Test
        void unaFotoDeUnChatSinVincularNoSeDescarga() {
            envioPosible();
            sinVincular();

            atiende(TelegramMother.conArchivo(null, TelegramMother.foto()));

            verify(bot).enviar(TelegramMother.CHAT, SIN_VINCULAR);
            verify(bot, never()).descargar(anyString());
            verifyNoInteractions(asistente);
        }

        @Test
        void unTextoTrasAbrirElEnlaceRecibeOtraVezElTextoDeEnlaceAceptadoSinLlegarAlAsistente() {
            envioPosible();
            sinVincular();
            conPedido(TelegramMother.pedidoDeAna());

            atiende(TelegramMother.texto("hola"));

            verify(bot).enviar(TelegramMother.CHAT, ENLACE_ACEPTADO);
            verifyNoInteractions(asistente);
        }

        @Test
        void elContactoPropioSinEnlaceNoVinculaYRecibeElTextoDeChatSinVincular() {
            envioPosible();
            sinVincular();

            atiende(TelegramMother.privado(TelegramMother.contactoPropio(TelegramMother.TELEFONO)));

            verify(bot).enviar(TelegramMother.CHAT, SIN_VINCULAR);
            verify(chats, never()).vincular(any(), anyLong(), anyString(), any());
            verifyNoInteractions(planes);
        }

        @Test
        void unContactoDeOtraPersonaSinEnlaceRecibeElTextoDeChatSinVincular() {
            envioPosible();
            sinVincular();

            atiende(TelegramMother.privado(new MensajeDeTelegram.Contacto(888002L, TelegramMother.TELEFONO)));

            verify(bot).enviar(TelegramMother.CHAT, SIN_VINCULAR);
            verify(chats, never()).vincular(any(), anyLong(), anyString(), any());
        }

        @Test
        void unContactoReenviadoConElEnlaceAbiertoNoVincula() {
            envioPosible();
            conPedido(TelegramMother.pedidoDeAna());

            atiende(TelegramMother.privado(new MensajeDeTelegram.Contacto(888002L, TelegramMother.TELEFONO)));

            verify(bot).enviar(TelegramMother.CHAT, CONTACTO_AJENO);
            verify(chats, never()).vincular(any(), anyLong(), anyString(), any());
            verifyNoInteractions(planes);
        }

        @Test
        void unContactoSinUserIdConElEnlaceAbiertoNoVincula() {
            envioPosible();
            conPedido(TelegramMother.pedidoDeAna());

            atiende(TelegramMother.privado(new MensajeDeTelegram.Contacto(null, TelegramMother.TELEFONO)));

            verify(bot).enviar(TelegramMother.CHAT, CONTACTO_AJENO);
            verify(chats, never()).vincular(any(), anyLong(), anyString(), any());
        }

        @ParameterizedTest
        @NullSource
        @ValueSource(strings = {"", "abc", "+0573009990001", "57300", "+5730099900011234567", "+573009990002"})
        void unTelefonoQueNoEsElDelPedidoRecibeNumeroDistintoSinVincular(String telefono) {
            envioPosible();
            conPedido(TelegramMother.pedidoDeAna());

            atiende(TelegramMother.privado(TelegramMother.contactoPropio(telefono)));

            verify(bot).enviar(TelegramMother.CHAT, NUMERO_DISTINTO);
            verify(chats, never()).vincular(any(), anyLong(), anyString(), any());
            verifyNoInteractions(planes);
        }

        @Test
        void unPedidoSinPhoneRecibeNumeroDistinto() {
            envioPosible();
            conPedido(TelegramMother.pedidoDeAna(null, false));

            atiende(TelegramMother.privado(TelegramMother.contactoPropio(TelegramMother.TELEFONO)));

            verify(bot).enviar(TelegramMother.CHAT, NUMERO_DISTINTO);
            verify(chats, never()).vincular(any(), anyLong(), anyString(), any());
        }

        @Test
        void unPhoneQueSalioDeLaListaRecibeElGenericoSinVincularNiConsultarElPlan() {
            envioPosible();
            conPedido(TelegramMother.pedidoDeAna(TelegramMother.TELEFONO, false));

            atiende(TelegramMother.privado(TelegramMother.contactoPropio(TelegramMother.TELEFONO)));

            verify(bot).enviar(TelegramMother.CHAT, NO_VINCULADO);
            verify(chats, never()).vincular(any(), anyLong(), anyString(), any());
            verifyNoInteractions(planes);
            assertThat(logs.list).allSatisfy(evento ->
                    assertThat(evento.getFormattedMessage()).doesNotContain("9990001"));
        }

        /** Telegram manda phone_number a veces sin +: se agrega antes de compararlo con el phone del pedido. */
        @Test
        void elContactoPropioConElPhoneDelPedidoVinculaSaludaYQuitaElBoton() {
            envioPosible();
            conPedido(TelegramMother.pedidoDeAna());
            when(chats.vincular(ANA, TelegramMother.CHAT, TelegramMother.TELEFONO, AHORA))
                    .thenReturn(Mono.just(TelegramMother.vinculacion(TelegramMother.ana())));

            atiende(TelegramMother.privado(TelegramMother.contactoPropio(" 573009990001 ")));

            verify(chats).vincular(ANA, TelegramMother.CHAT, TelegramMother.TELEFONO, AHORA);
            verify(bot).enviar(TelegramMother.CHAT, RECIEN_VINCULADO);
            verify(desvinculado, never()).atender(any(), anyLong(), any());
            assertThat(logs.list).isNotEmpty().allSatisfy(evento ->
                    assertThat(evento.getFormattedMessage()).doesNotContain("9990001"));
        }

        /** Se compara con el phone que el usuario tiene al compartir, no con el de cuando pidio el enlace. */
        @Test
        void conElPhoneCambiadoDespuesDePedirElEnlaceVinculaConElNuevo() {
            envioPosible();
            conPedido(TelegramMother.pedidoDeAna("+573009990002", true));
            when(chats.vincular(ANA, TelegramMother.CHAT, "+573009990002", AHORA))
                    .thenReturn(Mono.just(TelegramMother.vinculacion(TelegramMother.ana())));

            atiende(TelegramMother.privado(TelegramMother.contactoPropio("573009990002")));

            verify(bot).enviar(TelegramMother.CHAT, RECIEN_VINCULADO);
        }

        @Test
        void unChatVinculadoAOtraCuentaQueVinculaConSuEnlaceDesvinculaALaOtraYLaAvisaAntesDelSaludo() {
            envioPosible();
            conPedido(TelegramMother.pedidoDeAna());
            when(chats.vincular(ANA, TelegramMother.CHAT, TelegramMother.TELEFONO, AHORA))
                    .thenReturn(Mono.just(TelegramMother.vinculacion(TelegramMother.ana(),
                            TelegramMother.desvinculado(CARLOS, TelegramMother.CHAT, "es"),
                            TelegramMother.desvinculado(CARLOS, CHAT_DE_CARLOS, "en"))));
            when(desvinculado.atender(any(), anyLong(), any())).thenReturn(Mono.empty());

            atiende(TelegramMother.privado(TelegramMother.contactoPropio(TelegramMother.TELEFONO)));

            InOrder orden = inOrder(desvinculado, bot);
            orden.verify(desvinculado).atender(CARLOS, TelegramMother.CHAT, Locale.of("es"));
            orden.verify(desvinculado).atender(CARLOS, CHAT_DE_CARLOS, Locale.of("en"));
            orden.verify(bot).enviar(TelegramMother.CHAT, RECIEN_VINCULADO);
        }

        @Test
        void unAvisoQueFallaNoCambiaElSaludoNiDeshaceLaVinculacion() {
            envioPosible();
            conPedido(TelegramMother.pedidoDeAna());
            when(chats.vincular(ANA, TelegramMother.CHAT, TelegramMother.TELEFONO, AHORA))
                    .thenReturn(Mono.just(TelegramMother.vinculacion(TelegramMother.ana(),
                            TelegramMother.desvinculado(CARLOS, CHAT_DE_CARLOS, "es"))));
            when(desvinculado.atender(CARLOS, CHAT_DE_CARLOS, Locale.of("es")))
                    .thenReturn(Mono.error(new IllegalStateException("Telegram caido")));

            atiende(TelegramMother.privado(TelegramMother.contactoPropio(TelegramMother.TELEFONO)));

            verify(bot).enviar(TelegramMother.CHAT, RECIEN_VINCULADO);
            assertThat(logs.list).anySatisfy(evento ->
                    assertThat(evento.getFormattedMessage()).contains("IllegalStateException")
                            .doesNotContain("Telegram caido"));
        }

        /** Otro update consumio el pedido entre medias: el mensaje se atiende como el de un chat sin enlace. */
        @Test
        void siElPedidoYaNoEstabaAlVincularSeAtiendeComoChatSinEnlace() {
            envioPosible();
            sinVincular();
            when(chats.pedidoAbierto(TelegramMother.CHAT, AHORA))
                    .thenReturn(Mono.just(TelegramMother.pedidoDeAna()), Mono.empty());
            when(chats.vincular(ANA, TelegramMother.CHAT, TelegramMother.TELEFONO, AHORA)).thenReturn(Mono.empty());

            atiende(TelegramMother.privado(TelegramMother.contactoPropio(TelegramMother.TELEFONO)));

            verify(bot).enviar(TelegramMother.CHAT, SIN_VINCULAR);
            verify(desvinculado, never()).atender(any(), anyLong(), any());
        }

        @Test
        void unStartConTokenAbreElEnlaceEnUnChatSinVincularSinTocarLaVinculacion() {
            envioPosible();
            when(chats.abrirEnlace(TelegramMother.TOKEN_DE_ENLACE, TelegramMother.CHAT, AHORA))
                    .thenReturn(Mono.just(TelegramMother.ana()));

            atiende(TelegramMother.texto("/start " + TelegramMother.TOKEN_DE_ENLACE));

            verify(bot).enviar(TelegramMother.CHAT, ENLACE_ACEPTADO);
            verify(chats, never()).usuarioDelChat(anyLong());
            verify(chats, never()).vincular(any(), anyLong(), anyString(), any());
            verifyNoInteractions(asistente);
        }

        @Test
        void unStartConTokenSeAtiendeAntesDeMirarSiElChatEstaVinculadoAOtraCuenta() {
            envioPosible();
            when(chats.abrirEnlace(TelegramMother.TOKEN_DE_ENLACE, TelegramMother.CHAT, AHORA))
                    .thenReturn(Mono.just(TelegramMother.ana()));

            atiende(TelegramMother.texto(" /start   " + TelegramMother.TOKEN_DE_ENLACE + " "));

            verify(bot).enviar(TelegramMother.CHAT, ENLACE_ACEPTADO);
            verify(chats, never()).usuarioDelChat(anyLong());
            verify(chats, never()).desvincular(any(), anyLong());
        }

        @Test
        void elMismoEnlaceAbiertoDosVecesDesdeElMismoChatRespondeIgual() {
            envioPosible();
            when(chats.abrirEnlace(TelegramMother.TOKEN_DE_ENLACE, TelegramMother.CHAT, AHORA))
                    .thenReturn(Mono.just(TelegramMother.ana()));

            atiende(TelegramMother.texto("/start " + TelegramMother.TOKEN_DE_ENLACE));
            atiende(TelegramMother.texto("/start " + TelegramMother.TOKEN_DE_ENLACE));

            verify(bot, times(2)).enviar(TelegramMother.CHAT, ENLACE_ACEPTADO);
        }

        @Test
        void unEnlaceQueNoSirveRecibeElTextoSinBotonSinLlegarAlAsistente() {
            envioPosible();
            when(chats.abrirEnlace("abc123", TelegramMother.CHAT, AHORA)).thenReturn(Mono.empty());

            atiende(TelegramMother.texto("/start abc123"));

            verify(bot).enviar(TelegramMother.CHAT, ENLACE_INVALIDO);
            verifyNoInteractions(asistente);
            assertThat(logs.list).allSatisfy(evento ->
                    assertThat(evento.getFormattedMessage()).doesNotContain("abc123"));
        }

        @Test
        void unFalloAlAbrirElEnlacePideReintentarSinElTokenEnElLog() {
            envioPosible();
            when(chats.abrirEnlace(anyString(), anyLong(), any()))
                    .thenReturn(Mono.error(new IllegalStateException("base caida")));

            atiende(TelegramMother.texto("/start abc123"));

            verify(bot).enviar(TelegramMother.CHAT, REINTENTAR);
            assertThat(logs.list).allSatisfy(evento ->
                    assertThat(evento.getFormattedMessage()).doesNotContain("abc123"));
        }

        @Test
        void unFalloAlLeerElPedidoDeUnContactoPideReintentar() {
            envioPosible();
            when(chats.pedidoAbierto(TelegramMother.CHAT, AHORA))
                    .thenReturn(Mono.error(new IllegalStateException("base caida")));

            atiende(TelegramMother.privado(TelegramMother.contactoPropio(TelegramMother.TELEFONO)));

            verify(bot).enviar(TelegramMother.CHAT, REINTENTAR);
            verify(chats, never()).vincular(any(), anyLong(), anyString(), any());
        }

        @Test
        void unFalloAlLeerElPedidoDeUnTextoDeUnChatSinVincularPideReintentar() {
            envioPosible();
            sinVincular();
            when(chats.pedidoAbierto(TelegramMother.CHAT, AHORA))
                    .thenReturn(Mono.error(new IllegalStateException("base caida")));

            atiende(TelegramMother.texto("hola"));

            verify(bot).enviar(TelegramMother.CHAT, REINTENTAR);
        }

        @Test
        void unFalloAlResolverElChatPideReintentar() {
            envioPosible();
            when(chats.usuarioDelChat(TelegramMother.CHAT))
                    .thenReturn(Mono.error(new IllegalStateException("base caida")));

            atiende(TelegramMother.texto("hola"));

            verify(bot).enviar(TelegramMother.CHAT, REINTENTAR);
        }

        /** Telegram es del acceso total (FIN-171): un gratis no vincula ni consume su pedido. */
        @Test
        void elContactoPropioDeUnUsuarioGratisNoVinculaYDiceQueRequiereAccesoTotal() {
            envioPosible();
            conPedido(TelegramMother.pedidoDeAna());
            gratis();

            atiende(TelegramMother.privado(TelegramMother.contactoPropio(TelegramMother.TELEFONO)));

            verify(bot).enviar(TelegramMother.CHAT, SIN_ACCESO_TOTAL);
            verify(chats, never()).vincular(any(), anyLong(), anyString(), any());
            assertThat(logs.list).allSatisfy(evento ->
                    assertThat(evento.getFormattedMessage()).doesNotContain("9990001"));
        }

        /** Sin saber el plan no se vincula: el fallo cierra, no abre. */
        @Test
        void unFalloAlConsultarElPlanAlVincularPideReintentarYNoVincula() {
            envioPosible();
            conPedido(TelegramMother.pedidoDeAna());
            when(planes.accesoTotal(ANA)).thenReturn(Mono.error(new IllegalStateException("base caida")));

            atiende(TelegramMother.privado(TelegramMother.contactoPropio(TelegramMother.TELEFONO)));

            verify(bot).enviar(TelegramMother.CHAT, REINTENTAR);
            verify(chats, never()).vincular(any(), anyLong(), anyString(), any());
        }

        @Test
        void unFalloAlVincularPideReintentarSinElTelefonoEnElLog() {
            envioPosible();
            conPedido(TelegramMother.pedidoDeAna());
            when(chats.vincular(any(), anyLong(), anyString(), any()))
                    .thenReturn(Mono.error(new IllegalStateException("base caida")));

            atiende(TelegramMother.privado(TelegramMother.contactoPropio(TelegramMother.TELEFONO)));

            verify(bot).enviar(TelegramMother.CHAT, REINTENTAR);
            verify(desvinculado, never()).atender(any(), anyLong(), any());
            assertThat(logs.list).allSatisfy(evento ->
                    assertThat(evento.getFormattedMessage()).doesNotContain("9990001"));
        }

        /** Telegram reintenta un update que no recibe 2xx: el fallo del envio no llega al webhook. */
        @Test
        void unFalloAlResponderTerminaSinError() {
            sinVincular();
            when(bot.enviar(anyLong(), any())).thenReturn(Mono.error(new IllegalStateException("Telegram caido")));

            atiende(TelegramMother.privado(null));
        }
    }

    @Nested
    class ConElAsistente {

        private void responde(RespuestaDelAsistente respuesta) {
            when(asistente.atender(any(), any(), any(), any())).thenReturn(Mono.just(respuesta));
        }

        @Test
        void unTextoLlegaAlAsistenteComoElUsuarioDelChatYSeEnviaSuAclaracionTalCual() {
            envioPosible();
            vinculado();
            responde(new RespuestaDelAsistente.Texto("En que cuenta?"));

            atiende(TelegramMother.texto("gaste 20 mil"));

            verify(asistente).atender(ANA, "gaste 20 mil", null, null);
            verify(bot).enviar(TelegramMother.CHAT, new RespuestaDelBot("En que cuenta?", TecladoDelBot.NINGUNO));
        }

        @Test
        void loRegistradoSaleConLosBotonesDelGrupo() {
            envioPosible();
            vinculado();
            RespuestaDelAsistente.Registro registro = new RespuestaDelAsistente.Registro(GRUPO,
                    List.of(TelegramMother.gasto("Almuerzo")));
            responde(registro);

            atiende(TelegramMother.texto("almuerzo 45 mil"));

            verify(bot).enviar(TelegramMother.CHAT, new RespuestaDelBot(
                    ES.registro(registro, TelegramMother.ana().zona()),
                    new TecladoDelBot.ConfirmarODescartar(GRUPO, "Confirmar", "Descartar")));
        }

        @Test
        void unaCorreccionConMovimientosSaleConLosBotonesDeSuGrupo() {
            envioPosible();
            vinculado();
            RespuestaDelAsistente.Correccion correccion = new RespuestaDelAsistente.Correccion("Corregí el movimiento 1.",
                    GRUPO, List.of(TelegramMother.gasto("Almuerzo")));
            responde(correccion);

            atiende(TelegramMother.texto("el 1 en Mercado"));

            verify(bot).enviar(TelegramMother.CHAT, new RespuestaDelBot(
                    ES.correccion(correccion, TelegramMother.ana().zona()),
                    new TecladoDelBot.ConfirmarODescartar(GRUPO, "Confirmar", "Descartar")));
        }

        @Test
        void unaCorreccionSinMovimientosSaleSinTeclado() {
            envioPosible();
            vinculado();
            responde(new RespuestaDelAsistente.Correccion("Corregí el movimiento 1.", GRUPO, List.of()));

            atiende(TelegramMother.texto("el 1 en Mercado"));

            verify(bot).enviar(TelegramMother.CHAT, new RespuestaDelBot("Corregí el movimiento 1.",
                    TecladoDelBot.NINGUNO));
        }

        @Test
        void elSaldoSaleSinBotones() {
            envioPosible();
            vinculado();
            RespuestaDelAsistente.Saldo saldo = new RespuestaDelAsistente.Saldo(LocalDate.of(2026, 10, 1),
                    LocalDate.of(2026, 10, 31), "COP", BigDecimal.ONE, BigDecimal.ONE, BigDecimal.ZERO,
                    BigDecimal.ZERO, List.of());
            responde(saldo);

            atiende(TelegramMother.texto("mi saldo"));

            verify(bot).enviar(TelegramMother.CHAT, new RespuestaDelBot(ES.saldo(saldo),
                    TecladoDelBot.NINGUNO));
        }

        @Test
        void losFormatosSeLeenEnCadaUpdateYElRangoSaleEnElDeCadaUno() {
            envioPosible();
            when(chats.usuarioDelChat(TelegramMother.CHAT)).thenReturn(
                    Mono.just(TelegramMother.ana("es", DateFormat.MDY, NumberFormat.COMMA_DOT)),
                    Mono.just(TelegramMother.ana("es", DateFormat.DMY_TEXT, NumberFormat.DOT_COMMA)));
            responde(new RespuestaDelAsistente.Saldo(LocalDate.of(2026, 10, 1), LocalDate.of(2026, 10, 31), "COP",
                    new BigDecimal("45000.5"), BigDecimal.ONE, BigDecimal.ZERO, BigDecimal.ZERO, List.of()));

            atiende(TelegramMother.texto("mi saldo"));
            atiende(TelegramMother.texto("mi saldo"));

            InOrder orden = inOrder(bot);
            orden.verify(bot).enviar(eq(TelegramMother.CHAT),
                    argThat(r -> r.texto().startsWith("Del 10/01/2026 al 10/31/2026:\nIngresos: 45,000.5 COP")));
            orden.verify(bot).enviar(eq(TelegramMother.CHAT),
                    argThat(r -> r.texto().startsWith("Del 01/oct/2026 al 31/oct/2026:\nIngresos: 45.000,5 COP")));
        }

        @Test
        void losMovimientosSalenEnLaZonaDelUsuario() {
            envioPosible();
            vinculado();
            RespuestaDelAsistente.Movimientos consulta = new RespuestaDelAsistente.Movimientos(
                    LocalDate.of(2026, 10, 1), LocalDate.of(2026, 10, 31), "COP", BigDecimal.ZERO,
                    new BigDecimal("45000"), new BigDecimal("-45000"), List.of(TelegramMother.gasto("Almuerzo")));
            responde(consulta);

            atiende(TelegramMother.texto("mis gastos"));

            verify(bot).enviar(TelegramMother.CHAT, new RespuestaDelBot(
                    ES.movimientos(consulta, TelegramMother.ana().zona()), TecladoDelBot.NINGUNO));
        }

        @Test
        void unaFotoSeDescargaYLlegaConSuPieComoImagenJpeg() {
            envioPosible();
            vinculado();
            when(bot.descargar("foto-grande")).thenReturn(Mono.just(BYTES));
            responde(new RespuestaDelAsistente.Texto("ok"));

            atiende(TelegramMother.conArchivo("el recibo", TelegramMother.foto()));

            verify(asistente).atender(ANA, "el recibo", "image/jpeg", BYTES);
        }

        @Test
        void unaNotaDeVozSinPieLlegaSinTexto() {
            envioPosible();
            vinculado();
            when(bot.descargar("voz-file-id")).thenReturn(Mono.just(BYTES));
            responde(new RespuestaDelAsistente.Texto("ok"));

            atiende(TelegramMother.conArchivo(null, TelegramMother.notaDeVoz()));

            verify(asistente).atender(ANA, null, "audio/ogg", BYTES);
        }

        /** Un video, un documento o un sticker llegan sin texto, archivo ni contacto. */
        @Test
        void unMensajeSinContenidoQueElBotEntiendaRecibeElTextoDeNoAdmitido() {
            envioPosible();
            vinculado();

            atiende(TelegramMother.privado(null));

            verify(bot).enviar(TelegramMother.CHAT, NO_ADMITIDO);
            verifyNoInteractions(asistente);
        }

        @Test
        void unArchivoQueTelegramDeclaraMasGrandeQueElTopeNoSeDescarga() {
            envioPosible();
            vinculado();

            atiende(TelegramMother.conArchivo(null, new ArchivoDeTelegram("voz-grande", "audio/ogg",
                    ArchivoDeTelegram.TOPE_ARCHIVO + 1L)));

            verify(bot).enviar(TelegramMother.CHAT, ARCHIVO_NO_ADMITIDO);
            verify(bot, never()).descargar(anyString());
            verifyNoInteractions(asistente);
        }

        @Test
        void unArchivoSinTamanoDeclaradoSeDescarga() {
            envioPosible();
            vinculado();
            when(bot.descargar("sin-tamano")).thenReturn(Mono.just(BYTES));
            responde(new RespuestaDelAsistente.Texto("ok"));

            atiende(TelegramMother.conArchivo(null, new ArchivoDeTelegram("sin-tamano", "audio/mpeg", null)));

            verify(asistente).atender(ANA, null, "audio/mpeg", BYTES);
        }

        @Test
        void unArchivoQueElAsistenteNoAdmiteRecibeElTextoDeArchivoNoAdmitido() {
            envioPosible();
            vinculado();
            when(bot.descargar("voz-file-id")).thenReturn(Mono.just(BYTES));
            responde(new RespuestaDelAsistente.ArchivoNoAdmitido());

            atiende(TelegramMother.conArchivo(null, TelegramMother.notaDeVoz()));

            verify(bot).enviar(TelegramMother.CHAT, ARCHIVO_NO_ADMITIDO);
        }

        @Test
        void unFalloDelModeloPideReintentarSinElTextoEnElLog() {
            envioPosible();
            vinculado();
            when(asistente.atender(any(), any(), any(), any()))
                    .thenReturn(Mono.error(new IllegalStateException("el modelo no respondio")));

            atiende(TelegramMother.texto("mi secreto 4455"));

            verify(bot).enviar(TelegramMother.CHAT, REINTENTAR);
            assertThat(logs.list).isNotEmpty().allSatisfy(evento ->
                    assertThat(evento.getFormattedMessage()).doesNotContain("4455"));
        }

        @Test
        void siTelegramNoEntregaElArchivoPideReintentar() {
            envioPosible();
            vinculado();
            when(bot.descargar("foto-grande")).thenReturn(Mono.error(new IllegalStateException("getFile 400")));

            atiende(TelegramMother.conArchivo(null, TelegramMother.foto()));

            verify(bot).enviar(TelegramMother.CHAT, REINTENTAR);
            verifyNoInteractions(asistente);
        }

        @Test
        void unTextoDeMasDeMilCaracteresRespondeEnEspanolSinLlamarAlAsistente() {
            envioPosible();
            vinculado();

            atiende(TelegramMother.texto("a".repeat(MensajeDeTelegram.TOPE_TEXTO + 1)));

            verify(bot).enviar(TelegramMother.CHAT, TEXTO_DEMASIADO_LARGO);
            verifyNoInteractions(asistente);
        }

        @Test
        void unPieDeFotoDeMasDeMilCaracteresRespondeEnInglesSinDescargarNiLlamarAlAsistente() {
            envioPosible();
            when(chats.usuarioDelChat(TelegramMother.CHAT)).thenReturn(Mono.just(TelegramMother.anaEn()));

            atiende(TelegramMother.conArchivo("a".repeat(MensajeDeTelegram.TOPE_TEXTO + 1), TelegramMother.foto()));

            verify(bot).enviar(TelegramMother.CHAT, new RespuestaDelBot(
                    "The message is too long. Write up to 1000 characters.", TecladoDelBot.NINGUNO));
            verify(bot, never()).descargar(anyString());
            verifyNoInteractions(asistente);
        }

        @Test
        void unTextoDeExactamenteMilCaracteresLlegaAlAsistenteCompleto() {
            String mil = "a".repeat(MensajeDeTelegram.TOPE_TEXTO);
            envioPosible();
            vinculado();
            responde(new RespuestaDelAsistente.Texto("ok"));

            atiende(TelegramMother.texto(mil));

            verify(asistente).atender(ANA, mil, null, null);
        }

        @Test
        void siElAsistenteDevuelveTextoDemasiadoLargoRespondeElTextoFijo() {
            envioPosible();
            vinculado();
            responde(new RespuestaDelAsistente.TextoDemasiadoLargo());

            atiende(TelegramMother.texto("hola"));

            verify(bot).enviar(TelegramMother.CHAT, TEXTO_DEMASIADO_LARGO);
        }
    }

    @Nested
    class UsuarioGratis {

        private PublisherProbe<Void> cerrar;

        @BeforeEach
        void gratisYVinculado() {
            cerrar = PublisherProbe.empty();
            lenient().when(bot.cerrarEspera("cb-1")).thenReturn(cerrar.mono());
            lenient().when(chats.usuarioDelChat(TelegramMother.CHAT)).thenReturn(Mono.just(TelegramMother.ana()));
            gratis();
        }

        private void nadaSeEnvia() {
            verify(bot, never()).enviar(anyLong(), any());
            verifyNoInteractions(asistente, grupos, desvinculado);
            verify(chats, never()).vincular(any(), anyLong(), anyString(), any());
            verify(chats, never()).desvincular(any(), anyLong());
        }

        /** El enlace es la unica excepcion: con un usuario gratis tambien se abre, y el rechazo llega al compartir. */
        @Test
        void unStartConTokenSigueLaVinculacionYRecibeElTextoDeEnlaceAceptado() {
            envioPosible();
            when(chats.abrirEnlace(TelegramMother.TOKEN_DE_ENLACE, TelegramMother.CHAT, AHORA))
                    .thenReturn(Mono.just(TelegramMother.ana()));

            atiende(TelegramMother.texto("/start " + TelegramMother.TOKEN_DE_ENLACE));

            verify(bot).enviar(TelegramMother.CHAT, ENLACE_ACEPTADO);
            verifyNoInteractions(asistente, grupos);
        }

        @Test
        void unTextoNoLlegaAlAsistenteNiRecibeRespuesta() {
            atiende(TelegramMother.texto("gaste 20 mil"));

            nadaSeEnvia();
        }

        @Test
        void unaFotoNoSeDescargaNiRecibeRespuesta() {
            atiende(TelegramMother.conArchivo("el mercado", TelegramMother.foto()));

            verify(bot, never()).descargar(anyString());
            nadaSeEnvia();
        }

        @Test
        void unStartNoRecibeSaludo() {
            atiende(TelegramMother.texto("/start"));

            nadaSeEnvia();
        }

        @Test
        void desvincularNoPideConfirmacion() {
            atiende(TelegramMother.texto("/desvincular"));

            nadaSeEnvia();
        }

        @Test
        void unContactoCompartidoNoRecibeRespuestaNiCambiaElVinculo() {
            atiende(TelegramMother.privado(TelegramMother.contactoPropio(TelegramMother.TELEFONO)));

            nadaSeEnvia();
        }

        @Test
        void elLogDiceQueNoSeRespondeSinElTelefonoNiElTexto() {
            atiende(TelegramMother.texto("gaste 20 mil"));

            assertThat(logs.list).anySatisfy(evento ->
                    assertThat(evento.getFormattedMessage()).contains("sin acceso total")
                            .contains(String.valueOf(TelegramMother.CHAT)));
            assertThat(logs.list).allSatisfy(evento ->
                    assertThat(evento.getFormattedMessage()).doesNotContain("gaste 20 mil").doesNotContain("9990001"));
        }

        @Test
        void unChatSinVincularSigueRecibiendoElTextoFijoSinConsultarElPlan() {
            envioPosible();
            when(chats.usuarioDelChat(TelegramMother.CHAT)).thenReturn(Mono.empty());

            atiende(TelegramMother.texto("gaste 20 mil"));

            verify(bot).enviar(TelegramMother.CHAT, SIN_VINCULAR);
            verifyNoInteractions(planes);
        }

        @ParameterizedTest
        @ValueSource(strings = {"confirmar:71000000-0000-7000-8000-000000000001",
                "descartar:71000000-0000-7000-8000-000000000001", "desvincular:confirmar", "desvincular:cancelar"})
        void unBotonSoloCierraLaEspera(String datos) {
            atiende(TelegramMother.pulsar(datos));

            cerrar.assertWasSubscribed();
            verify(bot, never()).quitarBotones(anyLong(), anyLong());
            nadaSeEnvia();
        }

        @Test
        void alVolverAPagoElSiguienteUpdateSeAtiendeSinVolverAVincular() {
            envioPosible();
            when(planes.accesoTotal(ANA)).thenReturn(Mono.just(false), Mono.just(true));

            atiende(TelegramMother.texto("/start"));
            atiende(TelegramMother.texto("/start"));

            verify(bot).enviar(TelegramMother.CHAT, YA_VINCULADO);
            verify(chats, never()).vincular(any(), anyLong(), anyString(), any());
        }

        @Test
        void unFalloAlConsultarElPlanDeUnTextoPideReintentar() {
            envioPosible();
            when(planes.accesoTotal(ANA)).thenReturn(Mono.error(new IllegalStateException("base caida")));

            atiende(TelegramMother.texto("gaste 20 mil"));

            verify(bot).enviar(TelegramMother.CHAT, REINTENTAR);
            verifyNoInteractions(asistente);
        }

        @Test
        void unFalloAlConsultarElPlanDeUnBotonDiceQueNoPudoGuardar() {
            envioPosible();
            when(planes.accesoTotal(ANA)).thenReturn(Mono.error(new IllegalStateException("base caida")));

            atiende(TelegramMother.pulsar("confirmar:" + GRUPO));

            verify(bot).enviar(TelegramMother.CHAT, NO_GUARDADO);
            verifyNoInteractions(grupos);
        }
    }

    @Nested
    class UpdateRepetido {

        @Test
        void unMensajeYaAtendidoNoSeProcesa() {
            when(updates.primeraVez(UPDATE)).thenReturn(Mono.just(false));

            atiende(TelegramMother.texto("gaste 20 mil"));

            verifyNoInteractions(bot, chats, asistente);
        }

        @Test
        void unBotonYaAtendidoNoSeProcesa() {
            when(updates.primeraVez(UPDATE)).thenReturn(Mono.just(false));

            atiende(TelegramMother.pulsar("confirmar:" + GRUPO));

            verifyNoInteractions(bot, chats, grupos);
        }

        @Test
        void siNoSePuedeRegistrarElUpdatePideReintentar() {
            envioPosible();
            when(updates.primeraVez(UPDATE)).thenReturn(Mono.error(new IllegalStateException("base caida")));

            atiende(TelegramMother.texto("gaste 20 mil"));

            verify(bot).enviar(TelegramMother.CHAT, REINTENTAR);
            verifyNoInteractions(chats, asistente);
        }
    }

    @Nested
    class Botones {

        private PublisherProbe<Void> cerrar;

        @BeforeEach
        void esperaCerrable() {
            cerrar = PublisherProbe.empty();
            lenient().when(bot.cerrarEspera("cb-1")).thenReturn(cerrar.mono());
            lenient().when(bot.quitarBotones(anyLong(), anyLong())).thenReturn(Mono.empty());
        }

        @Test
        void confirmarGuardaElGrupoQuitaLosBotonesYDiceCuantos() {
            envioPosible();
            vinculado();
            when(grupos.confirmar(ANA, GRUPO)).thenReturn(Mono.just(2));

            atiende(TelegramMother.pulsar("confirmar:" + GRUPO));

            cerrar.assertWasSubscribed();
            verify(bot).quitarBotones(TelegramMother.CHAT, 55L);
            verify(bot).enviar(TelegramMother.CHAT, new RespuestaDelBot("Listo, guardé 2 movimientos.",
                    TecladoDelBot.NINGUNO));
        }

        @Test
        void descartarBorraElGrupoQuitaLosBotonesYLoDice() {
            envioPosible();
            vinculado();
            when(grupos.descartar(ANA, GRUPO)).thenReturn(Mono.empty());

            atiende(TelegramMother.pulsar("descartar:" + GRUPO));

            verify(bot).quitarBotones(TelegramMother.CHAT, 55L);
            verify(bot).enviar(TelegramMother.CHAT, DESCARTADOS);
        }

        @Test
        void unGrupoQueYaNoEstaPendienteQuitaLosBotonesYLoDice() {
            envioPosible();
            vinculado();
            when(grupos.confirmar(ANA, GRUPO))
                    .thenReturn(Mono.error(new GrupoYaNoPendienteException(new IllegalStateException("409"))));

            atiende(TelegramMother.pulsar("confirmar:" + GRUPO));

            verify(bot).quitarBotones(TelegramMother.CHAT, 55L);
            verify(bot).enviar(TelegramMother.CHAT, YA_NO_PENDIENTE);
        }

        @Test
        void otroErrorAlGuardarDejaLosBotonesYDiceQueNoPudo() {
            envioPosible();
            vinculado();
            when(grupos.confirmar(ANA, GRUPO)).thenReturn(Mono.error(new IllegalStateException("cuenta archivada")));

            atiende(TelegramMother.pulsar("confirmar:" + GRUPO));

            verify(bot, never()).quitarBotones(anyLong(), anyLong());
            verify(bot).enviar(TelegramMother.CHAT, NO_GUARDADO);
        }

        @ParameterizedTest
        @NullSource
        @ValueSource(strings = {"", "borrar:71000000-0000-7000-8000-000000000001", "confirmar:no-es-un-uuid",
                "confirmar:1-1-1-1-1", "confirmar:71000000-0000-7000-8000-000000000001:extra"})
        void unBotonConDatosDesconocidosSoloCierraLaEspera(String datos) {
            vinculado();

            atiende(TelegramMother.pulsar(datos));

            cerrar.assertWasSubscribed();
            verify(bot, never()).enviar(anyLong(), any());
            verifyNoInteractions(grupos);
        }

        @Test
        void unBotonSinSuMensajeSoloCierraLaEspera() {
            atiende(TelegramMother.pulsarSinMensaje("confirmar:" + GRUPO));

            cerrar.assertWasSubscribed();
            verify(bot, never()).enviar(anyLong(), any());
            verifyNoInteractions(chats, grupos);
        }

        @Test
        void unBotonDeUnGrupoRecibeQueSoloAtiendeChatsPrivados() {
            envioPosible();

            atiende(TelegramMother.pulsarEnGrupo("confirmar:" + GRUPO));

            verify(bot).enviar(TelegramMother.GRUPO, SOLO_PRIVADOS);
            verifyNoInteractions(chats, grupos);
        }

        @Test
        void unBotonDeUnChatQueYaNoEstaVinculadoNoCambiaElGrupo() {
            envioPosible();
            sinVincular();

            atiende(TelegramMother.pulsar("confirmar:" + GRUPO));

            verify(bot).enviar(TelegramMother.CHAT, SIN_VINCULAR);
            verifyNoInteractions(grupos);
        }

        @Test
        void unFalloAlCerrarLaEsperaNoImpideConfirmar() {
            envioPosible();
            vinculado();
            when(bot.cerrarEspera("cb-1")).thenReturn(Mono.error(new IllegalStateException("Telegram caido")));
            when(grupos.confirmar(ANA, GRUPO)).thenReturn(Mono.just(1));

            atiende(TelegramMother.pulsar("confirmar:" + GRUPO));

            verify(bot).enviar(TelegramMother.CHAT, new RespuestaDelBot("Listo, guardé 1 movimiento.",
                    TecladoDelBot.NINGUNO));
        }

        @Test
        void unFalloAlQuitarLosBotonesNoImpideElMensaje() {
            envioPosible();
            vinculado();
            when(bot.quitarBotones(anyLong(), anyLong())).thenReturn(Mono.error(new IllegalStateException("400")));
            when(grupos.descartar(ANA, GRUPO)).thenReturn(Mono.empty());

            atiende(TelegramMother.pulsar("descartar:" + GRUPO));

            verify(bot).enviar(TelegramMother.CHAT, DESCARTADOS);
        }

        @Test
        void unFalloAlLeerElChatDiceQueNoPudoGuardar() {
            envioPosible();
            when(chats.usuarioDelChat(TelegramMother.CHAT))
                    .thenReturn(Mono.error(new IllegalStateException("base caida")));

            atiende(TelegramMother.pulsar("confirmar:" + GRUPO));

            verify(bot).enviar(TelegramMother.CHAT, NO_GUARDADO);
            verifyNoInteractions(grupos);
        }

        @Test
        void siNoSePuedeRegistrarElUpdateDiceQueNoPudoGuardar() {
            envioPosible();
            when(updates.primeraVez(UPDATE)).thenReturn(Mono.error(new IllegalStateException("base caida")));

            atiende(TelegramMother.pulsar("confirmar:" + GRUPO));

            verify(bot).enviar(TelegramMother.CHAT, NO_GUARDADO);
            verifyNoInteractions(grupos);
        }

        @Test
        void siNoSePuedeRegistrarElUpdateDeUnBotonSinMensajeNoEnviaNada() {
            when(updates.primeraVez(UPDATE)).thenReturn(Mono.error(new IllegalStateException("base caida")));

            atiende(TelegramMother.pulsarSinMensaje("confirmar:" + GRUPO));

            verify(bot, never()).enviar(anyLong(), any());
        }
    }

    @Nested
    class Desvincular {

        @BeforeEach
        void esperaCerrable() {
            lenient().when(bot.cerrarEspera("cb-1")).thenReturn(Mono.empty());
            lenient().when(bot.quitarBotones(anyLong(), anyLong())).thenReturn(Mono.empty());
        }

        @ParameterizedTest
        @ValueSource(strings = {"/desvincular", "/desvincular ya"})
        void elComandoEnUnChatVinculadoPideConfirmarConLosBotonesSinLlegarAlAsistente(String texto) {
            envioPosible();
            vinculado();

            atiende(TelegramMother.texto(texto));

            verify(bot).enviar(TelegramMother.CHAT, CONFIRMAR_DESVINCULAR);
            verifyNoInteractions(asistente, desvinculado);
            verify(chats, never()).desvincular(any(), anyLong());
        }

        @Test
        void elComandoEnUnChatSinVincularRecibeElTextoFijo() {
            envioPosible();
            sinVincular();

            atiende(TelegramMother.texto("/desvincular"));

            verify(bot).enviar(TelegramMother.CHAT, SIN_VINCULAR);
            verifyNoInteractions(asistente, desvinculado);
        }

        @Test
        void desvincularQuitaElChatLosBotonesYDelegaElAviso() {
            vinculado();
            when(chats.desvincular(ANA, TelegramMother.CHAT)).thenReturn(Mono.empty());
            when(desvinculado.atender(ANA, TelegramMother.CHAT, Locale.of("es"))).thenReturn(Mono.empty());

            atiende(TelegramMother.pulsar("desvincular:confirmar"));

            InOrder orden = inOrder(chats, bot, desvinculado);
            orden.verify(chats).desvincular(ANA, TelegramMother.CHAT);
            orden.verify(bot).quitarBotones(TelegramMother.CHAT, 55L);
            orden.verify(desvinculado).atender(ANA, TelegramMother.CHAT, Locale.of("es"));
            verify(bot, never()).enviar(anyLong(), any());
            verifyNoInteractions(grupos, asistente);
        }

        @Test
        void unFalloAlDesvincularPideReintentarYDejaLosBotones() {
            envioPosible();
            vinculado();
            when(chats.desvincular(ANA, TelegramMother.CHAT))
                    .thenReturn(Mono.error(new IllegalStateException("base caida")));

            atiende(TelegramMother.pulsar("desvincular:confirmar"));

            verify(bot).enviar(TelegramMother.CHAT, REINTENTAR);
            verify(bot, never()).quitarBotones(anyLong(), anyLong());
            verifyNoInteractions(desvinculado);
        }

        @Test
        void cancelarQuitaLosBotonesYNoCambiaNada() {
            envioPosible();
            vinculado();

            atiende(TelegramMother.pulsar("desvincular:cancelar"));

            verify(bot).quitarBotones(TelegramMother.CHAT, 55L);
            verify(bot).enviar(TelegramMother.CHAT, SIGUE_VINCULADO);
            verify(chats, never()).desvincular(any(), anyLong());
            verifyNoInteractions(desvinculado, asistente, grupos);
        }

        @ParameterizedTest
        @ValueSource(strings = {"desvincular:confirmar", "desvincular:cancelar"})
        void unBotonDeDesvincularDeUnChatSinVincularRecibeElTextoFijo(String datos) {
            envioPosible();
            sinVincular();

            atiende(TelegramMother.pulsar(datos));

            verify(bot).enviar(TelegramMother.CHAT, SIN_VINCULAR);
            verify(chats, never()).desvincular(any(), anyLong());
            verifyNoInteractions(desvinculado);
        }
    }

    /** FIN-201: los textos fijos salen en el idioma del usuario vinculado o, sin vincular, en el de Telegram. */
    @Nested
    class Idioma {

        private static final String SIN_VINCULAR_EN = "This chat is not linked to a FinanceApp account yet. To"
                + " link it, request the link from your profile on the web.";

        private static final String SIN_VINCULAR_ES = "Este chat todavía no está vinculado a una cuenta de FinanceApp."
                + " Para vincularlo, pide el enlace desde tu perfil en la web.";

        @BeforeEach
        void esperaCerrable() {
            lenient().when(bot.cerrarEspera("cb-1")).thenReturn(Mono.empty());
            lenient().when(bot.quitarBotones(anyLong(), anyLong())).thenReturn(Mono.empty());
        }

        private void vinculadoEnIngles() {
            when(chats.usuarioDelChat(TelegramMother.CHAT)).thenReturn(Mono.just(TelegramMother.anaEn()));
        }


        @Test
        void elSaludoDeUnUsuarioEnInglesSaleEnIngles() {
            envioPosible();
            vinculadoEnIngles();

            atiende(TelegramMother.texto("/start", "es"));

            verify(bot).enviar(TelegramMother.CHAT, new RespuestaDelBot(
                    "Hi, Ana. This chat is already linked to your FinanceApp account.", TecladoDelBot.NINGUNO));
        }

        @Test
        void loRegistradoParaUnUsuarioEnInglesSaleEnInglesConSusBotones() {
            envioPosible();
            vinculadoEnIngles();
            RespuestaDelAsistente.Registro registro = new RespuestaDelAsistente.Registro(GRUPO,
                    List.of(TelegramMother.gasto("Almuerzo")));
            when(asistente.atender(any(), any(), any(), any())).thenReturn(Mono.just(registro));

            atiende(TelegramMother.texto("lunch 45000"));

            verify(bot).enviar(TelegramMother.CHAT, new RespuestaDelBot("""
                    I registered 1 unconfirmed transaction:

                    1. Expense
                    Account: Billetera
                    Category: Mercado
                    Amount: 45,000 COP
                    Description: Almuerzo
                    Date: 17/10/2026

                    If you do not confirm them here, they stay in Pending on the web.""",
                    new TecladoDelBot.ConfirmarODescartar(GRUPO, "Confirm", "Discard")));
        }

        @Test
        void loRegistradoParaUnUsuarioEnEspanolSaleEnEspanolAunqueTelegramDigaIngles() {
            envioPosible();
            vinculado();
            RespuestaDelAsistente.Registro registro = new RespuestaDelAsistente.Registro(GRUPO,
                    List.of(TelegramMother.gasto("Almuerzo")));
            when(asistente.atender(any(), any(), any(), any())).thenReturn(Mono.just(registro));

            atiende(TelegramMother.texto("almuerzo 45 mil", "en-US"));

            verify(bot).enviar(eq(TelegramMother.CHAT), argThat(r ->
                    r.texto().startsWith("Registré 1 movimiento sin confirmar:")
                            && r.texto().contains("Monto: 45.000 COP")
                            && r.teclado().equals(new TecladoDelBot.ConfirmarODescartar(GRUPO, "Confirmar",
                                    "Descartar"))));
        }

        @Test
        void confirmarEnInglesDiceCuantosGuardo() {
            envioPosible();
            vinculadoEnIngles();
            when(grupos.confirmar(ANA, GRUPO)).thenReturn(Mono.just(2));

            atiende(TelegramMother.pulsar("confirmar:" + GRUPO, "es"));

            verify(bot).enviar(TelegramMother.CHAT, new RespuestaDelBot("Done, I saved 2 transactions.",
                    TecladoDelBot.NINGUNO));
        }

        @Test
        void descartarEnInglesLoDice() {
            envioPosible();
            vinculadoEnIngles();
            when(grupos.descartar(ANA, GRUPO)).thenReturn(Mono.empty());

            atiende(TelegramMother.pulsar("descartar:" + GRUPO));

            verify(bot).enviar(TelegramMother.CHAT, new RespuestaDelBot(
                    "I discarded the transactions. Nothing was saved.", TecladoDelBot.NINGUNO));
        }

        @Test
        void unFalloAlGuardarEnInglesDiceQueNoPudo() {
            envioPosible();
            vinculadoEnIngles();
            when(grupos.confirmar(ANA, GRUPO)).thenReturn(Mono.error(new IllegalStateException("cuenta archivada")));

            atiende(TelegramMother.pulsar("confirmar:" + GRUPO));

            verify(bot).enviar(TelegramMother.CHAT, new RespuestaDelBot(
                    "I could not save the transactions now. Try again or review them in Pending on the web.",
                    TecladoDelBot.NINGUNO));
        }

        @Test
        void desvincularEnInglesPideConfirmarConSusBotones() {
            envioPosible();
            vinculadoEnIngles();

            atiende(TelegramMother.texto("/desvincular"));

            verify(bot).enviar(TelegramMother.CHAT, new RespuestaDelBot("Do you want to unlink this chat from your"
                    + " FinanceApp account? To link it again you will have to request the link from your profile.",
                    new TecladoDelBot.ConfirmarDesvinculacion("Unlink", "Cancel")));
        }

        @Test
        void cancelarEnInglesDiceQueSigueVinculado() {
            envioPosible();
            vinculadoEnIngles();

            atiende(TelegramMother.pulsar("desvincular:cancelar"));

            verify(bot).enviar(TelegramMother.CHAT, new RespuestaDelBot(
                    "Done, this chat is still linked to your FinanceApp account.", TecladoDelBot.NINGUNO));
        }

        @Test
        void unContenidoNoAdmitidoEnInglesSaleEnIngles() {
            envioPosible();
            vinculadoEnIngles();

            atiende(TelegramMother.texto(null));

            verify(bot).enviar(TelegramMother.CHAT, new RespuestaDelBot(
                    "I only understand text, voice notes, audio and photos.", TecladoDelBot.NINGUNO));
        }

        @ParameterizedTest
        @CsvSource({
                "es, en, Alcanzaste el límite de mensajes del asistente. Intenta de nuevo en 13 segundos.",
                "en, es, You reached the assistant message limit. Try again in 13 seconds."
        })
        void elCupoAgotadoAvisaLaEsperaRedondeadaEnElIdiomaDelPerfil(String perfil, String telegram,
                String aviso) {
            envioPosible();
            var usuario = perfil.equals("en") ? TelegramMother.anaEn() : TelegramMother.ana();
            when(chats.usuarioDelChat(TelegramMother.CHAT)).thenReturn(Mono.just(usuario));
            var cupoAgotado = new DemasiadasPeticionesException("error.asistente.cupo-agotado", "data",
                    Duration.ofMillis(12_300));
            when(asistente.atender(ANA, "hola", null, null)).thenReturn(Mono.error(cupoAgotado));

            atiende(TelegramMother.texto("hola", telegram));

            verify(bot).enviar(TelegramMother.CHAT, new RespuestaDelBot(aviso, TecladoDelBot.NINGUNO));
        }

        @Test
        void unFalloDelAsistenteEnInglesSaleEnInglesDelUsuarioAunqueTelegramDigaEspanol() {
            envioPosible();
            vinculadoEnIngles();
            when(asistente.atender(any(), any(), any(), any()))
                    .thenReturn(Mono.error(new IllegalStateException("modelo caido")));

            atiende(TelegramMother.texto("hola", "es"));

            verify(bot).enviar(TelegramMother.CHAT, new RespuestaDelBot(
                    "I could not process your message. Try again in a moment.", TecladoDelBot.NINGUNO));
        }

        @Test
        void unFalloAlResolverElChatSaleEnElIdiomaDeTelegram() {
            envioPosible();
            when(chats.usuarioDelChat(TelegramMother.CHAT)).thenReturn(Mono.error(new IllegalStateException("base")));

            atiende(TelegramMother.texto("hola", "en"));

            verify(bot).enviar(TelegramMother.CHAT, new RespuestaDelBot(
                    "I could not process your message. Try again in a moment.", TecladoDelBot.NINGUNO));
        }

        @Test
        void unChatSinVincularConCodigoEnInglesRecibeElTextoEnInglesYElBotonEnIngles() {
            envioPosible();
            sinVincular();

            atiende(TelegramMother.texto("hola", "en-US"));

            verify(bot).enviar(TelegramMother.CHAT, new RespuestaDelBot(SIN_VINCULAR_EN, TecladoDelBot.QUITAR));
        }

        @ParameterizedTest
        @NullSource
        @ValueSource(strings = {"pt-BR", "es", ""})
        void unChatSinVincularConOtroCodigoOSinCodigoRecibeElTextoEnEspanol(String codigo) {
            envioPosible();
            sinVincular();

            atiende(TelegramMother.texto("hola", codigo));

            verify(bot).enviar(TelegramMother.CHAT, new RespuestaDelBot(SIN_VINCULAR_ES, TecladoDelBot.QUITAR));
        }

        @Test
        void unGrupoConCodigoEnInglesRecibeQueSoloAtiendeChatsPrivadosEnIngles() {
            envioPosible();

            atiende(TelegramMother.deGrupo(null, "en"));

            verify(bot).enviar(TelegramMother.GRUPO, new RespuestaDelBot("This bot only works in private chats.",
                    TecladoDelBot.NINGUNO));
        }

        @Test
        void unBotonDeUnGrupoConCodigoEnInglesRecibeQueSoloAtiendeChatsPrivadosEnIngles() {
            envioPosible();

            atiende(TelegramMother.pulsarEnGrupo("confirmar:" + GRUPO, "en"));

            verify(bot).enviar(TelegramMother.GRUPO, new RespuestaDelBot("This bot only works in private chats.",
                    TecladoDelBot.NINGUNO));
        }

        @Test
        void unBotonDeUnChatSinVincularConCodigoEnInglesRecibeElTextoEnIngles() {
            envioPosible();
            sinVincular();

            atiende(TelegramMother.pulsar("confirmar:" + GRUPO, "en"));

            verify(bot).enviar(TelegramMother.CHAT, new RespuestaDelBot(SIN_VINCULAR_EN, TecladoDelBot.QUITAR));
        }

        @Test
        void unFalloDeUnBotonSinUsuarioSaleEnElIdiomaDeTelegram() {
            envioPosible();
            when(chats.usuarioDelChat(TelegramMother.CHAT)).thenReturn(Mono.error(new IllegalStateException("base")));

            atiende(TelegramMother.pulsar("confirmar:" + GRUPO, "en"));

            verify(bot).enviar(TelegramMother.CHAT, new RespuestaDelBot(
                    "I could not save the transactions now. Try again or review them in Pending on the web.",
                    TecladoDelBot.NINGUNO));
        }

        @Test
        void unContactoAjenoConCodigoEnInglesRecibeElTextoEnIngles() {
            envioPosible();
            conPedido(TelegramMother.pedidoDeAnaEn());

            atiende(TelegramMother.privado(new MensajeDeTelegram.Contacto(888002L, TelegramMother.TELEFONO), "en"));

            verify(bot).enviar(TelegramMother.CHAT, new RespuestaDelBot(
                    "I can only link this chat with your own number. Share it with the button below.",
                    new TecladoDelBot.PedirContacto("Share my number")));
        }

        @Test
        void unEnlaceQueNoSirveConCodigoEnInglesRecibeElTextoEnIngles() {
            envioPosible();
            when(chats.abrirEnlace("abc123", TelegramMother.CHAT, AHORA)).thenReturn(Mono.empty());

            atiende(TelegramMother.texto("/start abc123", "en"));

            verify(bot).enviar(TelegramMother.CHAT, new RespuestaDelBot(
                    "This link no longer works. Request a new one from your profile on the web.",
                    TecladoDelBot.QUITAR));
        }

        @Test
        void unEnlaceDeUnUsuarioEnInglesDesdeUnTelegramEnEspanolSaleEnInglesConElBotonEnIngles() {
            envioPosible();
            when(chats.abrirEnlace(TelegramMother.TOKEN_DE_ENLACE, TelegramMother.CHAT, AHORA))
                    .thenReturn(Mono.just(TelegramMother.anaEn()));

            atiende(TelegramMother.texto("/start " + TelegramMother.TOKEN_DE_ENLACE, "es"));

            verify(bot).enviar(TelegramMother.CHAT, new RespuestaDelBot(
                    "Share your number with the button below to finish linking this chat.",
                    new TecladoDelBot.PedirContacto("Share my number")));
        }

        @Test
        void unTextoConElEnlaceAbiertoDeUnUsuarioEnInglesSaleEnInglesAunqueTelegramDigaEspanol() {
            envioPosible();
            sinVincular();
            conPedido(TelegramMother.pedidoDeAnaEn());

            atiende(TelegramMother.texto("hola", "es"));

            verify(bot).enviar(TelegramMother.CHAT, new RespuestaDelBot(
                    "Share your number with the button below to finish linking this chat.",
                    new TecladoDelBot.PedirContacto("Share my number")));
        }

        @Test
        void unNumeroDistintoConElEnlaceDeUnUsuarioEnInglesSaleEnIngles() {
            envioPosible();
            conPedido(TelegramMother.pedidoDeAnaEn());

            atiende(TelegramMother.privado(TelegramMother.contactoPropio("+573009990002"), "es"));

            verify(bot).enviar(TelegramMother.CHAT, new RespuestaDelBot("That number is not the phone of the account"
                    + " that requested the link. Check the phone in your profile and share it again.",
                    new TecladoDelBot.PedirContacto("Share my number")));
        }

        @Test
        void unPhoneSinAdmitirConElEnlaceDeUnUsuarioEnInglesSaleEnIngles() {
            envioPosible();
            conPedido(new PedidoDeVinculacion(TelegramMother.anaEn(), TelegramMother.TELEFONO, false));

            atiende(TelegramMother.privado(TelegramMother.contactoPropio(TelegramMother.TELEFONO), "es"));

            verify(bot).enviar(TelegramMother.CHAT, new RespuestaDelBot(
                    "I could not link this chat with that number.", TecladoDelBot.QUITAR));
        }

        @Test
        void alVincularElSaludoSaleEnElIdiomaDelUsuarioDelEnlaceNoEnElDeTelegram() {
            envioPosible();
            conPedido(TelegramMother.pedidoDeAnaEn());
            when(chats.vincular(ANA, TelegramMother.CHAT, TelegramMother.TELEFONO, AHORA))
                    .thenReturn(Mono.just(TelegramMother.vinculacion(TelegramMother.anaEn())));

            atiende(TelegramMother.privado(TelegramMother.contactoPropio(TelegramMother.TELEFONO), "es"));

            verify(bot).enviar(TelegramMother.CHAT, new RespuestaDelBot(
                    "Hi, Ana. This chat is now linked to your FinanceApp account.", TecladoDelBot.QUITAR));
        }

        @Test
        void alVincularUnUsuarioEnEspanolDesdeUnTelegramEnInglesElSaludoSaleEnEspanol() {
            envioPosible();
            conPedido(TelegramMother.pedidoDeAna());
            when(chats.vincular(ANA, TelegramMother.CHAT, TelegramMother.TELEFONO, AHORA))
                    .thenReturn(Mono.just(TelegramMother.vinculacion(TelegramMother.ana())));

            atiende(TelegramMother.privado(TelegramMother.contactoPropio(TelegramMother.TELEFONO), "en"));

            verify(bot).enviar(TelegramMother.CHAT, RECIEN_VINCULADO);
        }

        @Test
        void unUsuarioGratisEnInglesRecibeElRechazoEnInglesAunqueTelegramDigaEspanol() {
            envioPosible();
            conPedido(TelegramMother.pedidoDeAnaEn());
            when(planes.accesoTotal(ANA)).thenReturn(Mono.just(false));

            atiende(TelegramMother.privado(TelegramMother.contactoPropio(TelegramMother.TELEFONO), "es"));

            verify(bot).enviar(TelegramMother.CHAT, new RespuestaDelBot("Telegram requires full access.",
                    TecladoDelBot.QUITAR));
            verify(chats, never()).vincular(any(), anyLong(), anyString(), any());
        }

        @Test
        void unFalloAlVincularConElEnlaceDeUnUsuarioEnInglesPideReintentarEnIngles() {
            envioPosible();
            conPedido(TelegramMother.pedidoDeAnaEn());
            when(chats.vincular(any(), anyLong(), anyString(), any()))
                    .thenReturn(Mono.error(new IllegalStateException("base caida")));

            atiende(TelegramMother.privado(TelegramMother.contactoPropio(TelegramMother.TELEFONO), "es"));

            verify(bot).enviar(TelegramMother.CHAT, new RespuestaDelBot(
                    "I could not process your message. Try again in a moment.", TecladoDelBot.NINGUNO));
        }

        @Test
        void desvincularEnInglesDelegaElAvisoConElIdiomaDelUsuario() {
            vinculadoEnIngles();
            when(chats.desvincular(ANA, TelegramMother.CHAT)).thenReturn(Mono.empty());
            when(desvinculado.atender(ANA, TelegramMother.CHAT, Locale.of("en"))).thenReturn(Mono.empty());

            atiende(TelegramMother.pulsar("desvincular:confirmar"));

            verify(desvinculado).atender(ANA, TelegramMother.CHAT, Locale.of("en"));
            verify(bot, never()).enviar(anyLong(), any());
        }

        @Test
        void unFalloAlDesvincularEnInglesPideReintentarEnIngles() {
            envioPosible();
            vinculadoEnIngles();
            when(chats.desvincular(ANA, TelegramMother.CHAT))
                    .thenReturn(Mono.error(new IllegalStateException("base caida")));

            atiende(TelegramMother.pulsar("desvincular:confirmar"));

            verify(bot).enviar(TelegramMother.CHAT, new RespuestaDelBot(
                    "I could not process your message. Try again in a moment.", TecladoDelBot.NINGUNO));
        }
    }

    @Nested
    class RateLimitNoVinculados {

        @Test
        void elSextoMensajeDeUnChatNoVinculadoNoConsultaBaseNiResponde() {
            envioPosible();
            sinVincular();
            for (int i = 0; i < 5; i++) {
                StepVerifier.create(useCase.atender(UPDATE + i, TelegramMother.texto("hola"))).verifyComplete();
            }
            clearInvocations(updates, chats, bot);

            StepVerifier.create(useCase.atender(UPDATE + 5, TelegramMother.texto("hola"))).verifyComplete();

            verifyNoInteractions(updates, chats, bot);
        }

        @Test
        void elSextoBotonDeUnChatNoVinculadoNoConsultaBaseNiResponde() {
            envioPosible();
            when(bot.cerrarEspera(anyString())).thenReturn(Mono.empty());
            sinVincular();
            for (int i = 0; i < 5; i++) {
                StepVerifier.create(useCase.atender(UPDATE + i, TelegramMother.pulsar("confirmar:" + GRUPO)))
                        .verifyComplete();
            }
            clearInvocations(updates, chats, bot);

            StepVerifier.create(useCase.atender(UPDATE + 5, TelegramMother.pulsar("confirmar:" + GRUPO)))
                    .verifyComplete();

            verifyNoInteractions(updates, chats, bot);
        }

        @Test
        void unChatNoPrivadoSeLimitaAlSextoMensaje() {
            envioPosible();
            for (int i = 0; i < 5; i++) {
                StepVerifier.create(useCase.atender(UPDATE + i, TelegramMother.deGrupo(null))).verifyComplete();
            }
            clearInvocations(updates, chats, bot);

            StepVerifier.create(useCase.atender(UPDATE + 5, TelegramMother.deGrupo(null))).verifyComplete();

            verifyNoInteractions(updates, chats, bot);
        }

        @Test
        void enlacesInvalidosYFallosDeVinculacionCuentanParaElLimite() {
            envioPosible();
            when(chats.abrirEnlace("malo", TelegramMother.CHAT, AHORA)).thenReturn(Mono.empty());
            conPedido(TelegramMother.pedidoDeAna());
            for (int i = 0; i < 3; i++) {
                StepVerifier.create(useCase.atender(UPDATE + i, TelegramMother.texto("/start malo"))).verifyComplete();
            }
            for (int i = 3; i < 5; i++) {
                StepVerifier.create(useCase.atender(UPDATE + i,
                        TelegramMother.privado(new MensajeDeTelegram.Contacto(999L, TelegramMother.TELEFONO))))
                        .verifyComplete();
            }
            clearInvocations(updates, chats, bot);

            StepVerifier.create(useCase.atender(UPDATE + 5, TelegramMother.texto("hola"))).verifyComplete();

            verifyNoInteractions(updates, chats, bot);
        }

        @Test
        void unChatVinculadoNoSeLimitaTrasMasDeCincoMensajes() {
            envioPosible();
            vinculado();
            when(asistente.atender(eq(ANA), anyString(), any(), any()))
                    .thenReturn(Mono.just(new RespuestaDelAsistente.Texto("ok")));

            for (int i = 0; i < 7; i++) {
                StepVerifier.create(useCase.atender(UPDATE + i, TelegramMother.texto("hola " + i))).verifyComplete();
            }

            verify(bot, times(7)).enviar(eq(TelegramMother.CHAT), any());
            assertThat(cupoNoVinculados.estaLimitado(TelegramMother.CHAT)).isFalse();
        }

        @Test
        void alVincularSeLimpiaElCupoDelChat() {
            envioPosible();
            conPedido(TelegramMother.pedidoDeAna());
            when(chats.vincular(ANA, TelegramMother.CHAT, TelegramMother.TELEFONO, AHORA))
                    .thenReturn(Mono.just(TelegramMother.vinculacion(TelegramMother.ana())));
            for (int i = 0; i < 4; i++) {
                StepVerifier.create(useCase.atender(UPDATE + i,
                        TelegramMother.privado(new MensajeDeTelegram.Contacto(999L, TelegramMother.TELEFONO))))
                        .verifyComplete();
            }

            StepVerifier.create(useCase.atender(UPDATE + 4,
                    TelegramMother.privado(TelegramMother.contactoPropio(TelegramMother.TELEFONO))))
                    .verifyComplete();

            verify(cupoNoVinculados).limpiar(TelegramMother.CHAT);
            assertThat(cupoNoVinculados.estaLimitado(TelegramMother.CHAT)).isFalse();
        }

        @Test
        void siAdmitirFallaEnRafagaConcurrenteNoConsultaPedidoAbiertoNiContesta() {
            sinVincular();
            doReturn(false).when(cupoNoVinculados).admitir(TelegramMother.CHAT);

            atiende(TelegramMother.texto("hola"));

            verify(chats, never()).pedidoAbierto(anyLong(), any());
            verifyNoInteractions(bot);
        }
    }
}
