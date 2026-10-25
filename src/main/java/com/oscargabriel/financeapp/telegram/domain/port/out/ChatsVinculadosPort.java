package com.oscargabriel.financeapp.telegram.domain.port.out;

import java.util.UUID;

import com.oscargabriel.financeapp.telegram.domain.model.UsuarioDelBot;

import reactor.core.publisher.Mono;

/**
 * Que usuario tiene cada chat (FIN-60). Un chat cuenta como vinculado solo si su usuario sigue activo y
 * su phone sigue en la lista de admitidos.
 */
public interface ChatsVinculadosPort {

    /** Vacio si el chat no esta vinculado, o su usuario perdio el acceso. */
    Mono<UsuarioDelBot> usuarioDelChat(long chatId);

    /**
     * El mismo usuario que vincularia {@link #vincular}, sin escribir nada (FIN-171). Vacio si el telefono no esta
     * admitido o no es de exactamente un usuario activo.
     */
    Mono<UsuarioDelBot> usuarioConElTelefono(String telefono);

    /**
     * Vincula el chat al unico usuario activo cuyo phone es {@code telefono}, admitido, y lo quita de
     * cualquier otro. Vacio, sin tocar nada, si el telefono no esta admitido o no es de exactamente un
     * usuario activo.
     */
    Mono<UsuarioDelBot> vincular(long chatId, String telefono);

    /**
     * Quita el chat al usuario si todavia es el suyo (FIN-149). No toca su phone ni la lista de admitidos, asi que
     * compartir el contacto lo vuelve a vincular.
     */
    Mono<Void> desvincular(UUID usuario, long chatId);
}
