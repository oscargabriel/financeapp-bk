# Proposal

## Why

FIN-293, del epic FIN-11, nace de la revisión de seguridad y rendimiento del 10-11-2026. Hoy un usuario puede agotar la cuota por minuto del modelo o generar un coste sostenido alternando entre el chat web y Telegram.

## What Changes

- Aplicar la decisión de FIN-11 del 10-11-2026. Cada usuario tiene dos topes configurables por instancia, de 10 mensajes en el último minuto y 200 en las últimas 24 horas. Ambos canales consumen el mismo cupo.
- Rechazar un mensaje válido que exceda algún tope antes de invocar al modelo. En la web se devuelve el 429 de FIN-291 con el campo `data` y la espera en `Retry-After`. En Telegram el bot comunica la espera en el idioma del usuario y el webhook responde 200.
- Mantener fuera del conteo las entradas rechazadas por validación y conservar el contrato de `GET /api/assistant/limits`.

## Capabilities

### New Capabilities

### Modified Capabilities

- `asistente` incorpora el cupo compartido, las ventanas móviles y la respuesta cuando se agota.
- `telegram` incorpora el aviso de reintento para el chat vinculado.

## Impact

Afecta al procesamiento común de mensajes, los textos en español e inglés, la configuración de la app, el contrato de ambos recursos y sus pruebas JUnit y Bruno. La verificación incluye el build con cobertura y la colección completa contra la app local.

## Fuera de alcance

- El mensaje específico que el frontend muestra al recibir el 429. FIN-295.
