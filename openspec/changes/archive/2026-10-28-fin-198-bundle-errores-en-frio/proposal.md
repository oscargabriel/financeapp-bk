# Proposal

Origen: FIN-198, del epic FIN-74 (Calidad y mantenimiento). Salió de FIN-185, al instalar BlockHound en
la suite.

## Why

La primera respuesta de error de cada JVM en cada idioma carga `messages*.properties` del disco
(`ResourceBundleMessageSource.loadBundle` → `Properties.load`) en el hilo de Netty que atiende la
petición. En la suite es el 500 por `BlockingOperationError` que vio
`JwtSecurityIT.devuelve401ConUnTokenDeOtroEmisor`, tapado hoy por una excepción en
`BloqueosPermitidos`; en Cloud Run pasa en la primera respuesta de error de cada instancia.
`UnauthenticatedEntryPoint`, `WebExceptionHandler` y los demás usuarios de `TextoDeErrorPort` llegan
todos por `TextoDeErrorMessageSourceAdapter`.

## What Changes

- `TextoDeErrorMessageSourceAdapter` precarga los bundles de español e inglés al crearse el bean,
  antes de que Netty atienda peticiones.
- El adapter reduce el idioma pedido a `es` o `en` antes de resolver: un `es-CO`, un `en-GB` o un
  `fr` ya no abren un bundle nuevo (y una lectura nueva del disco) por cada variante. Los textos no
  cambian: hoy esas variantes ya caen en `messages.properties` o `messages_en.properties`.
- `BloqueosPermitidos` deja de permitir `ResourceBundleMessageSource.loadBundle`; la suite pasa con
  BlockHound activo.
- `TextosReales.puerto()` (soporte de tests) precarga igual que el bean.

Ningún cliente ve un cambio: mismo texto, mismo código y mismo status. Por eso el change lleva
`skip_specs: true`.

Decisiones del epic que aplica: «`AGENTS.md` guarda reglas, no historia» (14-10-2026): el porqué va
en `design.md` y `AGENTS.md` no cambia.

## Fuera de alcance

- La interpolación de Bean Validation (`ValidationMessages`) y cualquier otra carga perezosa que la
  suite no haya detectado: si BlockHound la encuentra, va a una tarea nueva.
- `LoggingFilter` y su `UUID.randomUUID`: es FIN-199.
- Configurar `spring.messages.cache-duration`: hoy no está puesto y el bundle queda en caché para
  siempre (ver *Risks* en `design.md`).

## Capabilities

### New Capabilities

Ninguna.

### Modified Capabilities

Ninguna: el comportamiento visible no cambia (`skip_specs: true`).

## Impact

- `compartido/infrastructure/adapter/out/TextoDeErrorMessageSourceAdapter.java`
- `src/test/.../compartido/support/BloqueosPermitidos.java` y `TextosReales.java`
- `src/test/.../compartido/infrastructure/adapter/out/TextoDeErrorMessageSourceAdapterTest.java`
- Sin cambios en el API, la base, `bruno/` ni la configuración.
