package com.oscargabriel.financeapp.core.infrastructure.adapter.in.web;

import jakarta.validation.Valid;
import lombok.AllArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.oscargabriel.financeapp.compartido.domain.exceptions.DomainException;
import com.oscargabriel.financeapp.compartido.domain.exceptions.ErrorCategory;
import com.oscargabriel.financeapp.compartido.domain.exceptions.ErrorCodes;
import com.oscargabriel.financeapp.compartido.infrastructure.adapter.in.web.UsuarioDelToken;
import com.oscargabriel.financeapp.core.domain.port.in.PreferencePort;
import com.oscargabriel.financeapp.core.infrastructure.adapter.in.web.dto.UpdatePreferencesRequest;
import com.oscargabriel.financeapp.core.infrastructure.adapter.in.web.dto.UserProfileResponse;

import reactor.core.publisher.Mono;

/** Las preferencias del usuario del token: idioma, formatos y moneda base (FIN-255). */
@RestController
@RequestMapping("/users/me/preferences")
@AllArgsConstructor
public class PreferenceController {

    private final PreferencePort preferencias;

    /** Responde el perfil completo, como GET /users/me: no hay GET /preferences (design.md de FIN-255). */
    @PatchMapping
    public Mono<UserProfileResponse> update(
            @AuthenticationPrincipal Jwt jwt,
            @Valid @RequestBody UpdatePreferencesRequest parche) {
        return Mono.defer(() -> {
                    if (parche.sinCambios()) {
                        throw new DomainException(ErrorCategory.INVALID_INPUT, ErrorCodes.VALIDATION_ERROR,
                                "error.validacion.parche-vacio", "body");
                    }
                    return preferencias.update(UsuarioDelToken.de(jwt), parche.toCommand());
                })
                .map(UserProfileResponse::from);
    }
}
