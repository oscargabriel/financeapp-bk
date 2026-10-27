package com.oscargabriel.financeapp.compartido.support;

import java.util.ArrayList;
import java.util.List;

/** Los mensajes de una falla de arranque y de todas sus causas. */
public final class FallaDeArranque {

    private FallaDeArranque() {
    }

    public static List<String> mensajes(Throwable fallo) {
        List<String> mensajes = new ArrayList<>();
        for (Throwable causa = fallo; causa != null; causa = causa.getCause()) {
            mensajes.add(String.valueOf(causa.getMessage()));
        }
        return mensajes;
    }
}
