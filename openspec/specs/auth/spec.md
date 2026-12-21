# auth Specification

## Purpose
Cómo se abre, se renueva y se cierra una sesión del API, y cuándo deja de servir cada token: el access
que autentica las rutas Bearer y el refresh que lo renueva.

## Requirements

### Requirement: El login entrega un access y un refresh
`POST /api/auth/login` con credenciales correctas SHALL responder 200 con `accessToken`, `tokenType`
`Bearer`, `expiresIn`, `refreshToken` y `refreshExpiresIn`. `expiresIn` SHALL valer 3600 y
`refreshExpiresIn` 86400 con la configuración por defecto, los dos en segundos. El refresh SHALL ser
un valor opaco, distinto en cada login.

#### Scenario: Login correcto
- **WHEN** el usuario del escenario hace login con su correo y su contraseña
- **THEN** la respuesta es 200 con `tokenType` `Bearer`, `expiresIn` 3600, `refreshExpiresIn` 86400, un `accessToken` y un `refreshToken` no vacíos

#### Scenario: Dos logins dan refresh distintos
- **WHEN** el mismo usuario hace login dos veces seguidas
- **THEN** los dos `refreshToken` son distintos y los dos sirven para refrescar

### Requirement: Refrescar la sesión
`POST /api/auth/refresh` SHALL recibir `{refreshToken}` y, si el refresh está vigente, responder 200
con la misma forma del login: un access nuevo y un refresh nuevo. El refresh nuevo SHALL vencer en el
mismo instante que el que reemplaza, así que `refreshExpiresIn` nunca crece al refrescar.

#### Scenario: Refresco correcto
- **WHEN** se envía el `refreshToken` recién recibido del login
- **THEN** la respuesta es 200 con `tokenType` `Bearer`, `expiresIn` 3600, un `accessToken` y un `refreshToken` distintos de los anteriores, y `refreshExpiresIn` mayor que 0 y no mayor que el del login

#### Scenario: El access nuevo sirve
- **WHEN** después del refresco se pide `GET /api/users/me` con el `accessToken` nuevo
- **THEN** la respuesta es 200 con el perfil del mismo usuario

#### Scenario: El refresh nuevo sirve para el siguiente refresco
- **WHEN** se refresca con el `refreshToken` que devolvió el refresco anterior
- **THEN** la respuesta es 200 con otro par nuevo y el mismo vencimiento de la sesión

### Requirement: Un refresh que no está vigente se rechaza
`POST /api/auth/refresh` SHALL responder 401 `UNAUTHENTICATED` en el campo `refreshToken`, sin
emitir tokens, si el refresh no existe, ya venció, ya se usó, fue revocado, es de antes del último
cambio de contraseña del usuario o es de un usuario desactivado o borrado. La respuesta MUST NOT
decir cuál de esos casos fue.

#### Scenario: Refresh inexistente
- **WHEN** se envía un `refreshToken` que el API nunca emitió
- **THEN** la respuesta es 401 con un error `UNAUTHENTICATED` en el campo `refreshToken`

#### Scenario: Refresh vencido
- **WHEN** se envía un refresh cuya sesión empezó hace más de 24 horas
- **THEN** la respuesta es 401 con un error `UNAUTHENTICATED` en el campo `refreshToken`

#### Scenario: Refresh de un usuario desactivado
- **WHEN** se envía un refresh vigente de un usuario con `is_active` en falso o con `deleted_at`
- **THEN** la respuesta es 401 con un error `UNAUTHENTICATED` en el campo `refreshToken`

### Requirement: Reusar un refresh cierra la sesión
Un refresh SHALL servir una sola vez. Si se presenta uno que ya se usó, la respuesta SHALL ser 401
`UNAUTHENTICATED` en `refreshToken` y el sistema SHALL revocar también el refresh que lo reemplazó y
cualquier otro vigente de la misma sesión.

#### Scenario: Refresh ya rotado
- **WHEN** se refresca con un refresh y después se vuelve a enviar ese mismo refresh
- **THEN** el segundo envío responde 401 con un error `UNAUTHENTICATED` en el campo `refreshToken`

#### Scenario: El reemplazo queda revocado
- **WHEN** después de ese reuso se envía el refresh que devolvió el primer refresco
- **THEN** la respuesta es 401 con un error `UNAUTHENTICATED` en el campo `refreshToken`

### Requirement: Cerrar sesión
`POST /api/auth/logout` SHALL recibir `{refreshToken}`, revocar ese refresh y todos los de su misma
sesión, y responder 204 sin cuerpo. SHALL responder 204 también si el refresh no existe, ya venció o
ya estaba revocado. Desde que responde, todo access de esa sesión SHALL dejar de servir, también el
que entregó un refresco; las otras sesiones del mismo usuario SHALL seguir sirviendo.

#### Scenario: Logout correcto
- **WHEN** se envía el `refreshToken` vigente de una sesión
- **THEN** la respuesta es 204 sin cuerpo

#### Scenario: El refresh no sirve después del logout
- **WHEN** después del logout se refresca con ese mismo `refreshToken`
- **THEN** la respuesta es 401 con un error `UNAUTHENTICATED` en el campo `refreshToken`

#### Scenario: Logout de un refresh desconocido
- **WHEN** se envía un `refreshToken` que el API nunca emitió
- **THEN** la respuesta es 204 sin cuerpo

#### Scenario: El access no sirve después del logout
- **WHEN** después del logout se pide `GET /api/users/me` con el access que entregó el login de esa sesión
- **THEN** la respuesta es 401 con un error `UNAUTHENTICATED` en el campo `authorization`

#### Scenario: El access de un refresco tampoco sirve después del logout
- **WHEN** una sesión se refresca, se cierra con el refresh nuevo y después se pide `GET /api/users/me` con el access que entregó el refresco
- **THEN** la respuesta es 401 con un error `UNAUTHENTICATED` en el campo `authorization`

