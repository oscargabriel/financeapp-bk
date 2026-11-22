## ADDED Requirements

### Requirement: Pedir el enlace para vincular Telegram
`POST /api/users/me/telegram/link`, con Bearer y sin cuerpo, SHALL crear un pedido de vinculación
del usuario del token y responder 200 con `url`, `https://t.me/<bot>?start=<token>`, y `expiresAt`,
el vencimiento en ISO-8601, a los 10 minutos del pedido. El token SHALL ser de un solo uso. Un pedido
nuevo del mismo usuario SHALL invalidar el anterior. No SHALL cambiar la vinculación actual.

#### Scenario: Pedido con celular admitido y acceso total
- **WHEN** Ana, en `COURTESY` y con `phone` `+573009990001` admitido, pide `POST /api/users/me/telegram/link`
- **THEN** la respuesta es 200 con `url` que empieza por `https://t.me/` y lleva `?start=` seguido del token
- **AND** `expiresAt` es 10 minutos después del pedido

#### Scenario: Un pedido nuevo invalida el anterior
- **WHEN** Ana pide dos veces el enlace y abre en el bot el token del primero
- **THEN** el bot responde que el enlace no sirve
- **AND** el token del segundo sigue sirviendo

#### Scenario: Pedir el enlace con el chat ya vinculado
- **WHEN** Ana, con `telegramLinked` `true`, pide el enlace
- **THEN** la respuesta es 200 y `GET /api/users/me` sigue trayendo `telegramLinked` `true`

### Requirement: El enlace exige acceso total y un celular admitido
`POST /api/users/me/telegram/link` SHALL responder 403 con un error `FULL_ACCESS_REQUIRED` en el
campo `plan` si el plan efectivo del usuario es `FREE`, y 409 con un error `INVALID_STATE` en el
campo `phone` si el usuario no tiene `phone` o su `phone` no está en la lista de admitidos. El 403
SHALL decidirse antes que el 409. En los dos casos no SHALL crearse ni reemplazarse ningún pedido.

#### Scenario: Usuario gratis
- **WHEN** Bea, gratis, con `phone` `+573009990007` admitido, pide el enlace
- **THEN** la respuesta es 403 con un error `FULL_ACCESS_REQUIRED` en el campo `plan`

#### Scenario: Sin celular
- **WHEN** un usuario con acceso total y sin `phone` pide el enlace
- **THEN** la respuesta es 409 con un error `INVALID_STATE` en el campo `phone`

#### Scenario: Celular que no está en la lista de admitidos
- **WHEN** un usuario con acceso total y un `phone` que no está en la lista de admitidos pide el enlace
- **THEN** la respuesta es 409 con un error `INVALID_STATE` en el campo `phone`

#### Scenario: Gratis y sin celular
- **WHEN** un usuario gratis y sin `phone` pide el enlace
- **THEN** la respuesta es 403 con un error `FULL_ACCESS_REQUIRED` en el campo `plan`, y ningún `INVALID_STATE`

#### Scenario: Un rechazo no invalida el pedido anterior
- **WHEN** Ana pide el enlace, después su `phone` sale de la lista de admitidos y lo pide otra vez
- **THEN** el segundo pedido responde 409 con un error `INVALID_STATE` en el campo `phone`
- **AND** el token del primero no cambia de estado

### Requirement: El pedido del enlace exige el Bearer del usuario
`POST /api/users/me/telegram/link` sin credencial, con el Basic de `/auth/*` o con el token de un
usuario desactivado o borrado SHALL responder 401 con un error `UNAUTHENTICATED` en el campo
`authorization`, sin crear ningún pedido.

#### Scenario: Sin credenciales
- **WHEN** se pide `POST /api/users/me/telegram/link` sin cabecera `Authorization`
- **THEN** la respuesta es 401 con un error `UNAUTHENTICATED` en el campo `authorization`

#### Scenario: Con el Basic compartido
- **WHEN** se pide `POST /api/users/me/telegram/link` con el Basic de `/auth/*`
- **THEN** la respuesta es 401 con un error `UNAUTHENTICATED` en el campo `authorization` y la cabecera `WWW-Authenticate: Bearer`

#### Scenario: Token de un usuario desactivado
- **WHEN** un usuario con `is_active` en falso, o con `deleted_at`, pide el enlace con un token aún vigente
- **THEN** la respuesta es 401 con un error `UNAUTHENTICATED` en el campo `authorization`

