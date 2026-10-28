package com.oscargabriel.financeapp.core.infrastructure.adapter.in.web.dto;

import java.math.BigDecimal;
import java.util.stream.Stream;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Null;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

import com.oscargabriel.financeapp.core.domain.model.UpdateAccountCommand;
import com.oscargabriel.financeapp.core.infrastructure.adapter.in.web.dto.validation.Formatos;
import com.oscargabriel.financeapp.core.infrastructure.adapter.in.web.dto.validation.MontoNumeric;
import com.oscargabriel.financeapp.core.infrastructure.adapter.in.web.dto.validation.TasaMensual;

/**
 * El parche de PATCH /accounts/{id}: todo opcional, y null es "no cambia". Cada campo que viene cumple
 * el formato del alta y no puede ir en blanco. Que el cupo, los dias, la tasa y el interes a 1 cuota solo
 * valgan en una CREDIT lo decide el caso de uso, porque el tipo no viene en el cuerpo: es el de la cuenta
 * guardada.
 *
 * currentBalance y type se leen solo para rechazarlos: ignorarlos haria creer al cliente que los
 * cambio. isActive si se modifica (FA-68): desactivar y reactivar es un campo mas del parche.
 */
public record UpdateAccountRequest(

        @Pattern(regexp = Formatos.NO_EN_BLANCO, message = "error.validacion.nombre-en-blanco")
        @Size(max = 80, message = "error.validacion.nombre-max-80")
        String name,

        @Pattern(regexp = Formatos.NO_EN_BLANCO, message = "error.validacion.moneda-en-blanco")
        @Pattern(regexp = Formatos.CODIGO_MONEDA, message = "error.validacion.moneda-formato")
        String currencyCode,

        @MontoNumeric(message = "error.validacion.saldo-inicial-formato")
        BigDecimal initialBalance,

        @Positive(message = "error.validacion.cupo-positivo")
        @MontoNumeric(message = "error.validacion.cupo-formato")
        BigDecimal creditLimit,

        @Min(value = 1, message = "error.validacion.dia-corte-rango")
        @Max(value = 31, message = "error.validacion.dia-corte-rango")
        Integer statementDay,

        @Min(value = 1, message = "error.validacion.dia-pago-rango")
        @Max(value = 31, message = "error.validacion.dia-pago-rango")
        Integer paymentDueDay,

        @TasaMensual
        BigDecimal monthlyInterestRate,

        Boolean chargesSingleInstallmentInterest,

        @Null(message = "error.validacion.saldo-vigente-calculado-corregir")
        BigDecimal currentBalance,

        @Null(message = "error.validacion.tipo-cuenta-inmutable")
        String type,

        Boolean isActive) {

    /** Un parche que no cambia nada se rechaza en el controlador, antes de leer la cuenta. */
    public boolean sinCambios() {
        return Stream.of(name, currencyCode, initialBalance, creditLimit, statementDay, paymentDueDay,
                        monthlyInterestRate, chargesSingleInstallmentInterest, isActive)
                .allMatch(campo -> campo == null);
    }

    public UpdateAccountCommand toCommand() {
        return new UpdateAccountCommand(name, currencyCode, initialBalance, creditLimit, statementDay, paymentDueDay,
                monthlyInterestRate, chargesSingleInstallmentInterest, isActive);
    }
}
