package com.oscargabriel.financeapp.telegram.domain.model;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Locale;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;

import com.oscargabriel.financeapp.telegram.support.TelegramMother;

class MensajeDeTelegramTest {

    @ParameterizedTest
    @ValueSource(strings = {"/start", "/start abc123", " /start "})
    void esStartConOSinParametro(String texto) {
        assertThat(TelegramMother.texto(texto).esStart()).isTrue();
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"/startx", "hola /start", "/stop", "start"})
    void noEsStartOtroTexto(String texto) {
        assertThat(TelegramMother.texto(texto).esStart()).isFalse();
    }

    @ParameterizedTest
    @ValueSource(strings = {"/start abc123", " /start   abc123  ", "/start abc_-123"})
    void elParametroDeStartEsElTextoDespuesDelComando(String texto) {
        assertThat(TelegramMother.texto(texto).parametroDeStart()).contains(texto.strip().substring(6).strip());
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"/start", " /start ", "/startx abc", "hola /start abc", "/desvincular abc"})
    void sinParametroOSinStartNoHayParametro(String texto) {
        assertThat(TelegramMother.texto(texto).parametroDeStart()).isEmpty();
    }

    @ParameterizedTest
    @ValueSource(strings = {"/desvincular", " /desvincular ", "/desvincular ya"})
    void esDesvincularConOSinParametro(String texto) {
        assertThat(TelegramMother.texto(texto).esDesvincular()).isTrue();
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"/desvincularme", "desvincular", "quiero /desvincular", "/start"})
    void noEsDesvincularOtroTexto(String texto) {
        assertThat(TelegramMother.texto(texto).esDesvincular()).isFalse();
    }

    @Test
    void unMensajeConTextoTieneContenido() {
        assertThat(TelegramMother.texto("gaste 45000").sinContenido()).isFalse();
    }

    @Test
    void unMensajeConArchivoYSinTextoTieneContenido() {
        assertThat(TelegramMother.conArchivo(null, TelegramMother.notaDeVoz()).sinContenido()).isFalse();
    }

    @Test
    void unContactoEsContenido() {
        assertThat(TelegramMother.privado(TelegramMother.contactoPropio(TelegramMother.TELEFONO)).sinContenido())
                .isFalse();
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"", "   "})
    void sinTextoArchivoNiContactoNoTieneContenido(String texto) {
        assertThat(TelegramMother.texto(texto).sinContenido()).isTrue();
    }

    @ParameterizedTest
    @ValueSource(strings = {"en-US", "EN", "en", "En-gb"})
    void unCodigoQueEmpiezaPorEnEsIngles(String codigo) {
        assertThat(TelegramMother.texto("hola", codigo).idiomaDeTelegram()).isEqualTo(Locale.of("en"));
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"pt-BR", "", "e", "es", "fr-en"})
    void cualquierOtroCodigoOSinCodigoEsEspanol(String codigo) {
        assertThat(TelegramMother.texto("hola", codigo).idiomaDeTelegram()).isEqualTo(Locale.of("es"));
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"en-US", "EN", "en", "pt-BR", ""})
    void elBotonSigueLaMismaReglaDeIdioma(String codigo) {
        Locale esperado = codigo != null && codigo.toLowerCase().startsWith("en") ? Locale.of("en") : Locale.of("es");

        assertThat(TelegramMother.pulsar("confirmar:x", codigo).idiomaDeTelegram()).isEqualTo(esperado);
        assertThat(TelegramMother.pulsar("confirmar:x", codigo).codigoDeIdioma()).isEqualTo(codigo);
    }

    @Test
    void elArchivoNoMuestraSuFileId() {
        assertThat(TelegramMother.notaDeVoz().toString()).doesNotContain(TelegramMother.notaDeVoz().fileId());
    }
}
