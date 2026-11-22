package com.oscargabriel.financeapp.core.support;

import java.util.UUID;

import com.oscargabriel.financeapp.compartido.domain.model.DateFormat;
import com.oscargabriel.financeapp.core.domain.model.Language;
import com.oscargabriel.financeapp.compartido.domain.model.NumberFormat;
import com.oscargabriel.financeapp.core.domain.model.Plan;
import com.oscargabriel.financeapp.core.domain.model.ProfileWithPlan;
import com.oscargabriel.financeapp.core.domain.model.RegistrationCommand;
import com.oscargabriel.financeapp.core.domain.model.UserCredentials;
import com.oscargabriel.financeapp.core.domain.model.UserProfile;

/** Altas de usuario para los tests. El comando base es valido y completo. */
public final class UserMother {

    public static final String EMAIL = "ana@ejemplo.com";
    public static final String PASSWORD = "unaClaveLarga";
    public static final String HASH = "$2a$10$noEsUnHashReal";

    public static final UUID ID = UUID.fromString("10000000-0000-7000-8000-000000000001");

    private UserMother() {
    }

    /**
     * El perfil tal como lo guarda la base: correo en minusculas, sin apellido y con celular. Registrado
     * con contrasena, sin Google y sin chat de Telegram.
     */
    public static UserProfile unPerfil() {
        return new UserProfile(ID, EMAIL, "Ana", null, "+573001234567", "COP", "America/Bogota", Language.ES, DateFormat.DMY, NumberFormat.DOT_COMMA, true, false,
                false);
    }

    /** El perfil con el plan PAID, como lo devuelve UserPort (FIN-31). */
    public static ProfileWithPlan conPlan(UserProfile perfil) {
        return new ProfileWithPlan(perfil, Plan.PAID);
    }

    /** Como unPerfil(), con el idioma en ingles (FIN-188). */
    public static UserProfile unPerfilEnIngles() {
        return new UserProfile(ID, EMAIL, "Ana", null, "+573001234567", "COP", "America/Bogota", Language.EN,
                DateFormat.DMY, NumberFormat.DOT_COMMA, true, false, false);
    }

    /** Como unPerfil(), con los formatos que no son los de por defecto: iso y comma-dot (FIN-233). */
    public static UserProfile unPerfilConFormatos() {
        return new UserProfile(ID, EMAIL, "Ana", null, "+573001234567", "COP", "America/Bogota", Language.ES,
                DateFormat.ISO, NumberFormat.COMMA_DOT, true, false, false);
    }

    /** Registrado con Google, sin contrasena (FIN-52). */
    public static UserProfile unPerfilDeGoogle() {
        return new UserProfile(ID, EMAIL, "Ana", null, "+573001234567", "COP", "America/Bogota", Language.ES, DateFormat.DMY, NumberFormat.DOT_COMMA, false, true,
                false);
    }

    /** Como unPerfil(), con un chat de Telegram vinculado y el celular admitido (FIN-60). */
    public static UserProfile unPerfilConTelegram() {
        return new UserProfile(ID, EMAIL, "Ana", null, "+573001234567", "COP", "America/Bogota", Language.ES, DateFormat.DMY, NumberFormat.DOT_COMMA, true, false,
                true);
    }

    /** Como unPerfil(), sin celular (FIN-206). */
    public static UserProfile unPerfilSinCelular() {
        return new UserProfile(ID, EMAIL, "Ana", null, null, "COP", "America/Bogota", Language.ES, DateFormat.DMY, NumberFormat.DOT_COMMA, true, false,
                false);
    }

    /** Las de unPerfil(): con contrasena y sin Google. */
    public static UserCredentials credenciales() {
        return new UserCredentials(ID, HASH, 0, null);
    }

    /** Las de unPerfilDeGoogle(): sin contrasena y con la cuenta de GoogleMother (FIN-53). */
    public static UserCredentials credencialesDeGoogle() {
        return new UserCredentials(ID, null, 0, GoogleMother.SUB);
    }

    public static RegistrationCommand unAlta() {
        return new RegistrationCommand(EMAIL, PASSWORD, "Ana", "Gomez", "USD", "America/Lima", null, Language.ES);
    }

    public static RegistrationCommand unAltaEn() {
        return new RegistrationCommand(EMAIL, PASSWORD, "Ana", "Gomez", "USD", "America/Lima", null, Language.EN);
    }

    public static RegistrationCommand unAltaConCelular(String celular) {
        return new RegistrationCommand(EMAIL, PASSWORD, "Ana", "Gomez", "USD", "America/Lima", celular, Language.ES);
    }

    /** Sin los dos campos opcionales: el caso de uso tiene que completarlos. */
    public static RegistrationCommand unAltaSinPreferencias() {
        return new RegistrationCommand(EMAIL, PASSWORD, "Ana", null, null, null, null, Language.ES);
    }
}
