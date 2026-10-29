package com.oscargabriel.financeapp.compartido.infrastructure.adapter.out;

import java.util.List;
import java.util.Locale;

import org.springframework.context.MessageSource;
import org.springframework.stereotype.Component;

import com.oscargabriel.financeapp.compartido.domain.port.out.TextoDeErrorPort;

import jakarta.annotation.PostConstruct;
import lombok.AllArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * Sobre el MessageSource de Boot (messages.properties en espanol, messages_en.properties en ingles).
 * Con argumentos aplica MessageFormat; sin ellos el texto sale literal, apostrofos incluidos.
 * Reduce el idioma a espanol o ingles y precarga los dos bundles al arrancar, para que ninguna
 * resolucion lea del disco en un hilo no bloqueante.
 */
@Slf4j
@Component
@AllArgsConstructor
public class TextoDeErrorMessageSourceAdapter implements TextoDeErrorPort {

    private static final Locale ESPANOL = Locale.of("es");
    private static final Locale INGLES = Locale.ENGLISH;

    private final MessageSource mensajes;

    // La primera resolucion de un idioma lee su bundle del disco; no puede pasar en el event loop.
    @PostConstruct
    public void precargar() {
        mensajes.getMessage("error.servidor.inesperado", null, null, ESPANOL);
        mensajes.getMessage("error.servidor.inesperado", null, null, INGLES);
    }

    @Override
    public String texto(String clave, List<Object> argumentos, Locale idioma) {
        String texto = mensajes.getMessage(clave, argumentos.toArray(), null, idiomaDe(idioma));
        if (texto == null) {
            log.warn("Texto de error sin traducir: {}", clave);
            return clave;
        }
        return texto;
    }

    private static Locale idiomaDe(Locale idioma) {
        return idioma != null && INGLES.getLanguage().equals(idioma.getLanguage()) ? INGLES : ESPANOL;
    }
}
