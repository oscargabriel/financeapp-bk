# Proposal

Origen: **FIN-321** (epic **FIN-13**, *Despliegue y operación*).

## Why

El API no declara en `SecurityConfig.comun()` las cabeceras defensivas `Content-Security-Policy`, `Referrer-Policy` ni `HSTS`, el parseo de `cors.allowed-origins` conserva entradas vacías si la lista trae comas extra o espacios, y el default de `application.yaml` usa `DB_SSL_MODE=require`, que cifra el enlace con Neon pero no valida el certificado ni el hostname del servidor.

## What Changes

- Configurar en `SecurityConfig.comun()` las cabeceras `Content-Security-Policy` (`default-src 'none'; frame-ancestors 'none'`), `Referrer-Policy` (`no-referrer`) y `HSTS` (`max-age=31536000 ; includeSubDomains`) para las tres cadenas de seguridad.
- Filtrar entradas en blanco tras `split(",")` y `trim()` al construir la lista de orígenes permitidos en `SecurityConfig.corsConfigurationSource()`.
- Verificar que el truststore de la imagen distroless (`deployment/Dockerfile`, `mcr.microsoft.com/openjdk/jdk:25-distroless`) valida el certificado de Neon y, comprobado eso, cambiar el default de `spring.r2dbc.url` en `src/main/resources/application.yaml` de `${DB_SSL_MODE:require}` a `${DB_SSL_MODE:verify-full}`.
- Actualizar los tests unitarios, de integración y de configuración de Cloud Run (`SecurityConfigTest`, `JwtSecurityIT`, `CloudRunConfigTest`) y la mención en `docs/arquitectura.md`.

Decisiones del epic **FIN-13** aplicadas:
- La verificación de producción tras un despliegue del back es solo `GET /api/status` con Basic (18-10-2026): se mantiene en la validación posterior al pase para comprobar el arranque en Cloud Run contra Neon con `verify-full`.

## Capabilities

### New Capabilities
- `cabeceras-seguridad`: Cabeceras HTTP defensivas comunes a las tres cadenas de seguridad del API (`Content-Security-Policy`, `Referrer-Policy` y `Strict-Transport-Security`).

### Modified Capabilities
- `cors`: El parseo de `cors.allowed-origins` descarta entradas vacías o compuestas solo por espacios al dividir por comas.
- `arranque`: La URL R2DBC de la configuración de Cloud Run usa `sslMode=verify-full` por defecto cuando `DB_SSL_MODE` no está definida, manteniendo la sobrescritura por variable.

## Fuera de alcance

- Cambiar `CORS_ALLOWED_ORIGINS` de `*` a una lista explícita de orígenes en producción. FIN-40 (fuera de alcance del epic FIN-13).
- Activar `server.forward-headers-strategy: framework` para reescribir el esquema de la petición desde `X-Forwarded-Proto`. Descartado al proponer: `IpDelCliente` lee `X-Forwarded-For` directamente y el transformador de cabeceras reenviadas alteraría ese comportamiento; el criterio acota el cambio a `SecurityConfig.comun()`.

## Impact

- Código de producción: `SecurityConfig`, `src/main/resources/application.yaml`.
- Documentación: `docs/arquitectura.md` (comentario sobre `sslMode`).
- Tests: `SecurityConfigTest`, `JwtSecurityIT`, `CloudRunConfigTest`.
- Despliegue: en Cloud Run, si la variable `DB_SSL_MODE` no está fijada, el driver R2DBC pasará a validar la cadena de certificados y el hostname de Neon con el truststore de la imagen distroless.
