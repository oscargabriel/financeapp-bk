## ADDED Requirements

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
- **WHEN** tras solo desvincular, el usuario comparte su contacto desde el mismo chat
- **THEN** el chat queda vinculado otra vez y `GET /api/users/me` trae `telegramLinked` `true`

#### Scenario: Desvincular y borrar el celular
- **WHEN** un usuario con `telegramLinked` `true` y `phone` `+573009990003` pide `DELETE /api/users/me/telegram?removePhone=true`
- **THEN** la respuesta es 200 con `telegramLinked` `false` y `phone` `null`
- **AND** `+573009990003` sigue en la lista de admitidos

#### Scenario: El chat no se vuelve a vincular sin el celular
- **WHEN** tras desvincular y borrar el celular, el usuario comparte su contacto con `+573009990003` desde el mismo chat
- **THEN** el chat no se vincula y `GET /api/users/me` trae `telegramLinked` `false`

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

## MODIFIED Requirements

### Requirement: Cambiar el celular desvincula el chat de Telegram
Un `PATCH /api/users/me` que cambia el `phone` a otro valor, o lo borra, SHALL desvincular el chat de
Telegram del usuario, porque el chat se verificó con el teléfono anterior. Si el chat estaba
vinculado, el bot SHALL avisarle de la desvinculación, y un fallo de ese aviso MUST NOT cambiar la
respuesta. Un parche que no cambia el `phone`, o lo manda con el mismo valor, MUST NOT tocar la
vinculación ni enviar aviso.

#### Scenario: Cambio de celular con el chat vinculado
- **WHEN** un usuario con `telegramLinked` `true` cambia su `phone` por otro, también admitido
- **THEN** la respuesta es 200 con `telegramLinked` `false`
- **AND** el bot envía a su chat el aviso de desvinculación
- **AND** el siguiente mensaje desde su chat recibe el texto de chat sin vincular

#### Scenario: Borrar el celular con el chat vinculado
- **WHEN** un usuario con `telegramLinked` `true` manda `"phone": ""`
- **THEN** la respuesta es 200 con `phone` `null` y `telegramLinked` `false`
- **AND** el bot envía a su chat el aviso de desvinculación

#### Scenario: Cambio de celular sin chat vinculado
- **WHEN** un usuario con un chat guardado cuyo `phone` no está admitido, y por eso con `telegramLinked` `false`, cambia su `phone`
- **THEN** la respuesta es 200 con `telegramLinked` `false`
- **AND** el bot no envía ningún aviso

#### Scenario: Telegram rechaza el aviso
- **WHEN** un usuario con `telegramLinked` `true` cambia su `phone` y Telegram no acepta el aviso
- **THEN** la respuesta es 200 con el `phone` nuevo y `telegramLinked` `false`

#### Scenario: Parche sin cambiar el celular
- **WHEN** un usuario con `telegramLinked` `true` cambia solo su nombre, o manda su mismo `phone`
- **THEN** la respuesta es 200 con `telegramLinked` `true`
- **AND** el bot no envía ningún aviso
