# Spec Delta

## ADDED Requirements

### Requirement: Modificación parcial de las preferencias
`PATCH /api/users/me/preferences` SHALL aceptar cualquier subconjunto de `language`, `dateFormat`,
`numberFormat` y `baseCurrencyCode`. Un campo ausente o en `null` SHALL conservar su valor. La respuesta
SHALL ser 200 con el perfil completo tal como quedó, con la forma de `GET /api/users/me`.

#### Scenario: Las cuatro preferencias a la vez
- **WHEN** un usuario con idioma `es`, `dateFormat` `dmy`, `numberFormat` `dot-comma` y moneda `COP` manda `{"language": "en", "dateFormat": "iso", "numberFormat": "comma-dot", "baseCurrencyCode": "EUR"}`
- **THEN** la respuesta es 200 con esos cuatro valores y con el resto del perfil sin cambios, incluidos `firstName`, `hasPassword`, `googleLinked`, `telegramLinked` y `plan`

#### Scenario: Un solo campo conserva los demás
- **WHEN** un usuario con idioma `es`, `numberFormat` `dot-comma` y moneda `COP` manda `{"dateFormat": "iso"}`
- **THEN** la respuesta es 200 con `dateFormat` `iso`, `language` `es`, `numberFormat` `dot-comma` y `baseCurrencyCode` `COP`

#### Scenario: Un campo en null no cambia
- **WHEN** un usuario con idioma `es` manda `{"language": null, "dateFormat": "iso"}`
- **THEN** la respuesta es 200 con `language` `es` y `dateFormat` `iso`

#### Scenario: El GET refleja las preferencias
- **WHEN** después de un `PATCH /api/users/me/preferences` el usuario pide `GET /api/users/me`
- **THEN** el perfil es el de la respuesta del `PATCH`

#### Scenario: Sin credenciales
- **WHEN** se pide `PATCH /api/users/me/preferences` sin cabecera `Authorization`
- **THEN** la respuesta es 401 con un error `UNAUTHENTICATED` en el campo `authorization`

#### Scenario: Con el Basic compartido
- **WHEN** se pide `PATCH /api/users/me/preferences` con el Basic de `/auth/*`
- **THEN** la respuesta es 401 con un error `UNAUTHENTICATED` en el campo `authorization` y la cabecera `WWW-Authenticate: Bearer`

#### Scenario: Usuario desactivado con el token vigente
- **WHEN** un usuario desactivado o borrado pide `PATCH /api/users/me/preferences` con un token aún vigente
- **THEN** la respuesta es 401 con un error `UNAUTHENTICATED` en el campo `authorization`, y nada cambia

### Requirement: Formato del parche de preferencias
`baseCurrencyCode` MUST NOT ir en blanco y SHALL ser un código de tres letras. `language` SHALL ser `es` o
`en` en cualquier caja, sin espacios. `dateFormat` y `numberFormat` SHALL ser un valor de su catálogo en
cualquier caja, sin espacios. Un parche sin ninguna preferencia SHALL responder 400 `VALIDATION_ERROR` en
`body`. Ningún error SHALL modificar el perfil.

#### Scenario: Parche vacío
- **WHEN** el cuerpo es `{}` o solo trae campos en `null`
- **THEN** la respuesta es 400 con un error `VALIDATION_ERROR` en el campo `body`

#### Scenario: Solo campos del perfil
- **WHEN** el parche solo trae `{"firstName": "Otro"}`
- **THEN** la respuesta es 400 con un error `VALIDATION_ERROR` en el campo `body`, y el nombre no cambia

#### Scenario: Un campo del perfil junto a una preferencia
- **WHEN** el parche trae `{"firstName": "Otro", "dateFormat": "iso"}`
- **THEN** la respuesta es 200 con `dateFormat` `iso`, y el nombre no cambia

