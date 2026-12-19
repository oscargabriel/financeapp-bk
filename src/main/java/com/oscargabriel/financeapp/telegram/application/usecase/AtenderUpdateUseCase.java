package com.oscargabriel.financeapp.telegram.application.usecase;

import java.time.Clock;
import java.time.ZoneId;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Supplier;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.springframework.stereotype.Service;

import com.oscargabriel.financeapp.compartido.domain.exceptions.DemasiadasPeticionesException;
import com.oscargabriel.financeapp.compartido.domain.port.out.TextoTraducidoPort;
import com.oscargabriel.financeapp.telegram.domain.exceptions.GrupoYaNoPendienteException;
import com.oscargabriel.financeapp.telegram.domain.model.ArchivoDeTelegram;
import com.oscargabriel.financeapp.telegram.domain.model.BotonDeTelegram;
import com.oscargabriel.financeapp.telegram.domain.model.EventoDeTelegram;
import com.oscargabriel.financeapp.telegram.domain.model.MensajeDeTelegram;
import com.oscargabriel.financeapp.telegram.domain.model.PedidoDeVinculacion;
import com.oscargabriel.financeapp.telegram.domain.model.RespuestaDelAsistente;
import com.oscargabriel.financeapp.telegram.domain.model.RespuestaDelBot;
import com.oscargabriel.financeapp.telegram.domain.model.TecladoDelBot;
import com.oscargabriel.financeapp.telegram.domain.model.UsuarioDelBot;
import com.oscargabriel.financeapp.telegram.domain.model.Vinculacion;
import com.oscargabriel.financeapp.telegram.domain.port.in.AtenderUpdatePort;
import com.oscargabriel.financeapp.telegram.domain.port.in.ChatDesvinculadoPort;
import com.oscargabriel.financeapp.telegram.domain.port.out.AsistenteDelBotPort;
import com.oscargabriel.financeapp.telegram.domain.port.out.BotDeTelegramPort;
import com.oscargabriel.financeapp.telegram.domain.port.out.ChatsVinculadosPort;
import com.oscargabriel.financeapp.telegram.domain.port.out.GruposDelBotPort;
import com.oscargabriel.financeapp.telegram.domain.port.out.PlanDelBotPort;
import com.oscargabriel.financeapp.telegram.domain.port.out.UpdatesAtendidosPort;

import lombok.AllArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/**
 * Decide que contesta el bot. Solo atiende chats privados. Vincula el chat que abrio el enlace del perfil con
 * /start y comparte despues el contacto propio, que tiene que ser el phone de quien pidio el enlace (FIN-60,
 * FIN-206); el contacto sin enlace no vincula. El
 * chat vinculado habla con el asistente, y sus botones confirman o descartan lo que registro (FIN-61). /desvincular
 * pide confirmacion con botones (FIN-149). Un update se atiende como mucho una vez. Ni los telefonos ni el texto del
 * usuario van al log. Un chat vinculado a un usuario sin acceso total no recibe respuesta a nada (FIN-171): el plan
 * se consulta en cada update y el vinculo no se toca. Los textos salen en el idioma del usuario vinculado y, mientras
 * no se conoce, en el que indica Telegram (FIN-201).
 */
@Service
@AllArgsConstructor
@Slf4j
public class AtenderUpdateUseCase implements AtenderUpdatePort {

    /** La misma expresion E.164 que el phone del alta (FIN-59): telegram no importa el core. */
    private static final Pattern E164 = Pattern.compile("^\\+[1-9][0-9]{6,14}$");

    /** Los datos de los botones de ConfirmarODescartar, con el UUID canonico: UUID.fromString acepta mas. */
    private static final Pattern DATOS_DEL_BOTON = Pattern.compile(
            "^(confirmar|descartar):([0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12})$");

    private final BotDeTelegramPort bot;
    private final ChatsVinculadosPort chats;
    private final UpdatesAtendidosPort updates;
    private final AsistenteDelBotPort asistente;
    private final GruposDelBotPort grupos;
    private final ChatDesvinculadoPort desvinculado;
    private final PlanDelBotPort planes;
    private final TextoTraducidoPort textos;
    private final Clock reloj;
    private final CupoDeChatsNoVinculados cupoNoVinculados;

    /**
     * Termina vacio aun si algo falla, para que el webhook de 200 y Telegram no reintente: el fallo se responde en el
     * chat, y si el envio tambien falla ya quedo en el log de su adapter.
     */
    @Override
    public Mono<Void> atender(long updateId, EventoDeTelegram evento) {
        return switch (evento) {
            case MensajeDeTelegram mensaje -> atenderMensaje(updateId, mensaje);
            case BotonDeTelegram boton -> atenderBoton(updateId, boton);
        };
    }

