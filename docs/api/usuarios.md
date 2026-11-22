# Contrato del API — usuarios

Parte del [contrato del API](contrato-api.md). Lo común a todos los endpoints —URL base, formato,
autenticación y errores— está en [generalidades.md](generalidades.md).

### `GET /api/users/me`

El perfil del usuario del token. **Bearer.**

**200 OK**

```json
{
  "id": "0199a1b2-3c4d-7e5f-8a9b-0c1d2e3f4a5b",
  "email": "ana@correo.com",
  "firstName": "Ana",
  "lastName": "Pérez",
  "phone": "+573001234567",
  "baseCurrencyCode": "COP",
  "timezone": "America/Bogota",
  "language": "es",
  "dateFormat": "dmy",
  "numberFormat": "dot-comma",
  "hasPassword": true,
  "googleLinked": false,
  "telegramLinked": false,
  "plan": "FREE"
}
```

`lastName` y `phone` pueden venir en `null`. `language` (FIN-188) es `es` o `en`, nunca `null`: el idioma
que eligió el usuario, o el que se tomó de `Accept-Language` al registrarse
([auth.md](auth.md)); los usuarios anteriores quedaron en `es`. También viene en las respuestas de
`PATCH /users/me`, `PATCH /users/me/preferences` y de `DELETE /users/me/telegram`. La respuesta nunca trae la contraseña, su hash, el
identificador de la cuenta Google ni el del chat de Telegram.

`dateFormat` y `numberFormat` (FIN-233) son cómo el usuario quiere ver las fechas y los números, nunca
`null`:

| `dateFormat` | Patrón |
|---|---|
| `dmy` | `dd/MM/yyyy` |
| `mdy` | `MM/dd/yyyy` |
| `iso` | `yyyy-MM-dd` |
| `dmy-text` | `dd/MMM/yyyy` |

| `numberFormat` | Ejemplo |
|---|---|
| `dot-comma` | `1.234.567,89` |
| `comma-dot` | `1,234,567.89` |

Los usuarios anteriores quedaron en `dmy` y `dot-comma`. El API sigue enviando las fechas (`yyyy-MM-dd`)
y los montos (números JSON) igual: darles el formato es del cliente. También vienen en las respuestas
de `PATCH /users/me`, `PATCH /users/me/preferences` y de `DELETE /users/me/telegram`.

