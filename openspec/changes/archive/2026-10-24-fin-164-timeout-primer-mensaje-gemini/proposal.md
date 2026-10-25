# Proposal

Origen: FIN-164 (Error), del epic FIN-11 «Asistente y Telegram». Apareció en FIN-145 (20-10-2026) y
FIN-160 (23-10-2026), al verificar contra Gemini real (`gemini-3.1-flash-lite`) con
`dev@financeapp.local`: el primer intento de «Gaste 20mil en la sex Shop con visa gold» tras levantar
la app respondió 502 `EXTERNAL_SERVICE_ERROR` a los 20 s, y el segundo tardó 0,9 s y 13,2 s.

## Why

La tarea pedía saber primero si la demora era del primer llamado de la app o de Gemini. Las
mediciones del 24-10-2026 (detalle en `design.md`, *Mediciones*) dicen que **no es el primer
llamado**: el arranque en frío del cliente suma unos 2,3 s fijos. La causa es la capacidad de
`gemini-3.1-flash-lite`, el modelo del perfil local. Con el mismo mensaje y la app caliente, 14 de 41
envíos recibieron 503 y 4 tardaron entre 33 y 39 s. `gemini-3.5-flash-lite`, el del servicio,
respondió 30 de 30 (18 de texto, 12 con imagen) entre 0,76 y 10,5 s, en la misma ventana. Que fallara
justo el primer mensaje en FIN-145 y FIN-160 fue coincidencia.

Hoy un 503 o una cola larga de Gemini se traducen directo en un 502 al usuario. Un segundo intento
respondió casi siempre en pocos segundos, en las mediciones y en las corridas de FIN-113 y FIN-137.

## What Changes

- El adapter de Gemini reintenta **una vez** cuando Gemini responde 5xx, cuando la conexión falla o
  cuando un intento pasa de un tope por intento (`GEMINI_TIMEOUT_INTENTO`, 15 s por defecto). No
  reintenta un 4xx ni una respuesta que no se puede interpretar.
- `GEMINI_TIMEOUT` sigue siendo el tope de toda la llamada, reintento incluido, así que el peor caso
  que ve un cliente no cambia. Su default pasa de 20 s a 30 s, el valor que el servicio ya tiene
  desde FIN-134, para que el local se comporte igual que el servicio.
- Si los dos intentos fallan o se acaba el tope total, la respuesta sigue siendo el 502
  `EXTERNAL_SERVICE_ERROR` de hoy, sin crear nada. La conversación pendiente sigue disponible.
- El perfil local pasa a `gemini-3.5-flash-lite`, el mismo modelo del servicio (decisión del usuario
  del 24-10-2026, al tomar esta tarea). Revierte lo de FA-100 (10-10-2026), que dejaba el local en
  `gemini-3.1-flash-lite`. `application-local.yaml` y `application-prod.yaml` no se versionan: se
  cambian en la máquina, y `AGENTS.md` y `docs/despliegue.md` lo registran.
- La corrida contra Gemini real queda en `docs/verificaciones-manuales.md`.

Decisiones del epic FIN-11 que aplica: ninguna lo restringe. El reintento no cambia lo que el
asistente entiende ni lo que registra. La regla «la conversación se olvida al registrar, al
responder una consulta, al vencer…» (17-10-2026) se respeta: un 502 no la olvida, como hoy.

## Capabilities

### New Capabilities

Ninguna.

### Modified Capabilities

- `asistente`: *Falla del modelo* gana el reintento y el tope total. Un requisito nuevo,
  *Tiempos del modelo configurables*, fija los dos topes y sus defaults.

## Impact

- `ia/infrastructure/adapter/out/assistant/GeminiAssistantAdapter.java`: el reintento y el tope
  por intento, y su test.
- `src/main/resources/application.yaml` y `src/test/resources/application.yaml`: la propiedad
  `asistente.gemini.timeout-intento` y el default nuevo de `timeout`. `CloudRunConfigTest` comprueba
  los dos defaults.
- `docs/api/asistente.md`: el 502 ya trae un reintento hecho por el back, con su tope total.
- `docs/despliegue.md`, `AGENTS.md` y `docs/verificaciones-manuales.md`.
- Sin cambios de API, de esquema ni de `bruno/`: el stub no pasa por el adapter de Gemini.
- Costo: un mensaje que se reintenta paga los tokens dos veces (unos 2.500 de entrada y 70 de
  salida por intento de texto).

## Fuera de alcance

- Precalentar la conexión a Gemini al arrancar. El arranque en frío suma unos 2,3 s y no causa el
  502. Además, la imagen entrena el caché AOT arrancando la app sin red (FIN-20).
- Reintentar un 429: es cuota, y un segundo intento inmediato no lo arregla.
- Cambiar el modelo del servicio: ya es `gemini-3.5-flash-lite`.
- Las mismas defensas para el bot de Telegram en su propio cliente, o para ExchangeRate-API y
  Google: no se observó el problema ahí.