#### Scenario: Otra sesión del mismo usuario sigue sirviendo
- **WHEN** un usuario con dos sesiones abiertas con dos logins cierra una y después pide `GET /api/users/me` con el access de la otra
- **THEN** la respuesta es 200 con su perfil

### Requirement: Cuerpo del refresco y del logout
`POST /api/auth/refresh` y `POST /api/auth/logout` SHALL exigir `refreshToken` no vacío. Sin él
SHALL responder 400 `VALIDATION_ERROR` en el campo `refreshToken`, sin tocar ninguna sesión.

#### Scenario: Refresco sin refreshToken
- **WHEN** se pide `POST /api/auth/refresh` con `{}` o con `"refreshToken": "  "`
- **THEN** la respuesta es 400 con un error `VALIDATION_ERROR` en el campo `refreshToken`

#### Scenario: Logout sin refreshToken
- **WHEN** se pide `POST /api/auth/logout` con `{}`
- **THEN** la respuesta es 400 con un error `VALIDATION_ERROR` en el campo `refreshToken`

### Requirement: Refresco y logout usan la credencial Basic
`POST /api/auth/refresh` y `POST /api/auth/logout` SHALL exigir la credencial Basic compartida, como
el login. Sin ella, o con un Bearer, SHALL responder 401 `UNAUTHENTICATED` en `authorization` con la
cabecera `WWW-Authenticate: Basic`, sin tocar ninguna sesión.

#### Scenario: Sin credencial
- **WHEN** se pide `POST /api/auth/refresh` o `POST /api/auth/logout` sin cabecera `Authorization`
- **THEN** la respuesta es 401 con un error `UNAUTHENTICATED` en el campo `authorization` y la cabecera `WWW-Authenticate: Basic`

#### Scenario: Con un Bearer válido
- **WHEN** se pide `POST /api/auth/refresh` con un refresh vigente y un `Authorization: Bearer` válido en vez del Basic
- **THEN** la respuesta es 401 con un error `UNAUTHENTICATED` en el campo `authorization` y el refresh sigue sirviendo

### Requirement: El refresh no se guarda en claro
El sistema MUST NOT guardar el valor del refresh en la base de datos: SHALL guardar solo un hash que
no permita reconstruirlo.

#### Scenario: La base no tiene el refresh
- **WHEN** después de un login se buscan en `finance.refresh_tokens` las filas del usuario
- **THEN** ninguna columna contiene el `refreshToken` que recibió el cliente

### Requirement: Un access solo sirve mientras su sesión siga abierta
Toda ruta Bearer SHALL responder 401 `UNAUTHENTICATED` en `authorization` a un access con firma, emisor y vencimiento válidos si su usuario está desactivado o borrado, cambió la contraseña después de emitirlo, su sesión se cerró, se revocó por reuso o ya venció, o el token no trae marca o identificador de sesión. El cuerpo SHALL ser igual al de cualquier otro 401.

#### Scenario: Access de antes del cambio de contraseña
- **WHEN** un usuario cambia su contraseña y después pide `GET /api/accounts` con el access que tenía antes del cambio
- **THEN** la respuesta es 401 con un error `UNAUTHENTICATED` en el campo `authorization`

#### Scenario: Access de un usuario desactivado en cualquier ruta
- **WHEN** un usuario con `is_active` en falso pide `GET /api/accounts` con un access aún vigente
- **THEN** la respuesta es 401 con un error `UNAUTHENTICATED` en el campo `authorization`

#### Scenario: Access sin marca de sesión
- **WHEN** se pide una ruta Bearer con un token firmado con la clave y el emisor del API, sin vencer, pero sin la marca de sesión
- **THEN** la respuesta es 401 con un error `UNAUTHENTICATED` en el campo `authorization`

#### Scenario: Access que no dice a qué sesión pertenece
- **WHEN** se pide una ruta Bearer con un access firmado por el API, sin vencer y con la marca de sesión del usuario, pero sin la sesión a la que pertenece, como los emitidos antes de este cambio
- **THEN** la respuesta es 401 con un error `UNAUTHENTICATED` en el campo `authorization`, y el refresh de esa sesión sigue sirviendo para refrescar

#### Scenario: Access de una sesión revocada por reuso
- **WHEN** un refresh ya usado se vuelve a enviar y después se pide `GET /api/users/me` con el último access de esa sesión
- **THEN** la respuesta es 401 con un error `UNAUTHENTICATED` en el campo `authorization`

#### Scenario: Access de una sesión vencida
- **WHEN** se pide una ruta Bearer con un access cuya firma y vencimiento propios aún sirven, pero todas las filas vigentes de su sesión en `refresh_tokens` ya superaron `expires_at`
- **THEN** la respuesta es 401 con un error `UNAUTHENTICATED` en el campo `authorization`

### Requirement: El cambio de contraseña cierra las sesiones
Tras un `PUT /api/users/me/password` correcto, todo refresh emitido antes del cambio SHALL responder
401 `UNAUTHENTICATED` en `refreshToken` desde ese momento, y un login nuevo con la contraseña nueva
SHALL abrir una sesión que funciona.

#### Scenario: Refresh de antes del cambio
- **WHEN** un usuario cambia su contraseña y después refresca con el refresh que tenía antes del cambio
- **THEN** la respuesta es 401 con un error `UNAUTHENTICATED` en el campo `refreshToken`

#### Scenario: Sesión nueva tras el cambio
- **WHEN** después del cambio el usuario hace login con la contraseña nueva y refresca con el refresh recibido
- **THEN** las dos respuestas son 200

### Requirement: Registro con Google
`POST /api/auth/google/register` SHALL recibir `{idToken, timezone}`, con `timezone` opcional, y con
un ID token válido de un correo admitido y sin cuenta SHALL crear un usuario sin contraseña asociado
al identificador de Google del token. SHALL responder 201 con la misma forma que el login: un access
y un refresh de una sesión nueva.

