package com.oscargabriel.financeapp.core.infrastructure.adapter.in.web;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.InetAddress;
import java.net.InetSocketAddress;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.http.server.reactive.ServerHttpRequest;
import org.springframework.mock.http.server.reactive.MockServerHttpRequest;

class IpDelClienteTest {

    private static final String CABECERA = "X-Forwarded-For";

    private static final String CABECERA_CLIENTE = "X-Financeapp-Cliente";

    private static final String CLIENTE_VALIDO = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcde0123456789-_";

    private static MockServerHttpRequest.BaseBuilder<?> peticion() {
        return MockServerHttpRequest.post("/auth/login");
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
            "203.0.113.7                              | 203.0.113.7",
            "198.51.100.1, 203.0.113.7                | 203.0.113.7",
            "6.6.6.6,7.7.7.7,203.0.113.7              | 203.0.113.7",
            "   203.0.113.7   ,   198.51.100.2   | 198.51.100.2",
            "198.51.100.1,                             | 198.51.100.1"
    })
    void tomaElUltimoValorNoVacioDeLaCabecera(String cabecera, String esperada) {
        ServerHttpRequest request = peticion().header(CABECERA, cabecera).build();

        assertThat(IpDelCliente.de(request)).isEqualTo(esperada);
    }

    @Test
    void conLaCabeceraRepetidaTomaElUltimoValorDeLaUltimaLinea() {
        ServerHttpRequest request = peticion()
                .header(CABECERA, "6.6.6.6", "7.7.7.7")
                .header(CABECERA, "203.0.113.7")
                .build();

        assertThat(IpDelCliente.de(request)).isEqualTo("203.0.113.7");
    }

    @Test
    void sinCabeceraUsaLaDireccionRemota() throws Exception {
        ServerHttpRequest request = peticion()
                .remoteAddress(new InetSocketAddress(InetAddress.getByName("192.0.2.44"), 5555))
                .build();

        assertThat(IpDelCliente.de(request)).isEqualTo("192.0.2.44");
    }

    @Test
    void conLaCabeceraEnBlancoUsaLaDireccionRemota() throws Exception {
        ServerHttpRequest request = peticion()
                .header(CABECERA, "  ")
                .remoteAddress(new InetSocketAddress(InetAddress.getByName("192.0.2.44"), 5555))
                .build();

        assertThat(IpDelCliente.de(request)).isEqualTo("192.0.2.44");
    }

    @Test
    void sinCabeceraNiDireccionRemotaEsUnValorFijo() {
        assertThat(IpDelCliente.de(peticion().build())).isEqualTo("desconocida");
    }

    @Test
    void usaLaCabeceraDeClienteValidaPorEncimaDeXForwardedForYDireccionRemota() throws Exception {
        ServerHttpRequest request = peticion()
                .header(CABECERA_CLIENTE, CLIENTE_VALIDO)
                .header(CABECERA, "203.0.113.7")
                .remoteAddress(new InetSocketAddress(InetAddress.getByName("192.0.2.44"), 5555))
                .build();

        assertThat(IpDelCliente.de(request)).isEqualTo(CLIENTE_VALIDO);
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "",
            "   ",
            "ABCDEFGHIJKLMNOPQRSTUVWXYZabcde0123456789-",
            "ABCDEFGHIJKLMNOPQRSTUVWXYZabcde0123456789-_x",
            "ABCDEFGHIJKLMNOPQRSTUVWXYZabcde0123456789+/",
            "ABCDEFGHIJKLMNOPQRSTUVWXYZabcde0123456789-=",
            "ABCDEFGHIJKLMNOPQRSTUVWXYZabcde0123456789- ",
            "ABCDEFGHIJKLMNOPQRSTUVWXYZ abcde012345678-_"
    })
    void siLaCabeceraDeClienteEstaMalFormadaCaeAXForwardedFor(String valorInvalido) {
        ServerHttpRequest request = peticion()
                .header(CABECERA_CLIENTE, valorInvalido)
                .header(CABECERA, "203.0.113.7")
                .build();

        assertThat(IpDelCliente.de(request)).isEqualTo("203.0.113.7");
    }

    @Test
    void siLaCabeceraDeClienteEstaRepetidaCaeAXForwardedFor() {
        String otroValido = "zyxwvutsrqponmlkjihgfedcba9876543210_-ABCDE";
        ServerHttpRequest request = peticion()
                .header(CABECERA_CLIENTE, CLIENTE_VALIDO)
                .header(CABECERA_CLIENTE, otroValido)
                .header(CABECERA, "203.0.113.7")
                .build();

        assertThat(IpDelCliente.de(request)).isEqualTo("203.0.113.7");
    }

    @Test
    void siLaCabeceraDeClienteEstaMalFormadaYSinXForwardedForCaeALaDireccionRemota() throws Exception {
        ServerHttpRequest request = peticion()
                .header(CABECERA_CLIENTE, "valor-invalido")
                .remoteAddress(new InetSocketAddress(InetAddress.getByName("192.0.2.44"), 5555))
                .build();

        assertThat(IpDelCliente.de(request)).isEqualTo("192.0.2.44");
    }
}
