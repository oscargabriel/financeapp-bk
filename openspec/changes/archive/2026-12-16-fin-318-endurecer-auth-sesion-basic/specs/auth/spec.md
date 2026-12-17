# Spec Delta — auth

## ADDED Requirements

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

## MODIFIED Requirements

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