#### Scenario: Registro correcto
- **WHEN** se registra un ID token válido de un correo `@bruno.local` sin cuenta, con `timezone` `Europe/Madrid`
- **THEN** la respuesta es 201 con `tokenType` `Bearer`, `expiresIn` 3600, `refreshExpiresIn` 86400, un `accessToken` y un `refreshToken` no vacíos

#### Scenario: El usuario nuevo tiene los datos de Google
- **WHEN** después del registro se pide `GET /api/users/me` con el `accessToken` recibido
- **THEN** la respuesta es 200 con el correo del token en minúsculas, el nombre y el apellido de Google, `timezone` `Europe/Madrid` y `baseCurrencyCode` `COP`

#### Scenario: El usuario nuevo tiene las categorías por defecto
- **WHEN** después del registro se pide `GET /api/categories` con el `accessToken` recibido
- **THEN** la respuesta trae las categorías por defecto

#### Scenario: Registro sin zona
- **WHEN** se registra un ID token válido sin `timezone`
- **THEN** el usuario queda con `timezone` `America/Bogota`

#### Scenario: Google sin nombre de pila
- **WHEN** el ID token no trae nombre de pila ni nombre completo
- **THEN** el usuario queda con la parte del correo anterior a la `@` como nombre

### Requirement: El registro con Google pasa por la lista de admitidos
El registro con Google SHALL aplicar la misma lista de correos admitidos que el alta normal, sobre el
correo del ID token. Un correo no admitido SHALL recibir 403 `REGISTRATION_NOT_ALLOWED` en `email`,
aunque ya tenga cuenta, sin crear nada.

#### Scenario: Correo no admitido
- **WHEN** se registra un ID token válido de un correo que no está en la lista
- **THEN** la respuesta es 403 con un error `REGISTRATION_NOT_ALLOWED` en el campo `email`

### Requirement: El registro con Google no duplica cuentas
Si el correo del ID token ya es de un usuario no borrado, o su identificador de Google ya está
asociado a uno, el registro SHALL responder 409 `DUPLICATE_RESOURCE` en `email`, sin crear ni
vincular nada.

#### Scenario: Correo ya registrado
- **WHEN** se registra un ID token válido cuyo correo ya tiene cuenta con contraseña
- **THEN** la respuesta es 409 con un error `DUPLICATE_RESOURCE` en el campo `email`

#### Scenario: Google ya registrado
- **WHEN** se registra por segunda vez el mismo ID token que ya se registró
- **THEN** la respuesta es 409 con un error `DUPLICATE_RESOURCE` en el campo `email`

### Requirement: Login con Google
`POST /api/auth/google/login` SHALL recibir `{idToken}` y, si el identificador de Google del token es
de un usuario activo, responder 200 con la misma forma del login. El usuario SHALL buscarse por ese
identificador y no por el correo. La lista de admitidos no se consulta.

#### Scenario: Login correcto
- **WHEN** un usuario registrado con Google hace login con un ID token de la misma cuenta Google
- **THEN** la respuesta es 200 con `tokenType` `Bearer`, `expiresIn` 3600, `refreshExpiresIn` 86400, un `accessToken` y un `refreshToken` no vacíos

#### Scenario: El correo cambió después del registro
- **WHEN** un usuario con contraseña y cuenta Google vinculada cambia su correo en el perfil y después hace login con un ID token de la misma cuenta Google, que trae el correo anterior
- **THEN** la respuesta es 200 y el `accessToken` recibido abre el perfil de ese usuario

### Requirement: Login con Google sin cuenta
Si ningún usuario activo tiene el identificador de Google del token, ni hay un usuario activo con
ese correo que se pueda vincular, el login con Google SHALL responder 404 `ACCOUNT_NOT_REGISTERED`
en `idToken`, sin crear nada. Un usuario desactivado o borrado cuenta como inexistente.

#### Scenario: Google sin cuenta
- **WHEN** se hace login con un ID token válido de un correo sin cuenta
- **THEN** la respuesta es 404 con un error `ACCOUNT_NOT_REGISTERED` en el campo `idToken`

#### Scenario: Usuario desactivado
- **WHEN** se hace login con un ID token válido cuyo correo es el de un usuario con `is_active` en falso
- **THEN** la respuesta es 404 con un error `ACCOUNT_NOT_REGISTERED` en el campo `idToken`

### Requirement: La primera entrada con Google vincula la cuenta del mismo correo
Si no hay usuario con el identificador de Google del token pero sí un usuario activo con ese correo
y sin cuenta Google, el login con Google SHALL asociarle ese identificador y responder 200. Desde
ahí el usuario SHALL entrar con los dos métodos. Si ese usuario ya tiene otra cuenta Google, SHALL
responder 409 `DUPLICATE_RESOURCE` en `email` sin cambiar nada.

#### Scenario: Vinculación automática
- **WHEN** un usuario registrado con contraseña hace login con un ID token válido de su mismo correo
- **THEN** la respuesta es 200 con la forma del login

#### Scenario: La contraseña sigue sirviendo tras vincular
- **WHEN** después de la vinculación ese usuario hace login con su correo y su contraseña
- **THEN** la respuesta es 200

#### Scenario: Correo vinculado a otra cuenta Google
- **WHEN** se hace login con un ID token válido de otra cuenta Google cuyo correo es el de un usuario ya vinculado
- **THEN** la respuesta es 409 con un error `DUPLICATE_RESOURCE` en el campo `email`

### Requirement: El ID token de Google se verifica
El registro y el login con Google SHALL aceptar solo un ID token con firma de una llave pública de
Google, emisor de Google, `aud` igual al client ID configurado, sin vencer y con `email_verified`
verdadero. Cualquier otro SHALL recibir 401 `INVALID_CREDENTIALS` en `idToken`, sin crear ni
vincular nada.