    private Mono<Void> atenderMensaje(long updateId, MensajeDeTelegram mensaje) {
        return Mono.defer(() -> {
            if (cupoNoVinculados.estaLimitado(mensaje.chatId())) {
                return Mono.empty();
            }
            return updates.primeraVez(updateId)
                    .filter(Boolean::booleanValue)
                    .flatMap(primera -> responder(updateId, mensaje))
                    .onErrorResume(error -> fallo(updateId, error, textosDe(mensaje).reintentar()))
                    .flatMap(respuesta -> enviar(mensaje.chatId(), respuesta));
        });
    }

    private Mono<RespuestaDelBot> responder(long updateId, MensajeDeTelegram mensaje) {
        if (!mensaje.privado()) {
            return admitirNoVinculado(mensaje.chatId(), textosDe(mensaje).soloPrivados());
        }
        Optional<String> token = mensaje.parametroDeStart();
        if (token.isPresent()) {
            return abrirEnlace(token.get(), mensaje);
        }
        if (mensaje.contactoCompartido().isEmpty()) {
            return segunElChat(updateId, mensaje);
        }
        return chats.pedidoAbierto(mensaje.chatId(), reloj.instant())
                .flatMap(pedido -> contactoConPedido(updateId, mensaje, pedido))
                .switchIfEmpty(Mono.defer(() -> segunElChat(updateId, mensaje)));
    }

    /**
     * El enlace se abre antes de mirar si el chat esta vinculado: el dueno de un numero cuyo chat quedo en la cuenta de
     * otro tiene que poder moverlo (design.md de FIN-206, decision 5). Un enlace que no sirve se responde en el idioma
     * de Telegram: aun no hay usuario.
     */
    private Mono<RespuestaDelBot> abrirEnlace(String token, MensajeDeTelegram mensaje) {
        return chats.abrirEnlace(token, mensaje.chatId(), reloj.instant())
                .map(Optional::of)
                .defaultIfEmpty(Optional.empty())
                .flatMap(usuario -> {
                    if (!cupoNoVinculados.admitir(mensaje.chatId())) {
                        return Mono.empty();
                    }
                    if (usuario.isPresent()) {
                        return Mono.just(textosDe(usuario.get()).enlaceAceptado());
                    }
                    log.info("Enlace que no sirve en el chat {}", mensaje.chatId());
                    return Mono.just(textosDe(mensaje).enlaceInvalido());
                });
    }

    /**
     * El contacto de un chat con el enlace abierto. Lo que responde sale en el idioma del usuario del pedido y su
     * fallo tambien (design.md de FIN-206, decision 9). Vacio solo si el pedido ya no estaba al vincular: el mensaje
     * se atiende entonces como el de un chat sin enlace.
     */
    private Mono<RespuestaDelBot> contactoConPedido(long updateId, MensajeDeTelegram mensaje,
            PedidoDeVinculacion pedido) {
        UsuarioDelBot usuario = pedido.usuario();
        TextosDelBot deUsuario = textosDe(usuario);
        if (!mensaje.esContactoPropio()) {
            return admitirNoVinculado(mensaje.chatId(), deUsuario.contactoAjeno());
        }
        Optional<String> telefono = telefonoE164(mensaje.contacto().telefono())
                .filter(propio -> propio.equals(pedido.phone()));
        if (telefono.isEmpty()) {
            return admitirNoVinculado(mensaje.chatId(), deUsuario.numeroDistinto());
        }
        if (!pedido.admitido()) {
            log.info("No se pudo vincular el chat {}", mensaje.chatId());
            return admitirNoVinculado(mensaje.chatId(), deUsuario.noVinculado());
        }
        return planes.accesoTotal(usuario.id())
                .flatMap(acceso -> acceso ? vincular(mensaje.chatId(), usuario, telefono.get())
                        : sinAccesoTotal(mensaje.chatId(), usuario))
                .onErrorResume(error -> fallo(updateId, error, deUsuario.reintentar()));
    }

    private Mono<RespuestaDelBot> segunElChat(long updateId, MensajeDeTelegram mensaje) {
        return chats.usuarioDelChat(mensaje.chatId())
                .map(usuario -> soloConAccesoTotal(usuario, mensaje.chatId(),
                        () -> vinculado(updateId, usuario, mensaje)))
                .defaultIfEmpty(Mono.defer(() -> sinVincular(mensaje)))
                .flatMap(respuesta -> respuesta);
    }

