package com.oscargabriel.financeapp.telegram.domain.model;

import java.util.Optional;

/**
 * Un mensaje que llego al bot: a que chat responder, si es privado, quien lo escribio y el contacto que
 * comparte, si trae uno (FIN-60). {@code texto} es el text o el pie de foto, y {@code archivo} la foto, la
 * nota de voz o el audio (FIN-61). {@code remitenteId}, {@code contacto}, {@code texto} y {@code archivo}
 * pueden ser nulos. {@code codigoDeIdioma} es el language_code del remitente, nulo si no llega (FIN-201).
 */
public record MensajeDeTelegram(long chatId, boolean privado, Long remitenteId, Contacto contacto, String texto,
        ArchivoDeTelegram archivo, String codigoDeIdioma) implements EventoDeTelegram {

    public static final int TOPE_TEXTO = 1000;

    private static final String START = "/start";

    private static final String DESVINCULAR = "/desvincular";

    public Optional<Contacto> contactoCompartido() {
        return Optional.ofNullable(contacto);
    }

    /** Un contacto es el propio solo si su user_id es el del que escribe: si no, es de la agenda o reenviado. */
    public boolean esContactoPropio() {
        return contacto != null && contacto.userId() != null && contacto.userId().equals(remitenteId);
    }

    /** Lo primero que manda todo chat nuevo, con o sin el parametro de un enlace profundo. */
    public boolean esStart() {
        return esComando(START);
    }

    /** El token de un enlace profundo: lo que sigue a {@code /start }, sin espacios al borde. Vacio sin parametro (FIN-206). */
    public Optional<String> parametroDeStart() {
        if (!esStart()) {
            return Optional.empty();
        }
        return Optional.of(texto.strip().substring(START.length()).strip()).filter(parametro -> !parametro.isEmpty());
    }

    /** Pide desvincular el chat, con confirmacion (FIN-149). */
    public boolean esDesvincular() {
        return esComando(DESVINCULAR);
    }

    private boolean esComando(String comando) {
        if (texto == null) {
            return false;
        }
        String limpio = texto.strip();
        return limpio.equals(comando) || limpio.startsWith(comando + " ");
    }

    /** Un video, un documento, un sticker o cualquier tipo nuevo de Telegram: nada que el bot entienda. */
    public boolean sinContenido() {
        return (texto == null || texto.isBlank()) && archivo == null && contacto == null;
    }

    /** El telefono tal como lo manda Telegram, a veces sin +. Puede ser nulo. */
    public record Contacto(Long userId, String telefono) {

        /** Los telefonos no van a los logs: ni un log descuidado del mensaje los deja ahi. */
        @Override
        public String toString() {
            return "Contacto[userId=" + userId + ", telefono=***]";
        }
    }
}