#### Scenario: Token que no es de Google
- **WHEN** se registra o se hace login con un `idToken` que no es un ID token de Google válido
- **THEN** la respuesta es 401 con un error `INVALID_CREDENTIALS` en el campo `idToken`

#### Scenario: Token para otro client ID
- **WHEN** el ID token está firmado por Google pero su `aud` es otro client ID
- **THEN** la respuesta es 401 con un error `INVALID_CREDENTIALS` en el campo `idToken`

#### Scenario: Token vencido
- **WHEN** el ID token está firmado por Google para el client ID configurado, pero ya venció
- **THEN** la respuesta es 401 con un error `INVALID_CREDENTIALS` en el campo `idToken`

#### Scenario: Correo sin verificar
- **WHEN** el ID token es válido pero trae `email_verified` en falso
- **THEN** la respuesta es 401 con un error `INVALID_CREDENTIALS` en el campo `idToken`

### Requirement: Google no disponible
Si no se pueden obtener las llaves públicas de Google para verificar el ID token, el registro y el
login con Google SHALL responder 502 `EXTERNAL_SERVICE_ERROR` en `idToken`, sin crear ni vincular
nada.

#### Scenario: Llaves inalcanzables
- **WHEN** se hace login con Google y el servicio de llaves de Google no responde
- **THEN** la respuesta es 502 con un error `EXTERNAL_SERVICE_ERROR` en el campo `idToken`

### Requirement: Cuerpo del registro y del login con Google
El registro y el login con Google SHALL exigir `idToken` no vacío. Sin él SHALL responder 400
`VALIDATION_ERROR` en `idToken`. En el registro, un `timezone` que no sea una zona IANA SHALL
responder 400 `VALIDATION_ERROR` en `timezone`.

#### Scenario: Sin idToken
- **WHEN** se pide `POST /api/auth/google/login` o `POST /api/auth/google/register` con `{}`
- **THEN** la respuesta es 400 con un error `VALIDATION_ERROR` en el campo `idToken`

#### Scenario: Zona inválida
- **WHEN** se registra con Google con `timezone` `Marte/Olympus`
- **THEN** la respuesta es 400 con un error `VALIDATION_ERROR` en el campo `timezone`

### Requirement: El registro y el login con Google usan la credencial Basic
`POST /api/auth/google/register` y `POST /api/auth/google/login` SHALL exigir la credencial Basic
compartida. Sin ella, o con un Bearer, SHALL responder 401 `UNAUTHENTICATED` en `authorization` con
la cabecera `WWW-Authenticate: Basic`.

#### Scenario: Sin credencial
- **WHEN** se pide `POST /api/auth/google/login` sin cabecera `Authorization`
- **THEN** la respuesta es 401 con un error `UNAUTHENTICATED` en el campo `authorization` y la cabecera `WWW-Authenticate: Basic`

#### Scenario: Con un Bearer válido
- **WHEN** se pide `POST /api/auth/google/register` con un `Authorization: Bearer` válido en vez del Basic
- **THEN** la respuesta es 401 con un error `UNAUTHENTICATED` en el campo `authorization`

### Requirement: Las sesiones de Google son como las del login
Los tokens del registro y del login con Google SHALL refrescarse, cerrarse y vencer igual que los del
login con contraseña.

#### Scenario: Refrescar una sesión de Google
- **WHEN** se refresca con el `refreshToken` recibido del login con Google
- **THEN** la respuesta es 200 con un par nuevo

#### Scenario: Cerrar una sesión de Google
- **WHEN** se cierra sesión con el `refreshToken` de un login con Google y después se refresca con él
- **THEN** el logout responde 204 y el refresco 401 con un error `UNAUTHENTICATED` en el campo `refreshToken`

### Requirement: Login con contraseña de un usuario sin contraseña
`POST /api/auth/login` con el correo de un usuario que no tiene contraseña SHALL responder 401
`INVALID_CREDENTIALS` en `credentials`, igual que una contraseña incorrecta.

#### Scenario: Usuario registrado solo con Google
- **WHEN** un usuario registrado con Google hace login con su correo y cualquier contraseña
- **THEN** la respuesta es 401 con un error `INVALID_CREDENTIALS` en el campo `credentials`

### Requirement: Las sesiones vencidas se borran de la base
Al abrir una sesión, por login con contraseña, registro con Google o login con Google, el sistema
SHALL borrar de `finance.refresh_tokens` las filas de cualquier usuario cuya sesión venció hace más
de 7 días. MUST NOT borrar las filas de una sesión vigente, aunque estén usadas o revocadas, ni las de
una sesión vencida hace 7 días o menos.

#### Scenario: Sesión vencida hace más de 7 días
- **WHEN** un usuario tiene en la base una sesión que venció hace 8 días y otro usuario hace login
- **THEN** las filas de esa sesión ya no están en `finance.refresh_tokens`

#### Scenario: Sesión vencida dentro del margen
- **WHEN** un usuario tiene una sesión que venció hace 1 hora y otro usuario hace login
- **THEN** las filas de esa sesión siguen en `finance.refresh_tokens`

#### Scenario: Sesión vigente con filas usadas y revocadas
- **WHEN** un usuario tiene una sesión vigente con una fila usada y otra revocada y otro usuario hace login
- **THEN** las dos filas siguen en `finance.refresh_tokens`

### Requirement: El login fallido paga la verificación de la contraseña en todos los caminos
`POST /api/auth/login` SHALL verificar la contraseña recibida contra un hash en todo intento que pase la
validación del cuerpo. Si el correo no tiene un usuario que pueda autenticarse, o el usuario no tiene
contraseña, SHALL verificarla contra un hash señuelo del mismo algoritmo y costo. El resultado de esa
verificación MUST NOT abrir una sesión: la respuesta SHALL ser el 401 `INVALID_CREDENTIALS` en
`credentials` de una contraseña incorrecta.