    /**
     * Sin acceso total no hay respuesta: ni asistente, ni descarga, ni comandos. Va dentro del {@code map} de
     * {@code usuarioDelChat}, no despues: un usuario sin acceso total no debe caer en el texto de chat sin vincular.
     */
    private Mono<RespuestaDelBot> soloConAccesoTotal(UsuarioDelBot usuario, long chatId,
            Supplier<Mono<RespuestaDelBot>> respuesta) {
        return planes.accesoTotal(usuario.id())
                .flatMap(acceso -> {
                    if (acceso) {
                        return Mono.defer(respuesta);
                    }
                    log.info("Chat {} de un usuario sin acceso total: no se responde (usuario {})", chatId,
                            usuario.id());
                    return Mono.empty();
                });
    }

    /** Captura su propio fallo para responderlo en el idioma del usuario (design.md de FIN-201, decision 4). */
    private Mono<RespuestaDelBot> vinculado(long updateId, UsuarioDelBot usuario, MensajeDeTelegram mensaje) {
        TextosDelBot textosDelUsuario = textosDe(usuario);
        return respuestaVinculada(usuario, mensaje, textosDelUsuario)
                .onErrorResume(DemasiadasPeticionesException.class,
                        error -> Mono.just(textosDelUsuario.cupoAgotado(error.segundosDeEspera())))
                .onErrorResume(error -> fallo(updateId, error, textosDelUsuario.reintentar()));
    }

    private Mono<RespuestaDelBot> respuestaVinculada(UsuarioDelBot usuario, MensajeDeTelegram mensaje,
            TextosDelBot textosDelUsuario) {
        if (mensaje.contactoCompartido().isPresent() || mensaje.esStart()) {
            return Mono.just(textosDelUsuario.yaVinculado(usuario.nombre()));
        }
        if (mensaje.esDesvincular()) {
            return Mono.just(textosDelUsuario.confirmarDesvincular());
        }
        if (mensaje.sinContenido()) {
            return Mono.just(textosDelUsuario.noAdmitido());
        }
        if (mensaje.texto() != null && mensaje.texto().length() > MensajeDeTelegram.TOPE_TEXTO) {
            return Mono.just(textosDelUsuario.textoDemasiadoLargo());
        }
        ArchivoDeTelegram archivo = mensaje.archivo();
        if (archivo == null) {
            return asistente.atender(usuario.id(), mensaje.texto(), null, null)
                    .map(respuesta -> respuesta(respuesta, usuario.zona(), textosDelUsuario));
        }
        if (archivo.tamano() != null && archivo.tamano() > ArchivoDeTelegram.TOPE_ARCHIVO) {
            return Mono.just(textosDelUsuario.archivoNoAdmitido());
        }
        return bot.descargar(archivo.fileId())
                .flatMap(bytes -> asistente.atender(usuario.id(), mensaje.texto(), archivo.mime(), bytes))
                .map(respuesta -> respuesta(respuesta, usuario.zona(), textosDelUsuario));
    }

    /** Sin default: una respuesta nueva del asistente sin texto no compila. */
    private static RespuestaDelBot respuesta(RespuestaDelAsistente respuesta, ZoneId zona, TextosDelBot textos) {
        return switch (respuesta) {
            case RespuestaDelAsistente.Texto texto -> new RespuestaDelBot(texto.mensaje(), TecladoDelBot.NINGUNO);
            case RespuestaDelAsistente.Registro registro -> new RespuestaDelBot(textos.registro(registro, zona),
                    textos.confirmarODescartar(registro.grupo()));
            case RespuestaDelAsistente.Correccion correccion -> new RespuestaDelBot(
                    textos.correccion(correccion, zona),
                    correccion.movimientos().isEmpty()
                            ? TecladoDelBot.NINGUNO : textos.confirmarODescartar(correccion.grupo()));
            case RespuestaDelAsistente.Movimientos consulta -> new RespuestaDelBot(
                    textos.movimientos(consulta, zona), TecladoDelBot.NINGUNO);
            case RespuestaDelAsistente.Saldo saldo -> new RespuestaDelBot(textos.saldo(saldo),
                    TecladoDelBot.NINGUNO);
            case RespuestaDelAsistente.ArchivoNoAdmitido noAdmitido -> textos.archivoNoAdmitido();
            case RespuestaDelAsistente.TextoDemasiadoLargo demasiadoLargo -> textos.textoDemasiadoLargo();
        };
    }

