# Proposal

## Why

FIN-199 pertenece a FIN-74 (Calidad y mantenimiento). Al incorporar BlockHound en FIN-185, la suite en Linux detectó que `LoggingFilter` podía bloquear el event loop de Netty con una lectura de `/dev/urandom` al generar el `requestId`. La excepción temporal de FIN-185 permite esa llamada en la suite.

## What Changes

- Generar un identificador distinto por petición, en formato UUID v4 y sin operaciones bloqueantes en el event loop.
- Verificar que los logs en `boundedElastic` lleven el mismo `requestId` que la petición.
- Retirar la excepción de `LoggingFilter.filter` en BlockHound y comprobar la suite en Linux con `docker build`, además de Gradle y Bruno.

Aplica la decisión de FIN-74 del 13-10-2026 sobre registrar los bugs en la épica del trabajo donde aparecieron. El cambio sigue la revisión de la propuesta antes de implementar, acordada el 14-10-2026.

## Capabilities

### New Capabilities

- `trazabilidad` establece cómo se identifica cada petición y cómo se correlaciona con sus logs tras un salto de hilo.

### Modified Capabilities

## Impact

El cambio afecta a `LoggingFilter`, sus tests y la lista de excepciones de BlockHound. Se conserva el contrato del API.

## Fuera de alcance

Nada.