#### Scenario: Login correcto
- **WHEN** el usuario del escenario hace login con su correo y su contraseña
- **THEN** la respuesta es 200 con su sesión, y la contraseña se verificó una sola vez, contra el hash guardado

#### Scenario: Correo sin cuenta
- **WHEN** se hace login con un correo que no está registrado
- **THEN** la respuesta es 401 con un error `INVALID_CREDENTIALS` en el campo `credentials`, y la contraseña se verificó una vez contra el señuelo

#### Scenario: Usuario inactivo o borrado
- **WHEN** se hace login con el correo de un usuario inactivo o borrado y su contraseña
- **THEN** la respuesta es 401 con un error `INVALID_CREDENTIALS` en el campo `credentials`, y la contraseña se verificó una vez contra el señuelo

#### Scenario: Usuario sin contraseña
- **WHEN** un usuario registrado solo con Google hace login con su correo y cualquier contraseña
- **THEN** la respuesta es 401 con un error `INVALID_CREDENTIALS` en el campo `credentials`, y la contraseña se verificó una vez contra el señuelo

#### Scenario: El señuelo no abre sesión
- **WHEN** se hace login con un correo sin cuenta y la verificación contra el señuelo resulta verdadera
- **THEN** la respuesta es 401 con un error `INVALID_CREDENTIALS` en el campo `credentials` y no se emite ningún token

#### Scenario: Cuerpo sin correo o sin contraseña
- **WHEN** se pide `POST /api/auth/login` sin `email` o sin `password`
- **THEN** la respuesta es 400 con un error `VALIDATION_ERROR` en el campo que falta, y no se verifica ninguna contraseña

#### Scenario: Sin la credencial Basic
- **WHEN** se pide `POST /api/auth/login` sin cabecera `Authorization`, o con un `Authorization: Bearer` válido
- **THEN** la respuesta es 401 con un error `UNAUTHENTICATED` en el campo `authorization` y la cabecera `WWW-Authenticate: Basic`, y no se verifica ninguna contraseña

### Requirement: La cadena Basic acepta solo el usuario y la clave configurados
Las rutas de la cadena Basic (`/api/auth/*` y `GET /api/status`) SHALL aceptar solo el usuario y la clave configurados, los dos a la vez, comparados en tiempo constante y sin calcular un hash de contraseña por petición. Con cualquiera de los dos distinto o nulo SHALL responder el mismo 401 `UNAUTHENTICATED` en `authorization`, con `WWW-Authenticate: Basic`, de una petición sin credencial.

#### Scenario: Credencial correcta
- **WHEN** se pide `GET /api/status` con el usuario y la clave configurados
- **THEN** la petición llega al endpoint: la respuesta no es 401

#### Scenario: Clave incorrecta
- **WHEN** se pide `GET /api/status` con el usuario configurado y otra clave
- **THEN** la respuesta es 401 con un error `UNAUTHENTICATED` en el campo `authorization` y la cabecera `WWW-Authenticate: Basic`

#### Scenario: Usuario incorrecto con la clave correcta
- **WHEN** se pide `GET /api/status` con otro usuario y la clave configurada
- **THEN** la respuesta es 401 con un error `UNAUTHENTICATED` en el campo `authorization` y la cabecera `WWW-Authenticate: Basic`

#### Scenario: Principal o credenciales nulos
- **WHEN** el autenticador Basic recibe una petición con `principal` o `credentials` en `null`
- **THEN** la autenticación se rechaza sin compararlos como el texto `"null"`, produciendo el mismo 401 `UNAUTHENTICATED` en `authorization`

#### Scenario: Sin credencial
- **WHEN** se pide `GET /api/status` sin cabecera `Authorization`
- **THEN** la respuesta es 401 con un error `UNAUTHENTICATED` en el campo `authorization` y la cabecera `WWW-Authenticate: Basic`

#### Scenario: Con la credencial de otra cadena
- **WHEN** se pide `GET /api/status` con un `Authorization: Bearer` válido, o con el secreto del webhook de Telegram en su cabecera
- **THEN** la respuesta es 401 con un error `UNAUTHENTICATED` en el campo `authorization` y la cabecera `WWW-Authenticate: Basic`

#### Scenario: El rechazo no dice qué parte falló
- **WHEN** se compara la respuesta a un usuario incorrecto con la respuesta a una clave incorrecta
- **THEN** las dos tienen el mismo status, el mismo cuerpo y las mismas cabeceras de autenticación

### Requirement: El hash de contraseñas no ocupa los hilos que atienden peticiones
El sistema SHALL calcular y verificar los hashes de contraseña fuera de los hilos no bloqueables que
atienden las peticiones: en el login, el alta, el cambio de contraseña, la primera contraseña y la
confirmación con la clave actual al cambiar el correo. Las respuestas de esos endpoints y los hashes ya
guardados MUST NOT cambiar.

#### Scenario: Verificar desde un hilo que atiende peticiones
- **WHEN** se verifica una contraseña contra un hash desde un hilo no bloqueable
- **THEN** el cálculo corre en otro hilo, que admite bloqueo, y el resultado es el mismo

#### Scenario: Hashear desde un hilo que atiende peticiones
- **WHEN** se hashea una contraseña desde un hilo no bloqueable
- **THEN** el cálculo corre en otro hilo, que admite bloqueo, y el hash verifica contra esa contraseña

#### Scenario: Login con un hash guardado antes de este cambio
- **WHEN** el usuario del escenario, cuyo hash ya estaba en la base, hace login con su correo y su contraseña
- **THEN** la respuesta es 200 con su sesión

#### Scenario: Login con la contraseña incorrecta
- **WHEN** el usuario del escenario hace login con su correo y otra contraseña
- **THEN** la respuesta es 401 con un error `INVALID_CREDENTIALS` en el campo `credentials`

