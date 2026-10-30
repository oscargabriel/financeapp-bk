package com.oscargabriel.financeapp.compartido.support;

import org.springframework.context.support.ResourceBundleMessageSource;

import com.oscargabriel.financeapp.compartido.domain.port.out.TextoTraducidoPort;
import com.oscargabriel.financeapp.compartido.infrastructure.adapter.out.TextoTraducidoMessageSourceAdapter;

/**
 * El puerto de textos de la aplicacion sobre los messages*.properties reales, para los tests que
 * arman un WebExceptionHandler o un UnauthenticatedEntryPoint a mano, fuera de Spring.
 */
public final class TextosReales {

    private TextosReales() {
    }

    public static ResourceBundleMessageSource fuente() {
        ResourceBundleMessageSource fuente = new ResourceBundleMessageSource();
        fuente.setBasename("messages");
        fuente.setDefaultEncoding("UTF-8");
        fuente.setFallbackToSystemLocale(false);
        return fuente;
    }

    public static TextoTraducidoPort puerto() {
        TextoTraducidoMessageSourceAdapter adapter = new TextoTraducidoMessageSourceAdapter(fuente());
        adapter.precargar();
        return adapter;
    }
}
