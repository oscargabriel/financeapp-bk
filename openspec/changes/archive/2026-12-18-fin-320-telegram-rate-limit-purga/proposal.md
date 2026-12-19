# Proposal

Origen: **FIN-320** (epic **FIN-11**, *Asistente y Telegram*).

## Why

El webhook de Telegram tiene tres brechas de disponibilidad y robustez detectadas en la auditoría
del 15-12-2026: los chats no vinculados no tienen límite de tasa y pueden inundar la base de datos
y la Bot API; un update malformado con `file_id` nulo o en blanco provoca un `NullPointerException`
al descargar el archivo o al procesar una foto nula; y `TelegramUpdateR2dbcAdapter.primeraVez()`
ejecuta un `DELETE ... interval '2 days'` síncrono en cada update entrante en lugar de purgar de
forma periódica o muestreada.

## What Changes

- Aplicar en `AtenderUpdateUseCase` un rate limit en memoria de 5 mensajes por minuto por `chatId`
  (en un mapa acotado a 1000 entradas) solo para chats no vinculados, antes de consultar la base de
  datos o responder; al superar el límite el webhook responde 200 sin contestar.
- Filtrar `fileId != null && !fileId.isBlank()` (y elementos nulos en `photo`) en
  `TelegramUpdateRequest.archivo()` para que no lance `NullPointerException` ni construya un
  `ArchivoDeTelegram` sin `fileId` válido.
- Desacoplar la purga de filas vencidas (`received_at < now() - interval '2 days'`) en
  `TelegramUpdateR2dbcAdapter.primeraVez()` para que deje de ejecutar `DELETE` en cada update y la
  corra solo de forma muestreada por ventana de tiempo (como mucho una vez por hora).

### Decisiones del epic aplicadas

- **FIN-11 (15-12-2026):** Los chats no vinculados en Telegram llevan rate limit en memoria de 5
  mensajes por minuto por `chatId` (mapa acotado a 1000 entradas) antes de consultar BD o responder,
  bajo el supuesto de una sola instancia de `FIN-13`.

## Capabilities

### New Capabilities

(ninguna)

### Modified Capabilities

- `telegram`: añade el requisito de límite de tasa en memoria para chats no vinculados (5 mensajes
  por minuto por `chatId`, mapa acotado a 1000 entradas, respuesta 200 silenciosa sin consultar BD
  ni responder) y el requisito de ignorar archivos con `file_id` nulo o en blanco sin fallar.

## Fuera de alcance

- Límite distribuido (Redis o tabla en BD) para múltiples instancias del bot. Descartado al
  proponer: la decisión de FIN-11 del 15-12-2026 fija el límite en memoria bajo el supuesto de una
  sola instancia de FIN-13.
- Cambiar el cupo de mensajes del asistente para chats vinculados (`CupoDeMensajes` de `ia/`).
  Cubierto por FIN-319.

## Impact

- Módulo `telegram`: `AtenderUpdateUseCase`, nuevo componente `CupoDeChatsNoVinculados`,
  `TelegramUpdateRequest`, `TelegramUpdateR2dbcAdapter`.
- Tests del módulo `telegram`: `CupoDeChatsNoVinculadosTest` (nuevo), `AtenderUpdateUseCaseTest`,
  `TelegramUpdateRequestTest`, `TelegramUpdateR2dbcAdapterTest` (nuevo), `TelegramWebhookIT`.
- Colección Bruno: ajuste de `chat.id` en dos requests sin vincular de `bruno/telegram/` que
  compartían el chat `777001` antes de la vinculación de Ana (superando 5 mensajes/min en un mismo
  minuto durante `bru run`).
- Sin cambios de esquema SQL ni de contrato HTTP público.
