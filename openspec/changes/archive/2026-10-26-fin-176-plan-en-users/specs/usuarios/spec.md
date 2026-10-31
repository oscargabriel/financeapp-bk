# Spec Delta

## MODIFIED Requirements

### Requirement: Forma del perfil
`GET /api/users/me` y `PATCH /api/users/me` SHALL presentar el perfil como `{id, email, firstName,
lastName, phone, baseCurrencyCode, timezone, hasPassword, googleLinked, telegramLinked, plan}`.
`hasPassword` SHALL ser verdadero si el usuario tiene contraseña, `googleLinked` si tiene una cuenta
Google vinculada, y `telegramLinked` si tiene un chat de Telegram vinculado y su `phone` sigue en la
lista de admitidos. `plan` SHALL ser el plan efectivo del usuario, `FREE`, `COURTESY` o `PAID`. La
respuesta MUST NOT incluir la contraseña, su hash, el identificador de Google, el del chat ni la fecha
de fin de su plan.

#### Scenario: Leer el perfil
- **WHEN** un usuario registrado con `phone` `+573001234567` y sin apellido pide `GET /api/users/me` con su token
- **THEN** la respuesta es 200 con su `id`, `email`, `firstName`, `phone` `+573001234567`, `lastName` en `null`, `baseCurrencyCode` y `timezone`, y sin `password` ni `passwordHash`

#### Scenario: Usuario registrado con contraseña
- **WHEN** un usuario registrado con correo y contraseña, que nunca entró con Google, pide `GET /api/users/me`
- **THEN** la respuesta trae `hasPassword` `true` y `googleLinked` `false`

#### Scenario: Usuario registrado con Google
- **WHEN** un usuario registrado con Google pide `GET /api/users/me`
- **THEN** la respuesta trae `hasPassword` `false` y `googleLinked` `true`, y no trae el identificador de Google

#### Scenario: Usuario con los dos métodos
- **WHEN** un usuario con contraseña cuya cuenta se vinculó a Google en su primer login con Google pide `GET /api/users/me`
- **THEN** la respuesta trae `hasPassword` `true` y `googleLinked` `true`

#### Scenario: El PATCH trae los dos campos
- **WHEN** un usuario registrado con Google modifica su nombre con `PATCH /api/users/me`
- **THEN** la respuesta es 200 con `hasPassword` `false` y `googleLinked` `true`

#### Scenario: Usuario sin chat de Telegram
- **WHEN** un usuario recién registrado pide `GET /api/users/me`
- **THEN** la respuesta trae `telegramLinked` `false` y no trae el identificador del chat

#### Scenario: Chat vinculado con el teléfono admitido
- **WHEN** un usuario cuyo chat se vinculó compartiendo su contacto, y cuyo `phone` sigue admitido, pide `GET /api/users/me`
- **THEN** la respuesta trae `telegramLinked` `true`

#### Scenario: Chat guardado con un teléfono que ya no está admitido
- **WHEN** un usuario con un chat de Telegram guardado, cuyo `phone` no está en la lista de admitidos, pide `GET /api/users/me`
- **THEN** la respuesta trae `telegramLinked` `false`

#### Scenario: Plan en el perfil
- **WHEN** un usuario con el plan `COURTESY` con fecha de fin futura pide `GET /api/users/me`
- **THEN** la respuesta trae `plan` `COURTESY` y no trae la fecha de fin del plan ni un campo con la fuente del acceso

#### Scenario: El PATCH y la desvinculación traen el plan
- **WHEN** un usuario con el plan `FREE` modifica su nombre con `PATCH /api/users/me`, o desvincula su chat con `DELETE /api/users/me/telegram`
- **THEN** la respuesta es 200 con `plan` `FREE`