### Requirement: El celular declarado no es único
`POST /api/auth/register` y `PATCH /api/users/me` SHALL aceptar un `phone` que ya es el de otro
usuario, activo, desactivado o borrado, sin responder 409. Solo dos usuarios con el chat de Telegram
vinculado MUST NOT compartir el `phone`, y eso lo resuelve la vinculación, no el alta ni el perfil.

#### Scenario: Alta con el celular de otro usuario
- **WHEN** el alta trae un correo admitido y libre con `"phone": " +573001234567 "`, que es el `phone` de un usuario activo
- **THEN** la respuesta es 201 con `phone` `+573001234567`

#### Scenario: Alta con el celular de un usuario desactivado
- **WHEN** el alta trae, con un correo admitido y libre, el `phone` de un usuario desactivado y no borrado
- **THEN** la respuesta es 201 con ese `phone`

#### Scenario: Perfil con el celular de otro usuario
- **WHEN** el parche trae `{"firstName": "Otro", "phone": "+573001234567"}` y ese es el `phone` de otro usuario activo
- **THEN** la respuesta es 200 con ese `firstName` y ese `phone`

#### Scenario: Perfil con el celular de un usuario con el chat vinculado
- **WHEN** el parche trae el `phone` de otro usuario que tiene el chat de Telegram vinculado
- **THEN** la respuesta es 200 con ese `phone` y `telegramLinked` `false`
- **AND** el otro usuario sigue con `telegramLinked` `true`

#### Scenario: El propio celular
- **WHEN** el parche trae el `phone` que el usuario ya tiene
- **THEN** la respuesta es 200 con ese `phone`

## MODIFIED Requirements

### Requirement: Orden de las validaciones del alta
Con la restricción encendida, `POST /api/auth/register` SHALL resolver los errores en este orden:
primero los 400 `VALIDATION_ERROR` (formato del cuerpo y moneda inexistente), después el 403
`REGISTRATION_NOT_ALLOWED` y al final el 409 `DUPLICATE_RESOURCE` de correo repetido. A un correo no
admitido MUST NOT revelársele si ya existe una cuenta con él.

#### Scenario: Cuerpo inválido con un correo no admitido
- **WHEN** el alta trae un correo no admitido y `"password": "corta"`
- **THEN** la respuesta es 400 con un error `VALIDATION_ERROR` en el campo `password`, y ningún `REGISTRATION_NOT_ALLOWED`

#### Scenario: Moneda inexistente con un correo no admitido
- **WHEN** el alta trae un correo no admitido y `"baseCurrencyCode": "XYZ"`
- **THEN** la respuesta es 400 con un error `VALIDATION_ERROR` en el campo `baseCurrencyCode`

#### Scenario: Correo no admitido que ya tiene cuenta
- **WHEN** un usuario se registró con un correo y después ese correo sale de la lista, y otra alta trae el mismo correo
- **THEN** la respuesta es 403 `REGISTRATION_NOT_ALLOWED` en `email`, no 409

#### Scenario: Correo admitido que ya tiene cuenta
- **WHEN** el alta trae un correo admitido que ya tiene cuenta, sin distinguir mayúsculas
- **THEN** la respuesta es 409 con un error `DUPLICATE_RESOURCE` en el campo `email`

#### Scenario: Correo no admitido con el celular de otro usuario
- **WHEN** el alta trae un correo no admitido y el `phone` de otro usuario
- **THEN** la respuesta es 403 `REGISTRATION_NOT_ALLOWED` en `email`, no 409

#### Scenario: Correo y celular repetidos
- **WHEN** el alta trae un correo admitido que ya tiene cuenta y el `phone` de otro usuario
- **THEN** la respuesta es 409 con un solo error `DUPLICATE_RESOURCE`, en el campo `email`

### Requirement: Orden de las validaciones del parche del perfil
`PATCH /api/users/me` SHALL resolver los errores en este orden, y responder solo los del primer paso
que falle: formato de todos los campos, parche vacío, y contraseña actual y unicidad del correo.

#### Scenario: Contraseña equivocada con el celular de otro usuario
- **WHEN** el parche trae un `email` nuevo, un `currentPassword` equivocado y el `phone` de otro usuario
- **THEN** la respuesta es 400 con un error `INVALID_CREDENTIALS` en el campo `currentPassword`, y ningún `DUPLICATE_RESOURCE`

#### Scenario: Formato inválido con la contraseña equivocada
- **WHEN** el parche trae `"firstName": "   "`, un `email` nuevo y un `currentPassword` equivocado
- **THEN** la respuesta es 400 con un error `VALIDATION_ERROR` solo en el campo `firstName`