`telegramLinked` (FIN-60) es `true` si el usuario vinculó un chat del bot de Telegram con el enlace
que pide en [`POST /api/users/me/telegram/link`](#post-apiusersmetelegramlink) y compartiendo su
contacto **y** su `phone` sigue en la lista de admitidos. Es el mismo criterio con el que el bot
atiende cada mensaje: si el teléfono sale de la lista, el campo pasa a `false` y el bot trata el chat
como sin vincular desde el siguiente mensaje. Cómo se vincula está en [telegram.md](telegram.md).

`plan` (FIN-31, FIN-176) es `FREE`, `COURTESY` o `PAID`. `COURTESY` y `PAID` dan acceso total:
`COURTESY` es el que el dueño asigna a mano, con o sin fecha de fin, y `PAID` el de pago (hoy no lo
tiene nadie). Un plan con fecha de fin vencida sale `FREE`; la fecha de fin no se expone. Un usuario
que acaba de registrarse, por correo o con Google, es `FREE`. **Comparar contra `PAID` para decidir el
acceso es un error**: el acceso total es cualquier valor distinto de `FREE`. Se calcula en cada petición y no viaja en el token: un cambio aplica en la petición siguiente,
sin renovar la sesión. También viene en las respuestas de `PATCH /users/me`,
`PATCH /users/me/preferences` y de `DELETE /users/me/telegram`. Un cliente que no lo conozca puede ignorarlo.

`hasPassword` y `googleLinked` dicen con qué métodos entra el usuario (FIN-53):

| `hasPassword` | `googleLinked` | El usuario | Qué ofrece el cliente |
|---|---|---|---|
| `true` | `false` | Se registró con correo y contraseña y nunca entró con Google | Cambiar la contraseña |
| `false` | `true` | Se registró con Google | Definir la primera contraseña con [`POST /users/me/password`](#post-apiusersmepassword) |
| `true` | `true` | Tiene los dos: la primera entrada con Google vinculó su cuenta, o definió una contraseña | Cambiar la contraseña |

**Errores:** 401 `UNAUTHENTICATED` también si el usuario fue desactivado o borrado y su token
todavía no vence: el cliente lo trata como cualquier otro 401 y vuelve al login.

### `PATCH /api/users/me`

Modifica el perfil del usuario del token. **Bearer.** Se envían solo los campos que cambian.

**Parche**

| Campo | Tipo | Reglas |
|---|---|---|
| `firstName` | string | Hasta 100 caracteres, no en blanco. Se recorta |
| `lastName` | string | Hasta 100 caracteres. **En blanco lo borra** |
| `email` | string | Formato de correo, hasta 255 caracteres, no en blanco. Se guarda en minúsculas. **Si cambia, exige `currentPassword`** |
| `phone` | string | Las reglas del alta: `+` e indicativo (`+573001234567`). **En blanco lo borra** |
| `timezone` | string | Zona IANA, no en blanco |
| `currentPassword` | string | La contraseña actual. Solo se mira si el correo cambia |

- **Ausente o `null` es "no cambia".** Para vaciar el apellido o el celular se manda el texto en
  blanco (`""`).
- **El idioma, los formatos y la moneda base ya no se cambian aquí** (FIN-255): van por
  [`PATCH /users/me/preferences`](#patch-apiusersmepreferences). `language`, `dateFormat`, `numberFormat` y
  `baseCurrencyCode` se ignoran como cualquier campo desconocido: ni se validan ni cambian nada.
- Dos parches que se solapan guardan los dos si tocan campos distintos; sobre un mismo campo queda el
  último que se guarde. Cada respuesta muestra la fila tal como quedó con ese parche, así que la del
  primero puede no traer el cambio del segundo: el `GET` siguiente trae los dos.
- Un parche sin ningún campo modificable es 400 en `body`. `currentPassword` no cuenta, y tampoco los
  cuatro campos de preferencias que se ignoran: `{"baseCurrencyCode": "USD"}` o `{"language": "en"}`
  solos son un parche vacío.
- El correo cuenta como cambiado si difiere del guardado después de recortarlo y pasarlo a
  minúsculas. Mandar el mismo en otra caja no exige la contraseña.
- Cambiar el correo no invalida el token: sigue sirviendo hasta que vence.
- **Cambiar el `phone` desvincula el chat de Telegram** (FIN-60), porque el chat se verificó con el
  teléfono anterior: la respuesta trae `telegramLinked` en `false`. Borrarlo también desvincula;
  mandar el mismo `phone` no. Para volver a vincular, el usuario pide otro enlace con
  [`POST /users/me/telegram/link`](#post-apiusersmetelegramlink) y lo abre en el bot. Si el chat estaba vinculado, el bot le avisa que se desvinculó (FIN-148); un fallo de ese
  aviso no cambia la respuesta.

**Orden de los errores.** Sale solo el primer paso que falle, y ningún error aplica nada:

1. Formato de todos los campos, a la vez (400 en cada campo).
2. Parche vacío (400 en `body`).
3. Si el correo cambia: que el usuario tenga contraseña (409 en `currentPassword`), que la haya
   mandado y sea la correcta (400 en `currentPassword`) y que el correo esté libre (409 en `email`).

El celular no tiene paso de unicidad (FIN-206): dos usuarios pueden declarar el mismo `phone`, y no
hay 409 en `phone`. El número solo debe ser de una cuenta con un chat vinculado a la vez; eso lo
decide la vinculación en el bot, que desvincula a la otra cuenta (ver [telegram.md](telegram.md)).

```json
{
  "firstName": "Ana María",
  "phone": "+573109876543",
  "email": "ana.maria@correo.com",
  "currentPassword": "unaClaveLarga"
}
```

**200 OK** — el perfil completo como quedó, con la forma de `GET /api/users/me`.

**Errores propios**

| HTTP | `code` | `field` | Cuándo |
|---|---|---|---|
| 400 | `VALIDATION_ERROR` | `body` | El parche no trae ningún campo modificable |
| 400 | `VALIDATION_ERROR` | el campo | Formato inválido o campo obligatorio en blanco, uno por campo |
| 400 | `VALIDATION_ERROR` | `currentPassword` | El correo cambia y no vino la contraseña actual |
| 400 | `INVALID_CREDENTIALS` | `currentPassword` | El correo cambia y la contraseña actual no es correcta |
| 409 | `INVALID_STATE` | `currentPassword` | El correo cambia y el usuario no tiene contraseña (`hasPassword: false`), la mande o no |
| 409 | `DUPLICATE_RESOURCE` | `email` | Otro usuario ya usa ese correo, sin distinguir mayúsculas |

**La contraseña equivocada es 400, no 401.** El token es válido: un 401 haría que el cliente cerrara
la sesión de alguien que solo se equivocó al escribir. Se verifica antes que el correo, así que con
la contraseña mal nunca se sabe si el correo nuevo estaba libre.

**Un usuario sin contraseña no puede cambiar el correo** (FIN-53): recibe 409 `INVALID_STATE` en
`currentPassword`, mande o no `currentPassword`, distinto del 400 de la contraseña equivocada. Primero
define una con [`POST /users/me/password`](#post-apiusersmepassword). El resto del perfil lo modifica
sin contraseña.

### `PATCH /api/users/me/preferences`

Modifica las preferencias del usuario del token: el idioma, los formatos de fecha y de números y la
moneda base (FIN-255). **Bearer.** Se envían solo los campos que cambian. No hay `GET
/api/users/me/preferences`: la lectura sigue en [`GET /users/me`](#get-apiusersme), porque una ruta
aparte obligaría al cliente a una segunda carga al entrar.

**Parche**

| Campo | Tipo | Reglas |
|---|---|---|
| `language` | string | `es` o `en`, sin distinguir mayúsculas y sin espacios en el borde; no en blanco. Se guarda en minúsculas |
| `dateFormat` | string | `dmy`, `mdy`, `iso` o `dmy-text`, sin distinguir mayúsculas y sin espacios en el borde; no en blanco. Se guarda en minúsculas |
| `numberFormat` | string | `dot-comma` o `comma-dot`, con las mismas reglas que `dateFormat` |
| `baseCurrencyCode` | string | Código de 3 letras de una moneda **activa** del catálogo, no en blanco. Sin distinguir mayúsculas; se guarda en mayúsculas |

- **Ausente o `null` es "no cambia".**
- Un parche sin ninguna preferencia es 400 en `body`: `{}`, solo campos en `null` o solo campos del
  perfil (`{"firstName": "Otro"}`). Los campos del perfil se ignoran como cualquier campo desconocido, así
  que junto a una preferencia no cambian nada y no dan error. Las cuatro preferencias cuentan, solas o
  juntas: `{"baseCurrencyCode": "USD"}`, `{"language": "en"}` o `{"dateFormat": "iso"}` son un parche válido.
- Dos parches que se solapan guardan los dos si tocan campos distintos, también entre esta ruta y
  `PATCH /users/me`; sobre un mismo campo queda el último que se guarde. Cada respuesta muestra la fila
  tal como quedó con ese parche: el `GET` siguiente trae los dos.

**Cambiar la moneda base** (FIN-29). Es la moneda en que la persona ve todos sus totales: los
reportes, el saldo, el gasto mensual con sus metas y el asistente pasan a darla desde la respuesta
siguiente. No reescribe nada: cada movimiento conserva su monto, y los totales se reconvierten con
la tasa de la fecha de cada movimiento. Los saldos de las cuentas siguen en la moneda de cada cuenta.

- Mandar la moneda que ya tiene es 200 sin efecto: no consulta el catálogo ni las tasas.
- Antes de guardar una moneda distinta de la actual y de `USD`, el API asegura que exista una tasa
  `USD→<moneda>`, con las mismas reglas que `GET /api/exchange-rates` para hoy. Si no hay ninguna
  guardada y el proveedor no responde, es 502 y no se aplica nada del parche.

**Cambiar el idioma** (FIN-188). Cambia el idioma del usuario. Las categorías son datos suyos y no se
traducen, salvo las dos de respaldo (`isFallback`): al pasar a un idioma **distinto** del actual toman
el nombre de la categoría de respaldo de su mismo tipo en la semilla del idioma nuevo (`Otros gastos` y
`Otros ingresos` en `es`; `Other expenses` y `Other income` en `en`), con el mismo `id`, icono, color,
orden y movimientos.

- Mandar el idioma que ya tiene, en cualquier caja, es 200 sin efecto: no renombra nada.
- **Si el usuario ya tiene otra categoría viva con ese nombre** (sin distinguir mayúsculas), la de
  respaldo conserva el suyo y el idioma cambia igual: cada una de las dos se resuelve por separado.
  Una categoría borrada con ese nombre no cuenta.
- El renombre ocurre en la misma transacción que el cambio del idioma: un parche rechazado, como el de
  una moneda inactiva que viaja con el idioma, no cambia el idioma ni renombra.
- Las demás categorías no cambian.

**Cambiar los formatos** (FIN-233). `dateFormat` y `numberFormat` cambian cómo el usuario ve las fechas
y los números; el API sigue enviándolos igual ([`GET /users/me`](#get-apiusersme)). Un parche que solo
trae uno de los dos es válido y conserva el otro y el idioma.

- **No renombra categorías**: solo el cambio de idioma lo hace.
- **Cambiar el idioma no cambia los formatos**: después del registro son independientes. Un usuario con
  `iso` y `comma-dot` que manda `{"language": "en"}` los conserva.

**Orden de los errores.** Sale solo el primer paso que falle, y ningún error aplica nada:

1. Formato de todos los campos, a la vez (400 en cada campo).
2. Parche vacío (400 en `body`).
3. Moneda inexistente o inactiva (400 en `baseCurrencyCode`).
4. Tasa de la moneda nueva (502 en `server`).

```json
{
  "language": "en",
  "dateFormat": "iso",
  "baseCurrencyCode": "EUR"
}
```

**200 OK** — el perfil completo como quedó, con la forma de `GET /api/users/me`.

**Errores propios**

| HTTP | `code` | `field` | Cuándo |
|---|---|---|---|
| 400 | `VALIDATION_ERROR` | `body` | El parche no trae ninguna preferencia |
| 400 | `VALIDATION_ERROR` | `language` | No es `es` ni `en`, va en blanco o trae espacios en el borde |
| 400 | `VALIDATION_ERROR` | `dateFormat` | No es `dmy`, `mdy`, `iso` ni `dmy-text`, va en blanco o trae espacios en el borde |
| 400 | `VALIDATION_ERROR` | `numberFormat` | No es `dot-comma` ni `comma-dot`, va en blanco o trae espacios en el borde |
| 400 | `VALIDATION_ERROR` | `baseCurrencyCode` | En blanco o mal formada; o no existe en el catálogo o está inactiva |
| 502 | `EXTERNAL_SERVICE_ERROR` | `server` | La moneda nueva no tiene ninguna tasa guardada y el proveedor no respondió. Se puede reintentar |

### `DELETE /api/users/me/telegram`

Desvincula el chat de Telegram del usuario del token (FIN-148). **Bearer.** Sin cuerpo.

| Query param | Tipo | Reglas |
|---|---|---|
| `removePhone` | boolean | Opcional, `false` si falta. `true` o `false` sin distinguir mayúsculas. Con `true` también deja `phone` en `null` |

- No exige acceso total (FIN-171): un usuario gratis puede desvincular su chat para liberar el número.
- Solo desvincular conserva el `phone`: el usuario vuelve a vincular el chat pidiendo otro enlace
  con [`POST /users/me/telegram/link`](#post-apiusersmetelegramlink) y abriéndolo en el bot.
- Con `removePhone=true` el chat no se puede volver a vincular hasta que el usuario guarde otra vez
  un celular con `PATCH /api/users/me`.
- Si el chat estaba vinculado, el bot le avisa en ese chat que se desvinculó y se olvida la
  aclaración pendiente del asistente en el canal de Telegram; la del chat web sigue. Un fallo del
  aviso no cambia la respuesta.
- Sin chat vinculado responde lo mismo, sin error y sin aviso.
- La lista de admitidos no cambia, ni siquiera al borrar el celular.

**200 OK** — el perfil como quedó, con la forma de `GET /api/users/me`.

**Errores propios**

| HTTP | `code` | `field` | Cuándo |
|---|---|---|---|
| 400 | `VALIDATION_ERROR` | `removePhone` | No es `true` ni `false`. No se toca nada |
| 401 | `UNAUTHENTICATED` | `authorization` | Sin Bearer, con el Basic compartido, o el usuario fue desactivado o borrado |

### `POST /api/users/me/telegram/link`

Pide el enlace que abre el bot y vincula el chat del usuario del token (FIN-206). **Bearer.** Sin
cuerpo: el usuario sale del token.

```json
{
  "url": "https://t.me/<bot>?start=<token>",
  "expiresAt": "2026-11-13T15:10:00Z"
}
```

**200 OK**

| Campo | Tipo | Qué es |
|---|---|---|
| `url` | string | `https://t.me/<bot>?start=<token>`. El `<bot>` es `TELEGRAM_BOT_USERNAME`. El token son 43 caracteres de `A-Za-z0-9_-`, de un solo uso |
| `expiresAt` | string | El vencimiento, en UTC (ISO-8601). Son 10 minutos desde el pedido (`TELEGRAM_ENLACE_VIGENCIA`) |

- **Un pedido nuevo invalida el anterior**: el usuario tiene un solo pedido, y pedir otro reemplaza el
  token y quita el chat que lo hubiera abierto. Abrir el viejo en el bot responde que el enlace no sirve.
- Un pedido rechazado (403 o 409) no crea ni reemplaza nada: el token anterior sigue como estaba.
- Pedirlo con el chat ya vinculado es válido y no cambia la vinculación; sirve para mover la cuenta a
  otro chat.
- El enlace solo se abre en el bot y se completa con el contacto propio del `phone` de esta cuenta;
  ver *Vincular el chat* en [telegram.md](telegram.md).

**Orden de los errores.** Sale solo el primer paso que falle y ningún error crea un pedido:

1. Bearer válido (401).
2. Acceso total (403 en `plan`). Va antes que el celular: a un usuario gratis no le sirve agregarlo.
3. Un `phone` en el perfil que esté en la lista de admitidos (409 en `phone`).

**Errores propios**

| HTTP | `code` | `field` | Cuándo |
|---|---|---|---|
| 401 | `UNAUTHENTICATED` | `authorization` | Sin Bearer, con el Basic compartido, o el usuario fue desactivado o borrado |
| 403 | `FULL_ACCESS_REQUIRED` | `plan` | El plan efectivo es `FREE`, tenga o no celular |
| 409 | `INVALID_STATE` | `phone` | El usuario no tiene `phone`, o su `phone` no está en la lista de admitidos. `Para vincular Telegram hace falta un celular admitido en tu perfil` (`To link Telegram your profile needs an approved phone number` en inglés) |

### `PUT /api/users/me/password`

Cambia la contraseña del usuario del token. **Bearer.**

**Cuerpo**

| Campo | Tipo | Obligatorio | Reglas |
|---|---|---|---|
| `currentPassword` | string | sí | La contraseña actual |
| `newPassword` | string | sí | Las reglas del alta: al menos 8 caracteres y no más de 72 bytes en UTF-8 |

```json
{ "currentPassword": "unaClaveLarga", "newPassword": "otraClaveLarga" }
```

**204 No Content** — sin cuerpo. Desde ese momento el login funciona con la nueva y no con la
anterior, y **todas las sesiones del usuario quedan cerradas** (FIN-47): todo access y todo refresh
emitido antes del cambio, incluido el access con el que se pidió, responde 401. El 204 no trae
tokens nuevos: el cliente vuelve al login. Un cambio rechazado no cierra ninguna sesión.

**Errores propios**

| HTTP | `code` | `field` | Cuándo |
|---|---|---|---|
| 400 | `VALIDATION_ERROR` | el campo | Falta una de las dos, o la nueva no cumple las reglas |
| 400 | `INVALID_CREDENTIALS` | `currentPassword` | La contraseña actual no es correcta. 400 y no 401, por lo mismo que en el `PATCH` |
| 409 | `INVALID_STATE` | `currentPassword` | El usuario no tiene contraseña (`hasPassword: false`): la define con [`POST /users/me/password`](#post-apiusersmepassword). No cierra sesiones |

### `POST /api/users/me/password`

Define la **primera** contraseña de un usuario que no tiene ninguna, el que se registró con Google
(FIN-53). **Bearer.** Para que una sesión ajena abierta (un equipo prestado, un token robado) no
baste para quedarse con acceso permanente, exige además confirmar la identidad con Google **en ese
momento**.

**Cuerpo**

| Campo | Tipo | Obligatorio | Reglas |
|---|---|---|---|
| `idToken` | string | sí | Un ID token de Google Identity Services de la cuenta vinculada al usuario, recién emitido (ver abajo) |
| `newPassword` | string | sí | Las reglas del alta: al menos 8 caracteres y no más de 72 bytes en UTF-8 |

```json
{ "idToken": "eyJhbGciOiJSUzI1NiIs...", "newPassword": "unaClaveLarga" }
```

El ID token se obtiene como en el login con Google (ver
[Google Identity Services](auth.md#google-identity-services)) y se verifica igual. Además:

- su emisión (`iat`) tiene que estar a **5 minutos o menos** de la hora del servidor, antes o
  después. El cliente le pide el token a Google **justo al enviar** el formulario, no al abrirlo:
  el token con el que el usuario inició sesión ya no sirve;
- tiene que ser de la cuenta Google vinculada al usuario de la sesión. Cuenta el identificador de
  Google, no el correo.

**204 No Content**, sin cuerpo. Desde ese momento el usuario entra también con su correo y esa
contraseña, y sigue entrando con Google. Como el cambio de contraseña, **cierra todas las sesiones
del usuario**, incluida la del access con el que se pidió: el cliente vuelve al login, con Google o
con la contraseña nueva. Un rechazo no cierra ninguna.

**Errores**, en el orden en que se resuelven:

1. 400 `VALIDATION_ERROR` en `idToken` si falta, y en `newPassword` si falta o no cumple las reglas.
2. 409 `INVALID_STATE` en `newPassword` si el usuario ya tiene contraseña: la cambia con
   [`PUT /users/me/password`](#put-apiusersmepassword) y la actual. Sale sin consultar a Google.
3. 502 `EXTERNAL_SERVICE_ERROR` en `idToken` si no se pudieron obtener las llaves de Google. Se puede
   reintentar.
4. 400 `INVALID_CREDENTIALS` en `idToken` si el token no es válido, se emitió fuera de los 5 minutos
   o es de otra cuenta Google, sin decir cuál. **400 y no 401**: la sesión sigue siendo válida, y un
   401 haría que el cliente la cerrara.
