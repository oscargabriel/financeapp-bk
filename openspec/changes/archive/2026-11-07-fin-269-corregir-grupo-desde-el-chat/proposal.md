# Proposal

Origen: FIN-269, del epic FIN-11 (Asistente y Telegram). Lo pidió el usuario el 06-11-2026 al probar
la foto de un recibo de Farmatodo en el bot: lo registrado solo se podía confirmar o descartar entero,
sin corregir antes la categoría o las cuotas de un movimiento.

## Why

Tras «Registré 2 movimientos…» el asistente no sabe a qué se refiere «el 1»: `assistant_conversations`
solo guarda la aclaración de un alta y se borra al registrar. Para cambiar la categoría, el monto o las
cuotas de un pendiente hay que ir a Pendientes de la web.

## What Changes

- Tras un `CREATE_TRANSACTION`, el asistente recuerda el grupo por usuario y canal (tabla nueva
  `finance.assistant_pending_groups`), con sus movimientos en el orden del registro. Se olvida cuando
  ya no tiene pendientes, con un alta nueva por ese canal o a los 10 minutos de la última respuesta sobre
  él (el registro o una corrección); una consulta no lo olvida.
- El modelo recibe los pendientes del grupo con su número y una función nueva, `corregir_movimiento`,
  para cambiar la cuenta, la categoría, el monto, la descripción, la fecha o las cuotas de uno («el 1 en
  Mercado», «el 2 por 5.000»). «a 3 cuotas» sin número aplica a todos los gastos del grupo en tarjeta de
  crédito; «el 1 a una cuota» lo devuelve a una.
- `intent` nuevo `UPDATE_TRANSACTIONS` en `POST /api/assistant/messages`: `group` con el `id` del grupo
  y en `transactions` lo que sigue pendiente, cada uno con su `number` del registro. Los números no
  cambian: lo confirmado o descartado por botón o en la web no se renumera.
- Una corrección que no se puede aplicar (un número que no está pendiente, una categoría que el usuario
  no tiene, cuotas que no caben) es `NEEDS_CLARIFICATION` con el motivo: no cambia nada, tampoco en los
  otros movimientos del mismo mensaje, y el grupo sigue recordado.
- El bot responde a `UPDATE_TRANSACTIONS` con el `message` y la lista de lo que sigue pendiente, en el
  formato del registro y con los botones Confirmar y Descartar del grupo.
- Valor nuevo de `intent` que consume el chat web (ítem 3 de `## Riesgo`): el front actual no lo conoce y
  lo adapta FIN-271. La tabla nueva entra por `update/` (ítem 1).

Decisiones del epic que aplica:

- «Después de registrar, el asistente recuerda el grupo, en el bot y en el chat web, y se le corrigen por
  número cuenta, categoría, monto, descripción, fecha y cuotas…» (06-11-2026), que reemplaza «La
  conversación se olvida al registrar» (17-10-2026) en lo que toca al grupo: la aclaración se sigue
  olvidando al registrar.
- «Las cuotas se dicen en el primer mensaje o al corregir. Sin número de movimiento aplican a todos los
  gastos del grupo en tarjeta de crédito, cada uno como su propia compra» (06-11-2026).
- «Un gasto pendiente en tarjeta de crédito guarda su número de cuotas, de 1 a 48; 1 es lo de hoy»
  (06-11-2026).
- «El asistente recuerda la aclaración que pidió hasta registrar… nunca fotos ni audio, en una tabla con
  una conversación por usuario y canal que vence a los 10 minutos» (17-10-2026): el grupo sigue la misma
  forma y el mismo plazo, y tampoco guarda nada del usuario, solo ids.
- El modelo conoce nombres, nunca ids ni saldos (FA-77): los pendientes le llegan con número y nombres.

El `## Modelo de datos` y el `## Contrato` de la tarea se aplican tal como vienen.

## Fuera de alcance

- Confirmar o descartar por número una parte del grupo («confirma el 1 y el 3»): es FIN-270.
- Botones por movimiento en Telegram (fuera de alcance del epic, 06-11-2026).
- Cambiar el tipo de un pendiente o la cuenta destino de una transferencia: el epic nombra cuenta,
  categoría, monto, descripción, fecha y cuotas.
- Juntar un recibo en una sola compra en cuotas por el total (fuera de alcance del epic).
- El chat web: numerar, mostrar las cuotas y la lista de una corrección es FIN-271.
- Olvidar el grupo al desvincular Telegram: la decisión del epic no lo pide y el grupo es del usuario,
  no del chat (ver `design.md`).

## Capabilities

### New Capabilities

Ninguna.

### Modified Capabilities

- `asistente`: el grupo recordado, la función de corregir, el `intent` `UPDATE_TRANSACTIONS` y sus
  aclaraciones; `Mensaje al asistente` nombra la función nueva entre las conocidas.
- `telegram`: el bot muestra una corrección con la lista de lo pendiente y los botones del grupo.

## Impact

- Base: tabla nueva `finance.assistant_pending_groups` en `schema.sql`, un `update/` y
  `docs/database/modelo-datos.md`. No modifica tablas existentes.
- `ia`: modelo, puertos de salida nuevos (el grupo recordado y la corrección), `AssistantUseCase`,
  `GeminiAssistantAdapter`, `StubAssistantAdapter`, `FuncionesDelAsistente`, `funciones.json`,
  `instrucciones.txt`, una sección nueva de la instrucción y un adapter R2DBC propio.
- `puente`: un adapter nuevo que corrige con `TransactionPort.update` del core, todo o nada;
  `AsistenteDelBotAdapter` traduce el `intent` nuevo.
- `telegram`: `RespuestaDelAsistente`, `TextosDelBot`, `AtenderUpdateUseCase`.
- Textos nuevos en `messages.properties` y `messages_en.properties`.
- Contrato: `docs/api/asistente.md`, `docs/api/telegram.md` y la fila de `contrato-api.md`.
- `bruno/assistant/` y `bruno/telegram/`, réplica en `bruno-personal/`, y una sección nueva de
  `docs/verificaciones-manuales.md` contra Gemini.
