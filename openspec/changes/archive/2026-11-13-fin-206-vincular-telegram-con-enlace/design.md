# Design

## Context

Ver proposal.md (Why). Hoy `AtenderUpdateUseCase.sinVincular` busca con
`ChatsVinculadosPort.usuarioConElTelefono` al único usuario activo con ese `phone` y lo vincula con
`vincular(chatId, telefono)`. Las dos consultas viven en `TelegramChatR2dbcAdapter`, sobre
`finance.users`, sin puente al core (design.md de FIN-60, decisión 1). `ux_users_phone` hace único el
`phone` entre los no borrados, y `UserR2dbcAdapter.comoConflicto` traduce su violación al 409 en
`phone` del alta y del perfil. El aviso de desvinculación lo da `ChatDesvinculadoPort`, que también
usa el core por `puente/TelegramUnlinkAdapter`.

## Goals / Non-Goals

**Goals:**

- Que el chat solo se vincule a la cuenta que pidió el enlace, con el contacto propio de su `phone`.
- Que el índice del celular se relaje sin que dos chats vinculados compartan número.

**Non-Goals:**

- Cambiar `DELETE /api/users/me/telegram`, `/desvincular` ni la regla de chat vinculado
  (chat guardado, usuario activo y `phone` admitido).

## Decisions

### 1. El endpoint en el core; el bot lee y consume el pedido con consultas propias

`POST /api/users/me/telegram/link` va en `UserController` → `UserPort.requestTelegramLink` →
`UserUseCase`, como `DELETE /users/me/telegram`. El core escribe el pedido con un puerto propio,
`TelegramLinkRequestPort` (`TelegramLinkRequestR2dbcAdapter`). El bot lo abre, lo lee y lo borra
desde `TelegramChatR2dbcAdapter`, con consultas propias sobre `finance.telegram_link_requests`, igual
que ya hace con `finance.users`.

Descartado: un puerto de salida del bot y un adaptador en `puente/` que llame a un puerto de entrada
del core. Serían dos puertos y un adaptador para tres sentencias, y la vinculación necesita borrar el
pedido y escribir `users` en la misma transacción, que un puente partiría en dos.

### 2. El token: 32 bytes al azar en base64url, guardado como SHA-256

El token es el de `RefreshTokenGeneratorPort.generar()` (43 caracteres de `A-Za-z0-9_-`, dentro de
los 64 que admite el parámetro `start` de Telegram) y se guarda solo su hash. El SHA-256 en hex pasa
a `compartido/domain/model/Sha256.hex(String)`, que usan `RefreshTokenGeneratorAdapter.hash` y
`TelegramChatR2dbcAdapter`: los dos módulos tienen que calcular el mismo hash y ninguno importa al
otro.

Descartado: un puerto generador propio del enlace, que repetiría el del refresh línea por línea; y
un token firmado sin tabla, que el issue ya descartó (no se invalida al usarlo ni al pedir otro).

`generar()` usa `SecureRandom`, que en Linux lee `/dev/urandom`: el caso de uso lo llama dentro de
`Mono.fromSupplier(...).subscribeOn(Schedulers.boundedElastic())`, para que BlockHound no lo corte
en el CI.

### 3. Orden de los rechazos del endpoint: el plan antes que el celular

403 `FULL_ACCESS_REQUIRED` en `plan` (con `AccesoTotal.exigir`) antes que 409 `INVALID_STATE` en
`phone`. A un usuario gratis no le sirve agregar el celular; el 403 le dice lo que de verdad le falta.
El celular se comprueba con el perfil (`findActiveProfile`) y una consulta nueva de la lista,
`RegistrationAllowlistPort.isPhoneAllowed(phone)`, que compara exacto (sin la regla de dominio del
correo).

### 4. El pedido: una fila por usuario, reemplazada con un upsert

`INSERT … ON CONFLICT (user_id) DO UPDATE SET token_hash, chat_id = NULL, expires_at`. Un pedido
nuevo invalida el anterior porque el hash viejo deja de existir. `expires_at` sale del `Clock` más
`telegram.enlace.vigencia` (10 minutos). Las filas vencidas quedan hasta el siguiente pedido del
usuario: como mucho una por usuario, no hace falta limpiarlas.

### 5. Abrir el enlace es un UPDATE condicionado

`/start <token>` corre un solo
`UPDATE telegram_link_requests SET chat_id = :chat … WHERE token_hash = :hash AND expires_at > :ahora
AND (chat_id IS NULL OR chat_id = :chat)` unido a `users` activos y no borrados, con `RETURNING` de
los datos del usuario para el idioma. Cero filas es el enlace que no sirve. Se atiende antes de mirar
si el chat está vinculado: el dueño real de un número cuyo chat quedó en la cuenta de otro tiene que
poder moverlo, y esa cuenta no tiene cómo pedir el enlace si es gratis.

Con cero filas no cambia nada más. Con una, en la misma transacción, el chat suelta los otros pedidos
que tenía abiertos (`UPDATE … SET chat_id = NULL WHERE chat_id = :chat AND token_hash <> :hash`): un
chat tiene a lo sumo un pedido abierto y manda el último enlace que abrió. Sin esto, `pedidoAbierto`
tendría que desempatar entre dos pedidos del mismo chat, y el que vence más tarde no es
necesariamente el último abierto.

### 6. Vincular: una transacción que consume el pedido, libera y guarda

Con el contacto propio, el caso de uso compara el teléfono E.164 con el `phone` del usuario del
pedido, mira si está admitido y pide el plan (`PlanDelBotPort`). Si todo pasa,
`ChatsVinculadosPort.vincular(usuario, chatId, telefono)` en una transacción:

