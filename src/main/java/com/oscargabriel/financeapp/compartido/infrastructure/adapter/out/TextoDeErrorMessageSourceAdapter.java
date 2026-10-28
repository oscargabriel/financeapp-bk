package com.oscargabriel.financeapp.compartido.infrastructure.adapter.out;

import java.util.List;
import java.util.Locale;

import org.springframework.context.MessageSource;
import org.springframework.stereotype.Component;

import com.oscargabriel.financeapp.compartido.domain.port.out.TextoDeErrorPort;

import lombok.AllArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * Sobre el MessageSource de Boot (messages.properties en espanol, messages_en.properties en ingles).
 * Con argumentos aplica MessageFormat; sin ellos el texto sale literal, apostrofos incluidos.
 */
@Slf4j
@Component
@AllArgsConstructor
public class TextoDeErrorMessageSourceAdapter implements TextoDeErrorPort {

    private static final Locale ESPANOL = Locale.of("es");

    private final MessageSource mensajes;

    @Override
    public String texto(String clave, List<Object> argumentos, Locale idioma) {
        String texto = mensajes.getMessage(clave, argumentos.toArray(), null, idioma == null ? ESPANOL : idioma);
        if (texto == null) {
            log.warn("Texto de error sin traducir: {}", clave);
            return clave;
        }
        return texto;
    }
}
