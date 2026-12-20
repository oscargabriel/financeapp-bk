# Proposal

Origen: issue **FIN-323** del epic **FIN-74** (*Calidad y mantenimiento*), salido del lote de auditoría de seguridad y mejoras del 15-12-2026.

## Why

La infraestructura transversal de trazabilidad y manejo de errores en `compartido/` acumula cuatro riesgos de higiene y seguridad: `ReactorMdcHook` vuelca cualquier clave `String` del Reactor Context al MDC reservando un `HashMap` por cada señal; `LoggingFilter` duplica la escritura y limpieza de `MDC` fuera del hook; `UnauthenticatedEntryPoint` deja sin proteger `objectMapper.writeValueAsString`; y los logs de `WebConfig.requestLogger()` y `WebExceptionHandler` exponen query params completos o escriben texto derivado de entrada externa sin sanear saltos de línea (`\r`, `\n`), abriendo la puerta a filtración de datos sensibles e inyección de líneas de log.

## What Changes

- Restringir `ReactorMdcHook` para que solo propague la clave `"requestId"` del Reactor Context al MDC, sin crear un `HashMap` por señal ni copiar otras claves.
- Eliminar `MDC.put` y `.doFinally(MDC.remove)` redundantes en `LoggingFilter`, dejando la propagación del `requestId` exclusivamente en el Reactor Context y `ReactorMdcHook`.
- Registrar el log de entrada en `WebConfig.requestLogger()` dentro de una señal `onNext` (`Mono.just(path).doOnNext(...).flatMap(p -> chain.filter(exchange))`) y usar `getPath().value()` en lugar de `getURI()`, omitiendo los query params tanto en el log de entrada como en el de salida y conservando `requestId` en el MDC.
- Proteger `objectMapper.writeValueAsString(...)` en `UnauthenticatedEntryPoint` con `onErrorResume`, registrando el error y devolviendo un cuerpo JSON estático de respaldo con status 401 y cabecera `WWW-Authenticate`.
- Sanear `\r` y `\n` en los logs de `WebExceptionHandler` cuyos argumentos derivan de entrada externa (`ServerWebInputException`, `NumberFormatException`, `ResponseStatusException`, `IllegalArgumentException` sin clave conocida y excepciones no manejadas).

## Capabilities

### New Capabilities

(Ninguna)

### Modified Capabilities

- `trazabilidad`: restringe la propagación al MDC a `"requestId"`, omite query params en los logs de petición/respuesta de `WebConfig` y sanea `\r`/`\n` en los logs de error derivados de entrada externa en `WebExceptionHandler`.
- `errores`: añade degradación controlada con `onErrorResume` en `UnauthenticatedEntryPoint` cuando falla la serialización del cuerpo 401.

## Impact

- Código de producción en `compartido/`: `ReactorMdcHook`, `LoggingFilter`, `WebConfig`, `UnauthenticatedEntryPoint` y `WebExceptionHandler`.
- Tests unitarios en `compartido/`: `LoggingFilterTest`, `WebExceptionHandlerTest`, y nuevos `ReactorMdcHookTest`, `WebConfigTest` y `UnauthenticatedEntryPointTest`.
- Sin cambios en base de datos, contrato HTTP público, dependencias de Gradle ni colecciones Bruno.
- Decisiones del epic FIN-74 aplicadas: ninguna decisión específica restringe la implementación; se respeta el `## Fuera de alcance` del epic y la regla de no agregar historia a `AGENTS.md` (14-10-2026).

## Fuera de alcance

- Saneamiento de logs en otros módulos (`core/`, `ia/`, `telegram/`, `reportes/`) o en `UnauthenticatedEntryPoint` para `denegada.getMessage()`. Descartado al proponer: el alcance de FIN-323 acota el saneamiento de `\r`/`\n` a `WebExceptionHandler` y el resto de mensajes no derivan de entrada libre sin acotar o no forman parte de este issue.
- Migración global a `io.micrometer:context-propagation` con `Hooks.enableAutomaticContextPropagation()`. Descartado al proponer: la librería no está declarada en `build.gradle` y una allowlist explícita en `ReactorMdcHook` resuelve el problema sin nuevas dependencias ni cambios globales en la JVM.
