## MODIFIED Requirements

### Requirement: Forma del perfil
`GET /api/users/me` y `PATCH /api/users/me` SHALL presentar el perfil como `{id, email, firstName,
lastName, phone, baseCurrencyCode, timezone, language, dateFormat, numberFormat, hasPassword,
googleLinked, telegramLinked, plan}`.
`language` SHALL ser `es` o `en`, nunca `null`.
`dateFormat` SHALL ser `dmy` (`dd/MM/yyyy`), `mdy` (`MM/dd/yyyy`), `iso` (`yyyy-MM-dd`) o `dmy-text`
(`dd/MMM/yyyy`), nunca `null`. `numberFormat` SHALL ser `dot-comma` (`1.234.567,89`) o `comma-dot`
(`1,234,567.89`), nunca `null`.
`hasPassword` SHALL ser verdadero si el usuario tiene contraseña, `googleLinked` si tiene una cuenta
Google vinculada, y `telegramLinked` si tiene un chat de Telegram vinculado y su `phone` sigue en la
lista de admitidos. `plan` SHALL ser el plan efectivo del usuario, `FREE`, `COURTESY` o `PAID`. La
respuesta MUST NOT incluir la contraseña, su hash, el identificador de Google, el del chat ni la fecha
de fin de su plan.

#### Scenario: Leer el perfil
- **WHEN** un usuario registrado con `phone` `+573001234567` y sin apellido pide `GET /api/users/me` con su token
- **THEN** la respuesta es 200 con su `id`, `email`, `firstName`, `phone` `+573001234567`, `lastName` en `null`, `baseCurrencyCode`, `timezone`, `language`, `dateFormat` y `numberFormat`, y sin `password` ni `passwordHash`

#### Scenario: Usuario anterior al idioma
- **WHEN** un usuario creado antes de que el perfil tuviera idioma pide `GET /api/users/me`
- **THEN** la respuesta trae `language` `es`

#### Scenario: Usuario anterior a los formatos
- **WHEN** un usuario creado antes de que el perfil tuviera formatos, en cualquier idioma, pide `GET /api/users/me`
- **THEN** la respuesta trae `dateFormat` `dmy` y `numberFormat` `dot-comma`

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

#### Scenario: El PATCH y la desvinculación traen el idioma
- **WHEN** un usuario con idioma `en` modifica su nombre con `PATCH /api/users/me`, o desvincula su chat con `DELETE /api/users/me/telegram`
- **THEN** la respuesta es 200 con `language` `en`

#### Scenario: El PATCH y la desvinculación traen los formatos
- **WHEN** un usuario con `dateFormat` `iso` y `numberFormat` `comma-dot` modifica su nombre con `PATCH /api/users/me`, o desvincula su chat con `DELETE /api/users/me/telegram`
- **THEN** la respuesta es 200 con `dateFormat` `iso` y `numberFormat` `comma-dot`

### Requirement: Modificación parcial del perfil
`PATCH /api/users/me` SHALL aceptar cualquier subconjunto de `firstName`, `lastName`, `email`, `phone`,
`timezone`, `baseCurrencyCode`, `language`, `dateFormat` y `numberFormat`, con las reglas de formato del
alta. Un campo ausente o en `null` SHALL conservar su valor. `lastName` y `phone` en blanco SHALL borrar
el valor. La respuesta SHALL ser 200 con el perfil tal como quedó.

#### Scenario: Cambiar nombre, celular y zona
- **WHEN** el parche trae `{"firstName": " Ana María ", "phone": "+573109876543", "timezone": "Europe/Madrid"}`
- **THEN** la respuesta es 200 con `firstName` `Ana María`, `phone` `+573109876543` y `timezone` `Europe/Madrid`, y el resto del perfil sin cambios

#### Scenario: Borrar el celular y el apellido
- **WHEN** el parche trae `{"phone": "", "lastName": "  "}`
- **THEN** la respuesta es 200 con `phone` y `lastName` en `null`

#### Scenario: El GET refleja el cambio
- **WHEN** después de un `PATCH` el usuario pide `GET /api/users/me`
- **THEN** el perfil es el de la respuesta del `PATCH`

