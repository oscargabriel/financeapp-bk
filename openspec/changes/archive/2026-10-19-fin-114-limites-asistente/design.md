# Design

## Context

Hoy cada límite del multipart vive en un sitio distinto:

| Límite | Dónde |
|---|---|
| N imágenes | `asistente.max-imagenes` (`ASISTENTE_MAX_IMAGENES`, 3), inyectado en `AssistantController` y pasado a `LectorDeMensajeMultipart.leer` |
| Un audio | Un `1` literal en el lector: `audios > 1` y `maxImagenes + 1` partes |
| 5 MB por archivo | `AssistantFile.TOPE_BYTES` |
| 10 MB entre todos | `AssistantMessage.TOPE_TOTAL_BYTES` |
| 1000 caracteres | `AssistantMessageRequest.TOPE` |
| Tipos | `AssistantFileType`, con `mime()` y `esAudio()` |

El criterio del issue pide que lo publicado y lo validado salgan de lo mismo.

## Goals / Non-Goals

**Goals:** un solo origen por límite, compartido por la validación y la respuesta.

**Non-Goals:** volver configurable algo más que N; mover la lectura de `max-imagenes` fuera del
controlador.

## Decisions

### 1. `GET /api/assistant/limits` en `AssistantController`, sin puerto

El endpoint lee la propiedad que el controlador ya tiene (`maxImagenes`) y constantes del dominio;
no hay persistencia ni regla que orquestar. Es el caso de la excepción de `AGENTS.md` para
`GET /api/catalogs/account-types`, que lee un enum sin puerto ni caso de uso, aunque aquí además lee
una propiedad.

Descartado:
- **Una operación `limites()` en `AssistantPort`** con su implementación en `AssistantUseCase`: el
  caso de uso tendría que recibir `max-imagenes`, que hoy es solo del canal web y lo usa el
  controlador para leer el multipart. Habría dos lecturas de la propiedad, o habría que mover la del
  controlador, y eso toca la validación de FIN-113 sin ganar nada.
- **Un controlador aparte** (`AssistantLimitsController`): repetiría el `@Value` y la comprobación de
  `>= 1`, y podrían separarse. En el mismo controlador, el `maxImagenes` que se publica es el mismo
  campo que se pasa al lector.

Ruta en inglés como el resto (`/assistant/messages`), bajo el mismo recurso. Como cualquier ruta
fuera de `/auth/*`, `/status` y el webhook, la recoge la cadena JWT de `@Order(2)`: no se toca
`SecurityConfig`.

### 2. Forma de la respuesta

```json
{
  "maxImages": 3,
  "maxAudios": 1,
  "maxFileBytes": 5242880,
  "maxTotalBytes": 10485760,
  "maxTextLength": 1000,
  "imageTypes": ["image/jpeg", "image/png", "image/webp", "image/heic", "image/heif"],
  "audioTypes": ["audio/ogg", "audio/mpeg", "audio/wav", "audio/aac", "audio/flac", "audio/webm", "audio/mp4"]
}
```

Un objeto plano, en el camelCase en inglés de `AssistantMessageResponse`. Los tamaños en bytes, como
los compara la validación, para que el front compare `file.size` sin convertir. `maxTotalBytes` no
lo pide el issue, pero el API rechaza por él: sin publicarlo, el front ofrecería tres imágenes de 4
MB. Los tipos en el orden del enum, filtrados con `esAudio()`.

Descartado: una lista de `{tipo, mimes}` o un objeto por tipo de archivo (`images: {max, types}`).
Anida sin necesidad: hay solo dos tipos y los tamaños son comunes a los dos.

### 3. El máximo de audios como constante del dominio

`AssistantMessage.MAX_AUDIOS = 1`, junto a `TOPE_TOTAL_BYTES`. El lector la usa en vez del `1`
(`audios > MAX_AUDIOS`, `maxImagenes + MAX_AUDIOS` partes) y la respuesta la publica. Sin esto, el
`maxAudios` publicado sería un segundo `1` que nada ata al de la validación.

El mensaje `AUDIO_REPETIDO` y `TIPO_NO_ADMITIDO` siguen como textos fijos: armarlos desde la
constante y el enum no lo pide el issue, y sus tests comparan el texto.

## Risks / Trade-offs

- [Cambiar `MAX_AUDIOS` a más de 1 cambiaría también el mensaje que no la cita] → Queda escrito en el
  javadoc de la constante; el epic no prevé más de un audio.
- [El front cachea los límites y el servicio cambia N] → Fuera de este repo: el front los lee al
  abrir el chat (FIN-117). Si cachea de más, el 400 de la validación sigue protegiendo el API.
