# usuarios Specification

## Purpose
Los datos del propio usuario: qué acepta el alta, cómo se leen y se modifican desde el perfil y cómo
se cambia la contraseña. El usuario siempre sale del token, nunca de la URL.

## Requirements

### Requirement: Celular en el alta
`POST /api/auth/register` SHALL aceptar `phone` opcional en formato internacional E.164: un `+`, un
primer dígito de 1 a 9 y de 7 a 15 dígitos en total, sin espacios ni separadores, tolerando espacios
en el borde, que se recortan. El celular SHALL guardarse con el `+`. La respuesta del alta SHALL
incluir `phone`, en `null` si no vino.

#### Scenario: Alta con celular
- **WHEN** el alta trae `"phone": " +573001234567 "` con el resto de campos válidos
- **THEN** la respuesta es 201 con `phone` `+573001234567`

#### Scenario: Alta sin celular
- **WHEN** el alta no trae `phone`
- **THEN** la respuesta es 201 con `phone` en `null`

#### Scenario: Celular mal formado en el alta
- **WHEN** el alta trae `"phone": "300 123"` o `"phone": "abc1234567"`
- **THEN** la respuesta es 400 con un error `VALIDATION_ERROR` en el campo `phone` y el usuario no se crea

#### Scenario: Celular sin indicativo en el alta
- **WHEN** el alta trae `"phone": "3001234567"`
- **THEN** la respuesta es 400 con un error `VALIDATION_ERROR` en el campo `phone` y el usuario no se crea

#### Scenario: Celular con separadores en el alta
- **WHEN** el alta trae `"phone": "+57 300 123 4567"` o `"phone": "+57-3001234567"`
- **THEN** la respuesta es 400 con un error `VALIDATION_ERROR` en el campo `phone` y el usuario no se crea

#### Scenario: Indicativo que empieza por cero
- **WHEN** el alta trae `"phone": "+0573001234567"`
- **THEN** la respuesta es 400 con un error `VALIDATION_ERROR` en el campo `phone` y el usuario no se crea

#### Scenario: Celular con más de 15 dígitos
- **WHEN** el alta trae `"phone": "+5730012345678901"`
- **THEN** la respuesta es 400 con un error `VALIDATION_ERROR` en el campo `phone` y el usuario no se crea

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

### Requirement: El perfil es el del usuario del token
Las rutas de `/api/users/me` SHALL operar sobre el usuario del `sub` del token y SHALL exigir Bearer.
Sin credencial o con el Basic compartido SHALL responder 401 `UNAUTHENTICATED` en `authorization`.
Un token válido de un usuario desactivado o borrado SHALL responder 401 `UNAUTHENTICATED` en
`authorization`.

#### Scenario: Sin credenciales
- **WHEN** se pide `GET /api/users/me`, `PATCH /api/users/me`, `PUT /api/users/me/password` o `POST /api/users/me/password` sin cabecera `Authorization`
- **THEN** la respuesta es 401 con un error `UNAUTHENTICATED` en el campo `authorization`

#### Scenario: Con el Basic compartido
- **WHEN** se pide cualquiera de esas rutas con el Basic de `/auth/*`
- **THEN** la respuesta es 401 con un error `UNAUTHENTICATED` en el campo `authorization` y la cabecera `WWW-Authenticate: Bearer`

#### Scenario: Token de un usuario desactivado
- **WHEN** un usuario con `is_active` en falso, o con `deleted_at`, pide `GET /api/users/me` con un token aún vigente
- **THEN** la respuesta es 401 con un error `UNAUTHENTICATED` en el campo `authorization`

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

### Requirement: Cambiar el correo exige la contraseña actual
Si `email`, normalizado en minúsculas y sin espacios, difiere del actual, el parche SHALL traer
`currentPassword` y SHALL coincidir con la contraseña del usuario. El correo nuevo SHALL estar libre
sin distinguir mayúsculas. Si vuelve a ser el mismo correo, no SHALL exigirse la contraseña.

#### Scenario: Cambio de correo con la contraseña correcta
- **WHEN** el parche trae `{"email": " Nuevo@Correo.com ", "currentPassword": "<la actual>"}`
- **THEN** la respuesta es 200 con `email` `nuevo@correo.com`, y el login con el correo nuevo y la misma contraseña funciona

#### Scenario: Cambio de correo sin la contraseña
- **WHEN** el parche trae un `email` distinto del actual sin `currentPassword`
- **THEN** la respuesta es 400 con un error `VALIDATION_ERROR` en el campo `currentPassword` y el correo no cambia

#### Scenario: Cambio de correo con la contraseña equivocada
- **WHEN** el parche trae un `email` distinto del actual y un `currentPassword` que no es la contraseña
- **THEN** la respuesta es 400 con un error `INVALID_CREDENTIALS` en el campo `currentPassword` y el correo no cambia

