package com.oscargabriel.financeapp.compartido.domain.exceptions;

public record DomainError(String code, String description, String field) {

    public static DomainError of(String code, String description, String field) {
        return new DomainError(code, description, field);
    }
}
