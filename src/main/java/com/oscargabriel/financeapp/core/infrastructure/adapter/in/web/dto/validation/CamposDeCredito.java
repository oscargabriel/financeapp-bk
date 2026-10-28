package com.oscargabriel.financeapp.core.infrastructure.adapter.in.web.dto.validation;

import static java.lang.annotation.ElementType.TYPE;
import static java.lang.annotation.RetentionPolicy.RUNTIME;

import java.lang.annotation.Retention;
import java.lang.annotation.Target;
import java.math.BigDecimal;

import jakarta.validation.Constraint;
import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;
import jakarta.validation.Payload;

import com.oscargabriel.financeapp.core.domain.model.AccountType;
import com.oscargabriel.financeapp.core.infrastructure.adapter.in.web.dto.CreateAccountRequest;

/**
 * Cupo, dia de corte, dia de pago, tasa de interes e interes a 1 cuota dependen del tipo: en rango para una
 * CREDIT y prohibidos en las demas. Cada error sale sobre su propio campo, no sobre la clase. Tienen que salir
 * como 400 y no llegar a ck_accounts_credit_fields.
 */
@Retention(RUNTIME)
@Target(TYPE)
@Constraint(validatedBy = CamposDeCredito.Validador.class)
public @interface CamposDeCredito {

    String message() default "error.validacion.campos-credito";

    Class<?>[] groups() default {};

    Class<? extends Payload>[] payload() default {};

    class Validador implements ConstraintValidator<CamposDeCredito, CreateAccountRequest> {

        @Override
        public boolean isValid(CreateAccountRequest cuenta, ConstraintValidatorContext context) {
            AccountType tipo = tipo(cuenta.type());
            // Con el tipo invalido no se sabe si los campos sobran: ya hay un error en type.
            if (tipo == null) {
                return true;
            }
            context.disableDefaultConstraintViolation();
            return tipo == AccountType.CREDIT
                    ? enRango(cuenta, context)
                    : ausentes(cuenta, context);
        }

        private static boolean enRango(CreateAccountRequest cuenta, ConstraintValidatorContext context) {
            boolean valido = true;
            BigDecimal limite = cuenta.creditLimit();
            if (limite != null && (limite.signum() <= 0 || !Montos.cabe(limite))) {
                valido = error(context, "creditLimit", "error.validacion.cupo-positivo-formato");
            }
            if (!esDiaDelMes(cuenta.statementDay())) {
                valido = error(context, "statementDay", "error.validacion.dia-corte-rango");
            }
            if (!esDiaDelMes(cuenta.paymentDueDay())) {
                valido = error(context, "paymentDueDay", "error.validacion.dia-pago-rango");
            }
            BigDecimal tasa = cuenta.monthlyInterestRate();
            if (tasa != null && !Tasas.cabe(tasa)) {
                valido = error(context, "monthlyInterestRate", Tasas.FUERA_DE_RANGO);
            }
            return valido;
        }

        private static boolean ausentes(CreateAccountRequest cuenta, ConstraintValidatorContext context) {
            boolean valido = true;
            if (cuenta.creditLimit() != null) {
                valido = error(context, "creditLimit", "error.cuenta.cupo-solo-credito");
            }
            if (cuenta.statementDay() != null) {
                valido = error(context, "statementDay", "error.cuenta.corte-solo-credito");
            }
            if (cuenta.paymentDueDay() != null) {
                valido = error(context, "paymentDueDay", "error.cuenta.pago-solo-credito");
            }
            if (cuenta.monthlyInterestRate() != null) {
                valido = error(context, "monthlyInterestRate", "error.cuenta.tasa-solo-credito");
            }
            if (cuenta.chargesSingleInstallmentInterest() != null) {
                valido = error(context, "chargesSingleInstallmentInterest",
                        "error.cuenta.interes-una-cuota-solo-credito");
            }
            return valido;
        }

        private static boolean error(ConstraintValidatorContext context, String campo, String texto) {
            context.buildConstraintViolationWithTemplate(texto).addPropertyNode(campo).addConstraintViolation();
            return false;
        }

        private static boolean esDiaDelMes(Integer dia) {
            return dia == null || (dia >= 1 && dia <= 31);
        }

        /** El tipo del cuerpo, o null si falta o no es uno de AccountType. */
        static AccountType tipo(String valor) {
            if (valor == null || valor.isBlank()) {
                return null;
            }
            try {
                return AccountType.valueOf(valor.trim().toUpperCase());
            } catch (IllegalArgumentException e) {
                return null;
            }
        }
    }
}
