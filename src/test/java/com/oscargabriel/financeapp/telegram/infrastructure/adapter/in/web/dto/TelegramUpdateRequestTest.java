package com.oscargabriel.financeapp.telegram.infrastructure.adapter.in.web.dto;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

import com.oscargabriel.financeapp.telegram.domain.model.ArchivoDeTelegram;
import com.oscargabriel.financeapp.telegram.domain.model.BotonDeTelegram;
import com.oscargabriel.financeapp.telegram.domain.model.EventoDeTelegram;
import com.oscargabriel.financeapp.telegram.domain.model.MensajeDeTelegram;
import com.oscargabriel.financeapp.telegram.support.TelegramMother;

import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;

class TelegramUpdateRequestTest {

    private static final ObjectMapper JSON = JsonMapper.builder().build();

    private static EventoDeTelegram evento(String cuerpo) {
        return JSON.readValue(cuerpo, TelegramUpdateRequest.class).evento().orElseThrow();
    }

    private static MensajeDeTelegram mensaje(String cuerpo) {
        return (MensajeDeTelegram) evento(cuerpo);
    }

    @Test
    void unTextoLlegaComoTextoSinArchivo() {
        MensajeDeTelegram mensaje = mensaje(TelegramMother.mensajeDeTexto());

        assertThat(mensaje.texto()).isEqualTo("hola");
        assertThat(mensaje.archivo()).isNull();
        assertThat(mensaje.privado()).isTrue();
    }

    /** Telegram ordena los tamanos de menor a mayor: va el ultimo. */
    @Test
    void unaFotoConPieLlegaConElPieYLaFotoMasGrande() {
        MensajeDeTelegram mensaje = mensaje(TelegramMother.fotoConPie());

        assertThat(mensaje.texto()).isEqualTo("almuerzo 45000");
        assertThat(mensaje.archivo()).isEqualTo(new ArchivoDeTelegram("foto-grande", "image/jpeg", 90_000L));
    }

    @Test
    void unaNotaDeVozSinMimeLlegaComoAudioOgg() {
        MensajeDeTelegram mensaje = mensaje(TelegramMother.notaDeVozSinMime());

        assertThat(mensaje.texto()).isNull();
        assertThat(mensaje.archivo()).isEqualTo(new ArchivoDeTelegram("voz", "audio/ogg", 12_000L));
    }

    @Test
    void unAudioLlegaConSuMime() {
        assertThat(mensaje(TelegramMother.audio()).archivo())
                .isEqualTo(new ArchivoDeTelegram("cancion", "audio/mpeg", 40_000L));
    }

    @Test
    void unVideoLlegaSinContenido() {
        assertThat(mensaje(TelegramMother.video()).sinContenido()).isTrue();
    }

    @Test
    void unBotonLlegaConSuChatSuMensajeYSusDatos() {
        assertThat(evento(TelegramMother.boton("confirmar:abc")))
                .isEqualTo(new BotonDeTelegram("cb-1", TelegramMother.CHAT, true, 50L, "confirmar:abc", null));
    }

    @Test
    void unBotonSinMensajeLlegaSinChatNiMensaje() {
        assertThat(evento(TelegramMother.botonSinMensaje()))
                .isEqualTo(new BotonDeTelegram("cb-2", null, false, null, "confirmar:x", null));
    }

    @Test
    void unMensajeLlevaElLanguageCodeDeSuRemitente() {
        assertThat(mensaje(TelegramMother.mensajeDeTextoConIdioma("en-US")).codigoDeIdioma()).isEqualTo("en-US");
    }

    @Test
    void unMensajeSinLanguageCodeOSinFromLlegaSinCodigo() {
        assertThat(mensaje(TelegramMother.mensajeDeTexto()).codigoDeIdioma()).isNull();
        assertThat(mensaje(TelegramMother.sinFrom()).codigoDeIdioma()).isNull();
    }

