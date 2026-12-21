# Proposal

Origen: **FIN-319** (`[BK] Acotar CupoDeMensajes, límites del asistente en ia/ y blindar systemInstruction de Gemini`), parte del epic **FIN-11** (Asistente y Telegram).

## Why

La auditoría de seguridad y rendimiento del backend detectó cuatro brechas en el asistente (`ia/`) y su puente con Telegram:
1. `CupoDeMensajes` usa un `LinkedHashMap` sin tope de entradas protegido por un `synchronized` global sobre los hilos de Reactor.
2. Telegram permite pasar mensajes de texto o pies de hasta 4096 caracteres al asistente, eludiendo el límite de 1000 caracteres del chat web.
3. `GeminiAssistantAdapter` no fija `maxOutputTokens`, no sanea saltos de línea en `lista()` ni en `pendiente.aclaracion()` y sustituye marcadores de `systemInstruction` con `.replace()` secuenciales (permitiendo re-expansión si un nombre contiene `{categorias}` u otro marcador).
4. `AssistantUseCase` no acota la cantidad de `crear_movimiento` por turno ni el rango de fechas y filas de `consultarMovimientos()`.

Este cambio aplica las decisiones de `FIN-11`:
- Límites del asistente (`ia/`): texto de Telegram acotado a 1000 caracteres igual que la web (si los supera, el bot responde que es demasiado largo sin llamar a Gemini ni truncar), máximo 25 movimientos por turno, `consultarMovimientos` acotado a 1 año y 500 filas (avisando al modelo si se truncó), y `maxOutputTokens` en 8192 o `thinkingBudget` si el modelo usa thinking para no cortar llamadas a funciones (15-12-2026).
- Cupo de mensajes en memoria por usuario de 10 por minuto y 200 en 24 horas sumando web y Telegram (10-11-2026).

## What Changes

- **`CupoDeMensajes` y `CupoDeMensajesProperties`**: sustituir el `LinkedHashMap` con `synchronized` global por un `ConcurrentHashMap` acotado por `asistente.cupo-max-entradas` (por defecto 10 000) y reloj monótono con `AtomicReference<Instant>`, sin bloqueo global sobre el event loop.
- **Límite de 1000 caracteres en Telegram y `AssistantMessage`**: rechazar en `AtenderUpdateUseCase` (antes de descargar adjuntos o llamar al asistente) y en `AsistenteDelBotAdapter` / `AssistantMessage` todo texto o pie que supere 1000 caracteres, respondiendo en el idioma del usuario (`es`/`en`) sin truncar ni llamar a Gemini. Actualizar `docs/api/telegram.md` y la colección Bruno.
- **Blindaje y `maxOutputTokens` en `GeminiAssistantAdapter`**: incluir `generationConfig.maxOutputTokens = 8192` en la petición a Gemini, aplicar `enUnaLinea()` a cada elemento de `lista()` y a `pendiente.aclaracion()`, y reemplazar marcadores de `instrucciones.txt` y `aclaracion-pendiente.txt` en una sola pasada con `Matcher.replaceAll` y `Matcher.quoteReplacement`.
- **Límites en `AssistantUseCase` y `AsistenteReporteR2dbcAdapter`**: rechazar con aclaración (sin crear movimientos ni guardar conversación pendiente) cualquier turno con más de 25 `crear_movimiento`; acotar `consultarMovimientos()` a un rango máximo de 1 año y a 500 filas (`LIMIT 501` en SQL para detectar truncamiento sin `COUNT(*)`), avisando en el resumen cuando el resultado se truncó.

## Capabilities

### New Capabilities
<!-- Ninguna -->

### Modified Capabilities
- `asistente`: acotar el mapa de `CupoDeMensajes` sin `synchronized` global, fijar `maxOutputTokens` en 8192 y blindar la construcción de `systemInstruction` en `GeminiAssistantAdapter`, limitar a 25 los `crear_movimiento` por turno y acotar `consultarMovimientos` a 1 año y 500 filas avisando si el resultado se truncó.
- `telegram`: rechazar mensajes de texto o pies de adjunto que superen 1000 caracteres en un chat vinculado, respondiendo un texto fijo en el idioma del usuario (`es`/`en`) sin descargar el archivo ni llamar a Gemini.

## Fuera de alcance

- Rate limit en memoria para chats no vinculados, validación de `file_id` nulo y purga desacoplada en Telegram. FIN-320.
- Video y álbumes de varias fotos en Telegram. Fuera de alcance del epic FIN-11.
- Agregar campos nuevos al JSON de `report` en `POST /api/assistant/messages` para señalar truncamiento. Descartado al proponer: el contrato de FIN-319 solo modifica `docs/api/telegram.md` y el asistente mantiene el esquema de `report` comunicando el truncamiento en `message`.

## Impact

- Código: `ia/` (`CupoDeMensajes`, `CupoDeMensajesProperties`, `AssistantMessage`, `AssistantUseCase`, `ReportQueryPort`, `AsistenteReporteR2dbcAdapter`, `GeminiAssistantAdapter`), `puente/` (`AsistenteDelBotAdapter`), `telegram/` (`MensajeDeTelegram`, `RespuestaDelAsistente`, `AtenderUpdateUseCase`, `TextosDelBot`).
- Recursos y configuración: `application.yaml`, `src/test/resources/application.yaml`, `messages.properties`, `messages_en.properties`.
- Contrato y pruebas: `docs/api/telegram.md`, `bruno/telegram/` (y réplica en `bruno-personal/telegram/`), tests unitarios y de integración.