#### Scenario: Moneda inactiva y contraseña equivocada
- **WHEN** el parche trae un `email` nuevo, un `currentPassword` equivocado y `"baseCurrencyCode": "XTS"`
- **THEN** la respuesta es 400 con un error `INVALID_CREDENTIALS` en el campo `currentPassword`: la moneda se ignora

#### Scenario: Contraseña equivocada con una moneda válida
- **WHEN** el parche trae un `email` nuevo, un `currentPassword` equivocado y `"baseCurrencyCode": "MXN"`
- **THEN** la respuesta es 400 con un error `INVALID_CREDENTIALS` en el campo `currentPassword`, y no se busca la tasa de `MXN`

#### Scenario: Formato inválido con una moneda inactiva
- **WHEN** el parche trae `"firstName": "   "` y `"baseCurrencyCode": "XTS"`
- **THEN** la respuesta es 400 con un error `VALIDATION_ERROR` solo en el campo `firstName`

#### Scenario: Moneda inactiva con el celular de otro usuario
- **WHEN** el parche trae `"baseCurrencyCode": "XTS"` y el `phone` de otro usuario
- **THEN** la respuesta es 200 con ese `phone`: la moneda se ignora

### Requirement: Desvincular Telegram desde el perfil
`DELETE /api/users/me/telegram` SHALL desvincular el chat de Telegram del usuario del token y
responder 200 con el perfil, en la misma forma que `GET /api/users/me`. Sin el parámetro
`removePhone`, o con `false`, SHALL conservar su `phone`; con `removePhone=true` SHALL dejarlo en
nulo. Sin chat vinculado SHALL responder igual, sin error. MUST NOT modificar la lista de admitidos.

#### Scenario: Solo desvincular
- **WHEN** un usuario con `telegramLinked` `true` y `phone` `+573009990003` pide `DELETE /api/users/me/telegram`
- **THEN** la respuesta es 200 con `telegramLinked` `false` y `phone` `+573009990003`
- **AND** el siguiente mensaje desde su chat recibe el texto de chat sin vincular

#### Scenario: Volver a vincular tras solo desvincular
- **WHEN** tras solo desvincular, el usuario pide el enlace, lo abre desde el mismo chat y comparte su contacto
- **THEN** el chat queda vinculado otra vez y `GET /api/users/me` trae `telegramLinked` `true`

#### Scenario: Desvincular y borrar el celular
- **WHEN** un usuario con `telegramLinked` `true` y `phone` `+573009990003` pide `DELETE /api/users/me/telegram?removePhone=true`
- **THEN** la respuesta es 200 con `telegramLinked` `false` y `phone` `null`
- **AND** `+573009990003` sigue en la lista de admitidos

#### Scenario: El chat no se vuelve a vincular sin el celular
- **WHEN** tras desvincular y borrar el celular, el usuario pide `POST /api/users/me/telegram/link`
- **THEN** la respuesta es 409 con un error `INVALID_STATE` en el campo `phone`
- **AND** `GET /api/users/me` trae `telegramLinked` `false`

#### Scenario: Sin chat vinculado
- **WHEN** un usuario con `telegramLinked` `false` pide `DELETE /api/users/me/telegram`
- **THEN** la respuesta es 200 con `telegramLinked` `false` y su `phone` sin cambios
- **AND** el bot no envía ningún aviso

#### Scenario: Sin chat vinculado y borrando el celular
- **WHEN** un usuario con `telegramLinked` `false` y un `phone` pide `DELETE /api/users/me/telegram?removePhone=true`
- **THEN** la respuesta es 200 con `phone` `null`
- **AND** el bot no envía ningún aviso

#### Scenario: removePhone mal formado
- **WHEN** un usuario pide `DELETE /api/users/me/telegram?removePhone=si`
- **THEN** la respuesta es 400 con un error `VALIDATION_ERROR` en el campo `removePhone`, y la vinculación y el `phone` no cambian

#### Scenario: Sin credenciales
- **WHEN** se pide `DELETE /api/users/me/telegram` sin cabecera `Authorization`
- **THEN** la respuesta es 401 con un error `UNAUTHENTICATED` en el campo `authorization`

#### Scenario: Con el Basic compartido
- **WHEN** se pide `DELETE /api/users/me/telegram` con el Basic de `/auth/*`
- **THEN** la respuesta es 401 con un error `UNAUTHENTICATED` en el campo `authorization` y la cabecera `WWW-Authenticate: Bearer`

