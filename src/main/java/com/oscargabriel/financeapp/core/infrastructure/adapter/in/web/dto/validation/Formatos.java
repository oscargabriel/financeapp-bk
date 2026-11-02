package com.oscargabriel.financeapp.core.infrastructure.adapter.in.web.dto.validation;

/**
 * Expresiones de @Pattern compartidas por los requests. Todas aceptan el valor vacio: de exigir el
 * campo se encarga @NotBlank, y asi un campo vacio da un solo error y no tambien el de formato. Los
 * espacios del borde se toleran porque el caso de uso recorta antes de guardar.
 */
public final class Formatos {

    /** El mismo patron que el CHECK ck_users_email, para no aceptar aqui lo que la base rechaza. */
    public static final String EMAIL = "^\\s*$|^\\s*[^@\\s]+@[^@\\s]+\\.[A-Za-z]{2,}\\s*$";

    /** En cualquier caja, como lo acepta UUID.fromString. */
    public static final String UUID =
            "^\\s*([0-9A-Fa-f]{8}-[0-9A-Fa-f]{4}-[0-9A-Fa-f]{4}-[0-9A-Fa-f]{4}-[0-9A-Fa-f]{12})?\\s*$";

    public static final String CODIGO_MONEDA ="^\\s*([A-Za-z]{3})?\\s*$";

    /** El mismo patron que los CHECK de color de categories y default_categories, en cualquier caja. */
    public static final String COLOR_HEX = "^\\s*(#[0-9A-Fa-f]{6})?\\s*$";

    /**
     * E.164: el + obligatorio, un indicativo que no empieza por 0 y de 7 a 15 digitos en total, sin
     * separadores. Asi se guarda tal como lo entrega Telegram, que lo compara al vincular el chat (FIN-60).
     */
    public static final String CELULAR = "^\\s*(\\+[1-9][0-9]{6,14})?\\s*$";

    /** Compartido por el alta y el parche del perfil, que validan el mismo campo. */
    public static final String MENSAJE_CELULAR = "error.validacion.celular-formato";

    /** Vacio, o al menos 8 caracteres de cualquier tipo, espacios incluidos. */
    public static final String AL_MENOS_8 = "^\\s*$|^[\\s\\S]{8,}$";

    /**
     * La excepcion a la regla de arriba: para los campos de un parche, donde null es "no cambia" y no
     * hay @NotBlank que reporte el vacio. @Pattern deja pasar el null, asi que solo cae el texto en blanco.
     */
    public static final String NO_EN_BLANCO = "^[\\s\\S]*\\S[\\s\\S]*$";

    /**
     * es o en en cualquier caja, sin espacios: solo el selector del front lo manda (FIN-188, decision 5).
     * Acepta el blanco, como los demas formatos: lo rechaza NO_EN_BLANCO, y asi no salen dos errores.
     */
    public static final String IDIOMA = "^(?:(?i:es|en)|\\s*)$";

    /** Un valor del catalogo de DateFormat en cualquier caja, sin espacios; acepta el blanco como IDIOMA. */
    public static final String FORMATO_FECHA = "^(?:(?i:dmy|mdy|iso|dmy-text)|\\s*)$";

    /** Un valor del catalogo de NumberFormat en cualquier caja, sin espacios; acepta el blanco como IDIOMA. */
    public static final String FORMATO_NUMERO = "^(?:(?i:dot-comma|comma-dot)|\\s*)$";

    private Formatos() {
    }
}
