package com.oscargabriel.financeapp.core.infrastructure.adapter.in.web;

import jakarta.validation.Valid;
import lombok.AllArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.oscargabriel.financeapp.compartido.domain.exceptions.DomainException;
import com.oscargabriel.financeapp.compartido.domain.exceptions.ErrorCategory;
import com.oscargabriel.financeapp.compartido.domain.exceptions.ErrorCodes;
import com.oscargabriel.financeapp.compartido.infrastructure.adapter.in.web.UsuarioDelToken;
import com.oscargabriel.financeapp.core.domain.model.ChangePasswordCommand;
import com.oscargabriel.financeapp.core.domain.port.in.UserPort;
import com.oscargabriel.financeapp.core.infrastructure.adapter.in.web.dto.ChangePasswordRequest;
import com.oscargabriel.financeapp.core.infrastructure.adapter.in.web.dto.FirstPasswordRequest;
import com.oscargabriel.financeapp.core.infrastructure.adapter.in.web.dto.TelegramLinkResponse;
import com.oscargabriel.financeapp.core.infrastructure.adapter.in.web.dto.UpdateUserProfileRequest;
import com.oscargabriel.financeapp.core.infrastructure.adapter.in.web.dto.UserProfileResponse;

import reactor.core.publisher.Mono;

/** "me" y no un id en la ruta: el usuario sale siempre del token. */
@RestController
@RequestMapping("/users/me")
@AllArgsConstructor
public class UserController {

    private final UserPort usuarios;

    @GetMapping
    public Mono<UserProfileResponse> profile(@AuthenticationPrincipal Jwt jwt) {
        return Mono.defer(() -> usuarios.get(UsuarioDelToken.de(jwt)))
                .map(UserProfileResponse::from);
    }

    @PatchMapping
    public Mono<UserProfileResponse> update(
            @AuthenticationPrincipal Jwt jwt,
            @Valid @RequestBody UpdateUserProfileRequest parche) {
        return Mono.defer(() -> {
                    if (parche.sinCambios()) {
                        throw new DomainException(ErrorCategory.INVALID_INPUT, ErrorCodes.VALIDATION_ERROR,
                                "error.validacion.parche-vacio", "body");
                    }
                    return usuarios.update(UsuarioDelToken.de(jwt), parche.toCommand());
                })
                .map(UserProfileResponse::from);
    }

    /** Responde el perfil para que el front no tenga que pedirlo otra vez (design.md de FIN-148, decision 1). */
    @DeleteMapping("/telegram")
    public Mono<UserProfileResponse> unlinkTelegram(
            @AuthenticationPrincipal Jwt jwt,
            @RequestParam(required = false) String removePhone) {
        return Mono.defer(() -> usuarios.unlinkTelegram(UsuarioDelToken.de(jwt), borrarCelular(removePhone)))
                .map(UserProfileResponse::from);
    }

    /** Sin cuerpo: el usuario sale del token. El 200 trae el enlace que abre el bot (FIN-206). */
    @PostMapping("/telegram/link")
    public Mono<TelegramLinkResponse> requestTelegramLink(@AuthenticationPrincipal Jwt jwt) {
        return Mono.defer(() -> usuarios.requestTelegramLink(UsuarioDelToken.de(jwt)))
                .map(TelegramLinkResponse::from);
    }

    private static boolean borrarCelular(String removePhone) {
        if (removePhone == null || removePhone.equalsIgnoreCase("false")) {
            return false;
        }
        if (removePhone.equalsIgnoreCase("true")) {
            return true;
        }
        throw new DomainException(ErrorCategory.INVALID_INPUT, ErrorCodes.VALIDATION_ERROR,
                "error.validacion.remove-phone-booleano", "removePhone");
    }

    /** PUT porque reemplaza el valor entero, y no es parte del recurso que devuelve el GET. */
    @PutMapping("/password")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public Mono<Void> changePassword(
            @AuthenticationPrincipal Jwt jwt,
            @Valid @RequestBody ChangePasswordRequest request) {
        return Mono.defer(() -> usuarios.changePassword(UsuarioDelToken.de(jwt),
                new ChangePasswordCommand(request.currentPassword(), request.newPassword())));
    }

    /** POST porque crea el valor que el PUT reemplaza: solo para quien no tiene contrasena (FIN-53). */
    @PostMapping("/password")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public Mono<Void> setFirstPassword(
            @AuthenticationPrincipal Jwt jwt,
            @Valid @RequestBody FirstPasswordRequest request) {
        return Mono.defer(() -> usuarios.setFirstPassword(UsuarioDelToken.de(jwt), request.toCommand()));
    }
}
