package com.oscargabriel.financeapp.telegram.application.usecase;

import java.time.ZoneId;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Supplier;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.springframework.stereotype.Service;

import com.oscargabriel.financeapp.compartido.domain.port.out.TextoTraducidoPort;
import com.oscargabriel.financeapp.telegram.domain.exceptions.GrupoYaNoPendienteException;
import com.oscargabriel.financeapp.telegram.domain.model.ArchivoDeTelegram;
import com.oscargabriel.financeapp.telegram.domain.model.BotonDeTelegram;
import com.oscargabriel.financeapp.telegram.domain.model.EventoDeTelegram;
import com.oscargabriel.financeapp.telegram.domain.model.MensajeDeTelegram;
import com.oscargabriel.financeapp.telegram.domain.model.RespuestaDelAsistente;
import com.oscargabriel.financeapp.telegram.domain.model.RespuestaDelBot;
import com.oscargabriel.financeapp.telegram.domain.model.TecladoDelBot;
import com.oscargabriel.financeapp.telegram.domain.model.UsuarioDelBot;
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
import reactor.core.publisher.Mono;

/**
 * Decide que contesta el bot. Solo atiende chats privados y vincula el que comparte el contacto propio (FIN-60). El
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
        return updates.primeraVez(updateId)
                .filter(Boolean::booleanValue)
                .flatMap(primera -> responder(updateId, mensaje))
                .onErrorResume(error -> fallo(updateId, error, textosDe(mensaje).reintentar()))
                .flatMap(respuesta -> enviar(mensaje.chatId(), respuesta));
    }

    private Mono<RespuestaDelBot> responder(long updateId, MensajeDeTelegram mensaje) {
        if (!mensaje.privado()) {
            return Mono.just(textosDe(mensaje).soloPrivados());
        }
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
        };
    }

    private Mono<RespuestaDelBot> sinVincular(MensajeDeTelegram mensaje) {
        TextosDelBot deTelegram = textosDe(mensaje);
        if (mensaje.contactoCompartido().isEmpty()) {
            return Mono.just(deTelegram.sinVincular());
        }
        if (!mensaje.esContactoPropio()) {
            return Mono.just(deTelegram.contactoAjeno());
        }
        return telefonoE164(mensaje.contacto().telefono())
                .map(telefono -> chats.usuarioConElTelefono(telefono)
                        .flatMap(candidato -> planes.accesoTotal(candidato.id())
                                .flatMap(acceso -> acceso ? vincular(mensaje.chatId(), telefono)
                                        : sinAccesoTotal(mensaje.chatId(), candidato))))
                .orElseGet(Mono::empty)
                .switchIfEmpty(Mono.fromSupplier(() -> {
                    log.info("No se pudo vincular el chat {}", mensaje.chatId());
                    return deTelegram.noVinculado();
                }));
    }

    /** El saludo de un chat recien vinculado sale en el idioma del usuario del telefono, no en el de Telegram. */
    private Mono<RespuestaDelBot> vincular(long chatId, String telefono) {
        return chats.vincular(chatId, telefono)
                .doOnNext(usuario -> log.info("Chat {} vinculado al usuario {}", chatId, usuario.id()))
                .map(usuario -> textosDe(usuario).recienVinculado(usuario.nombre()));
    }

    private Mono<RespuestaDelBot> sinAccesoTotal(long chatId, UsuarioDelBot usuario) {
        log.info("Chat {} no se vincula: el usuario {} no tiene acceso total", chatId, usuario.id());
        return Mono.just(textosDe(usuario).sinAccesoTotal());
    }

    /**
     * Cierra la espera del boton siempre. Sin el mensaje del boton no hay a que chat responder ni que botones quitar;
     * el usuario sale del chat vinculado, nunca de los datos del boton (design.md de FIN-61, decision 4).
     */
    private Mono<Void> atenderBoton(long updateId, BotonDeTelegram boton) {
        return updates.primeraVez(updateId)
                .filter(Boolean::booleanValue)
                .flatMap(primera -> cerrarEspera(boton).then(Mono.defer(() -> responder(boton))))
                .onErrorResume(error -> fallo(updateId, error, textosDe(boton).noGuardado()))
                .flatMap(respuesta -> boton.chatId() == null ? Mono.empty() : enviar(boton.chatId(), respuesta));
    }

    private Mono<RespuestaDelBot> responder(BotonDeTelegram boton) {
        if (boton.chatId() == null) {
            return Mono.empty();
        }
        if (!boton.privado()) {
            return Mono.just(textosDe(boton).soloPrivados());
        }
        return chats.usuarioDelChat(boton.chatId())
                .map(usuario -> soloConAccesoTotal(usuario, boton.chatId(), () -> resolverBoton(usuario, boton)))
                .defaultIfEmpty(Mono.fromSupplier(() -> textosDe(boton).sinVincular()))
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