#### Scenario: Cambio de contraseña con la actual equivocada
- **WHEN** se pide `PUT /api/users/me/password` con un `currentPassword` que no es el del usuario
- **THEN** la respuesta es 400 con un error `INVALID_CREDENTIALS` en el campo `currentPassword`, y la nueva contraseña no llega a hashearse

#### Scenario: Sin credencial
- **WHEN** se pide `POST /api/auth/login` sin cabecera `Authorization`
- **THEN** la respuesta es 401 con un error `UNAUTHENTICATED` en el campo `authorization`, y no se verifica ninguna contraseña

### Requirement: El login se bloquea tras cinco fallos del mismo correo e IP
`POST /api/auth/login` SHALL responder 429 `TOO_MANY_REQUESTS` en `credentials`, con la cabecera
`Retry-After` en segundos, cuando el par correo normalizado e IP del cliente acumula cinco fallos en
quince minutos. El 429 SHALL salir antes de verificar la contraseña, aunque sea la correcta, y MUST NOT
abrir una sesión.

#### Scenario: El sexto intento
- **WHEN** un correo falla cinco veces la contraseña desde una IP en menos de quince minutos y vuelve a intentar desde esa IP
- **THEN** la respuesta es 429 con un error `TOO_MANY_REQUESTS` en el campo `credentials` y una cabecera `Retry-After` entre 1 y 900

#### Scenario: Bloqueado con la contraseña correcta
- **WHEN** el par está bloqueado y se envía la contraseña correcta
- **THEN** la respuesta es 429 con un error `TOO_MANY_REQUESTS` en el campo `credentials`, no se verifica la contraseña y no se emite ningún token

#### Scenario: El quinto intento todavía se verifica
- **WHEN** un correo lleva cuatro fallos y envía la contraseña correcta desde la misma IP
- **THEN** la respuesta es 200 con su sesión

#### Scenario: Los cinco primeros fallos
- **WHEN** un correo falla la contraseña por primera, segunda, tercera, cuarta o quinta vez
- **THEN** la respuesta es 401 con un error `INVALID_CREDENTIALS` en el campo `credentials`

#### Scenario: Intentos simultáneos
- **WHEN** llegan a la vez más de cinco intentos del mismo correo y la misma IP
- **THEN** se verifica la contraseña de cinco como máximo y el resto recibe 429

#### Scenario: Sin la credencial Basic
- **WHEN** se pide `POST /api/auth/login` sin cabecera `Authorization`, o con un `Authorization: Bearer` válido
- **THEN** la respuesta es 401 con un error `UNAUTHENTICATED` en el campo `authorization`, y el intento no cuenta

### Requirement: El bloqueo del login es del par correo e IP
El conteo por par SHALL llevarse por el correo normalizado (sin espacios alrededor y en minúsculas) y
la IP del cliente, juntos. El mismo correo desde otra IP MUST NOT quedar bloqueado, y otro correo
desde la misma IP MUST NOT quedar bloqueado por los fallos del par mientras la IP no alcance su
propio límite. Un correo sin cuenta SHALL contar igual que uno registrado.

#### Scenario: El mismo correo desde otra IP
- **WHEN** un correo está bloqueado desde una IP y hace login con su contraseña desde otra
- **THEN** la respuesta es 200 con su sesión

#### Scenario: Otro correo desde la misma IP
- **WHEN** un correo está bloqueado desde una IP sin que la IP haya alcanzado su límite global y otro correo falla la contraseña desde esa misma IP
- **THEN** la respuesta es 401 con un error `INVALID_CREDENTIALS` en el campo `credentials`

#### Scenario: Mayúsculas y espacios
- **WHEN** los cinco fallos llegan con el mismo correo escrito con distintas mayúsculas o con espacios alrededor
- **THEN** cuentan para el mismo par y el sexto intento recibe 429

#### Scenario: Correo sin cuenta
- **WHEN** un correo que no está registrado falla cinco veces desde una IP y vuelve a intentar
- **THEN** la respuesta es 429 con un error `TOO_MANY_REQUESTS` en el campo `credentials`, igual que la de un correo registrado

### Requirement: Un login correcto borra los fallos del par
Un login correcto SHALL borrar los fallos acumulados de su par correo e IP.

#### Scenario: Acierto tras cuatro fallos
- **WHEN** un correo falla cuatro veces, entra con la contraseña correcta y después falla otras cuatro
- **THEN** ninguno de esos intentos recibe 429

### Requirement: El bloqueo del login vence
El bloqueo SHALL durar quince minutos desde el último fallo contado. Un intento rechazado con 429 MUST
NOT contar ni alargar el bloqueo. Un fallo de más de quince minutos SHALL dejar de contar.

#### Scenario: Pasados los quince minutos
- **WHEN** pasan quince minutos desde el quinto fallo y el correo hace login con su contraseña desde la misma IP
- **THEN** la respuesta es 200 con su sesión

#### Scenario: Insistir no alarga el bloqueo
- **WHEN** un par bloqueado sigue intentando durante los quince minutos
- **THEN** cada intento recibe 429 con un `Retry-After` cada vez menor, y a los quince minutos del quinto fallo vuelve a poder intentar

#### Scenario: Fallos espaciados
- **WHEN** un correo falla cuatro veces, espera más de quince minutos y vuelve a fallar
- **THEN** la respuesta es 401 con un error `INVALID_CREDENTIALS` en el campo `credentials`, y ese fallo es el primero de la ventana nueva

### Requirement: Solo cuentan las contraseñas fallidas del login
Para el límite SHALL contar solo un `POST /api/auth/login` que termina en 401 `INVALID_CREDENTIALS`. Un
cuerpo inválido, un error del servidor, el login con Google, el registro, el refresco y el logout MUST
NOT contar, y ninguno de ellos SHALL recibir el 429 de este límite.

