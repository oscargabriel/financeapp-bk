package com.oscargabriel.financeapp.compartido.domain.model;

import java.math.BigDecimal;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.util.Locale;

import com.oscargabriel.financeapp.compartido.domain.exceptions.ArgumentoInvalidoException;

/** Como el usuario quiere ver los numeros (FIN-233): solo presentacion, el API envia los montos igual. */
public enum NumberFormat {
    DOT_COMMA("dot-comma"),
    COMMA_DOT("comma-dot");

    private final String code;

    NumberFormat(String code) {
        this.code = code;
    }

    /** El codigo en minusculas, tal como lo guarda finance.users.number_format. */
    public String code() {
        return code;
    }

    /** El formato inicial de un alta: el habitual del idioma ("en" da COMMA_DOT; cualquier otro, DOT_COMMA). */
    public static NumberFormat forLanguage(String codigoDeIdioma) {
        return "en".equals(codigoDeIdioma) ? COMMA_DOT : DOT_COMMA;
    }

    /** El monto con hasta cuatro decimales y los separadores de este formato; una instancia por llamada porque DecimalFormat no es seguro entre hilos. */
    public String format(BigDecimal value) {
        return decimalFormat("#,##0.####").format(value);
    }

    /** Un DecimalFormat nuevo con el patron dado y los separadores de este formato; DecimalFormat no es seguro entre hilos. */
    public DecimalFormat decimalFormat(String patron) {
        DecimalFormatSymbols symbols = new DecimalFormatSymbols(Locale.ROOT);
        symbols.setGroupingSeparator(this == DOT_COMMA ? '.' : ',');
        symbols.setDecimalSeparator(this == DOT_COMMA ? ',' : '.');
        return new DecimalFormat(patron, symbols);
    }

    /** Sin distinguir mayusculas. El formato ya lo valido el DTO: otro valor es un error de programacion. */
    public static NumberFormat of(String value) {
        for (NumberFormat format : values()) {
            if (format.code.equalsIgnoreCase(value)) {
                return format;
            }
        }
        throw new ArgumentoInvalidoException("error.formato-numero.no-admitido", value);
    }
}
