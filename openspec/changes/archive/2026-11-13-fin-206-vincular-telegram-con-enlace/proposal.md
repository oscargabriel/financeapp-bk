# Proposal

Origen: FIN-206, del epic FIN-11 (Asistente y Telegram). Surgió del riesgo que quedó abierto en el
PR #4 de FIN-147.

## Why

Hoy el bot vincula el chat a la cuenta que tiene en su perfil el número del contacto compartido, y
ese número no lo verificó nadie: otra cuenta puede declarar primero tu celular, a ti el alta y el
perfil te responden 409, y cuando compartes tu contacto el bot vincula tu chat a esa cuenta.
Compartir el contacto prueba de quién es el número, no a qué cuenta pertenece: falta saber desde qué
cuenta se pide la vinculación.

## What Changes

- **Endpoint nuevo** `POST /api/users/me/telegram/link` (Bearer, sin cuerpo): crea un pedido de
  vinculación de un solo uso que vence a los 10 minutos y responde
  `{ "url": "https://t.me/<bot>?start=<token>", "expiresAt": "<ISO-8601>" }`. Un pedido nuevo
  invalida el anterior. 403 `FULL_ACCESS_REQUIRED` en `plan` si el plan es gratis; 409
  `INVALID_STATE` en `phone` si no hay celular o no está en la lista de admitidos.
- **Tabla nueva** `finance.telegram_link_requests` (una fila por usuario, con el SHA-256 del token,
  el chat que abrió el enlace y el vencimiento), con su update y rollback en `docs/database/update/`.
- **El bot vincula solo con enlace**: `/start <token>` válido asocia el pedido al chat y pide el
  contacto; el contacto propio cuyo número es el `phone` de la cuenta del enlace vincula el chat y
  borra el pedido. **BREAKING**: el contacto compartido sin enlace previo ya no vincula; el bot dice
  que se vincula desde el perfil.
- **Si el número ya estaba vinculado en otra cuenta**, esa cuenta queda desvinculada y su chat recibe
  el aviso de desvinculación de FIN-148.
- **`ux_users_phone` pasa a ser parcial** sobre los usuarios con el chat vinculado: el alta y
  `PATCH /api/users/me` dejan de responder 409 `DUPLICATE_RESOURCE` en `phone`.
- **Textos del bot que cambian**: el de chat sin vincular (ya no ofrece el botón de compartir el
  número) y el aviso de desvinculación (ya no dice «escríbeme y comparte tu número»). Textos nuevos
  para el enlace aceptado, el enlace inválido y el número que no es el de la cuenta.
- **Variable nueva** `TELEGRAM_BOT_USERNAME`, sin default, para armar la `url`; la vigencia del
  enlace va en los properties.

Decisiones del epic FIN-11 que aplica:

- «El chat de Telegram se vincula desde el perfil web: un enlace de un solo uso, que vence a los 10
  minutos, abre el bot, y el bot vincula solo si el contacto propio compartido es el `phone` de esa
  cuenta. Compartir el contacto sin enlace ya no vincula.» (29-10-2026). La lista de admitidos y el
  formato internacional siguen (13-10-2026).
- «El `phone` declarado en el perfil no es único: solo lo es entre los usuarios con el chat
  vinculado […] Si un número ya vinculado en una cuenta se vincula en otra, la anterior queda
  desvinculada con el aviso de siempre.» (29-10-2026), que reemplaza la del 18-10-2026.
- «Toda desvinculación avisa al chat» (18-10-2026).
- Un usuario gratis no vincula el chat (FIN-171) y un chat de un usuario gratis no recibe respuesta.

## Fuera de alcance

- El botón «Vincular Telegram» del perfil y quitar el mensaje de «celular duplicado» del front: son
  FIN-207, en `financeapp-fr`.
- Revalidar los chats que ya están vinculados: se conservan. Los vinculó el flujo anterior, que solo
  pudo tomar el número de un `phone` único.
- Limpiar los pedidos vencidos con un job: cada usuario tiene a lo sumo una fila, que el siguiente
  pedido reemplaza.
- Video y álbumes de fotos en Telegram, que el epic deja fuera (13-10-2026 y 16-10-2026).

## Capabilities

### New Capabilities

Ninguna.

### Modified Capabilities

- `usuarios`: el endpoint nuevo `POST /api/users/me/telegram/link`; el alta y el parche del perfil
  ya no responden 409 por el celular; el orden de sus validaciones pierde ese paso.
- `telegram`: la vinculación pasa por el enlace (`/start <token>` y el contacto de la cuenta del
  enlace); el contacto sin enlace ya no vincula; un número vinculado en otra cuenta la desvincula con
  aviso; los textos de chat sin vincular y del aviso de desvinculación cambian.

## Impact

- Código: `core` (`UserController`, `UserPort`, `UserUseCase`, `UserR2dbcAdapter`, puerto y adapter
  nuevos del pedido de vinculación, configuración nueva en `application/config/`), `telegram`
  (`AtenderUpdateUseCase`, `ChatsVinculadosPort`, `TelegramChatR2dbcAdapter`, `MensajeDeTelegram`,
  `TextosDelBot`), `compartido` (el SHA-256 que comparten los dos módulos).
- Base: tabla nueva e índice cambiado, en `schema.sql` y en un update con rollback.
- API: `usuarios.md`, `auth.md`, `telegram.md`, `contrato-api.md`.
- Configuración: `TELEGRAM_BOT_USERNAME` en `application.yaml`, el de test, el `RUN` de entrenamiento
  del `Dockerfile`, la lista de *Configuración local* y el servicio de Cloud Run.
- Front: FIN-207 consume el endpoint y deja de mostrar el 409 del celular.
