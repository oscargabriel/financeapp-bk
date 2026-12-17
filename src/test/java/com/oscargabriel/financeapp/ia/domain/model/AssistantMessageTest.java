package com.oscargabriel.financeapp.ia.domain.model;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import com.oscargabriel.financeapp.compartido.domain.exceptions.ArgumentoInvalidoException;
import com.oscargabriel.financeapp.compartido.support.TextoEnEspanol;

class AssistantMessageTest {

    private static final byte[] JPEG = {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, 0x00};
    private static final byte[] OGG = {'O', 'g', 'g', 'S'};

    @Nested
    class Archivo {

        @Test
        void admiteHastaElTope() {
            AssistantFile archivo = new AssistantFile(AssistantFileType.JPEG, new byte[AssistantFile.TOPE_BYTES]);

            assertThat(archivo.contenido()).hasSize(5 * 1024 * 1024);
            assertThat(archivo.tamano()).isEqualTo(5 * 1024 * 1024);
        }

        @Test
        void rechazaUnByteSobreElTope() {
            assertThatThrownBy(() -> new AssistantFile(AssistantFileType.JPEG, new byte[AssistantFile.TOPE_BYTES + 1]))
                    .isInstanceOfSatisfying(ArgumentoInvalidoException.class, e -> {
                        assertThat(e.clave()).isEqualTo("error.asistente.archivo-tamano");
                        assertThat(e.argumentos()).containsExactly(AssistantFile.TOPE_BYTES);
                        assertThat(TextoEnEspanol.es(e.clave(), e.argumentos().toArray()))
                                .isEqualTo("El archivo tiene que tener entre 1 byte y 5242880 bytes");
                    });
        }

        @Test
        void rechazaUnArchivoVacio() {
            assertThatThrownBy(() -> new AssistantFile(AssistantFileType.JPEG, new byte[0]))
                    .isInstanceOfSatisfying(ArgumentoInvalidoException.class,
                            e -> assertThat(e.clave()).isEqualTo("error.asistente.archivo-tamano"));
        }

        @Test
        void rechazaUnArchivoSinTipo() {
            assertThatThrownBy(() -> new AssistantFile(null, JPEG)).isInstanceOf(NullPointerException.class);
        }

        @Test
        void cambiarElArregloDeOrigenNoCambiaElArchivo() {
            byte[] origen = JPEG.clone();
            AssistantFile archivo = new AssistantFile(AssistantFileType.JPEG, origen);

            origen[0] = 0;
            archivo.contenido()[1] = 0;

            assertThat(archivo.contenido()).containsExactly(JPEG);
        }
    }

    @Nested
    class Mensaje {

        @Test
        void soloTexto() {
            AssistantMessage mensaje = AssistantMessage.deTexto("gaste 20 mil");

            assertThat(mensaje.texto()).isEqualTo("gaste 20 mil");
            assertThat(mensaje.archivos()).isEmpty();
        }

        @Test
        void soloArchivo() {
            AssistantFile archivo = new AssistantFile(AssistantFileType.JPEG, JPEG);

            AssistantMessage mensaje = new AssistantMessage(null, List.of(archivo));

            assertThat(mensaje.texto()).isNull();
            assertThat(mensaje.archivos()).containsExactly(archivo);
        }

        @Test
        void variasImagenesYUnAudioEnOrden() {
            AssistantFile imagen = new AssistantFile(AssistantFileType.JPEG, JPEG);
            AssistantFile audio = new AssistantFile(AssistantFileType.OGG, OGG);
            AssistantFile otraImagen = new AssistantFile(AssistantFileType.JPEG, JPEG);

            AssistantMessage mensaje = new AssistantMessage("con la Nequi", List.of(imagen, audio, otraImagen));

            assertThat(mensaje.archivos()).containsExactly(imagen, audio, otraImagen);
        }

