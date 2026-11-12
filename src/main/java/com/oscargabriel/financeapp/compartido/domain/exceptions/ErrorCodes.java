package com.oscargabriel.financeapp.compartido.domain.exceptions;

import lombok.Getter;

/**
 * Categorias de error del API. Nombrar en SCREAMING_SNAKE_CASE describiendo la categoria, no el
 * mensaje ni el detalle tecnico. Los codigos de dominio se agregan cuando exista el dominio que
 * los necesite.
 */
@Getter
public enum ErrorCodes {

    VALIDATION_ERROR("VALIDATION_ERROR"),
    INVALID_ARGUMENT("INVALID_ARGUMENT"),
    INVALID_NUMBER_FORMAT("INVALID_NUMBER_FORMAT"),
    JSON_PARSING_ERROR("JSON_PARSING_ERROR"),
    NOT_FOUND("NOT_FOUND"),
    INVALID_CREDENTIALS("INVALID_CREDENTIALS"),
    UNAUTHENTICATED("UNAUTHENTICATED"),
    REGISTRATION_NOT_ALLOWED("REGISTRATION_NOT_ALLOWED"),
    ACCOUNT_NOT_REGISTERED("ACCOUNT_NOT_REGISTERED"),
    DUPLICATE_RESOURCE("DUPLICATE_RESOURCE"),
    RESOURCE_IN_USE("RESOURCE_IN_USE"),
    INVALID_STATE("INVALID_STATE"),
    INSUFFICIENT_FUNDS("INSUFFICIENT_FUNDS"),
    FULL_ACCESS_REQUIRED("FULL_ACCESS_REQUIRED"),
    PAYLOAD_TOO_LARGE("PAYLOAD_TOO_LARGE"),
    TOO_MANY_REQUESTS("TOO_MANY_REQUESTS"),
    EXTERNAL_SERVICE_ERROR("EXTERNAL_SERVICE_ERROR"),
    INTERNAL_SERVER_ERROR("INTERNAL_SERVER_ERROR");

    private final String code;

    ErrorCodes(String code) {
        this.code = code;
    }
}