### Requirement: Formato del parche del perfil
Cada campo enviado SHALL cumplir el formato del alta. `firstName`, `email`, `timezone` y
`baseCurrencyCode` MUST NOT ir en blanco. `language` SHALL ser `es` o `en` en cualquier caja, sin
espacios. `dateFormat` y `numberFormat` SHALL ser un valor de su catálogo en cualquier caja, sin
espacios. Un parche sin ningún campo modificable SHALL responder 400 `VALIDATION_ERROR` en `body`;
`currentPassword` no cuenta como campo modificable. Ningún error SHALL modificar el perfil.

#### Scenario: Parche vacío
- **WHEN** el cuerpo es `{}`, solo trae campos en `null` o solo trae `currentPassword`
- **THEN** la respuesta es 400 con un error `VALIDATION_ERROR` en el campo `body`

#### Scenario: Nombre en blanco o demasiado largo
- **WHEN** el parche trae `"firstName": "   "` o un nombre de 101 caracteres
- **THEN** la respuesta es 400 con un error `VALIDATION_ERROR` en el campo `firstName`

#### Scenario: Celular, correo o zona mal formados
- **WHEN** el parche trae `"phone": "12-34"`, `"email": "sin-arroba"` o `"timezone": "Marte/Base"`
- **THEN** la respuesta es 400 con un error `VALIDATION_ERROR` en el campo correspondiente, uno por campo

#### Scenario: Celular sin indicativo en el parche
- **WHEN** el parche trae `"phone": "3109876543"`
- **THEN** la respuesta es 400 con un error `VALIDATION_ERROR` en el campo `phone` y el perfil no cambia

#### Scenario: Moneda en blanco o mal formada
- **WHEN** el parche trae `"baseCurrencyCode": "  "`, `"baseCurrencyCode": "US"` o `"baseCurrencyCode": "U5D"`
- **THEN** la respuesta es 400 con un error `VALIDATION_ERROR` en el campo `baseCurrencyCode`

#### Scenario: Idioma no admitido
- **WHEN** el parche trae `"language": "fr"`, `"language": ""`, `"language": " en "` o `"language": "eng"`
- **THEN** la respuesta es 400 con un error `VALIDATION_ERROR` en el campo `language`, y el perfil no cambia

#### Scenario: Idioma inválido con otro campo válido
- **WHEN** el parche trae `{"firstName": "Otro", "language": "pt"}`
- **THEN** la respuesta es 400 con un error `VALIDATION_ERROR` en el campo `language`, y el nombre no cambia

#### Scenario: Formato de fecha no admitido
- **WHEN** el parche trae `"dateFormat": "ymd"`, `"dateFormat": ""`, `"dateFormat": "  "` o `"dateFormat": " iso "`
- **THEN** la respuesta es 400 con un único error `VALIDATION_ERROR` en el campo `dateFormat`, y el perfil no cambia

#### Scenario: Formato de números no admitido
- **WHEN** el parche trae `"numberFormat": "dot"`, `"numberFormat": ""`, `"numberFormat": "  "` o `"numberFormat": " comma-dot "`
- **THEN** la respuesta es 400 con un único error `VALIDATION_ERROR` en el campo `numberFormat`, y el perfil no cambia

#### Scenario: Formato inválido con otro campo válido
- **WHEN** el parche trae `{"firstName": "Otro", "dateFormat": "ymd"}`
- **THEN** la respuesta es 400 con un error `VALIDATION_ERROR` en el campo `dateFormat`, y el nombre no cambia

## ADDED Requirements

### Requirement: Cambio de los formatos desde el perfil
`dateFormat` y `numberFormat` en el parche SHALL cambiar el formato correspondiente, sin distinguir
mayúsculas, y SHALL guardarse en minúsculas. Un parche que solo trae uno de los dos SHALL ser válido y
SHALL conservar el otro y `language`. Cambiar un formato MUST NOT renombrar ninguna categoría.

#### Scenario: Cada valor del catálogo de fechas
- **WHEN** el parche trae `{"dateFormat": "dmy"}`, `{"dateFormat": "mdy"}`, `{"dateFormat": "iso"}` o `{"dateFormat": "dmy-text"}`
- **THEN** la respuesta es 200 con ese `dateFormat`

#### Scenario: Cada valor del catálogo de números
- **WHEN** el parche trae `{"numberFormat": "dot-comma"}` o `{"numberFormat": "comma-dot"}`
- **THEN** la respuesta es 200 con ese `numberFormat`

