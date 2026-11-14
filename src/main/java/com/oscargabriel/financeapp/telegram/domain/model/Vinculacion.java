package com.oscargabriel.financeapp.telegram.domain.model;

import java.util.List;
import java.util.Locale;
import java.util.UUID;

/**
 * El resultado de vincular un chat (FIN-206): el usuario que lo tiene ahora y los que lo perdieron y contaban como
 * vinculados, que reciben el aviso de desvinculacion en su idioma.
 */
public record Vinculacion(UsuarioDelBot vinculado, List<Desvinculado> desvinculados) {

    /** Otro usuario que quedo sin su chat: el aviso va a {@code chatId}, el que tenia. */
    public record Desvinculado(UUID usuario, long chatId, Locale idioma) {
    }
}
