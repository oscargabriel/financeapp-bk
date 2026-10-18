# Proposal

Origen: FIN-136, del epic FIN-11 (Asistente y Telegram). Surgió al probar el bot en producción en
FIN-134 (17-10-2026): tras «Falta la cuenta. Tus cuentas: bancolombia nomina.», la respuesta «si de
bancolombia nomina» llegó como mensaje suelto y salió `UNSUPPORTED`.

## Why

Hoy cada mensaje al asistente es independiente: cuando pide una aclaración, lo que el modelo entendió
se pierde y la respuesta del usuario no tiene con qué juntarse. El usuario tiene que repetir el
movimiento completo, y en el bot eso es justo lo que no se espera de un chat.

## What Changes

- El asistente guarda, por usuario y canal, la conversación de una aclaración de alta: los
  movimientos que entendió el modelo, tal como los escribió, y el texto de la aclaración pedida.
  Nunca el texto, la foto ni el audio del usuario.
- El mensaje siguiente del mismo usuario por el mismo canal llega al modelo junto con esa
  conversación. Si la responde, el modelo vuelve a pedir el alta con los datos completos; si no
  (una consulta, otro gasto), lo atiende como mensaje nuevo.
- Cada mensaje atendido reemplaza la conversación: si termina en otra aclaración de alta, se guarda
  la nueva; con cualquier otro resultado (registro, consulta, `UNSUPPORTED`, una aclaración de una
  consulta), se borra. Una falla del modelo no la toca.
- La conversación vence a los 10 minutos sin respuesta, configurable con
  `asistente.conversacion.vence` (`ASISTENTE_CONVERSACION_VENCE`). Una vencida no se usa.
- Tabla nueva `finance.assistant_conversations`, una fila por usuario y canal.
- El stub del modelo entiende `completar <json>`, que completa los movimientos de la conversación
  guardada, para que `bruno/` ejerza el flujo de dos mensajes.
- `docs/api/asistente.md` cambia «Cada mensaje es independiente» por la regla nueva.

Decisiones del epic FIN-11 que aplica:

- 17-10-2026: el asistente recuerda la aclaración hasta registrar, en el bot y en el chat web; se
  guarda lo que entendió el modelo (los movimientos propuestos y la aclaración), nunca fotos ni
  audio, en una tabla con una conversación por usuario y canal que vence a los 10 minutos
  (properties del back). Reemplaza la del 16-10-2026 «Para el modelo cada mensaje sigue siendo
  independiente». El hilo del chat web sigue sin guardarse.
- 17-10-2026: la conversación se olvida al registrar, al responder una consulta, al vencer o cuando
  el mensaje siguiente no responde la aclaración.
- 16-10-2026: la web y Telegram usan el mismo `POST /api/assistant/messages` por el mismo puerto, así
  que el cambio vive en `ia/` y el bot lo recibe sin tocar `telegram/`.

Lo que se recuerda es la aclaración de un **alta**. La aclaración de una consulta (una fecha sola,
una categoría que no existe) no se guarda: el epic habla de «los movimientos propuestos» y de
recordar «hasta registrar», y una consulta se rehace en un mensaje.

## Fuera de alcance

- Guardar el historial del chat web (fuera de alcance del epic, 16-10-2026): el front no cambia.
- Recordar la aclaración de una consulta.
- Recordar algo más allá de una aclaración: un registro o una consulta cierran la conversación.
- Video y álbumes de Telegram (fuera de alcance del epic).

## Capabilities

### New Capabilities

Ninguna.

### Modified Capabilities

- `asistente`: requisitos nuevos para la conversación de una aclaración (qué se guarda, cuándo se
  usa, cuándo se olvida, vencimiento configurable, aislamiento por usuario y canal) y lo que recibe el
  modelo con ella.

## Impact

- `ia/`: `AssistantUseCase`, `AssistantContext`, un record de dominio y un puerto de salida nuevos,
  `GeminiAssistantAdapter`, `StubAssistantAdapter`, un adapter R2DBC nuevo y la instrucción del modelo
  (`src/main/resources/asistente/`).
- Configuración: `application.yaml` y `src/test/resources/application.yaml`.
- Base: `docs/database/schema.sql`, un update en `docs/database/update/` (solo crea una tabla, no
  reinicia los datos locales) y `docs/database/modelo-datos.md`.
- Docs: `docs/api/asistente.md`, `docs/despliegue.md` (la variable nueva) y
  `docs/verificaciones-manuales.md` (la respuesta con Gemini real).
- `bruno/assistant/` y `bruno/telegram/`: casos de dos mensajes contra el stub.
- Sin cambios en el contrato de la respuesta ni en el front.
