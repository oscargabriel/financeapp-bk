package com.oscargabriel.financeapp.telegram.domain.model;

import java.util.UUID;

/**
 * El teclado que acompana una respuesta. Los textos de sus botones los trae cada teclado, ya en el idioma de quien
 * los lee (FIN-201); como se dibuja en la Bot API lo decide su adapter.
 */
public sealed interface TecladoDelBot {

    /** Deja el teclado como esta. */
    TecladoDelBot NINGUNO = new Ninguno();

    /** Quita el boton de compartir el contacto. */
    TecladoDelBot QUITAR = new Quitar();

    record Ninguno() implements TecladoDelBot {
    }

    /** Un boton que comparte el contacto propio del que lo toca. */
    record PedirContacto(String compartir) implements TecladoDelBot {
    }

    record Quitar() implements TecladoDelBot {
    }

    /** Los botones Desvincular y Cancelar de /desvincular (FIN-149). */
    record ConfirmarDesvinculacion(String desvincular, String cancelar) implements TecladoDelBot {

        public static final String DESVINCULAR = "desvincular:confirmar";

        public static final String CANCELAR = "desvincular:cancelar";
    }

    /**
     * Los botones Confirmar y Descartar de un grupo registrado (FIN-61). Los datos del boton llevan el id
     * del grupo: 46 bytes, bajo los 64 que admite Telegram.
     */
    record ConfirmarODescartar(UUID grupo, String confirmar, String descartar) implements TecladoDelBot {

        public static final String CONFIRMAR = "confirmar:";

        public static final String DESCARTAR = "descartar:";

        public String datosDeConfirmar() {
            return CONFIRMAR + grupo;
        }

        public String datosDeDescartar() {
            return DESCARTAR + grupo;
        }
    }
}
