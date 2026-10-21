# Proposal

FIN-114, del epic FIN-11 (Asistente y Telegram).

## Why

FIN-113 dejó el máximo de imágenes por mensaje en una propiedad del servicio, y el resto de los
límites del chat web (un audio, 5 MB por archivo, 10 MB entre todos, 1000 caracteres, los tipos
admitidos) como constantes del back. El front (FIN-117) no tiene cómo conocerlos: si los copia, se
separan en cuanto el servicio cambie `ASISTENTE_MAX_IMAGENES`, y ofrece adjuntar lo que el API
rechaza con 400.

Aplica la decisión del epic del 16-10-2026: «Un mensaje puede llevar texto, una nota de voz y hasta N
imágenes juntos. N va en los properties del back, 3 por defecto, para ajustarlo tras probar. El back
publica sus límites y el front los lee de ahí». Y la del mismo día sobre el audio del navegador
(`audio/webm`, `audio/mp4`), que entra en la lista de tipos publicada.

## What Changes

- Endpoint nuevo `GET /api/assistant/limits`, con Bearer, que responde los límites de un mensaje del
  chat web: máximo de imágenes, máximo de audios, tamaño máximo por archivo y entre todos, largo
  máximo del texto, y los `Content-Type` de imagen y de audio admitidos.
- Los valores salen de lo mismo que lee la validación de `POST /api/assistant/messages`: cambiar
  `ASISTENTE_MAX_IMAGENES` cambia a la vez lo que se publica y lo que se rechaza. El máximo de un
  audio, que hoy es un `1` escrito en el lector multipart, pasa a una constante que comparten los dos.
- `docs/api/asistente.md` describe el endpoint y `docs/api/contrato-api.md` suma su fila.
- `bruno/assistant/` suma los requests del endpoint (los valores, sin token y con Basic), y
  `bruno-personal/asistente/` el suyo.

## Capabilities

### New Capabilities

Ninguna.

### Modified Capabilities

- `asistente`: requisito nuevo de los límites publicados, con su autenticación.

## Fuera de alcance

- Que el front lea los límites y reduzca las imágenes (FIN-117 y la decisión del 16-10-2026 sobre el
  proxy de Vercel): es del otro repo.
- Límites del bot de Telegram: manda un archivo por mensaje y no usa este endpoint.
- Que `max-imagenes` deje de ser solo del canal web, o que los demás topes se vuelvan configurables:
  el epic solo pide configurar N.
- Video (fuera de alcance del epic, 13-10-2026).

## Impact

- Código: `ia/infrastructure/adapter/in/web/AssistantController` (endpoint nuevo), un DTO de
  respuesta nuevo en su `dto/`, `ia/domain/model/AssistantMessage` (constante del máximo de audios) y
  `LectorDeMensajeMultipart` (la usa).
- API: un `GET` nuevo, sin cambios en los existentes.
- Sin cambios de base de datos ni de configuración: la propiedad `asistente.max-imagenes` ya existe.