        @Test
        void rechazaUnMensajeSinTextoNiArchivo() {
            assertThatThrownBy(() -> new AssistantMessage(null, List.of()))
                    .isInstanceOfSatisfying(ArgumentoInvalidoException.class,
                            e -> assertThat(e.clave()).isEqualTo("error.asistente.mensaje-vacio"));
        }

        @Test
        void unaListaNulaEsUnMensajeSinArchivos() {
            assertThat(new AssistantMessage("hola", null).archivos()).isEmpty();
        }

        @Test
        void rechazaUnTextoEnBlanco() {
            AssistantFile archivo = new AssistantFile(AssistantFileType.JPEG, JPEG);

            assertThatThrownBy(() -> new AssistantMessage("  ", List.of(archivo)))
                    .isInstanceOfSatisfying(ArgumentoInvalidoException.class,
                            e -> assertThat(e.clave()).isEqualTo("error.asistente.texto-en-blanco"));
        }

        @Test
        void rechazaDosAudios() {
            AssistantFile audio = new AssistantFile(AssistantFileType.OGG, OGG);

            assertThatThrownBy(() -> new AssistantMessage(null, List.of(audio, audio)))
                    .isInstanceOfSatisfying(ArgumentoInvalidoException.class,
                            e -> assertThat(e.clave()).isEqualTo("error.asistente.audio-repetido"));
        }

        @Test
        void admiteJustoElTopeTotal() {
            AssistantFile cincoMegas = new AssistantFile(AssistantFileType.JPEG, new byte[AssistantFile.TOPE_BYTES]);

            AssistantMessage mensaje = new AssistantMessage(null, List.of(cincoMegas, cincoMegas));

            assertThat(AssistantMessage.TOPE_TOTAL_BYTES).isEqualTo(10 * 1024 * 1024);
            assertThat(mensaje.archivos()).hasSize(2);
        }

        @Test
        void rechazaUnByteSobreElTopeTotal() {
            AssistantFile cincoMegas = new AssistantFile(AssistantFileType.JPEG, new byte[AssistantFile.TOPE_BYTES]);
            AssistantFile unByte = new AssistantFile(AssistantFileType.JPEG, new byte[1]);

            assertThatThrownBy(() -> new AssistantMessage(null, List.of(cincoMegas, cincoMegas, unByte)))
                    .isInstanceOfSatisfying(ArgumentoInvalidoException.class, e -> {
                        assertThat(e.clave()).isEqualTo("error.asistente.total-bytes");
                        assertThat(e.argumentos()).containsExactly(AssistantMessage.TOPE_TOTAL_BYTES);
                    });
        }

        @Test
        void admiteUnTextoDeHastaMilCaracteres() {
            String mil = "a".repeat(AssistantMessage.MAX_TEXTO);

            AssistantMessage mensaje = AssistantMessage.deTexto(mil);

            assertThat(AssistantMessage.MAX_TEXTO).isEqualTo(1000);
            assertThat(mensaje.texto()).hasSize(1000);
        }

        @Test
        void rechazaUnTextoDeMasDeMilCaracteres() {
            String largo = "a".repeat(AssistantMessage.MAX_TEXTO + 1);

            assertThatThrownBy(() -> new AssistantMessage(largo, List.of()))
                    .isInstanceOfSatisfying(ArgumentoInvalidoException.class,
                            e -> assertThat(e.clave()).isEqualTo("error.asistente.mensaje-max-1000"));
        }

        @Test
        void laListaEsUnaCopiaInmodificable() {
            AssistantFile archivo = new AssistantFile(AssistantFileType.JPEG, JPEG);
            List<AssistantFile> origen = new ArrayList<>(List.of(archivo));

            AssistantMessage mensaje = new AssistantMessage(null, origen);
            origen.add(archivo);

            assertThat(mensaje.archivos()).hasSize(1);
            assertThatThrownBy(() -> mensaje.archivos().add(archivo))
                    .isInstanceOf(UnsupportedOperationException.class);
        }
    }
}
