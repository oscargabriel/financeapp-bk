# Proposal

Origen: FIN-148, del epic FIN-11 (Asistente y Telegram).

## Why

Hoy un chat de Telegram solo se desvincula cambiando o borrando el `phone` en `PATCH /api/users/me`,
y en silencio: quien perdió el número no tiene cómo soltar el chat para vincularlo a otra cuenta, y
el chat no se entera de que dejó de estar vinculado. El perfil de la web (FIN-150) necesita una
acción para desvincular, con la opción de borrar también el celular.

Decisiones del epic que aplica:

- 18-10-2026: Telegram se desvincula desde el perfil web o con `/desvincular` del bot, sin hacer
  falta el número. Desde la web hay dos opciones: solo desvincular, o desvincular y borrar el número
  para que no se pueda volver a vincular. La lista de admitidos no se toca.
- 18-10-2026: toda desvinculación avisa al chat, venga del perfil, del bot o de cambiar o borrar el
  celular.
- 17-10-2026: la conversación del asistente es una por usuario y canal (FIN-136); este change la
  olvida al desvincular.

## What Changes

- Endpoint nuevo `DELETE /api/users/me/telegram`, con Bearer. Sin parámetros solo desvincula el chat
  y conserva el `phone`; con `?removePhone=true` además deja el `phone` en nulo. Responde 200 con el
  perfil, igual que `GET /api/users/me`. Sin chat vinculado responde lo mismo, sin error y sin aviso.
  `removePhone` con un valor que no sea `true` ni `false` es 400 `VALIDATION_ERROR` en
  `removePhone`.
- Al desvincularse un chat que estaba vinculado —por este endpoint, o por cambiar o borrar el `phone`
  en `PATCH /api/users/me`—, el bot le manda un aviso fijo y se olvida la conversación del usuario en
  el canal de Telegram. Si Telegram o el olvido fallan, la desvinculación se mantiene y la respuesta
  no cambia.
- El siguiente mensaje de ese chat recibe la respuesta de chat sin vincular, con el botón para
  compartir el contacto (ya pasa hoy; queda escrito como escenario).
- La lista de admitidos (`finance.registration_allowlist`) no cambia en ningún caso.

## Capabilities

### New Capabilities

Ninguna.

### Modified Capabilities

- `usuarios`: requisito nuevo de desvincular Telegram desde el perfil, con o sin borrar el celular; el
  de *Cambiar el celular desvincula el chat de Telegram* suma el aviso al chat.
- `telegram`: requisito nuevo del aviso que recibe un chat al desvincularse, y de lo que pasa si
  Telegram no lo acepta.
- `asistente`: *Cuándo se olvida la conversación* suma la desvinculación del chat, para el canal de
  Telegram.

## Fuera de alcance

- El comando `/desvincular` del bot con confirmación: es FIN-149, que reutiliza el aviso y el olvido
  de este change.
- La pantalla del perfil: es FIN-150, en el front.
- Tocar la lista de admitidos, ni siquiera al borrar el número (decisión del 18-10-2026).

## Impact

- `core`: `UserController`, `UserPort`, `UserUseCase`, `UserRepositoryPort`, `UserR2dbcAdapter`
  (consulta nueva y `ACTUALIZAR_PERFIL` devuelve el chat que desvinculó), un modelo nuevo para el
  perfil guardado y un puerto de salida nuevo hacia Telegram.
- `telegram`: un puerto de entrada y un caso de uso nuevos que avisan y olvidan;
  `AsistenteDelBotPort` suma olvidar la conversación.
- `ia`: un puerto de entrada y un caso de uso nuevos para olvidar la conversación de un canal.
- `puente/`: un adapter nuevo (core → telegram) y `AsistenteDelBotAdapter` suma el olvido.
- Contrato: `docs/api/usuarios.md` y su fila en `contrato-api.md`. El front (FIN-150) consume el
  endpoint.
- `bruno/telegram/` y `bruno-personal/`; `docs/database/test-data.sql` no cambia de esquema.
- Sin cambios de esquema: la consulta usa `RETURNING old.*` de PostgreSQL 18, la versión de local y
  de Neon.