#### Scenario: El mismo correo en otra caja
- **WHEN** el parche trae el correo actual en mayúsculas y sin `currentPassword`
- **THEN** la respuesta es 200 y el correo sigue igual, en minúsculas

#### Scenario: Correo de otro usuario
- **WHEN** el parche trae, con la contraseña correcta, un correo que ya usa otro usuario, en cualquier caja
- **THEN** la respuesta es 409 con un error `DUPLICATE_RESOURCE` en el campo `email` y el correo no cambia

### Requirement: Cambio de contraseña
`PUT /api/users/me/password` SHALL recibir `{currentPassword, newPassword}`, los dos obligatorios.
`newPassword` sigue las reglas del alta: al menos 8 caracteres y no más de 72 bytes en UTF-8. Si
`currentPassword` coincide, SHALL guardar la nueva y responder 204 sin cuerpo. Un cambio correcto
SHALL cerrar todas las sesiones del usuario: el access con el que se pidió y todo access y refresh
emitidos antes dejan de servir, como describe la capacidad `auth`. Un cambio rechazado no cierra
ninguna.

#### Scenario: Cambio correcto
- **WHEN** el usuario envía su contraseña actual y una nueva de 12 caracteres
- **THEN** la respuesta es 204, el login con la nueva funciona y con la anterior da 401 `INVALID_CREDENTIALS`

#### Scenario: El token del cambio deja de servir
- **WHEN** después de un cambio correcto el usuario pide `GET /api/users/me` con el mismo access con el que cambió la contraseña
- **THEN** la respuesta es 401 con un error `UNAUTHENTICATED` en el campo `authorization`

#### Scenario: Contraseña actual equivocada
- **WHEN** `currentPassword` no es la contraseña del usuario
- **THEN** la respuesta es 400 con un error `INVALID_CREDENTIALS` en el campo `currentPassword`, la contraseña no cambia y el access con el que se pidió sigue sirviendo

#### Scenario: Contraseña nueva que no cumple las reglas
- **WHEN** `newPassword` tiene 7 caracteres o pasa de 72 bytes
- **THEN** la respuesta es 400 con un error `VALIDATION_ERROR` en el campo `newPassword`

#### Scenario: Faltan campos
- **WHEN** el cuerpo no trae `currentPassword` o `newPassword`
- **THEN** la respuesta es 400 con un error `VALIDATION_ERROR` en cada campo que falta

### Requirement: Alta solo para correos admitidos
Con la restricción encendida, `POST /api/auth/register` SHALL crear el usuario solo si su correo,
recortado y en minúsculas, está en la lista de admitidos, como correo exacto o porque la lista
admite su dominio completo. Un correo que no esté admitido MUST recibir 403
`REGISTRATION_NOT_ALLOWED` en el campo `email`, y no se crean ni el usuario ni sus categorías.

#### Scenario: Correo admitido de forma exacta, escrito con mayúsculas
- **WHEN** la lista admite `invitado@financeapp.local` y el alta trae `"email": "Invitado@FinanceApp.LOCAL"` con el resto de campos válidos
- **THEN** la respuesta es 201 con `email` `invitado@financeapp.local`

#### Scenario: Correo admitido por su dominio
- **WHEN** la lista admite `@bruno.local` y el alta trae `"email": "registro-1@bruno.local"` con el resto de campos válidos
- **THEN** la respuesta es 201

#### Scenario: Correo no admitido
- **WHEN** la lista no admite ni `fuera@no-admitido.local` ni su dominio, y el alta trae ese correo con el resto de campos válidos
- **THEN** la respuesta es 403 con un error `REGISTRATION_NOT_ALLOWED` en el campo `email`
- **AND** un login con ese correo y esa contraseña responde 401 `INVALID_CREDENTIALS`, porque el usuario no se creó

#### Scenario: Un dominio admitido no admite sus subdominios
- **WHEN** la lista admite `@bruno.local` y el alta trae `"email": "ana@otro.bruno.local"`
- **THEN** la respuesta es 403 con un error `REGISTRATION_NOT_ALLOWED` en el campo `email`

#### Scenario: Sin credencial
- **WHEN** se pide el alta de un correo no admitido sin cabecera `Authorization`, o con un Bearer válido
- **THEN** la respuesta es 401 `UNAUTHENTICATED`, no 403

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

### Requirement: La restricción del alta se apaga por configuración
La restricción del alta SHALL estar encendida salvo que la configuración la apague de forma
explícita. Apagada, `POST /api/auth/register` MUST aceptar cualquier correo que cumpla las demás
reglas, sin consultar la lista.

#### Scenario: Restricción apagada
- **WHEN** la restricción está apagada y el alta trae un correo que la lista no admite, con el resto de campos válidos
- **THEN** la respuesta es 201