#### Scenario: Moneda en blanco o mal formada
- **WHEN** el parche trae `"baseCurrencyCode": "  "`, `"baseCurrencyCode": "US"` o `"baseCurrencyCode": "U5D"`
- **THEN** la respuesta es 400 con un error `VALIDATION_ERROR` en el campo `baseCurrencyCode`

#### Scenario: Idioma no admitido
- **WHEN** el parche trae `"language": "fr"`, `"language": ""`, `"language": " en "` o `"language": "eng"`
- **THEN** la respuesta es 400 con un error `VALIDATION_ERROR` en el campo `language`, y el perfil no cambia

#### Scenario: Idioma inválido con otro campo válido
- **WHEN** el parche trae `{"dateFormat": "iso", "language": "pt"}`
- **THEN** la respuesta es 400 con un error `VALIDATION_ERROR` en el campo `language`, y el `dateFormat` no cambia

#### Scenario: Formato de fecha no admitido
- **WHEN** el parche trae `"dateFormat": "ymd"`, `"dateFormat": ""`, `"dateFormat": "  "` o `"dateFormat": " iso "`
- **THEN** la respuesta es 400 con un único error `VALIDATION_ERROR` en el campo `dateFormat`, y el perfil no cambia

#### Scenario: Formato de números no admitido
- **WHEN** el parche trae `"numberFormat": "dot"`, `"numberFormat": ""`, `"numberFormat": "  "` o `"numberFormat": " comma-dot "`
- **THEN** la respuesta es 400 con un único error `VALIDATION_ERROR` en el campo `numberFormat`, y el perfil no cambia

#### Scenario: Formato inválido con otro campo válido
- **WHEN** el parche trae `{"language": "en", "dateFormat": "ymd"}`
- **THEN** la respuesta es 400 con un error `VALIDATION_ERROR` en el campo `dateFormat`, y el idioma no cambia

#### Scenario: Varios campos inválidos
- **WHEN** el parche trae `{"language": "fr", "dateFormat": "ymd", "numberFormat": "dot", "baseCurrencyCode": "US"}`
- **THEN** la respuesta es 400 con un error `VALIDATION_ERROR` por cada uno de los cuatro campos

### Requirement: Orden de las validaciones del parche de preferencias
`PATCH /api/users/me/preferences` SHALL resolver los errores en este orden, y responder solo los del primer
paso que falle: formato de todos los campos, parche vacío, moneda base activa y tasa de la moneda nueva. La
tasa MUST NOT buscarse si un paso anterior falla.

#### Scenario: Formato inválido con una moneda inactiva
- **WHEN** el parche trae `"language": "fr"` y `"baseCurrencyCode": "XTS"`
- **THEN** la respuesta es 400 con un error `VALIDATION_ERROR` solo en el campo `language`

#### Scenario: Moneda inactiva no busca la tasa
- **WHEN** el parche trae `{"baseCurrencyCode": "XTS"}`
- **THEN** la respuesta es 400 con un error `VALIDATION_ERROR` en el campo `baseCurrencyCode`, y no se busca ninguna tasa

### Requirement: El parche del perfil no cambia las preferencias
`PATCH /api/users/me` MUST NOT cambiar `language`, `dateFormat`, `numberFormat` ni `baseCurrencyCode`. Esos
campos SHALL ignorarse como cualquier campo desconocido, sin validar su valor.

#### Scenario: Solo preferencias en el parche del perfil
- **WHEN** se pide `PATCH /api/users/me` con `{"language": "en", "dateFormat": "iso", "numberFormat": "comma-dot", "baseCurrencyCode": "EUR"}`
- **THEN** la respuesta es 400 con un error `VALIDATION_ERROR` en el campo `body`, y el perfil no cambia

