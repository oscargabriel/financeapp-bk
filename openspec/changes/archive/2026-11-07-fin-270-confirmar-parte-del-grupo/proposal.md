# Proposal

Origen: FIN-270, del epic FIN-11 (Asistente y Telegram). Depende de FIN-269 (el grupo recordado y el
intent `UPDATE_TRANSACTIONS`), en `Por revisar`.

## Why

Desde FIN-269 el asistente recuerda el grupo que registró y corrige sus pendientes por número, pero el
grupo solo se confirma o se descarta entero, con los botones o desde la web. El usuario quiere decir en el
chat «confirma el 1 y el 3» o «descarta el 2» y dejar el resto pendiente para revisarlo después. El core
ya aprueba y rechaza pendientes sueltos (`POST /api/transactions/pending/approve` y `/pending/reject`);
falta que el asistente lo haga por número sobre el grupo recordado.

## What Changes

- Dos funciones nuevas del modelo, `confirmar_movimientos` y `descartar_movimientos`, con `numeros` y
  `excepto` (listas de números del registro). Sin `numeros` actúan sobre todo lo que sigue pendiente,
  menos lo de `excepto`: «guarda todos menos el 2». Como `corregir_movimiento`, solo se ofrecen con un
  grupo recordado y en un mensaje sin imágenes ni audio.
- Un mensaje puede corregir, descartar y confirmar a la vez («el 2 en Mercado y confirma todos»): se
  corrige primero, después se descarta y al final se confirma, y la respuesta es una sola.
- La respuesta es `UPDATE_TRANSACTIONS`, como la corrección: `group.transactions` trae lo que sigue
  pendiente y `message` dice qué se corrigió, qué se descartó, qué se guardó, qué no se pudo guardar y por
  qué, y qué sigue pendiente.
- Confirmar no es todo o nada, como `pending/approve`: lo que no se puede aprobar (cuenta desactivada,
  saldo insuficiente, categoría borrada, tarjeta sin días para las cuotas) sigue pendiente y los demás se
  guardan. Un pendiente con cuotas se confirma como compra en cuotas (FIN-266). Corregir y descartar sí
  son todo o nada.
- Si ya no queda nada pendiente, `group.transactions` es `[]`, el grupo se olvida y el bot responde solo
  con el `message`, sin botones. Los botones del mensaje del registro siguen actuando sobre lo que quede.
- Textos nuevos en `messages.properties` y `messages_en.properties`.
- `docs/api/asistente.md`, `docs/api/telegram.md`, la colección `bruno/` y
  `docs/verificaciones-manuales.md` (los casos contra Gemini).

Decisiones del epic FIN-11 que aplica:

- «Del grupo que registró el asistente se puede confirmar o descartar una parte desde el chat, por número
  («confirma el 1 y el 3», «descarta el 2»); lo demás sigue pendiente en el grupo, y los botones Confirmar
  y Descartar actúan sobre lo que quede» (06-11-2026).
- «Después de registrar, el asistente recuerda el grupo […] Cada respuesta devuelve lo que sigue
  pendiente, con los botones, y los números son los de la lista del registro y no cambian. El grupo se
  olvida cuando ya no tiene pendientes […]» (06-11-2026).
- «Un gasto pendiente en tarjeta de crédito guarda su número de cuotas […] Al confirmarlo, en el chat o en
  Pendientes de la web, queda como compra en cuotas» (06-11-2026).

## Fuera de alcance

- Botones por movimiento en Telegram: se confirma por número, con texto o voz (epic, 06-11-2026).
- Confirmar o descartar con una foto o un audio: como la corrección, el grupo solo llega con texto.
- Que el chat web muestre la lista: es FIN-271, del front.
- Confirmar o descartar pendientes que no son del último grupo del canal: se hace en Pendientes de la web.

## Capabilities

### New Capabilities

Ninguna.

### Modified Capabilities

- `asistente`: confirmar y descartar por número pendientes del grupo recordado, juntos o con una
  corrección; lo que no se puede confirmar sigue pendiente; el grupo se olvida al quedar vacío.
- `telegram`: la respuesta de una corrección vale también para confirmar o descartar, y sin pendientes
  sale sin botones.

## Impact

- `ia`: `AssistantDecision` (la decisión de corregir pasa a llevar también confirmar y descartar),
  `FuncionesDelAsistente`, `GeminiAssistantAdapter`, `funciones.json`, `grupo-recordado.txt`,
  `instrucciones.txt`, `AssistantUseCase`; el puerto `PendingCorrectionPort` pasa a `GroupChangesPort`, con
  modelos nuevos para los cambios y su resultado.
- `puente`: `CorreccionDelAsistenteAdapter` pasa a `CambiosDelGrupoAdapter` y llama también
  `PendingApprovalPort.rejectBatch` y `approveBatch` del core, sin cambiar el core.
- `telegram`: sin cambios de código; solo tests y contrato.
- API: `POST /api/assistant/messages` no cambia de forma; `UPDATE_TRANSACTIONS` cubre también confirmar y
  descartar. Sin cambios de base de datos.
