package com.oscargabriel.financeapp.compartido.infrastructure.adapter.in.web;

import java.util.List;
import java.util.Locale;

import org.springframework.context.i18n.LocaleContext;
import org.springframework.context.i18n.SimpleLocaleContext;
import org.springframework.http.HttpHeaders;
import org.springframework.web.server.ServerWebExchange;
import org.springframework.web.server.i18n.LocaleContextResolver;

/**
 * El idioma de la respuesta, en un solo sitio: el que el filtro de la cadena JWT dejo en el atributo
 * del exchange (el guardado del usuario) y, si no hay, Accept-Language reducido a es/en, con es por
 * defecto. Reemplaza al AcceptHeaderLocaleContextResolver de Boot; WebExceptionHandler y
 * UnauthenticatedEntryPoint piden exchange.getLocaleContext().getLocale() y no repiten la regla.
 */
public class IdiomaDeLaPeticion implements LocaleContextResolver {

    /** El atributo del exchange es el canal porque WebExceptionHandler no ve el principal pero si los atributos. */
    public static final String ATRIBUTO = IdiomaDeLaPeticion.class.getName() + ".IDIOMA";

    private static final List<String> ADMITIDOS = List.of("es", "en");

    private static final String POR_DEFECTO = "es";

    @Override
    public LocaleContext resolveLocaleContext(ServerWebExchange exchange) {
        Object guardado = exchange.getAttribute(ATRIBUTO);
        if (guardado instanceof String codigo && ADMITIDOS.contains(codigo)) {
            return new SimpleLocaleContext(Locale.of(codigo));
        }
        String cabecera = exchange.getRequest().getHeaders().getFirst(HttpHeaders.ACCEPT_LANGUAGE);
        return new SimpleLocaleContext(Locale.of(codigoDe(cabecera)));
    }

    @Override
    public void setLocaleContext(ServerWebExchange exchange, LocaleContext localeContext) {
        throw new UnsupportedOperationException("El idioma de la peticion no se cambia: lo decide la sesion o la cabecera");
    }

    /** Una cabecera ausente, mal formada o sin ninguno de los dos idiomas cae en espanol. */
    public static String codigoDe(String acceptLanguage) {
        if (acceptLanguage == null) {
            return POR_DEFECTO;
        }
        try {
            String elegido = Locale.lookupTag(Locale.LanguageRange.parse(acceptLanguage), ADMITIDOS);
            return elegido == null ? POR_DEFECTO : elegido;
        } catch (IllegalArgumentException e) {
            return POR_DEFECTO;
        }
    }
}