#### Scenario: Preferencias junto a un campo del perfil
- **WHEN** un usuario con idioma `es`, `dateFormat` `dmy`, `numberFormat` `dot-comma` y moneda `COP` pide `PATCH /api/users/me` con `{"firstName": "Otro", "language": "en", "dateFormat": "iso", "numberFormat": "comma-dot", "baseCurrencyCode": "EUR"}`
- **THEN** la respuesta es 200 con `firstName` `Otro`, `language` `es`, `dateFormat` `dmy`, `numberFormat` `dot-comma` y `baseCurrencyCode` `COP`, y sus categorías de respaldo conservan sus nombres

#### Scenario: Una preferencia inválida en el parche del perfil no se valida
- **WHEN** se pide `PATCH /api/users/me` con `{"firstName": "Otro", "language": "pt", "baseCurrencyCode": "US"}`
- **THEN** la respuesta es 200 con `firstName` `Otro`, y el idioma y la moneda no cambian

### Requirement: Formato de los datos en el parche del perfil
Cada campo enviado a `PATCH /api/users/me` SHALL cumplir el formato del alta. `firstName`, `email` y
`timezone` MUST NOT ir en blanco. Un parche sin ningún campo modificable SHALL responder 400
`VALIDATION_ERROR` en `body`; `currentPassword` no cuenta como campo modificable, ni `language`,
`dateFormat`, `numberFormat` y `baseCurrencyCode`. Ningún error SHALL modificar el perfil.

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

## REMOVED Requirements

### Requirement: Formato del parche del perfil
**Reason**: `PATCH /api/users/me` deja de aceptar `language`, `dateFormat`, `numberFormat` y `baseCurrencyCode` (FIN-232, decisión del 03-11-2026), y seis de sus escenarios solo trataban de esos campos.
**Migration**: Las reglas de esos cuatro campos pasan a *Formato del parche de preferencias*, y las de los demás a *Formato de los datos en el parche del perfil*.

## RENAMED Requirements

- FROM: `### Requirement: Cambio de la moneda base desde el perfil`
- TO: `### Requirement: Cambio de la moneda base desde las preferencias`

- FROM: `### Requirement: Cambio del idioma desde el perfil`
- TO: `### Requirement: Cambio del idioma desde las preferencias`

- FROM: `### Requirement: Cambio de los formatos desde el perfil`
- TO: `### Requirement: Cambio de los formatos desde las preferencias`

## MODIFIED Requirements

### Requirement: Forma del perfil
`GET /api/users/me`, `PATCH /api/users/me` y `PATCH /api/users/me/preferences` SHALL presentar el perfil
como `{id, email, firstName, lastName, phone, baseCurrencyCode, timezone, language, dateFormat,
numberFormat, hasPassword, googleLinked, telegramLinked, plan}`.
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
`PATCH /api/users/me` SHALL aceptar cualquier subconjunto de `firstName`, `lastName`, `email`, `phone` y
`timezone`, con las reglas de formato del alta. Un campo ausente o en `null` SHALL conservar su valor.
`lastName` y `phone` en blanco SHALL borrar el valor. La respuesta SHALL ser 200 con el perfil tal como
quedó.

#### Scenario: Cambiar nombre, celular y zona
- **WHEN** el parche trae `{"firstName": " Ana María ", "phone": "+573109876543", "timezone": "Europe/Madrid"}`
- **THEN** la respuesta es 200 con `firstName` `Ana María`, `phone` `+573109876543` y `timezone` `Europe/Madrid`, y el resto del perfil sin cambios

#### Scenario: Borrar el celular y el apellido
- **WHEN** el parche trae `{"phone": "", "lastName": "  "}`
- **THEN** la respuesta es 200 con `phone` y `lastName` en `null`

#### Scenario: El GET refleja el cambio
- **WHEN** después de un `PATCH` el usuario pide `GET /api/users/me`
- **THEN** el perfil es el de la respuesta del `PATCH`