#### Scenario: Cuerpo inválido
- **WHEN** se pide el login sin `email` o sin `password` seis veces seguidas
- **THEN** cada respuesta es 400 con un error `VALIDATION_ERROR` en el campo que falta, y ninguna es 429

#### Scenario: Error del servidor
- **WHEN** un intento de login termina en un error que no es `INVALID_CREDENTIALS`
- **THEN** ese intento no cuenta como fallo

#### Scenario: Petición cortada por el cliente
- **WHEN** el cliente corta la conexión antes de recibir la respuesta del login
- **THEN** ese intento no cuenta como fallo

#### Scenario: Las otras rutas de la cadena Basic
- **WHEN** un correo está bloqueado desde una IP y desde esa IP se pide el registro, el refresco, el logout o el login con Google
- **THEN** ninguna de esas respuestas es 429

### Requirement: La IP del límite es la que ve la plataforma
El cliente del límite SHALL identificarse por la cabecera `X-Financeapp-Cliente` si llega una sola
vez con 43 caracteres base64url sin relleno (`[A-Za-z0-9_-]`). Si falta, viene repetida o está mal
formada, SHALL ignorarse sin error y usar el último valor de `X-Forwarded-For`, o la dirección remota
de la conexión si esa cabecera no viene. Los valores anteriores de `X-Forwarded-For` MUST NOT cambiar
el identificador.

#### Scenario: Cabecera de cliente válida detrás de la misma IP
- **WHEN** un correo acumula cinco fallos con una `X-Forwarded-For` y un valor válido de `X-Financeapp-Cliente`, y luego intenta el mismo correo con la misma `X-Forwarded-For` pero otro valor válido de `X-Financeapp-Cliente`
- **THEN** el primer cliente recibe 429 y el segundo recibe 401 con `INVALID_CREDENTIALS`

#### Scenario: Cabecera de cliente mal formada o repetida cae a la IP
- **WHEN** un correo acumula cinco fallos con una `X-Forwarded-For` y una cabecera `X-Financeapp-Cliente` mal formada (longitud distinta de 43, caracteres fuera de base64url, en blanco o repetida) y vuelve a intentar con la misma `X-Forwarded-For` sin `X-Financeapp-Cliente`
- **THEN** la cabecera mal formada se ignora sin error 400 y el sexto intento recibe 429

#### Scenario: Cabecera con valores del cliente
- **WHEN** llegan cinco fallos del mismo correo sin `X-Financeapp-Cliente`, con `X-Forwarded-For` de primer valor distinto cada vez y el mismo último valor, y un sexto intento
- **THEN** el sexto recibe 429

#### Scenario: Sin la cabecera
- **WHEN** llegan cinco fallos del mismo correo sin `X-Financeapp-Cliente` ni `X-Forwarded-For` desde la misma conexión, y un sexto intento
- **THEN** el sexto recibe 429

### Requirement: El conteo de intentos tiene un tope de memoria
Tanto el conteo por par como el conteo por IP SHALL guardar como máximo el número de entradas configurado, incluso bajo concurrencia. Al llegar al tope SHALL descartar primero las entradas vencidas y, si no alcanza, la entrada con el fallo más antiguo. El tamaño de cada entrada MUST NOT depender del largo del correo ni de la cabecera recibidos.

#### Scenario: Ráfaga de correos distintos
- **WHEN** fallan más correos distintos que el tope configurado
- **THEN** el conteo por par no guarda más entradas que el tope

#### Scenario: Ráfaga de IPs distintas
- **WHEN** fallan intentos desde más IPs distintas que el tope configurado
- **THEN** el conteo por IP no guarda más entradas que el tope

#### Scenario: Los vencidos salen primero
- **WHEN** un conteo está en el tope, con entradas vencidas y entradas vigentes, y falla una entrada nueva
- **THEN** se descartan las vencidas y las vigentes conservan sus fallos

#### Scenario: Altas y actualizaciones concurrentes en el tope
- **WHEN** varios hilos insertan claves nuevas en el tope mientras otros actualizan entradas existentes en paralelo
- **THEN** ni el conteo por par ni el conteo por IP superan el tope configurado

### Requirement: El login se bloquea cuando una IP acumula demasiados fallos
`POST /api/auth/login` SHALL responder 429 `TOO_MANY_REQUESTS` en `credentials`, con la cabecera
`Retry-After` en segundos, cuando la IP del cliente acumula el máximo configurado de fallos en su
ventana, con cualquier correo. El 429 SHALL salir antes de verificar la contraseña, MUST NOT abrir
una sesión y MUST NOT distinguir si se superó el límite por par o el límite por IP.

#### Scenario: Bloqueo por IP con correos distintos
- **WHEN** una misma IP falla la contraseña con correos distintos tantas veces como el máximo por IP en la ventana, sin llegar a cinco fallos con ningún correo, y vuelve a intentar con otro correo
- **THEN** la respuesta es 429 con un error `TOO_MANY_REQUESTS` en el campo `credentials`, una cabecera `Retry-After` entera positiva dentro de la ventana y sin emitir ningún token

#### Scenario: Bloqueado por IP con la contraseña correcta
- **WHEN** una IP está bloqueada por su límite global y un usuario envía su correo y contraseña correcta desde esa IP
- **THEN** la respuesta es 429 con un error `TOO_MANY_REQUESTS` en el campo `credentials`, no se verifica la contraseña y no se emite ningún token

#### Scenario: El límite del par actúa antes que el de la IP
- **WHEN** una IP acumula cinco fallos con el mismo correo antes de llegar al máximo por IP
- **THEN** el sexto intento de ese par recibe 429, mientras otro correo desde esa misma IP recibe 401 con `INVALID_CREDENTIALS`

#### Scenario: El bloqueo por IP vence y no se alarga al insistir
- **WHEN** una IP está bloqueada, sigue intentando durante la ventana y después deja pasar la ventana completa desde el último fallo contado
- **THEN** los intentos durante la ventana reciben 429 con `Retry-After` decreciente sin alargar el bloqueo, y pasada la ventana un nuevo intento vuelve a verificarse