    /**
     * Con un enlace abierto, otra vez el texto de enlace aceptado con el boton; sin el, el texto de chat sin vincular
     * en el idioma de Telegram, quitando el boton (design.md de FIN-206, decision 8).
     */
    private Mono<RespuestaDelBot> sinVincular(MensajeDeTelegram mensaje) {
        if (!cupoNoVinculados.admitir(mensaje.chatId())) {
            return Mono.empty();
        }
        return chats.pedidoAbierto(mensaje.chatId(), reloj.instant())
                .map(pedido -> textosDe(pedido.usuario()).enlaceAceptado())
                .switchIfEmpty(Mono.fromSupplier(() -> textosDe(mensaje).sinVincular()));
    }

    /**
     * El saludo sale en el idioma del usuario del enlace, no en el de Telegram. Los avisos a los desvinculados van despues
     * del commit y antes del saludo: un aviso que falla no deshace nada ni cambia el saludo (design.md de FIN-206,
     * decision 6).
     */
    private Mono<RespuestaDelBot> vincular(long chatId, UsuarioDelBot usuario, String telefono) {
        return chats.vincular(usuario.id(), chatId, telefono, reloj.instant())
                .doOnNext(vinculacion -> {
                    cupoNoVinculados.limpiar(chatId);
                    log.info("Chat {} vinculado al usuario {}", chatId, vinculacion.vinculado().id());
                })
                .flatMap(vinculacion -> Flux.fromIterable(vinculacion.desvinculados())
                        .concatMap(this::avisar)
                        .then(Mono.fromSupplier(() -> textosDe(vinculacion.vinculado())
                                .recienVinculado(vinculacion.vinculado().nombre()))));
    }

    private Mono<Void> avisar(Vinculacion.Desvinculado otro) {
        return Mono.defer(() -> desvinculado.atender(otro.usuario(), otro.chatId(), otro.idioma()))
                .onErrorResume(error -> {
                    log.warn("No se pudo avisar al chat {} de su desvinculacion: {}", otro.chatId(),
                            error.getClass().getSimpleName());
                    return Mono.empty();
                });
    }

    private Mono<RespuestaDelBot> sinAccesoTotal(long chatId, UsuarioDelBot usuario) {
        log.info("Chat {} no se vincula: el usuario {} no tiene acceso total", chatId, usuario.id());
        return admitirNoVinculado(chatId, textosDe(usuario).sinAccesoTotal());
    }

    private Mono<RespuestaDelBot> admitirNoVinculado(long chatId, RespuestaDelBot respuesta) {
        return cupoNoVinculados.admitir(chatId) ? Mono.just(respuesta) : Mono.empty();
    }

    /**
     * Cierra la espera del boton siempre. Sin el mensaje del boton no hay a que chat responder ni que botones quitar;
     * el usuario sale del chat vinculado, nunca de los datos del boton (design.md de FIN-61, decision 4).
     */
    private Mono<Void> atenderBoton(long updateId, BotonDeTelegram boton) {
        return Mono.defer(() -> {
            if (boton.chatId() != null && cupoNoVinculados.estaLimitado(boton.chatId())) {
                return Mono.empty();
            }
            return updates.primeraVez(updateId)
                    .filter(Boolean::booleanValue)
                    .flatMap(primera -> cerrarEspera(boton).then(Mono.defer(() -> responder(boton))))
                    .onErrorResume(error -> fallo(updateId, error, textosDe(boton).noGuardado()))
                    .flatMap(respuesta -> boton.chatId() == null ? Mono.empty() : enviar(boton.chatId(), respuesta));
        });
    }

    private Mono<RespuestaDelBot> responder(BotonDeTelegram boton) {
        if (boton.chatId() == null) {
            return Mono.empty();
        }
        if (!boton.privado()) {
            return admitirNoVinculado(boton.chatId(), textosDe(boton).soloPrivados());
        }
        return chats.usuarioDelChat(boton.chatId())
                .map(usuario -> soloConAccesoTotal(usuario, boton.chatId(), () -> resolverBoton(usuario, boton)))
                .defaultIfEmpty(Mono.defer(() -> admitirNoVinculado(boton.chatId(), textosDe(boton).sinVincular())))
                .flatMap(respuesta -> respuesta);
    }

    private Mono<RespuestaDelBot> resolverBoton(UsuarioDelBot usuario, BotonDeTelegram boton) {
        String datos = boton.datos() == null ? "" : boton.datos();
        TextosDelBot textosDelUsuario = textosDe(usuario);
        return switch (datos) {
            case TecladoDelBot.ConfirmarDesvinculacion.DESVINCULAR -> desvincular(usuario, boton, textosDelUsuario);
            case TecladoDelBot.ConfirmarDesvinculacion.CANCELAR ->
                    quitarBotones(boton).thenReturn(textosDelUsuario.sigueVinculado());
            default -> resolverGrupo(usuario, datos, boton, textosDelUsuario);
        };
    }

