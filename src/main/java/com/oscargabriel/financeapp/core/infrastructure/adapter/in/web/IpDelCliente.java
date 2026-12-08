package com.oscargabriel.financeapp.core.infrastructure.adapter.in.web;

import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.regex.Pattern;

import org.springframework.http.server.reactive.ServerHttpRequest;

/**
 * Identificador del cliente para el limite de intentos del login: primero {@code X-Financeapp-Cliente}
 * si llega una sola vez con 43 caracteres base64url sin relleno ({@code [A-Za-z0-9_-]}); si falta,
 * viene repetida o esta mal formada, cae al ultimo valor de {@code X-Forwarded-For}, que es el que
 * agrega la plataforma (lo que el cliente escriba queda a la izquierda y no cambia el par;
 * design.md de FIN-291, decision 6), o a la direccion remota de la conexion.
 */
final class IpDelCliente {

    private static final String CABECERA_CLIENTE = "X-Financeapp-Cliente";

    private static final Pattern FORMATO_CLIENTE = Pattern.compile("[A-Za-z0-9_-]{43}");

    private static final String CABECERA = "X-Forwarded-For";

    /** Lo que se cuenta cuando la peticion no trae ninguna direccion: todas esas comparten par. */
    private static final String DESCONOCIDA = "desconocida";

    private IpDelCliente() {
    }

    static String de(ServerHttpRequest request) {
        return deLaCabeceraDeCliente(request.getHeaders().get(CABECERA_CLIENTE))
                .or(() -> delUltimoValorDeLaCabecera(request.getHeaders().get(CABECERA)))
                .or(() -> deLaConexion(request.getRemoteAddress()))
                .orElse(DESCONOCIDA);
    }

    private static Optional<String> deLaCabeceraDeCliente(List<String> lineas) {
        if (lineas == null || lineas.size() != 1) {
            return Optional.empty();
        }
        String valor = lineas.getFirst();
        return FORMATO_CLIENTE.matcher(valor).matches()
                ? Optional.of(valor)
                : Optional.empty();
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