#### Scenario: Token de un usuario desactivado
- **WHEN** un usuario con `is_active` en falso, o con `deleted_at`, pide `DELETE /api/users/me/telegram` con un token aún vigente
- **THEN** la respuesta es 401 con un error `UNAUTHENTICATED` en el campo `authorization`, y no se toca ninguna fila

### Requirement: Parches simultáneos del perfil
Dos `PATCH` del mismo usuario que se solapan, los dos a `/api/users/me`, los dos a
`/api/users/me/preferences` o uno a cada ruta, SHALL guardar los cambios de los dos si tocan campos
distintos: un parche MUST NOT escribir un campo que no cambia respecto del perfil que leyó. Las
validaciones, su orden y los efectos de cambiar el idioma o el celular SHALL ser los de un parche solo.
Sobre un mismo campo SHALL quedar el valor del último que se guarde.

#### Scenario: Los dos formatos a la vez
- **WHEN** se solapan dos `PATCH /api/users/me/preferences`, uno con `{"dateFormat": "iso"}` y otro con `{"numberFormat": "comma-dot"}`
- **THEN** los dos responden 200, y `GET /api/users/me` trae `dateFormat` `iso` y `numberFormat` `comma-dot`

#### Scenario: Borrar un opcional mientras otro parche cambia otro campo
- **WHEN** se solapan dos `PATCH /api/users/me`, uno con `{"lastName": "", "phone": ""}` y otro con `{"timezone": "Europe/Madrid"}`
- **THEN** los dos responden 200, y `GET /api/users/me` trae `lastName` y `phone` en `null` y `timezone` `Europe/Madrid`

#### Scenario: Cambiar el celular mientras otro parche cambia otro campo
- **WHEN** un usuario con `telegramLinked` `true` solapa un `PATCH /api/users/me` que cambia su `phone` con otro que solo trae `firstName`
- **THEN** los dos responden 200, y `GET /api/users/me` trae los dos valores y `telegramLinked` `false`
- **AND** el bot envía un solo aviso de desvinculación

#### Scenario: Cambiar el idioma mientras otro parche cambia otro campo
- **WHEN** un usuario con idioma `es` solapa un `PATCH /api/users/me/preferences` con `{"language": "en"}` y un `PATCH /api/users/me` con `{"firstName": "Otro"}`
- **THEN** los dos responden 200, y `GET /api/users/me` trae `language` `en` y `firstName` `Otro`
- **AND** en `GET /api/categories` su `Otros gastos` se llama `Other expenses`

#### Scenario: Repetir el valor que se leyó no revierte a otro parche
- **WHEN** se solapan dos `PATCH /api/users/me`, uno que cambia el `phone` a otro valor y uno que manda el `phone` que el usuario tenía antes
- **THEN** los dos responden 200, y `GET /api/users/me` trae el `phone` nuevo

#### Scenario: Dos valores para el mismo campo
- **WHEN** se solapan dos `PATCH /api/users/me/preferences` con `dateFormat` distintos, los dos diferentes del guardado
- **THEN** los dos responden 200, y `GET /api/users/me` trae el `dateFormat` del último que se guardó

#### Scenario: Un parche rechazado no pisa al otro
- **WHEN** se solapan un `PATCH /api/users/me/preferences` con `{"dateFormat": "iso"}` y un `PATCH /api/users/me` con `{"firstName": "Otro", "email": "<el correo de otro usuario>"}` y la contraseña actual correcta
- **THEN** el primero responde 200, el segundo 409 con un error `DUPLICATE_RESOURCE` en el campo `email`
- **AND** `GET /api/users/me` trae `dateFormat` `iso` y el `firstName` y el `email` de antes

## REMOVED Requirements

### Requirement: El celular es de un solo usuario en el alta
**Reason**: Decisión del epic FIN-11 del 29-10-2026: el `phone` declarado no es único; solo lo es entre los usuarios con el chat vinculado, porque compartir el contacto prueba de quién es el número y no a qué cuenta pertenece.
**Migration**: *El celular declarado no es único* describe el alta con un celular repetido; la unicidad entre chats vinculados la resuelve la vinculación del bot.

### Requirement: El celular es de un solo usuario en el perfil
**Reason**: La misma decisión del 29-10-2026 sobre el `phone` del alta.
**Migration**: *El celular declarado no es único* describe el parche con un celular repetido.