    @Test
    void unBotonLlevaElLanguageCodeDeQuienLoToca() {
        assertThat(evento(TelegramMother.botonConIdioma("confirmar:abc", "en")))
                .isEqualTo(new BotonDeTelegram("cb-1", TelegramMother.CHAT, true, 50L, "confirmar:abc", "en"));
    }

    @Test
    void unBotonSinFromLlegaSinCodigo() {
        assertThat(((BotonDeTelegram) evento(TelegramMother.botonSinFrom())).codigoDeIdioma()).isNull();
    }

    @Test
    void unUpdateSinMensajeNiBotonNoTraeEvento() {
        assertThat(JSON.readValue(TelegramMother.sinMensaje(), TelegramUpdateRequest.class).evento()).isEmpty();
    }

    @Test
    void unaFotoConFileIdNuloOEnBlancoSeIgnora() {
        String conNuloYBlanco = """
                {"update_id":10030,"message":{"message_id":30,"chat":{"id":123456,"type":"private"},
                 "photo":[{"file_id":null,"file_size":100},{"file_id":"   ","file_size":200}]}}""";

        MensajeDeTelegram resultado = mensaje(conNuloYBlanco);

        assertThat(resultado.archivo()).isNull();
        assertThat(resultado.sinContenido()).isTrue();
    }

    @Test
    void unaFotoConElementoNuloSeIgnoraSinFallar() {
        String soloElementoNulo = """
                {"update_id":10031,"message":{"message_id":31,"chat":{"id":123456,"type":"private"},
                 "photo":[null]}}""";
        String conElementoNuloAlFinal = """
                {"update_id":10032,"message":{"message_id":32,"chat":{"id":123456,"type":"private"},
                 "photo":[{"file_id":"foto-chica","file_size":1200},null]}}""";

        assertThat(mensaje(soloElementoNulo).archivo()).isNull();
        assertThat(mensaje(conElementoNuloAlFinal).archivo())
                .isEqualTo(new ArchivoDeTelegram("foto-chica", "image/jpeg", 1200L));
    }

    @Test
    void unaFotoCuyoUltimoTamanoNoTieneFileIdUsaElAnteriorValido() {
        String cuerpo = """
                {"update_id":10033,"message":{"message_id":33,"chat":{"id":123456,"type":"private"},
                 "photo":[{"file_id":"foto-chica","file_size":1200},
                          {"file_id":"","file_size":90000},
                          {"file_id":null,"file_size":120000}]}}""";

        assertThat(mensaje(cuerpo).archivo())
                .isEqualTo(new ArchivoDeTelegram("foto-chica", "image/jpeg", 1200L));
    }

    @Test
    void unaNotaDeVozOAudioConFileIdNuloOEnBlancoSeIgnoran() {
        String vozNula = """
                {"update_id":10034,"message":{"message_id":34,"chat":{"id":123456,"type":"private"},
                 "voice":{"file_id":null,"file_size":12000}}}""";
        String vozEnBlanco = """
                {"update_id":10035,"message":{"message_id":35,"chat":{"id":123456,"type":"private"},
                 "voice":{"file_id":"  ","file_size":12000}}}""";
        String audioNulo = """
                {"update_id":10036,"message":{"message_id":36,"chat":{"id":123456,"type":"private"},
                 "audio":{"file_id":null,"file_size":40000,"mime_type":"audio/mpeg"}}}""";
        String audioEnBlanco = """
                {"update_id":10037,"message":{"message_id":37,"chat":{"id":123456,"type":"private"},
                 "audio":{"file_id":"","file_size":40000,"mime_type":"audio/mpeg"}}}""";

        assertThat(mensaje(vozNula).archivo()).isNull();
        assertThat(mensaje(vozEnBlanco).archivo()).isNull();
        assertThat(mensaje(audioNulo).archivo()).isNull();
        assertThat(mensaje(audioEnBlanco).archivo()).isNull();
    }
}
