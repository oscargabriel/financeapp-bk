---
trigger: model_decision
description: "Configuración y arranque. Leer antes de leer o editar: src/main/resources/**, src/main/java/**/infrastructure/config/**, src/main/java/**/application/config/**, src/main/java/**/adapter/out/security/**."
---
<!-- Espejo de .claude/rules/configuracion.md: al editar la regla en el repo, actualiza también esta copia en el mismo commit (sync.ps1 estado marca si difieren). -->

# Configuración y arranque

Detalle y porqué: [docs/arquitectura.md](../../docs/arquitectura.md#configuración).

- **`application.yaml` es la configuración de Cloud Run**: la imagen solo lleva ese archivo y lo que
  el servicio necesite va ahí. `application-local.yaml` sobrescribe lo de desarrollo.
  `application-prod.yaml` no se versiona, **Cloud Run nunca lo lee** y es una copia del local con la
  conexión R2DBC a Neon; una clave nueva del local se copia también ahí.
- El pool está dimensionado para Neon: si sube el máximo de instancias, se rehace la cuenta de
  [Escalado](../../docs/despliegue.md#escalado), y se revisa el límite de intentos del login, que cuenta
  por instancia y en memoria.
- Los secretos y `CORS_ALLOWED_ORIGINS` se leen **sin default** y la app no arranca sin ellos. Un
  placeholder nuevo sin default se agrega también como `-D` al `RUN` de entrenamiento de
  `deployment/Dockerfile`, o el `docker build` falla. `R2dbcCredentialsCheck` hace fallar en el acto a
  `DB_USERNAME` y `DB_PASSWORD`: no lo borres por parecer vacío. `JWT_SECRET` mide 32 bytes o más y
  `TELEGRAM_WEBHOOK_SECRET`, 32 a 256 de `A-Za-z0-9_-`. `BASIC_USERNAME` y `BASIC_PASSWORD` no
  pueden quedar en blanco: la app no arranca; en `prod`, `BASIC_PASSWORD` exige además al menos 32 bytes en UTF-8.
- **El esquema `finance` lo fija `R2dbcSearchPathConfig`, no la URL**, y su customizer **reemplaza el
  mapa de opciones completo**: otra opción de arranque de Postgres va ahí, o se pierde
  ([por qué](../../docs/database/modelo-datos.md#configuración-de-la-aplicación)).
- `spring.profiles.active` es `${SPRING_PROFILES_ACTIVE}` **sin default**: en local se define
  `SPRING_PROFILES_ACTIVE=local`; la imagen trae `prod`. `CloudRunConfigTest` lo comprueba.
- `DatabaseStartupCheck` está apagado en la suite: al tocarlo, o tocar `PostgresHealthCheckAdapter` o
  `startup.db-check.*`, se corre [docs/verificaciones-manuales.md](../../docs/verificaciones-manuales.md).
- Se inyecta el `Clock` (`ClockConfig`) en vez de llamar a `YearMonth.now()`, y se prefiere `@Value`
  sobre inyectar `Environment`.
- **Tres cadenas y ninguna ruta pública**: Basic en `@Order(0)` (`/auth/*` y `/status`), el secreto
  del webhook de Telegram en `@Order(1)` y JWT en `@Order(2)`, última. CSRF, CORS y `formLogin` salen
  de `comun(...)`; las reglas van **sin** `/api` ([Seguridad](../../docs/arquitectura.md#seguridad)). Al
  tocarlas se prueba que las otras credenciales **no** sirvan: `JwtSecurityIT` y `TelegramWebhookIT`
  avisan si un matcher se corre.
- **BCrypt es solo para las contraseñas de los usuarios y siempre por `PasswordHasherPort`**, que es
  reactivo y lo saca del event loop: nadie inyecta el `PasswordEncoder` fuera de su adapter. La
  credencial Basic y el secreto de Telegram se comparan en tiempo constante
  (`AutenticacionBasic`, `AutenticacionDelWebhook`), sin `UserDetailsService`.
- **La clave de firma vive solo en `JwtConfig`**; `JwtTokenIssuerAdapter` recibe ese mismo bean. El
  decoder consulta la base en cada request Bearer (claims `sv` y `sid`, y `SesionDelTokenPort`),
  así que los slices que importan `JwtConfig` y los `*IT` que firman con `TokenMother` importan
  `SesionSiempreAbierta`.
- `application-local.yaml` no se versiona ni tiene archivo de ejemplo: sus claves están en
  [Configuración local](../../docs/arquitectura.md#configuración-local), y **esa lista se actualiza** al
  agregar una.
