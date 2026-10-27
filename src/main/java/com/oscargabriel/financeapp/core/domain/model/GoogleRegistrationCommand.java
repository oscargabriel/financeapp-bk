package com.oscargabriel.financeapp.core.domain.model;

/** El registro con Google (FIN-52): el ID token, la zona opcional del navegador y el idioma de Accept-Language. */
public record GoogleRegistrationCommand(String idToken, String timezone, Language language) {

    public String timezoneOrDefault() {
        return timezone == null || timezone.isBlank() ? RegistrationCommand.ZONA_POR_DEFECTO : timezone.trim();
    }
}
