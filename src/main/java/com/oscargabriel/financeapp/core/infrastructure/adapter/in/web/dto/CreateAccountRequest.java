package com.oscargabriel.financeapp.core.infrastructure.adapter.in.web.dto;

import java.math.BigDecimal;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Null;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import com.oscargabriel.financeapp.core.domain.model.AccountType;
import com.oscargabriel.financeapp.core.domain.model.CreateAccountCommand;
import com.oscargabriel.financeapp.core.infrastructure.adapter.in.web.dto.validation.CamposDeCredito;
import com.oscargabriel.financeapp.core.infrastructure.adapter.in.web.dto.validation.Formatos;
import com.oscargabriel.financeapp.core.infrastructure.adapter.in.web.dto.validation.MontoNumeric;
import com.oscargabriel.financeapp.core.infrastructure.adapter.in.web.dto.validation.SaldoInicialSegunElTipo;
import com.oscargabriel.financeapp.core.infrastructure.adapter.in.web.dto.validation.ValorDeEnum;

/**
 * Cuerpo del alta de una cuenta. currentBalance se lee solo para rechazarlo: lo calcula el sistema.
 *
 * Aqui va el formato; que la moneda este activa en el catalogo lo decide el caso de uso.
 */
@CamposDeCredito
@SaldoInicialSegunElTipo
public record CreateAccountRequest(

        @NotBlank(message = "error.validacion.nombre-obligatorio")
        @Size(max = 80, message = "error.validacion.nombre-max-80")
        String name,

        @NotBlank(message = "error.validacion.tipo-obligatorio")
        @ValorDeEnum(value = AccountType.class,
                message = "error.validacion.tipo-cuenta-valores")
        String type,

        @NotBlank(message = "error.validacion.moneda-obligatoria")
        @Pattern(regexp = Formatos.CODIGO_MONEDA, message = "error.validacion.moneda-formato")
        String currencyCode,

        @MontoNumeric(message = "error.validacion.saldo-inicial-formato")
        BigDecimal initialBalance,

        BigDecimal creditLimit,

        Integer statementDay,

        Integer paymentDueDay,

        BigDecimal monthlyInterestRate,

        Boolean chargesSingleInstallmentInterest,

        @Null(message = "error.validacion.saldo-vigente-calculado")
        BigDecimal currentBalance) {

    public CreateAccountCommand toCommand() {
        return new CreateAccountCommand(name, type, currencyCode, initialBalance, creditLimit,
                statementDay, paymentDueDay, monthlyInterestRate, chargesSingleInstallmentInterest, currentBalance);
    }
}
