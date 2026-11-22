package com.oscargabriel.financeapp.core.application.usecase;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

import org.springframework.stereotype.Component;

import com.oscargabriel.financeapp.core.application.config.SesionProperties;
import com.oscargabriel.financeapp.core.domain.model.NewRefreshToken;
import com.oscargabriel.financeapp.core.domain.model.RefreshToken;
import com.oscargabriel.financeapp.core.domain.model.SessionTokens;
import com.oscargabriel.financeapp.core.domain.model.UuidV7;
import com.oscargabriel.financeapp.core.domain.port.out.RefreshTokenGeneratorPort;
import com.oscargabriel.financeapp.core.domain.port.out.SesionRepositoryPort;
import com.oscargabriel.financeapp.core.domain.port.out.TokenIssuerPort;

import lombok.AllArgsConstructor;
import reactor.core.publisher.Mono;

/**
 * Abre la sesion de los tres logins: contrasena, registro con Google y login con Google (design.md de
 * FIN-52, decision 8). Que sea una sola es lo que hace que sus tokens se refresquen, se revoquen y
 * venzan igual.
 */
@Component
@AllArgsConstructor
public class AperturaDeSesion {

    /**
     * No la necesita la autenticacion: es el rastro de por que se cerro una sesion (design.md de
     * FIN-51, decision 3).
     */
    private static final Duration RETENCION_TRAS_VENCER = Duration.ofDays(7);

    private final TokenIssuerPort emisor;
    private final RefreshTokenGeneratorPort generador;
    private final SesionRepositoryPort sesiones;
    private final Clock clock;
    private final SesionProperties sesion;

    /**
     * Abre una familia nueva de refresh tokens que vence a las {@code refreshExpiration} de abrirla.
     * La base guarda el hash; el valor solo viaja en la respuesta. Antes borra las sesiones de todos los
     * usuarios vencidas hace mas de {@link #RETENCION_TRAS_VENCER}; si eso falla, no abre la sesion.
     */
    public Mono<SessionTokens> abrir(UUID userId, long tokenVersion) {
        return Mono.defer(() -> {
            Instant ahora = clock.instant();
            String refresh = generador.generar();
            UUID familyId = UuidV7.from(ahora);
            NewRefreshToken fila = new NewRefreshToken(
                    UuidV7.from(ahora),
                    userId,
                    familyId,
                    generador.hash(refresh),
                    tokenVersion,
                    ahora.plus(sesion.refreshExpiration()),
                    ahora);

            return sesiones.borrarVencidas(ahora.minus(RETENCION_TRAS_VENCER))
                    .then(Mono.defer(() -> sesiones.abrir(fila)))
                    .then(Mono.fromSupplier(() -> new SessionTokens(
                            emisor.issueFor(userId, tokenVersion, familyId),
                            new RefreshToken(refresh, sesion.refreshExpiration()))));
        });
    }
}
