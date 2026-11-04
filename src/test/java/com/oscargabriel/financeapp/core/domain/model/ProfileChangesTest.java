package com.oscargabriel.financeapp.core.domain.model;

import static org.assertj.core.api.Assertions.assertThat;

import com.oscargabriel.financeapp.compartido.domain.model.DateFormat;
import com.oscargabriel.financeapp.compartido.domain.model.NumberFormat;
import com.oscargabriel.financeapp.core.support.UserMother;
import org.junit.jupiter.api.Test;

class ProfileChangesTest {

    private static final UserProfile ACTUAL = UserMother.unPerfil();

    @Test
    void sinDiferenciasTodoQuedaSinCambio() {
        ProfileChanges cambios = ProfileChanges.between(ACTUAL, ACTUAL);

        assertThat(cambios).isEqualTo(new ProfileChanges(null, null, false, null, false, null, null, null, null, null, null));
    }

    @Test
    void soloElCorreoCambia() {
        ProfileChanges cambios = ProfileChanges.between(ACTUAL, conCambios(ACTUAL, "otra@ejemplo.com", "Ana", "+573001234567", "COP", "America/Bogota",
                Language.ES, DateFormat.DMY, NumberFormat.DOT_COMMA));

        assertThat(cambios).isEqualTo(new ProfileChanges("otra@ejemplo.com", null, false, null, false, null, null, null, null, null, null));
    }

    @Test
    void soloElNombreCambia() {
        ProfileChanges cambios = ProfileChanges.between(ACTUAL, conCambios(ACTUAL, ACTUAL.email(), "Maria", "+573001234567", "COP", "America/Bogota",
                Language.ES, DateFormat.DMY, NumberFormat.DOT_COMMA));

        assertThat(cambios).isEqualTo(new ProfileChanges(null, "Maria", false, null, false, null, null, null, null, null, null));
    }

    @Test
    void soloLaMonedaCambia() {
        ProfileChanges cambios = ProfileChanges.between(ACTUAL, conCambios(ACTUAL, ACTUAL.email(), "Ana", "+573001234567", "USD", "America/Bogota",
                Language.ES, DateFormat.DMY, NumberFormat.DOT_COMMA));

        assertThat(cambios).isEqualTo(new ProfileChanges(null, null, false, null, false, null, "USD", null, null, null, null));
    }

    @Test
    void soloLaZonaCambia() {
        ProfileChanges cambios = ProfileChanges.between(ACTUAL, conCambios(ACTUAL, ACTUAL.email(), "Ana", "+573001234567", "COP", "Europe/Madrid",
                Language.ES, DateFormat.DMY, NumberFormat.DOT_COMMA));

        assertThat(cambios).isEqualTo(new ProfileChanges(null, null, false, null, false, null, null, "Europe/Madrid", null, null, null));
    }

    @Test
    void soloElIdiomaCambia() {
        ProfileChanges cambios = ProfileChanges.between(ACTUAL, conCambios(ACTUAL, ACTUAL.email(), "Ana", "+573001234567", "COP", "America/Bogota",
                Language.EN, DateFormat.DMY, NumberFormat.DOT_COMMA));

        assertThat(cambios).isEqualTo(new ProfileChanges(null, null, false, null, false, null, null, null, Language.EN, null, null));
    }

    @Test
    void soloElFormatoDeFechaCambia() {
        ProfileChanges cambios = ProfileChanges.between(ACTUAL, conCambios(ACTUAL, ACTUAL.email(), "Ana", "+573001234567", "COP", "America/Bogota",
                Language.ES, DateFormat.ISO, NumberFormat.DOT_COMMA));

        assertThat(cambios).isEqualTo(new ProfileChanges(null, null, false, null, false, null, null, null, null, DateFormat.ISO, null));
    }

    @Test
    void soloElFormatoDeNumerosCambia() {
        ProfileChanges cambios = ProfileChanges.between(ACTUAL, conCambios(ACTUAL, ACTUAL.email(), "Ana", "+573001234567", "COP", "America/Bogota",
                Language.ES, DateFormat.DMY, NumberFormat.COMMA_DOT));

        assertThat(cambios).isEqualTo(new ProfileChanges(null, null, false, null, false, null, null, null, null, null, NumberFormat.COMMA_DOT));
    }

    @Test
    void borrarElApellidoLoMarcaConValorNull() {
        UserProfile conApellido = new UserProfile(ACTUAL.id(), ACTUAL.email(), "Ana", "Perez", ACTUAL.phone(), "COP", "America/Bogota", Language.ES,
                DateFormat.DMY, NumberFormat.DOT_COMMA, true, false, false);

        ProfileChanges cambios = ProfileChanges.between(conApellido, ACTUAL);

        assertThat(cambios).isEqualTo(new ProfileChanges(null, null, true, null, false, null, null, null, null, null, null));
    }

    @Test
    void borrarElCelularLoMarcaConValorNull() {
        UserProfile sinCelular = new UserProfile(ACTUAL.id(), ACTUAL.email(), "Ana", null, null, "COP", "America/Bogota", Language.ES,
                DateFormat.DMY, NumberFormat.DOT_COMMA, true, false, false);

        ProfileChanges cambios = ProfileChanges.between(ACTUAL, sinCelular);

        assertThat(cambios).isEqualTo(new ProfileChanges(null, null, false, null, true, null, null, null, null, null, null));
    }

    @Test
    void cambiarElCelularTraeBooleanoYValor() {
        ProfileChanges cambios = ProfileChanges.between(ACTUAL, conCambios(ACTUAL, ACTUAL.email(), "Ana", "+573109876543", "COP", "America/Bogota",
                Language.ES, DateFormat.DMY, NumberFormat.DOT_COMMA));

        assertThat(cambios).isEqualTo(new ProfileChanges(null, null, false, null, true, "+573109876543", null, null, null, null, null));
    }

    @Test
    void elMismoValorDelApellidoOElCelularNoLoMarca() {
        UserProfile conApellido = new UserProfile(ACTUAL.id(), ACTUAL.email(), "Ana", "Perez", ACTUAL.phone(), "COP", "America/Bogota", Language.ES,
                DateFormat.DMY, NumberFormat.DOT_COMMA, true, false, false);

        ProfileChanges cambios = ProfileChanges.between(conApellido, conApellido);

        assertThat(cambios.lastNameChanged()).isFalse();
        assertThat(cambios.lastName()).isNull();
        assertThat(cambios.phoneChanged()).isFalse();
        assertThat(cambios.phone()).isNull();
    }

    private static UserProfile conCambios(UserProfile base, String email, String firstName, String phone, String currency, String timezone,
            Language language, DateFormat dateFormat, NumberFormat numberFormat) {
        return new UserProfile(base.id(), email, firstName, base.lastName(), phone, currency, timezone, language, dateFormat, numberFormat,
                base.hasPassword(), base.googleLinked(), base.telegramLinked());
    }
}
