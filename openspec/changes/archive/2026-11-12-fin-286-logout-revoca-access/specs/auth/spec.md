# Spec Delta

## MODIFIED Requirements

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

### Requirement: Un access solo sirve mientras su sesión siga abierta
Toda ruta Bearer SHALL responder 401 `UNAUTHENTICATED` en `authorization` a un access con firma,
emisor y vencimiento válidos si su usuario está desactivado o borrado, si el usuario cambió la
contraseña después de emitirlo, si su sesión se cerró con logout o quedó revocada por el reuso de un
refresh, o si el token no trae la marca de sesión del usuario o no dice a qué sesión pertenece. El
cuerpo SHALL ser el de cualquier otro 401, sin decir cuál de esos casos fue.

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