    /**
     * El aviso y el olvido de la conversacion los hace ChatDesvinculadoPort, el mismo de la cuenta: no queda otra
     * respuesta que enviar. Si no se pudo quitar el chat, los botones quedan para reintentar (design.md de FIN-149).
     */
    private Mono<RespuestaDelBot> desvincular(UsuarioDelBot usuario, BotonDeTelegram boton,
            TextosDelBot textosDelUsuario) {
        return chats.desvincular(usuario.id(), boton.chatId())
                .doOnSuccess(hecho -> log.info("Chat {} desvinculado del usuario {} desde el bot", boton.chatId(),
                        usuario.id()))
                .then(Mono.defer(() -> quitarBotones(boton)))
                .then(Mono.defer(() -> desvinculado.atender(usuario.id(), boton.chatId(), usuario.idioma())))
                .then(Mono.<RespuestaDelBot>empty())
                .onErrorResume(error -> {
                    log.warn("No se pudo desvincular el chat {}: {}", boton.chatId(), error.getClass().getSimpleName());
                    return Mono.just(textosDelUsuario.reintentar());
                });
    }

    /** Datos que no son de ConfirmarODescartar: nada mas que la espera ya cerrada. */
    private Mono<RespuestaDelBot> resolverGrupo(UsuarioDelBot usuario, String datosDelBoton, BotonDeTelegram boton,
            TextosDelBot textosDelUsuario) {
        Matcher datos = DATOS_DEL_BOTON.matcher(datosDelBoton);
        if (!datos.matches()) {
            return Mono.empty();
        }
        UUID grupo = UUID.fromString(datos.group(2));
        Mono<RespuestaDelBot> resultado = datos.group(1).equals("confirmar")
                ? grupos.confirmar(usuario.id(), grupo)
                        .map(cuantos -> new RespuestaDelBot(textosDelUsuario.confirmados(cuantos),
                                TecladoDelBot.NINGUNO))
                : grupos.descartar(usuario.id(), grupo).thenReturn(textosDelUsuario.descartados());
        return resultado
                .onErrorResume(GrupoYaNoPendienteException.class, yaNo -> Mono.just(textosDelUsuario.yaNoPendiente()))
                .flatMap(respuesta -> quitarBotones(boton).thenReturn(respuesta))
                .onErrorResume(error -> {
                    log.warn("No se pudo resolver el grupo {} del chat {}: {}", grupo, boton.chatId(),
                            error.getClass().getSimpleName());
                    return Mono.just(textosDelUsuario.noGuardado());
                });
    }

    private Mono<Void> cerrarEspera(BotonDeTelegram boton) {
        return bot.cerrarEspera(boton.callbackId()).onErrorResume(error -> Mono.empty());
    }

    private Mono<Void> quitarBotones(BotonDeTelegram boton) {
        return bot.quitarBotones(boton.chatId(), boton.messageId()).onErrorResume(error -> Mono.empty());
    }

    private Mono<Void> enviar(long chatId, RespuestaDelBot respuesta) {
        return bot.enviar(chatId, respuesta).onErrorResume(error -> Mono.empty());
    }

    /** Solo el tipo del error: el mensaje de una excepcion podria llevar lo que escribio el usuario. */
    private static Mono<RespuestaDelBot> fallo(long updateId, Throwable error, RespuestaDelBot respuesta) {
        log.warn("No se pudo atender el update {}: {}", updateId, error.getClass().getSimpleName());
        return Mono.just(respuesta);
    }

    private TextosDelBot textosDe(EventoDeTelegram evento) {
        return textosDe(evento.idiomaDeTelegram());
    }

    private TextosDelBot textosDe(UsuarioDelBot usuario) {
        return new TextosDelBot(textos, usuario.idioma(), usuario.fechas(), usuario.numeros());
    }

    private TextosDelBot textosDe(Locale idioma) {
        return new TextosDelBot(textos, idioma);
    }

    /** Telegram manda phone_number a veces sin +. */
    private static Optional<String> telefonoE164(String telefono) {
        return Optional.ofNullable(telefono)
                .map(String::trim)
                .map(t -> t.startsWith("+") ? t : "+" + t)
                .filter(t -> E164.matcher(t).matches());
    }
}
