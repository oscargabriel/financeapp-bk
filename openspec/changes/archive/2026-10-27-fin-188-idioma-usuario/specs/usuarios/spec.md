## MODIFIED Requirements

### Requirement: Forma del perfil
`GET /api/users/me` y `PATCH /api/users/me` SHALL presentar el perfil como `{id, email, firstName,
lastName, phone, baseCurrencyCode, timezone, language, hasPassword, googleLinked, telegramLinked, plan}`.
`language` SHALL ser `es` o `en`, nunca `null`.
`hasPassword` SHALL ser verdadero si el usuario tiene contraseña, `googleLinked` si tiene una cuenta
Google vinculada, y `telegramLinked` si tiene un chat de Telegram vinculado y su `phone` sigue en la
lista de admitidos. `plan` SHALL ser el plan efectivo del usuario, `FREE`, `COURTESY` o `PAID`. La
respuesta MUST NOT incluir la contraseña, su hash, el identificador de Google, el del chat ni la fecha
de fin de su plan.

#### Scenario: Leer el perfil
- **WHEN** un usuario registrado con `phone` `+573001234567` y sin apellido pide `GET /api/users/me` con su token
- **THEN** la respuesta es 200 con su `id`, `email`, `firstName`, `phone` `+573001234567`, `lastName` en `null`, `baseCurrencyCode`, `timezone` y `language`, y sin `password` ni `passwordHash`

#### Scenario: Usuario anterior al idioma
- **WHEN** un usuario creado antes de que el perfil tuviera idioma pide `GET /api/users/me`
- **THEN** la respuesta trae `language` `es`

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

### Requirement: Modificación parcial del perfil
`PATCH /api/users/me` SHALL aceptar cualquier subconjunto de `firstName`, `lastName`, `email`, `phone`,
`timezone`, `baseCurrencyCode` y `language`, con las reglas de formato del alta. Un campo ausente o en
`null` SHALL conservar su valor. `lastName` y `phone` en blanco SHALL borrar el valor. La respuesta
SHALL ser 200 con el perfil tal como quedó.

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

## ADDED Requirements

### Requirement: Cambio del idioma desde el perfil
`language` en el parche SHALL cambiar el idioma del usuario a `es` o `en`, sin distinguir mayúsculas,
y SHALL guardarse en minúsculas. Un parche que solo trae `language` SHALL ser válido. Mandar el idioma
actual, en cualquier caja, SHALL responder 200 sin cambiar el idioma ni ninguna categoría.

#### Scenario: Solo el idioma
- **WHEN** un usuario con idioma `es` manda `{"language": "EN"}`
- **THEN** la respuesta es 200 con `language` `en`, y `GET /api/users/me` trae `en`

#### Scenario: Idioma junto con otro campo
- **WHEN** un usuario con idioma `en` manda `{"firstName": "Ana", "language": "es"}`
- **THEN** la respuesta es 200 con `firstName` `Ana` y `language` `es`

#### Scenario: El mismo idioma
- **WHEN** un usuario con idioma `es` manda `{"language": "Es"}`
- **THEN** la respuesta es 200 con `language` `es`, y sus categorías no cambian

#### Scenario: Cambiar el idioma sin credenciales
- **WHEN** se pide `PATCH /api/users/me` con `{"language": "en"}` sin cabecera `Authorization`
- **THEN** la respuesta es 401 con un error `UNAUTHENTICATED` en el campo `authorization`

### Requirement: Cambiar el idioma renombra las categorías de respaldo
Al cambiar a un idioma distinto del actual, cada una de las dos categorías de respaldo vivas del
usuario SHALL tomar el nombre de la categoría de respaldo de su mismo tipo en la semilla del idioma
nuevo, conservando su id, icono, color, orden y movimientos. Si el usuario ya tiene otra categoría viva
con ese nombre, sin distinguir mayúsculas, esa de respaldo SHALL conservar el suyo y el idioma SHALL
cambiar igual. Las demás categorías MUST NOT cambiar.

#### Scenario: De español a inglés
- **WHEN** un usuario con idioma `es` y sus categorías de la semilla manda `{"language": "en"}`
- **THEN** en `GET /api/categories` su `Otros gastos` se llama `Other expenses` y su `Otros ingresos` `Other income`, con el mismo `id`, `icon` y `color` e `isFallback` `true`, y `Mercado` sigue llamándose `Mercado`

#### Scenario: De inglés a español
- **WHEN** un usuario con idioma `en` y sus categorías de la semilla manda `{"language": "es"}`
- **THEN** en `GET /api/categories` su `Other expenses` se llama `Otros gastos` y su `Other income` `Otros ingresos`, y `Groceries` sigue llamándose `Groceries`

#### Scenario: Otra categoría viva ya tiene el nombre
- **WHEN** un usuario con idioma `en` que creó la categoría `otros gastos` manda `{"language": "es"}`
- **THEN** la respuesta es 200 con `language` `es`, su `Other expenses` conserva ese nombre, su `Other income` pasa a `Otros ingresos` y `otros gastos` no cambia

#### Scenario: Una categoría borrada con el nombre no impide renombrar
- **WHEN** un usuario con idioma `en` que creó y borró la categoría `Otros gastos` manda `{"language": "es"}`
- **THEN** su `Other expenses` pasa a llamarse `Otros gastos`

#### Scenario: Un parche rechazado no renombra
- **WHEN** un usuario con idioma `es` manda `{"language": "en", "phone": "<el celular de otro usuario>"}`
- **THEN** la respuesta es 409 con un error `DUPLICATE_RESOURCE` en el campo `phone`, el idioma sigue en `es` y sus categorías de respaldo conservan sus nombres

### Requirement: Idioma inicial del registro
`POST /api/auth/register` y `POST /api/auth/google/register` SHALL guardar el idioma del usuario nuevo
a partir de `Accept-Language`: `en` si, entre `es` y `en`, el idioma preferido de la cabecera es `en`,
con sus subetiquetas de región y sus pesos; `es` en cualquier otro caso, también sin cabecera o con
una cabecera mal formada.

#### Scenario: Navegador en inglés
- **WHEN** se registra un usuario con `Accept-Language: en-US,en;q=0.9,es;q=0.8`
- **THEN** `GET /api/users/me` del usuario nuevo trae `language` `en`

#### Scenario: Navegador en español con inglés de segunda
- **WHEN** se registra un usuario con `Accept-Language: es-CO,es;q=0.9,en;q=0.8`
- **THEN** el usuario nuevo queda con `language` `es`

#### Scenario: El inglés es el único admitido de la lista
- **WHEN** se registra un usuario con `Accept-Language: fr-FR,fr;q=0.9,en;q=0.5`
- **THEN** el usuario nuevo queda con `language` `en`

#### Scenario: El peso decide sobre el orden
- **WHEN** se registra un usuario con `Accept-Language: en;q=0.4,es;q=0.6`
- **THEN** el usuario nuevo queda con `language` `es`

#### Scenario: Sin cabecera, sin idioma admitido o mal formada
- **WHEN** se registra un usuario sin `Accept-Language`, con `Accept-Language: fr`, con `Accept-Language: *` o con `Accept-Language: en;q=abc`
- **THEN** el registro responde como sin la cabecera y el usuario nuevo queda con `language` `es`

#### Scenario: Registro con Google en inglés
- **WHEN** se registra con Google un ID token válido de un correo admitido sin cuenta, con `Accept-Language: en-GB`
- **THEN** la respuesta es 201 y `GET /api/users/me` con el `accessToken` recibido trae `language` `en`
