package com.oscargabriel.financeapp.telegram.domain.port.out;

import java.time.Instant;
import java.util.UUID;

import com.oscargabriel.financeapp.telegram.domain.model.PedidoDeVinculacion;
import com.oscargabriel.financeapp.telegram.domain.model.UsuarioDelBot;
import com.oscargabriel.financeapp.telegram.domain.model.Vinculacion;

import reactor.core.publisher.Mono;

/**
 * Que usuario tiene cada chat (FIN-60) y el pedido de vinculacion que cada chat abre con el enlace del perfil
 * (FIN-206). Un chat cuenta como vinculado solo si su usuario sigue activo y su phone sigue en la lista de admitidos.
 */
public interface ChatsVinculadosPort {

    /** Vacio si el chat no esta vinculado, o su usuario perdio el acceso. */
    Mono<UsuarioDelBot> usuarioDelChat(long chatId);

    /**
     * Asocia al chat el pedido de ese token si existe, esta vigente a {@code ahora}, ningun otro chat lo abrio y su
     * usuario sigue activo. Abrirlo otra vez desde el mismo chat da el mismo usuario. Vacio, sin cambiar nada, si el
     * enlace no sirve.
     */
    Mono<UsuarioDelBot> abrirEnlace(String token, long chatId, Instant ahora);

    /**
     * El pedido vigente que el chat abrio, con el phone actual de su usuario y si esta admitido. Vacio sin pedido, o si
     * su usuario se desactivo o se borro.
     */
    Mono<PedidoDeVinculacion> pedidoAbierto(long chatId, Instant ahora);

    /**
     * Consume el pedido del chat y lo vincula al usuario, y quita el chat y el {@code telefono} a cualquier otro, todo
     * en una transaccion. Vacio, sin tocar nada, si el pedido ya no esta vigente.
     */
    Mono<Vinculacion> vincular(UUID usuario, long chatId, String telefono, Instant ahora);

    /**
     * Quita el chat al usuario si todavia es el suyo (FIN-149). No toca su phone ni la lista de admitidos.
     */
    Mono<Void> desvincular(UUID usuario, long chatId);
}
