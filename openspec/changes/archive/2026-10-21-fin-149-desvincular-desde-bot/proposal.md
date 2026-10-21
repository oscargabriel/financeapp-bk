# Proposal

Origen: FIN-149, del epic FIN-11 (Asistente y Telegram). Depende de FIN-148, entregado.

## Why

FIN-148 dejó desvincular el chat de Telegram solo desde el perfil web. Quien está en el chat no tiene
cómo soltarlo sin abrir la web, y el bot hoy solo reconoce `/start`: `/desvincular` llega al asistente
como cualquier texto.

## What Changes

- `/desvincular` en un chat privado vinculado no llega al asistente: el bot pregunta si desvincular el
  chat, con dos botones inline, «Desvincular» y «Cancelar».
- «Desvincular» limpia el chat del usuario, conserva su `phone`, olvida su conversación del canal de
  Telegram (FIN-136), quita los botones y envía el mismo aviso que FIN-148
  (`ChatDesvinculadoPort`). Un fallo al limpiar el chat responde «No pude procesar tu mensaje…» y deja
  los botones para reintentar.
- «Cancelar» no cambia nada, quita los botones y responde que el chat sigue vinculado.
- `/desvincular` en un chat sin vincular recibe el texto fijo de chat sin vincular con el botón de
  compartir el contacto, como cualquier mensaje de un chat sin vincular hoy.
- `docs/api/telegram.md` documenta el comando y los dos botones nuevos, y `bruno/telegram/` recorre el
  comando, Cancelar, Desvincular y el olvido de la conversación.

Supuestos que no fija el issue y quedan aquí:

- Los datos de los botones son `desvincular:confirmar` y `desvincular:cancelar`, sin el id del
  usuario: el usuario sale del chat vinculado, como con Confirmar y Descartar.
- «Cancelar» responde «Listo, este chat sigue vinculado a tu cuenta de FinanceApp.»: el criterio dice
  que no cambia nada, y un toque sin respuesta deja al usuario sin saber si se atendió.
- Un botón de desvincular que llega cuando el chat ya no está vinculado sigue la regla de hoy para
  todo botón de un chat sin vincular: el texto fijo de chat sin vincular, sin tocar nada.

Decisiones del epic que aplica:

- Telegram se desvincula desde el perfil web o con el comando `/desvincular` del bot, que pide
  confirmación con botones; no hace falta el número. La lista de admitidos no se toca (18-10-2026).
- Toda desvinculación avisa al chat, venga del perfil, del bot o de cambiar o borrar el celular
  (18-10-2026).
- La conversación se olvida al registrar, al responder una consulta, al vencer o cuando el mensaje
  siguiente no responde la aclaración (17-10-2026); FIN-148 sumó la desvinculación, y aquí entra la del
  bot.

## Fuera de alcance

- Registrar el comando en el menú del bot (`setMyCommands` o BotFather): es configuración del bot en
  Telegram, no del servicio. El comando funciona escrito a mano.
- Borrar el `phone` desde el bot: el epic deja esa opción solo en la web.
- El perfil web con el estado de Telegram (FIN-150, Frontend).

## Capabilities

### New Capabilities

Ninguna.

### Modified Capabilities

- `telegram`: el comando `/desvincular` con su confirmación, los botones Desvincular y Cancelar, el
  aviso también para la desvinculación desde el bot, y los datos de botón que el bot reconoce.
- `asistente`: desvincular desde el bot también olvida la conversación del canal de Telegram.

## Impact

- Módulo `telegram`: `MensajeDeTelegram`, `TecladoDelBot`, `ChatsVinculadosPort` y su adapter R2DBC,
  `AtenderUpdateUseCase`, `TelegramBotApiAdapter`, y el javadoc de `ChatDesvinculadoUseCase`.
- Sin cambios de esquema, de endpoints ni de `puente/`.
- `docs/api/telegram.md`, `bruno/telegram/`.
