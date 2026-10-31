package com.oscargabriel.financeapp.compartido.infrastructure.adapter.in.web.dto;

import java.io.Serial;
import java.io.Serializable;
import java.util.Locale;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.oscargabriel.financeapp.compartido.domain.exceptions.DomainError;
import com.oscargabriel.financeapp.compartido.domain.port.out.TextoTraducidoPort;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class ErrorDetail implements Serializable {

    @Serial
    private static final long serialVersionUID = 1L;

    @JsonProperty("code")
    private String code;

    @JsonProperty("description")
    private String description;

    @JsonProperty("field")
    private String field;

    public static ErrorDetail of(String code, String description, String field) {
        return new ErrorDetail(code, description, field);
    }

    /** El texto sale en el idioma pedido: el dominio solo trae la clave. */
    public static ErrorDetail from(DomainError error, TextoTraducidoPort texto, Locale idioma) {
        return new ErrorDetail(error.code(), texto.texto(error.clave(), error.argumentos(), idioma), error.field());
    }
}