#### Scenario: Intentos simultáneos desde la misma IP
- **WHEN** llegan a la vez desde una misma IP más intentos con correos distintos que el máximo por IP
- **THEN** se verifica la contraseña de ese máximo como mucho y el resto recibe 429

#### Scenario: Error del servidor o petición cortada no cuenta para la IP
- **WHEN** un intento de login termina en un error distinto de `INVALID_CREDENTIALS` o el cliente corta la conexión antes de recibir la respuesta
- **THEN** ese intento no cuenta para el límite por IP

### Requirement: Un login correcto no borra ni suma al conteo de la IP
Un login correcto MUST NOT borrar los fallos acumulados de la IP ni contar como fallo para ese
límite. Varias personas detrás de una misma IP que entren con su contraseña correcta MUST NOT quedar
bloqueadas.

#### Scenario: Login correcto tras fallos en la IP
- **WHEN** una IP acumula fallos con otros correos, un usuario entra con su contraseña correcta desde esa IP y después la IP acumula los fallos que le faltaban para llegar al máximo
- **THEN** el login correcto responde 200 con su sesión y el intento siguiente al máximo recibe 429 porque el acierto no borró los fallos previos de la IP

#### Scenario: Varios logins correctos desde la misma IP
- **WHEN** varios usuarios distintos entran con su contraseña correcta desde una misma IP más veces seguidas que el máximo por IP
- **THEN** todos reciben 200 con su sesión y ninguno recibe 429

### Requirement: El límite por IP se configura por entorno
El máximo de fallos por IP (`login.intentos.max-fallos-ip`) y su ventana
(`login.intentos.ventana-ip`) SHALL leerse de configuración con valores por defecto (30 fallos y 15
minutos). Un máximo menor que 1 o una ventana cero, negativa o no válida MUST impedir que la
aplicación arranque.

#### Scenario: Valores por defecto
- **WHEN** la aplicación arranca sin definir `LOGIN_INTENTOS_MAX_FALLOS_IP` ni `LOGIN_INTENTOS_VENTANA_IP`
- **THEN** aplica 30 fallos por IP y una ventana de 15 minutos

#### Scenario: Sobrescritura por variable de entorno
- **WHEN** la aplicación arranca con `LOGIN_INTENTOS_MAX_FALLOS_IP` y `LOGIN_INTENTOS_VENTANA_IP` válidos
- **THEN** aplica esos valores al límite por IP

#### Scenario: Valor inválido impide el arranque
- **WHEN** `login.intentos.max-fallos-ip` es cero o negativo, o `login.intentos.ventana-ip` es cero, negativa o no es una duración válida
- **THEN** la aplicación falla al arrancar nombrando la propiedad inválida

### Requirement: Cuerpo del login
`POST /api/auth/login` SHALL rechazar un cuerpo con `email` ausente, en blanco o mayor a 255 caracteres, o con `password` ausente, en blanco o mayor a 72 bytes en UTF-8, con 400 `VALIDATION_ERROR` en el campo correspondiente, sin invocar el caso de uso ni contar intento fallido.

#### Scenario: Credenciales dentro de los topes
- **WHEN** se pide `POST /api/auth/login` con credencial Basic válida, un `email` de hasta 255 caracteres y una `password` de hasta 72 bytes en UTF-8 de un usuario válido
- **THEN** la petición llega al caso de uso y responde 200 con la sesión

#### Scenario: Correo mayor a 255 caracteres
- **WHEN** se pide `POST /api/auth/login` con credencial Basic válida y un `email` de 256 caracteres
- **THEN** la respuesta es 400 con un error `VALIDATION_ERROR` en el campo `email` y no se invoca el caso de uso

#### Scenario: Contraseña mayor a 72 bytes en UTF-8
- **WHEN** se pide `POST /api/auth/login` con credencial Basic válida y una `password` de más de 72 bytes en UTF-8 (por ejemplo 73 bytes ASCII o menos de 72 caracteres con tildes o emojis)
- **THEN** la respuesta es 400 con un error `VALIDATION_ERROR` en el campo `password` y no se invoca el caso de uso

#### Scenario: Campos obligatorios ausentes
- **WHEN** se pide `POST /api/auth/login` con credencial Basic válida y `email` o `password` en blanco
- **THEN** la respuesta es 400 con errores `VALIDATION_ERROR` en los campos faltantes y no se invoca el caso de uso

#### Scenario: Sin credencial Basic
- **WHEN** se pide `POST /api/auth/login` sin cabecera `Authorization`
- **THEN** la respuesta es 401 con un error `UNAUTHENTICATED` en el campo `authorization`

#### Scenario: Con la credencial de otra cadena
- **WHEN** se pide `POST /api/auth/login` con un `Authorization: Bearer` válido o con la cabecera del webhook de Telegram
- **THEN** la respuesta es 401 con un error `UNAUTHENTICATED` en el campo `authorization`

### Requirement: La generación de tokens opacos no ocupa los hilos que atienden peticiones
El sistema SHALL generar los tokens opacos aleatorios de sesión y de vinculación fuera de los hilos no bloqueables que atienden las peticiones. El formato, el largo y la unicidad de los tokens MUST NOT cambiar.

#### Scenario: Generar token desde un hilo que atiende peticiones
- **WHEN** se genera un token opaco desde un hilo no bloqueable
- **THEN** la generación corre en un hilo que admite bloqueo y entrega un valor de 43 caracteres en Base64URL sin relleno

#### Scenario: Login, refresco y vinculación siguen emitiendo tokens
- **WHEN** un usuario hace login, refresca su sesión o solicita un enlace de Telegram
- **THEN** cada flujo recibe su token opaco y responde con el mismo contrato de siempre