### Requirement: Cambio de la moneda base desde las preferencias
`baseCurrencyCode` en `PATCH /api/users/me/preferences` SHALL cambiar la moneda en que la persona ve sus
totales, si es el código de una moneda activa del catálogo, sin distinguir mayúsculas y tolerando espacios
en el borde. La moneda SHALL guardarse en mayúsculas y el 200 SHALL traerla. Una moneda inexistente o
inactiva SHALL responder 400 `VALIDATION_ERROR` en `baseCurrencyCode`. Mandar la moneda actual SHALL
responder 200 sin cambiarla y sin buscar tasas.

#### Scenario: Cambio de moneda válido
- **WHEN** un usuario con moneda base `COP` manda `{"baseCurrencyCode": " usd ", "language": "en"}`
- **THEN** la respuesta es 200 con `baseCurrencyCode` `USD` y `language` `en`, y `GET /api/users/me` trae `USD`

#### Scenario: Solo la moneda
- **WHEN** un usuario con moneda base `COP` manda solo `{"baseCurrencyCode": "EUR"}`
- **THEN** la respuesta es 200 con `baseCurrencyCode` `EUR`

#### Scenario: Moneda inactiva
- **WHEN** el parche trae `{"language": "en", "baseCurrencyCode": "XTS"}` con `XTS` inactiva en el catálogo
- **THEN** la respuesta es 400 con un error `VALIDATION_ERROR` en el campo `baseCurrencyCode`, y ni el idioma ni la moneda cambian

#### Scenario: Moneda inexistente
- **WHEN** el parche trae `{"baseCurrencyCode": "XYZ"}`
- **THEN** la respuesta es 400 con un error `VALIDATION_ERROR` en el campo `baseCurrencyCode`

#### Scenario: La misma moneda en otra caja
- **WHEN** un usuario con moneda base `EUR` manda `{"baseCurrencyCode": "eur"}`
- **THEN** la respuesta es 200 con `baseCurrencyCode` `EUR`, sin consultar el catálogo, las tasas guardadas ni el proveedor

### Requirement: La moneda nueva necesita una tasa
Antes de guardar una moneda base distinta de la actual y de `USD`, el sistema SHALL resolver la tasa
`USD→<moneda nueva>` de hoy con las reglas de `tasas-de-cambio`: consulta al proveedor si le falta la
fila de hoy y el límite de consultas lo permite. Si no queda ninguna tasa guardada de esa moneda,
SHALL responder 502 `EXTERNAL_SERVICE_ERROR` en `server`, sin detalle del proveedor, y MUST NOT
aplicar nada del parche.

#### Scenario: Moneda con tasa de hoy guardada
- **WHEN** existe `USD→EUR` de hoy y un usuario con moneda `COP` cambia a `EUR`
- **THEN** la respuesta es 200 con `baseCurrencyCode` `EUR` y el proveedor no se consulta

#### Scenario: Moneda sin la tasa de hoy
- **WHEN** no existe `USD→EUR` de hoy, el proveedor responde EUR 0.8 y un usuario cambia a `EUR`
- **THEN** el proveedor se consulta, queda guardada `USD→EUR` de hoy y la respuesta es 200 con `EUR`

#### Scenario: Moneda sin ninguna tasa y proveedor caído
- **WHEN** no existe ninguna fila `USD→MXN`, el proveedor falla, y el parche trae `{"language": "en", "baseCurrencyCode": "MXN"}`
- **THEN** la respuesta es 502 con un error `EXTERNAL_SERVICE_ERROR` en el campo `server`, la descripción no menciona al proveedor, y ni el idioma ni la moneda cambian

#### Scenario: Cambio a USD
- **WHEN** un usuario con moneda `COP` cambia a `USD`
- **THEN** la respuesta es 200 con `USD` sin buscar tasas: `USD→USD` vale 1

### Requirement: Orden de las validaciones del parche del perfil
`PATCH /api/users/me` SHALL resolver los errores en este orden, y responder solo los del primer paso
que falle: formato de todos los campos, parche vacío, contraseña actual y unicidad del correo, y unicidad
del celular.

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
- **THEN** la respuesta es 409 con un error `DUPLICATE_RESOURCE` en el campo `phone`: la moneda se ignora

