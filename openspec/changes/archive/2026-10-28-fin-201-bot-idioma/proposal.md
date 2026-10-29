## Why

Origen: FIN-201, del epic FIN-187 (Idioma: español e inglés). Desde FIN-200 el asistente responde en
el idioma guardado del usuario, también por Telegram, pero los textos fijos del bot —vincular,
desvincular, errores, los botones y el armado de lo registrado, el saldo y los movimientos— siguen
en español. Un usuario en inglés recibe del bot una mezcla de los dos idiomas.

Decisiones del epic que aplica:

- Los textos fijos del bot (vincular, desvincular, errores, confirmar o descartar) siguen el idioma
  del usuario vinculado. Un chat sin vincular usa el `language_code` de Telegram: si empieza por
  `en`, inglés; con cualquier otro valor, español. (28-10-2026)
- El idioma se guarda en el usuario (`es`/`en`). (26-10-2026)
- El formato de números sigue al idioma: `es-CO` en español, `en-US` en inglés. (26-10-2026)
- Los datos no se traducen: la descripción de un movimiento y los nombres de cuentas y categorías
  salen tal como están. (28-10-2026)

## What Changes

- Todo texto fijo del bot sale en el idioma del usuario vinculado, leído en cada update: cambiar el
  idioma en el perfil cambia el del bot desde el mensaje siguiente. Incluye los botones («Compartir
  mi número», Confirmar, Descartar, Desvincular, Cancelar), los nombres de tipo («Transferencia»), los
  rótulos del registro, del saldo y de los movimientos, y los montos con el formato del idioma.
- El aviso de desvinculación sale en el idioma del usuario, venga del perfil
  (`DELETE /api/users/me/telegram`), de un cambio de `phone` en `PATCH /api/users/me` o del botón
  Desvincular del bot.
- Un chat sin vincular, y un chat no privado, responden según el `from.language_code` del update:
  inglés si empieza por `en`, español con cualquier otro valor o sin él. El webhook lee
  `message.from.language_code` y `callback_query.from.language_code`; ninguno es obligatorio.
- Un usuario gratis que intenta vincular recibe «Telegram requiere acceso total.» en su idioma: el
  teléfono ya dice de quién es.
- Los textos pasan a `messages.properties` y `messages_en.properties` con claves `telegram.…`. Los
  españoles no cambian.
- `docs/api/telegram.md` documenta el idioma de las respuestas y los dos campos nuevos del update.
- `docs/verificaciones-manuales.md` gana una corrida con los stubs que mira, en el log, el idioma de
  lo que el bot envía: Bruno no lo puede ver.

## Capabilities

### New Capabilities

Ninguna.

### Modified Capabilities

- `telegram`: el idioma de los textos fijos del bot, para chats vinculados, sin vincular y no
  privados, y del aviso de desvinculación; el cuerpo del update admite `from.language_code`.

## Fuera de alcance

- Las fechas siguen como `dd/mm/aaaa` en los dos idiomas: el epic solo decide el formato de los
  números.
- Las respuestas que arma el asistente (aclaraciones, lo no soportado): ya salen en el idioma del
  usuario desde FIN-200.
- Los nombres de cuentas y categorías, y la descripción de los movimientos, no se traducen
  (decisión del epic).
- La descripción del bot y la lista de comandos que muestra Telegram (`setMyDescription`,
  `setMyCommands`): se configuran en @BotFather, no los envía la app.
- La copia del contrato en el front: es FIN-203.

## Impact

- `telegram/`: `AtenderUpdateUseCase`, `ChatDesvinculadoUseCase`, `TextosDelBot`, `UsuarioDelBot`,
  `TecladoDelBot`, `MensajeDeTelegram`, `BotonDeTelegram`, `EventoDeTelegram`, `ChatDesvinculadoPort`,
  `TelegramChatR2dbcAdapter` (lee `finance.users.language`), `TelegramUpdateRequest` y
  `TelegramBotApiAdapter`.
- `core/`: `TelegramUnlinkPort.unlinked` recibe el idioma del perfil y `UserUseCase` se lo pasa;
  `puente/TelegramUnlinkAdapter` lo traduce.
- `messages.properties` y `messages_en.properties`: claves `telegram.…`.
- Sin cambios de esquema, de endpoints del front ni de `bruno/`.