#### Scenario: Solo el formato de fecha
- **WHEN** un usuario con `dateFormat` `dmy`, `numberFormat` `dot-comma` e idioma `es` manda `{"dateFormat": "ISO"}`
- **THEN** la respuesta es 200 con `dateFormat` `iso`, `numberFormat` `dot-comma` y `language` `es`, y `GET /api/users/me` trae lo mismo

#### Scenario: Solo el formato de números
- **WHEN** un usuario con `dateFormat` `iso`, `numberFormat` `dot-comma` e idioma `es` manda `{"numberFormat": "Comma-Dot"}`
- **THEN** la respuesta es 200 con `numberFormat` `comma-dot`, `dateFormat` `iso` y `language` `es`, y `GET /api/users/me` trae lo mismo

#### Scenario: Cambiar un formato no renombra categorías
- **WHEN** un usuario con idioma `es` manda `{"numberFormat": "comma-dot"}`
- **THEN** sus categorías de respaldo conservan sus nombres

#### Scenario: Cambiar los formatos sin credenciales
- **WHEN** se pide `PATCH /api/users/me` con `{"dateFormat": "iso"}` sin cabecera `Authorization`
- **THEN** la respuesta es 401 con un error `UNAUTHENTICATED` en el campo `authorization`

#### Scenario: Cambiar los formatos con el Basic compartido
- **WHEN** se pide `PATCH /api/users/me` con `{"dateFormat": "iso"}` con el Basic de `/auth/*`
- **THEN** la respuesta es 401 con un error `UNAUTHENTICATED` en el campo `authorization` y la cabecera `WWW-Authenticate: Bearer`

### Requirement: Cambiar el idioma no cambia los formatos
Cambiar `language` MUST NOT modificar `dateFormat` ni `numberFormat`: después del registro son
independientes.

#### Scenario: De español a inglés con los formatos de siempre
- **WHEN** un usuario con idioma `es`, `dateFormat` `dmy` y `numberFormat` `dot-comma` manda `{"language": "en"}`
- **THEN** la respuesta es 200 con `language` `en`, `dateFormat` `dmy` y `numberFormat` `dot-comma`

#### Scenario: Con los formatos ya elegidos
- **WHEN** un usuario con idioma `es`, `dateFormat` `iso` y `numberFormat` `comma-dot` manda `{"language": "en"}`
- **THEN** la respuesta es 200 con `language` `en`, `dateFormat` `iso` y `numberFormat` `comma-dot`

### Requirement: Formatos iniciales del registro
`POST /api/auth/register` y `POST /api/auth/google/register` SHALL guardar `dateFormat` `dmy` en el
usuario nuevo, y `numberFormat` `comma-dot` si su idioma inicial es `en` o `dot-comma` en cualquier otro
caso. Las respuestas de esas altas MUST NOT cambiar.

#### Scenario: Alta en inglés
- **WHEN** se registra un usuario con `Accept-Language: en-US,en;q=0.9,es;q=0.5`
- **THEN** `GET /api/users/me` del usuario nuevo trae `language` `en`, `dateFormat` `dmy` y `numberFormat` `comma-dot`

#### Scenario: Alta en español
- **WHEN** se registra un usuario con `Accept-Language: es-CO,es;q=0.9`
- **THEN** `GET /api/users/me` del usuario nuevo trae `language` `es`, `dateFormat` `dmy` y `numberFormat` `dot-comma`

#### Scenario: Alta sin cabecera
- **WHEN** se registra un usuario sin `Accept-Language`
- **THEN** `GET /api/users/me` del usuario nuevo trae `language` `es`, `dateFormat` `dmy` y `numberFormat` `dot-comma`

#### Scenario: Registro con Google en inglés
- **WHEN** se registra con Google un ID token válido de un correo admitido sin cuenta, con `Accept-Language: en-GB`
- **THEN** la respuesta es 201 y `GET /api/users/me` con el `accessToken` recibido trae `language` `en`, `dateFormat` `dmy` y `numberFormat` `comma-dot`

#### Scenario: Registro con Google en español
- **WHEN** se registra con Google un ID token válido de un correo admitido sin cuenta, con `Accept-Language: es`
- **THEN** la respuesta es 201 y `GET /api/users/me` con el `accessToken` recibido trae `language` `es`, `dateFormat` `dmy` y `numberFormat` `dot-comma`
