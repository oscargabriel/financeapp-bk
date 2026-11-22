package com.oscargabriel.financeapp.core.infrastructure.adapter.in.web;

import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;

import org.springframework.http.server.reactive.ServerHttpRequest;

/**
 * La IP con la que el login cuenta los intentos: el ultimo valor de {@code X-Forwarded-For}, que es el
 * que agrega la plataforma; lo que el cliente escriba queda a la izquierda y no cambia el par. Sin la
 * cabecera, la direccion remota de la conexion. Es a proposito el ultimo y no el primero, que es lo
 * que toma {@code server.forward-headers-strategy} (design.md de FIN-291, decision 6).
 */
final class IpDelCliente {

    private static final String CABECERA = "X-Forwarded-For";

    /** Lo que se cuenta cuando la peticion no trae ninguna direccion: todas esas comparten par. */
    private static final String DESCONOCIDA = "desconocida";

    private IpDelCliente() {
    }

    static String de(ServerHttpRequest request) {
        return delUltimoValorDeLaCabecera(request.getHeaders().get(CABECERA))
                .or(() -> deLaConexion(request.getRemoteAddress()))
                .orElse(DESCONOCIDA);
    }

    private static Optional<String> delUltimoValorDeLaCabecera(List<String> lineas) {
        if (lineas == null) {
            return Optional.empty();
        }
        return Arrays.stream(String.join(",", lineas).split(","))
                .map(String::trim)
                .filter(valor -> !valor.isEmpty())
                .reduce((anterior, ultimo) -> ultimo);
    }

    private static Optional<String> deLaConexion(InetSocketAddress direccion) {
        return Optional.ofNullable(direccion)
                .map(InetSocketAddress::getAddress)
                .map(InetAddress::getHostAddress);
    }
}
