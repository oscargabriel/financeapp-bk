# Spec Delta

## ADDED Requirements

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