1. `DELETE` del pedido de ese usuario y ese chat, vigente. Cero filas (otro update lo consumió) →
   vacío, y el mensaje se atiende como chat sin enlace.
2. `UPDATE users SET telegram_chat_id = NULL WHERE id <> :id AND deleted_at IS NULL AND
   (telegram_chat_id = :chat OR (phone = :telefono AND telegram_chat_id IS NOT NULL))`, con
   `RETURNING` del chat anterior (`old.`), el idioma y si su `phone` estaba admitido.
3. `UPDATE` del chat del usuario.

Devuelve el usuario vinculado y la lista de los desvinculados que contaban como vinculados (`phone`
admitido). Después del commit, `AtenderUpdateUseCase` llama a `ChatDesvinculadoPort.atender` por
cada uno —olvida su conversación y envía el aviso en su idioma— y al final responde el saludo. El
aviso nunca falla hacia afuera, así que no deshace nada.

El paso 2 libera también a los usuarios con el chat guardado y el `phone` sin admitir: no cuentan como
vinculados (no reciben aviso), pero su fila chocaría con el índice nuevo.

### 7. `ux_users_phone` parcial sobre los chats guardados

`CREATE UNIQUE INDEX ux_users_phone ON finance.users (phone) WHERE phone IS NOT NULL AND
telegram_chat_id IS NOT NULL AND deleted_at IS NULL`, con el mismo nombre. El alta guarda el chat en
nulo y el parche que cambia el `phone` lo pone en nulo, así que solo la vinculación puede chocar: el
409 de `comoConflicto` para el celular se borra junto con `INDICE_CELULAR` y la clave
`error.usuario.celular-registrado`.

Descartado: el índice sobre los usuarios vinculados según la regla completa (con la lista de
admitidos): un índice no puede consultar otra tabla.

### 8. Orden de `AtenderUpdateUseCase.responder`

1. Chat no privado → solo privados.
2. `/start <token>` → abrir el enlace (decisión 5).
3. Contacto con un pedido abierto por el chat → vincular (decisión 6).
4. Lo de hoy: chat vinculado (con la regla del usuario gratis) o sin vincular. Sin vincular, con un
   pedido abierto responde otra vez el texto de enlace aceptado con el botón; sin pedido, el texto
   nuevo de chat sin vincular, quitando el botón.

Solo los contactos y los mensajes de chats sin vincular pagan la consulta del pedido.

### 9. Idioma

Lo que responde el bot con un pedido abierto sale en el idioma del usuario del pedido: la consulta lo
trae y arma un `UsuarioDelBot`. Sin pedido sigue el idioma de Telegram.

### 10. Configuración

Record `EnlaceDeTelegramProperties` (`@ConfigurationProperties("telegram.enlace")`, `@Validated`) en
`core/application/config/`, con `botUsername` (`@NotBlank`, `@Pattern("^[A-Za-z0-9_]{5,32}$")`) y
`vigencia` (`Duration`, 10 minutos por defecto). `telegram.enlace.bot-username` vale
`${TELEGRAM_BOT_USERNAME}` sin default: la app no arranca sin él, como el token del bot. Va también
como `-D` en el `RUN` de entrenamiento del `Dockerfile` y en el `application.yaml` de test.

### Transiciones del pedido (abierto → consumido)

- **Escritura concurrente sobre la misma fila**: dos `/start` del mismo token desde chats distintos
  los ordena el bloqueo de fila del `UPDATE`; el segundo vuelve a evaluar el `WHERE` y no cambia
  nada. Dos contactos del mismo chat: el `DELETE … RETURNING` deja pasar uno. Dos cuentas con el
  mismo `phone` vinculando a la vez: el índice corta la segunda, su transacción se revierte con el
  pedido intacto y el bot responde reintentar.
- **Fecha en la zona del usuario**: no aplica; el vencimiento es un instante contra `clock.instant()`.
- **Referencia que se desactiva entre el pedido y la vinculación**: usuario desactivado o borrado →
  las consultas lo filtran y el pedido no cuenta; `phone` fuera de la lista → texto genérico;
  plan gratis → «Telegram requiere acceso total.»; `phone` cambiado → se compara con el actual.
- **Lote que falla a medias**: la vinculación es una sola transacción; los avisos van después del
  commit y un fallo suyo solo queda en el log.

## Risks / Trade-offs

- [Los chats vinculados con el flujo viejo no se revalidan] → Se aceptan: el flujo viejo solo podía
  vincular con un `phone` único, y el usuario es el único en producción. Queda en Fuera de alcance.
- [Dos módulos escriben `telegram_link_requests`] → El core solo hace el upsert; el bot solo abre y
  consume. Cada sentencia lleva un comentario que nombra a la otra parte.
- [La colección de Bruno vincula ahora en tres pasos] → Cada vinculación de `bruno/telegram/` pide el
  enlace, guarda el token en una variable con un script y lo abre con `/start`.

## Migration Plan

`docs/database/update/20261113_01_enlace_de_telegram.sql` crea la tabla y recrea `ux_users_phone`
parcial. Va **antes** del despliegue: la app vieja no lee la tabla, y el índice nuevo es más laxo que
el viejo, así que no rompe a la vieja. No modifica datos y no reinicia los datos locales (solo crea
una tabla y relaja un índice). Rollback, tras revertir la app: `DROP TABLE
finance.telegram_link_requests;` y recrear el índice viejo, que falla si ya hay celulares repetidos
(el encabezado lo dice). `TELEGRAM_BOT_USERNAME` se agrega al servicio de Cloud Run antes del
despliegue, y se anota en `docs/despliegue.md`.