#### Scenario: Sin configuración explícita
- **WHEN** la aplicación arranca sin definir la restricción
- **THEN** la restricción queda encendida

### Requirement: El login no consulta la lista de admitidos
`POST /api/auth/login` MUST NOT consultar la lista de admitidos: un usuario activo que se registró
inicia sesión aunque su correo ya no esté en la lista. Para cortarle el acceso se desactiva el
usuario.

#### Scenario: Usuario registrado cuyo correo no está en la lista
- **WHEN** `prueba@financeapp.local`, que existe, está activo y no está en la lista, inicia sesión con su contraseña
- **THEN** la respuesta es 200 con un `accessToken`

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

### Requirement: Un usuario sin contraseña no puede probar la actual
Para un usuario sin contraseña, `PUT /api/users/me/password` y un `PATCH /api/users/me` que cambie el
correo SHALL responder 409 `INVALID_STATE` en `currentPassword`, haya enviado o no `currentPassword`,
sin cambiar nada y sin cerrar sesiones. Es un error distinto del de contraseña equivocada: el usuario
define primero su contraseña con `POST /api/users/me/password`.

#### Scenario: Cambio de contraseña sin tener una
- **WHEN** un usuario registrado con Google pide `PUT /api/users/me/password` con cualquier `currentPassword` y una `newPassword` válida
- **THEN** la respuesta es 409 con un error `INVALID_STATE` en el campo `currentPassword` y el access con el que se pidió sigue sirviendo

#### Scenario: Cambio de correo sin tener contraseña
- **WHEN** un usuario registrado con Google pide `PATCH /api/users/me` con un `email` distinto y cualquier `currentPassword`
- **THEN** la respuesta es 409 con un error `INVALID_STATE` en el campo `currentPassword` y el correo no cambia

#### Scenario: Cambio de correo sin tener contraseña y sin enviarla
- **WHEN** un usuario registrado con Google pide `PATCH /api/users/me` con un `email` distinto y sin `currentPassword`
- **THEN** la respuesta es 409 con un error `INVALID_STATE` en el campo `currentPassword`, no un `VALIDATION_ERROR`, y el correo no cambia

#### Scenario: Otros cambios del perfil sin contraseña
- **WHEN** un usuario registrado con Google pide `PATCH /api/users/me` con su mismo correo y un nombre nuevo
- **THEN** la respuesta es 200 con el nombre nuevo

### Requirement: Definir la primera contraseña
`POST /api/users/me/password` SHALL recibir `{idToken, newPassword}`, los dos obligatorios, y con un
ID token de Google aceptado SHALL guardar `newPassword` como la contraseña de un usuario que no tiene
ninguna y responder 204 sin cuerpo. `newPassword` sigue las reglas del alta: al menos 8 caracteres y
no más de 72 bytes en UTF-8. Desde ahí el usuario SHALL entrar también con correo y contraseña.

#### Scenario: Definición correcta
- **WHEN** un usuario registrado con Google envía un ID token recién emitido de su cuenta Google y una `newPassword` de 12 caracteres
- **THEN** la respuesta es 204, y el login con su correo y esa contraseña da 200

#### Scenario: El perfil refleja la contraseña
- **WHEN** después de definirla el usuario hace login y pide `GET /api/users/me`
- **THEN** la respuesta trae `hasPassword` `true` y `googleLinked` `true`

#### Scenario: Sigue entrando con Google
- **WHEN** después de definirla el usuario hace login con Google
- **THEN** la respuesta es 200

#### Scenario: Contraseña nueva que no cumple las reglas
- **WHEN** `newPassword` tiene 7 caracteres o pasa de 72 bytes
- **THEN** la respuesta es 400 con un error `VALIDATION_ERROR` en el campo `newPassword`

#### Scenario: Faltan campos
- **WHEN** el cuerpo no trae `idToken` o `newPassword`
- **THEN** la respuesta es 400 con un error `VALIDATION_ERROR` en cada campo que falta

### Requirement: La primera contraseña exige confirmar la identidad con Google
El ID token SHALL pasar la verificación de Google del login con Google, su emisión SHALL estar a 5
minutos o menos de la hora actual, antes o después, y su identificador SHALL ser el de la cuenta
Google vinculada al usuario del token de sesión. Si no, SHALL responder 400 `INVALID_CREDENTIALS` en `idToken`, sin decir cuál falló, sin
guardar nada y sin cerrar sesiones. Es 400 y no 401: el access con el que se pidió sigue siendo válido.

#### Scenario: Token que no es de Google
- **WHEN** el `idToken` no es un ID token de Google válido
- **THEN** la respuesta es 400 con un error `INVALID_CREDENTIALS` en el campo `idToken`, y el access con el que se pidió sigue sirviendo