### Requirement: Cambio del idioma desde las preferencias
`language` en `PATCH /api/users/me/preferences` SHALL cambiar el idioma del usuario a `es` o `en`, sin
distinguir mayúsculas, y SHALL guardarse en minúsculas. Un parche que solo trae `language` SHALL ser
válido. Mandar el idioma actual, en cualquier caja, SHALL responder 200 sin cambiar el idioma ni ninguna
categoría.

#### Scenario: Solo el idioma
- **WHEN** un usuario con idioma `es` manda `{"language": "EN"}`
- **THEN** la respuesta es 200 con `language` `en`, y `GET /api/users/me` trae `en`

#### Scenario: Idioma junto con otro campo
- **WHEN** un usuario con idioma `en` manda `{"dateFormat": "iso", "language": "es"}`
- **THEN** la respuesta es 200 con `dateFormat` `iso` y `language` `es`

#### Scenario: El mismo idioma
- **WHEN** un usuario con idioma `es` manda `{"language": "Es"}`
- **THEN** la respuesta es 200 con `language` `es`, y sus categorías no cambian

#### Scenario: Cambiar el idioma sin credenciales
- **WHEN** se pide `PATCH /api/users/me/preferences` con `{"language": "en"}` sin cabecera `Authorization`
- **THEN** la respuesta es 401 con un error `UNAUTHENTICATED` en el campo `authorization`

### Requirement: Cambiar el idioma renombra las categorías de respaldo
Al cambiar a un idioma distinto del actual, cada una de las dos categorías de respaldo vivas del
usuario SHALL tomar el nombre de la categoría de respaldo de su mismo tipo en la semilla del idioma
nuevo, conservando su id, icono, color, orden y movimientos, en la misma transacción que el cambio del
idioma. Si el usuario ya tiene otra categoría viva con ese nombre, sin distinguir mayúsculas, esa de
respaldo SHALL conservar el suyo y el idioma SHALL cambiar igual. Las demás categorías MUST NOT cambiar.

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
- **WHEN** un usuario con idioma `es` manda `{"language": "en", "baseCurrencyCode": "XTS"}` con `XTS` inactiva en el catálogo
- **THEN** la respuesta es 400 con un error `VALIDATION_ERROR` en el campo `baseCurrencyCode`, el idioma sigue en `es` y sus categorías de respaldo conservan sus nombres

### Requirement: Cambio de los formatos desde las preferencias
`dateFormat` y `numberFormat` en `PATCH /api/users/me/preferences` SHALL cambiar el formato
correspondiente, sin distinguir mayúsculas, y SHALL guardarse en minúsculas. Un parche que solo trae uno de
los dos SHALL ser válido y SHALL conservar el otro y `language`. Cambiar un formato MUST NOT renombrar
ninguna categoría.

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
- **WHEN** se pide `PATCH /api/users/me/preferences` con `{"dateFormat": "iso"}` sin cabecera `Authorization`
- **THEN** la respuesta es 401 con un error `UNAUTHENTICATED` en el campo `authorization`

#### Scenario: Cambiar los formatos con el Basic compartido
- **WHEN** se pide `PATCH /api/users/me/preferences` con `{"dateFormat": "iso"}` con el Basic de `/auth/*`
- **THEN** la respuesta es 401 con un error `UNAUTHENTICATED` en el campo `authorization` y la cabecera `WWW-Authenticate: Bearer`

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
- **WHEN** se solapan un `PATCH /api/users/me/preferences` con `{"dateFormat": "iso"}` y un `PATCH /api/users/me` con `{"firstName": "Otro", "phone": "<el celular de otro usuario>"}`
- **THEN** el primero responde 200, el segundo 409 con un error `DUPLICATE_RESOURCE` en el campo `phone`
- **AND** `GET /api/users/me` trae `dateFormat` `iso` y el `firstName` y el `phone` de antes
