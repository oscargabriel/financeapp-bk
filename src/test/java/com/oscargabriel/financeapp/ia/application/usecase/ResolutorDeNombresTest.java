package com.oscargabriel.financeapp.ia.application.usecase;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.function.Function;

import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;

class ResolutorDeNombresTest {

    private final ResolutorDeNombres<String> cuentas = new ResolutorDeNombres<>(
            List.of("Nequi", "Tarjeta Débito", "Efectivo"), Function.identity());

    @ParameterizedTest
    @ValueSource(strings = {"Tarjeta Débito", "tarjeta debito", "  TARJETA DÉBITO  "})
    void encuentraElNombreSinMayusculasTildesNiEspaciosEnLosExtremos(String nombre) {
        assertThat(cuentas.buscar(nombre)).isEqualTo(new ResolutorDeNombres.Unico<>("Tarjeta Débito"));
    }

    @Test
    void unNombreQueNoEstaNoSeResuelve() {
        assertThat(cuentas.buscar("Bancolombia")).isEqualTo(new ResolutorDeNombres.Ninguno<>());
    }

    /** Coincidir de forma parcial seria adivinar: «tarjeta» no elige «Tarjeta Débito». */
    @Test
    void unNombreParcialNoSeResuelve() {
        assertThat(cuentas.buscar("tarjeta")).isEqualTo(new ResolutorDeNombres.Ninguno<>());
    }

    @Test
    void sinNombreNoSeResuelve() {
        assertThat(cuentas.buscar(null)).isEqualTo(new ResolutorDeNombres.Ninguno<>());
    }

    @Test
    void dosQueNormalizanIgualSonAmbiguos() {
        ResolutorDeNombres<String> categorias = new ResolutorDeNombres<>(
                List.of("Café", "cafe ", "Mercado"), Function.identity());

        assertThat(categorias.buscar("CAFE")).isEqualTo(new ResolutorDeNombres.Varios<>());
    }

    @Nested
    class LoDichoNombraLaCuenta {

        private final ResolutorDeNombres<String> cuentasDeDev = new ResolutorDeNombres<>(
                List.of("Efectivo", "Bancolombia Nómina", "CDT Bancolombia", "Nequi", "Mastercard Oro",
                        "Visa en dólares"), Function.identity());

        @Test
        void loDichoIgualSinTildesNiMayusculasNombraLaCuenta() {
            assertThat(cuentasDeDev.nombrado("bancolombia nomina"))
                    .isEqualTo(new ResolutorDeNombres.Unico<>("Bancolombia Nómina"));
        }

        @Test
        void lasPalabrasDeLoDichoEnElNombreNombranLaCuenta() {
            assertThat(cuentasDeDev.nombrado("la mastercard"))
                    .isEqualTo(new ResolutorDeNombres.Unico<>("Mastercard Oro"));
        }

        @Test
        void lasPalabrasDelNombreEnLoDichoNombranLaCuenta() {
            assertThat(cuentasDeDev.nombrado("mi nequi")).isEqualTo(new ResolutorDeNombres.Unico<>("Nequi"));
        }

        @Test
        void unaCuentaTraducidaNoSeNombra() {
            assertThat(cuentasDeDev.nombrado("visa gold")).isEqualTo(new ResolutorDeNombres.Ninguno<>());
        }

        @Test
        void unaPalabraEnComunNoBasta() {
            assertThat(cuentasDeDev.nombrado("visa platino")).isEqualTo(new ResolutorDeNombres.Ninguno<>());
        }

        @Test
        void loDichoQueNombraVariasEsAmbiguo() {
            assertThat(cuentasDeDev.nombrado("bancolombia")).isEqualTo(new ResolutorDeNombres.Varios<>());
        }

        @Test
        void laIgualdadExactaGanaALaContencion() {
            ResolutorDeNombres<String> ahorros = new ResolutorDeNombres<>(
                    List.of("Ahorros", "Ahorros USD"), Function.identity());

            assertThat(ahorros.nombrado("ahorros")).isEqualTo(new ResolutorDeNombres.Unico<>("Ahorros"));
        }

        @ParameterizedTest
        @NullSource
        @ValueSource(strings = {"la de", "  "})
        void soloPalabrasVaciasNoNombraNada(String dicho) {
            assertThat(cuentasDeDev.nombrado(dicho)).isEqualTo(new ResolutorDeNombres.Ninguno<>());
        }
    }
}
