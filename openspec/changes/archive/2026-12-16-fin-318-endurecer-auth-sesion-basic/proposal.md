# Proposal

## Origen

- Issue: `FIN-318` — `[BK] Endurecer POST /api/auth/login, sesión JWT, AutenticacionBasic y RefreshTokenGeneratorPort`
- Epic: `FIN-6` — Identidad y sesiones

### Decisiones del epic aplicadas

- Access de 1 hora y refresh de 24 horas con tope fijo desde el login; la sesión se cierra cuando vence o se rechaza el refresh, al cerrar sesión y al cambiar la contraseña (12-10-2026).
- El login responde 429 tras 5 contraseñas fallidas en 15 minutos para el mismo correo e IP, con el conteo en memoria de la instancia y sin tabla nueva (10-11-2026).
- `/auth/register`, `/auth/refresh` y `/auth/google/*` no llevan rate limit adicional por IP; `X-Financeapp-Cliente` sigue solo en `POST /auth/login` (15-12-2026).

## Why

La auditoría de seguridad del backend detectó cinco brechas en el flujo de autenticación y sesiones: `POST /api/auth/login` acepta payloads arbitrariamente grandes antes de ir a PostgreSQL y BCrypt; la generación de tokens opacos con `SecureRandom` corre sobre el event loop de Reactor en login y refresco (bloqueante en Linux sobre `/dev/urandom`); `IntentosDeLogin` puede superar `maxEntradas` si otro hilo actualiza la entrada más antigua durante `liberarLugar`; `SesionDelTokenR2dbcAdapter` no comprueba `r.expires_at > NOW()`, permitiendo usar un access token cuya sesión ya venció; y `AutenticacionBasic` convierte `null` a `"null"` antes de comparar y no exige una clave larga en producción.

## What Changes

- **Validación de `POST /api/auth/login`**: `LoginRequest` valida `@Size(max = 255)` en `email` y `@MaxBytesUtf8(72)` en `password`, devolviendo `400` `VALIDATION_ERROR` en el campo correspondiente, igual que `POST /api/auth/register`. Se actualizan `docs/api/auth.md` y las colecciones Bruno (`bruno/` y `bruno-personal/`).
- **Generación de tokens opacos fuera del event loop**: `RefreshTokenGeneratorPort.generar()` pasa a devolver `Mono<String>` ejecutado sobre `Schedulers.boundedElastic()` en `RefreshTokenGeneratorAdapter`, y se adaptan todos sus llamadores (`AperturaDeSesion`, `AuthUseCase`, `UserUseCase`).
- **Tope estricto bajo concurrencia en `IntentosDeLogin`**: `ConteoAcotado.liberarLugar` reintenta el desalojo mientras `entradas.size() >= maxEntradas`, eliminando la carrera con `computeIfPresent` concurrente.
- **Vencimiento de sesión al validar el access token**: `SesionDelTokenR2dbcAdapter.SESION_ABIERTA` agrega `AND r.expires_at > NOW()` para que un access token de una sesión ya vencida responda `401`.
- **Endurecimiento de `AutenticacionBasic`**: rechaza explícitamente `principal` o `credentials` nulos antes de comparar y exige al menos 32 bytes UTF-8 en `spring.security.basic.password` cuando el perfil `prod` está activo (actualizando también el entrenamiento AOT de `deployment/Dockerfile`, `docs/despliegue.md` y la regla de configuración).

## Capabilities

### New Capabilities

(ninguna)

### Modified Capabilities

- `auth`: añade validación de longitud en `POST /api/auth/login`, generación de tokens opacos fuera de hilos no bloqueables, rechazo de access tokens cuya sesión ya venció, garantía del tope de memoria bajo concurrencia en `IntentosDeLogin` y rechazo explícito de credenciales nulas en `AutenticacionBasic`.
- `arranque`: exige al menos 32 bytes en `spring.security.basic.password` cuando el perfil `prod` está activo.

## Fuera de alcance

- Rate limit adicional en `/auth/register`, `/auth/refresh` y `/auth/google/*`. Descartado al proponer: decisión del epic FIN-6 (15-12-2026) que deja el límite y `X-Financeapp-Cliente` solo en `POST /auth/login`.
- Rotar la credencial `BASIC_PASSWORD` desplegada en Secret Manager o exigir 32 bytes en `application-local.yaml`. La rotación en producción corresponde a FIN-14; la validación de 32 bytes aplica solo al perfil `prod` para no romper el entorno local existente.

## Impact

- **Código**: `LoginRequest`, `RefreshTokenGeneratorPort`, `RefreshTokenGeneratorAdapter`, `AperturaDeSesion`, `AuthUseCase`, `UserUseCase`, `IntentosDeLogin`, `SesionDelTokenR2dbcAdapter`, `AutenticacionBasic`, `SecurityConfig`.
- **Despliegue y configuración**: `deployment/Dockerfile` (flag `-DBASIC_PASSWORD` del entrenamiento AOT con perfil `prod`), `docs/despliegue.md`, `.claude/rules/configuracion.md` y `.agents/rules/configuracion.md`.
- **Contrato y pruebas**: `docs/api/auth.md`, `bruno/auth/`, `bruno-personal/auth/`, tests unitarios y de slice afectados.