#### Scenario: Token emitido hace más de 5 minutos
- **WHEN** el `idToken` es válido y de la cuenta vinculada pero se emitió hace 10 minutos
- **THEN** la respuesta es 400 con un error `INVALID_CREDENTIALS` en el campo `idToken` y la contraseña no se define

#### Scenario: Token con la emisión una hora adelante
- **WHEN** el `idToken` es válido y de la cuenta vinculada pero su emisión está una hora después de la hora actual
- **THEN** la respuesta es 400 con un error `INVALID_CREDENTIALS` en el campo `idToken` y la contraseña no se define

#### Scenario: Token de otra cuenta Google
- **WHEN** el `idToken` es válido y reciente pero de una cuenta Google distinta de la vinculada al usuario
- **THEN** la respuesta es 400 con un error `INVALID_CREDENTIALS` en el campo `idToken` y la contraseña no se define

### Requirement: Solo un usuario sin contraseña define la primera
Si el usuario ya tiene contraseña, `POST /api/users/me/password` SHALL responder 409 `INVALID_STATE`
en `newPassword`, sin verificar el ID token, sin cambiar la contraseña y sin cerrar sesiones. Ese
usuario cambia la suya con `PUT /api/users/me/password`.

#### Scenario: Usuario con contraseña
- **WHEN** un usuario registrado con correo y contraseña pide `POST /api/users/me/password` con un cuerpo válido
- **THEN** la respuesta es 409 con un error `INVALID_STATE` en el campo `newPassword`, y su contraseña sigue siendo la misma

#### Scenario: Segunda definición
- **WHEN** un usuario que ya definió su primera contraseña vuelve a pedir `POST /api/users/me/password`
- **THEN** la respuesta es 409 con un error `INVALID_STATE` en el campo `newPassword`

### Requirement: Definir la primera contraseña cierra las sesiones
Una definición correcta SHALL cerrar todas las sesiones del usuario, como el cambio de contraseña: el
access con el que se pidió y todo access y refresh emitidos antes dejan de servir.

#### Scenario: El token de la definición deja de servir
- **WHEN** después de una definición correcta el usuario pide `GET /api/users/me` con el mismo access con el que la definió
- **THEN** la respuesta es 401 con un error `UNAUTHENTICATED` en el campo `authorization`

#### Scenario: El refresh anterior deja de servir
- **WHEN** después de una definición correcta se pide `POST /api/auth/refresh` con un refresh emitido antes
- **THEN** la respuesta es 401 con un error `UNAUTHENTICATED` en el campo `refreshToken`

### Requirement: Google no disponible al definir la primera contraseña
Si no se pueden obtener las llaves públicas de Google para verificar el ID token,
`POST /api/users/me/password` SHALL responder 502 `EXTERNAL_SERVICE_ERROR` en `idToken`, sin guardar
nada.

#### Scenario: Llaves inalcanzables
- **WHEN** las llaves de Google no responden al verificar el `idToken`
- **THEN** la respuesta es 502 con un error `EXTERNAL_SERVICE_ERROR` en el campo `idToken`

### Requirement: La lista de admitidos acepta teléfonos solo para el bot
La lista de admitidos SHALL aceptar, además de correos y dominios, teléfonos en el mismo formato
E.164 de `phone`, con el `+`. Un teléfono de la lista solo admite vincular un chat de Telegram:
`POST /api/auth/register` MUST NOT tenerlo en cuenta, ni por el correo ni por el `phone` del alta.

#### Scenario: Alta con el celular admitido y el correo no admitido
- **WHEN** la lista admite `+573009990001` pero no el correo `fuera@no-admitido.local` ni su dominio, y el alta trae ese correo con `"phone": "+573009990001"` y el resto de campos válidos
- **THEN** la respuesta es 403 con un error `REGISTRATION_NOT_ALLOWED` en el campo `email`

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

### Requirement: Un usuario gratis puede desvincular Telegram
`DELETE /api/users/me/telegram` MUST NOT exigir acceso total: un usuario con el plan efectivo `FREE`
SHALL poder desvincular su chat, con o sin `removePhone`, igual que uno con acceso total, para liberar
el número aunque el bot ya no le responda.

#### Scenario: Desvincular siendo gratis
- **WHEN** Bea, gratis, con `telegramLinked` `true` y `phone` `+573009990007`, pide
  `DELETE /api/users/me/telegram`
- **THEN** la respuesta es 200 con `telegramLinked` `false`, `phone` `+573009990007` y `plan` `FREE`

#### Scenario: Desvincular y borrar el celular siendo gratis
- **WHEN** Bea, gratis, pide `DELETE /api/users/me/telegram?removePhone=true`
- **THEN** la respuesta es 200 con `telegramLinked` `false` y `phone` `null`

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
