package com.oscargabriel.financeapp.compartido.infrastructure.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.server.i18n.LocaleContextResolver;

import com.oscargabriel.financeapp.compartido.infrastructure.adapter.in.web.IdiomaDeLaPeticion;

/** El nombre del bean es el que WebHttpHandlerBuilder busca: reemplaza al resolver de Boot (FIN-189). */
@Configuration
public class IdiomaConfig {

    @Bean
    public LocaleContextResolver localeContextResolver() {
        return new IdiomaDeLaPeticion();
    }
}
