package com.oscargabriel.financeapp.compartido.support;

import java.util.Locale;

import org.springframework.context.support.ResourceBundleMessageSource;

import com.oscargabriel.financeapp.compartido.domain.exceptions.DomainError;

/**
 * El texto en espanol de un error, resuelto contra messages.properties como lo hace la aplicacion.
 * Los tests que comparan una description lo usan para seguir comparando el texto de hoy (FIN-189):
 * asi prueban, de paso, que el espanol no cambio. Una clave sin texto vuelve tal cual.
 */
public final class TextoEnEspanol {

    private static final Locale ESPANOL = Locale.of("es");

    private static final ResourceBundleMessageSource FUENTE = TextosReales.fuente();

    static {
        FUENTE.getMessage("", null, null, ESPANOL);
    }

    private TextoEnEspanol() {
    }

    public static String es(DomainError error) {
        return es(error.clave(), error.argumentos().toArray());
    }

    public static String es(String clave, Object... argumentos) {
        String texto = FUENTE.getMessage(clave, argumentos, null, ESPANOL);
        return texto == null ? clave : texto;
    }
}
