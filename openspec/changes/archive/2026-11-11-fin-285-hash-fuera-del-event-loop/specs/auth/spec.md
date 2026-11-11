# Spec Delta

## ADDED Requirements

### Requirement: La cadena Basic acepta solo el usuario y la clave configurados
Las rutas de la cadena Basic (`/api/auth/*` y `GET /api/status`) SHALL aceptar solo el usuario y la
clave configurados, los dos a la vez, comparados en tiempo constante y sin calcular un hash de
contraseña por petición. Con cualquiera de los dos distinto SHALL responder el mismo 401
`UNAUTHENTICATED` en `authorization`, con `WWW-Authenticate: Basic`, de una petición sin credencial.

#### Scenario: Credencial correcta
- **WHEN** se pide `GET /api/status` con el usuario y la clave configurados
- **THEN** la petición llega al endpoint: la respuesta no es 401

#### Scenario: Clave incorrecta
- **WHEN** se pide `GET /api/status` con el usuario configurado y otra clave
- **THEN** la respuesta es 401 con un error `UNAUTHENTICATED` en el campo `authorization` y la cabecera `WWW-Authenticate: Basic`

#### Scenario: Usuario incorrecto con la clave correcta
- **WHEN** se pide `GET /api/status` con otro usuario y la clave configurada
- **THEN** la respuesta es 401 con un error `UNAUTHENTICATED` en el campo `authorization` y la cabecera `WWW-Authenticate: Basic`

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
