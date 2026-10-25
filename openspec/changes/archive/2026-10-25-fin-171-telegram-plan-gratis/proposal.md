# Proposal

Origen: FIN-171, del epic FIN-75 (Planes de usuario). Depende de FIN-31, que dejó el plan efectivo en
`ResolvePlanPort` (en `Por revisar`). Riesgo del issue: ítem 2 (permisos).

## Why

Desde FIN-31 cada usuario tiene un plan, y FIN-170 ya cerró las finanzas compartidas a quien es
gratis, pero el bot de Telegram no mira el plan: un usuario gratis con el chat vinculado sigue
registrando por el bot y uno sin vincular puede vincularse. El epic decidió que Telegram es del
acceso total.

## What Changes

- Un chat vinculado a un usuario gratis no recibe respuesta a nada: texto, foto, nota de voz, audio,
  contacto, `/start`, `/desvincular` ni botones. El mensaje no llega al asistente, el archivo no se
  descarga y un botón no confirma, no descarta ni desvincula. El update queda anotado como atendido.
- El vínculo no se toca: el chat sigue guardado y `telegramLinked` sigue en `true`. Con acceso total
  otra vez, el siguiente mensaje se atiende sin volver a vincular, porque el plan se consulta en cada
  update.
- Un chat sin vincular que comparte el contacto propio, con un teléfono que vincularía, de un usuario
  gratis, no se vincula, y el bot responde «Telegram requiere acceso total.» quitando el botón.
- `DELETE /api/users/me/telegram` sigue disponible para un usuario gratis, para liberar el número.
  Hoy ya lo está: el change lo fija con un escenario y un request de Bruno.
- `telegram` pide el plan con un puerto de salida propio que cumple un adaptador de `puente/` con
  `ResolvePlanPort`, como `AGENTS.md` ya prevé para FIN-171.
- `test-data.sql` siembra `telegram-gratis@financeapp.local`, sin cortesía y con su chat vinculado,
  para la carpeta `bruno/telegram/`.

Decisiones del epic FIN-75 que aplica:

- Gratis no tiene Telegram (25-10-2026).
- El back calcula el plan efectivo en un solo punto (25-10-2026): todo pasa por `ResolvePlanPort`.
- El plan se consulta en cada petición, no viaja en el JWT (25-10-2026): en el bot, en cada update.
- Bajar a gratis no borra ni cambia nada: Telegram queda en pausa y vuelve intacto (25-10-2026).
- Con un usuario gratis el bot no responde y el vínculo se conserva; si comparte su contacto para
  vincular, no se vincula y el bot responde «Telegram requiere acceso total» (25-10-2026).

## Fuera de alcance

- Avisar al chat cuando el usuario baja a gratis o vuelve a pago: el epic decidió que el bot calla.
- El plan en el front y la marca de Telegram en el perfil: FIN-172.
- La suscripción de la etapa 2 (epic, *Fuera de alcance*): entra en `ResolvePlanPort` sin tocar el bot.
- El chat web con el asistente, que sigue en gratis (decisión del epic).

## Capabilities

### New Capabilities

Ninguna.

### Modified Capabilities

- `telegram`: un chat vinculado a un usuario gratis no recibe respuesta y conserva el vínculo; un
  usuario gratis no vincula el chat.
- `usuarios`: un usuario gratis puede desvincular Telegram desde el perfil.

## Impact

- `telegram`: `AtenderUpdateUseCase`, `ChatsVinculadosPort` y `TelegramChatR2dbcAdapter` (una lectura
  del usuario por teléfono sin vincular), y un puerto de salida nuevo, `PlanDelBotPort`.
- `puente`: `PlanDelBotAdapter`, sobre `ResolvePlanPort` del core.
- Ningún endpoint cambia de forma: `docs/api/telegram.md` suma las filas del usuario gratis.
- `docs/database/test-data.sql`: el usuario `telegram-gratis@`. No cambia el esquema.
- `bruno/telegram/`: requests del usuario gratis. `bruno-personal/` no cambia: ningún endpoint
  cambia de ruta, cuerpo ni autenticación, y los requests nuevos son del escenario de
  `telegram-gratis@`, que en Neon no existe.
- `AGENTS.md`: la frase que dice quién consume `ResolvePlanPort` pasa a nombrar al bot.
