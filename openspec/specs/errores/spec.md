# errores Specification

## Purpose

Fija la forma común de los errores del API y el idioma en que sale su `description`, que el front
muestra tal cual.

## Requirements

### Requirement: Forma común de los errores

Todo error del API SHALL salir como `{"errors":[{code, description, field}]}`. `code` y `field` MUST
ser los mismos en los dos idiomas; solo `description` cambia con el idioma.

#### Scenario: El mismo error en los dos idiomas
- **WHEN** dos usuarios, uno con `language` `es` y otro con `en`, piden `POST /api/accounts` con un cuerpo sin `name`
- **THEN** los dos reciben 400 con `code` `VALIDATION_ERROR` y `field` `name`, y solo difiere la `description`

### Requirement: Con Bearer válido manda el idioma guardado del usuario

Con un Bearer válido, la `description` de todos los errores de la respuesta SHALL salir en el
`language` guardado del usuario, aunque la petición traiga un `Accept-Language` distinto.

#### Scenario: 400 acumulado en inglés
- **WHEN** un usuario con `language` `en` pide `POST /api/accounts` con un cuerpo sin `name`, sin `type` y sin `currencyCode`
- **THEN** recibe 400 con un `VALIDATION_ERROR` por cada uno de `name`, `type` y `currencyCode`, y todas las `description` en inglés

#### Scenario: El idioma guardado gana a la cabecera
- **WHEN** un usuario con `language` `en` pide `POST /api/accounts` con un cuerpo sin `name` y `Accept-Language: es`
- **THEN** recibe 400 `VALIDATION_ERROR` sobre `name` con la `description` en inglés

#### Scenario: Un error de dominio en el idioma del usuario
- **WHEN** un usuario con `language` `en` pide `DELETE /api/accounts/{id}` con un id que no es suyo
- **THEN** recibe 404 `NOT_FOUND` sobre `id` con la `description` en inglés

#### Scenario: El cambio de idioma rige desde la petición siguiente
- **WHEN** un usuario cambia su `language` de `en` a `es` con `PATCH /api/users/me/preferences` y después provoca un 400 con el mismo access token
- **THEN** la `description` del 400 sale en español

### Requirement: Sin Bearer válido manda Accept-Language

Sin un Bearer válido —rutas Basic (`/auth/*`, `/status`), el webhook de Telegram, cualquier 401— la
`description` SHALL salir en el idioma de `Accept-Language` reducido a `es` o `en`. Si la cabecera
falta, está mal formada o no pide ninguno de los dos, SHALL salir en `es`.

#### Scenario: Login fallido en inglés
- **WHEN** se pide `POST /api/auth/login` con el Basic compartido, una contraseña equivocada y `Accept-Language: en-US,en;q=0.9`
- **THEN** recibe 401 `INVALID_CREDENTIALS` sobre `credentials` con la `description` en inglés

#### Scenario: 401 sin token en inglés
- **WHEN** se pide `GET /api/accounts` sin `Authorization` y con `Accept-Language: en`
- **THEN** recibe 401 `UNAUTHENTICATED` sobre `authorization` con la `description` en inglés

#### Scenario: Un token inválido no usa el idioma de nadie
- **WHEN** se pide `GET /api/accounts` con un Bearer mal firmado y `Accept-Language: en`
- **THEN** recibe 401 `UNAUTHENTICATED` sobre `authorization` con la `description` en inglés

#### Scenario: Sin cabecera sale en español
- **WHEN** se pide `GET /api/accounts` sin `Authorization` ni `Accept-Language`
- **THEN** recibe 401 `UNAUTHENTICATED` sobre `authorization` con la `description` "Autenticacion requerida"

#### Scenario: Otro idioma sale en español
- **WHEN** se pide `GET /api/accounts` sin `Authorization` y con `Accept-Language: fr-FR`
- **THEN** recibe 401 `UNAUTHENTICATED` sobre `authorization` con la `description` "Autenticacion requerida"

#### Scenario: Cabecera mal formada sale en español
- **WHEN** se pide `GET /api/accounts` sin `Authorization` y con `Accept-Language: ;;;`
- **THEN** recibe 401 `UNAUTHENTICATED` sobre `authorization` con la `description` "Autenticacion requerida"

#### Scenario: El webhook de Telegram con otra credencial
- **WHEN** se pide `POST /api/telegram/webhook` con un secreto equivocado y `Accept-Language: en`
- **THEN** recibe 401 `UNAUTHENTICATED` sobre `authorization` con la `description` en inglés

### Requirement: Los errores del servidor también se traducen sin detalle técnico

El 500 `INTERNAL_SERVER_ERROR` (`field` `server`) y el 502 `EXTERNAL_SERVICE_ERROR` SHALL salir con
la `description` en el idioma elegido, y MUST NOT incluir el mensaje de la excepción, una traza ni
nombres internos en ninguno de los dos idiomas.

#### Scenario: 500 en inglés
- **WHEN** una petición de un usuario con `language` `en` falla con una excepción no manejada
- **THEN** recibe 500 `INTERNAL_SERVER_ERROR` sobre `server` con un texto genérico en inglés y sin el mensaje de la excepción

#### Scenario: 502 en inglés
- **WHEN** el modelo del asistente no responde a una petición de un usuario con `language` `en`
- **THEN** recibe 502 `EXTERNAL_SERVICE_ERROR` sobre `server` con la `description` en inglés

#### Scenario: Un argumento inválido sin texto conocido
- **WHEN** una `IllegalArgumentException` sin texto propio llega al manejador de errores
- **THEN** la respuesta es 400 `INVALID_ARGUMENT` sobre `parameter` con un texto genérico en el idioma elegido, no el mensaje de la excepción

#### Scenario: Cuerpo ilegible
- **WHEN** un usuario con `language` `es` pide `POST /api/accounts` con un cuerpo que no es JSON
- **THEN** recibe 400 `JSON_PARSING_ERROR` sobre `body` con la `description` "Cuerpo de la peticion invalido", sin el motivo técnico del parser

### Requirement: El español conserva la redacción de hoy

La `description` en español SHALL ser, para cada error, el mismo texto que el API devolvía antes de
este cambio.

#### Scenario: Usuario en español sin cabecera
- **WHEN** un usuario con `language` `es` pide `POST /api/accounts` con un cuerpo sin `name`
- **THEN** recibe 400 `VALIDATION_ERROR` sobre `name` con la `description` "El nombre es obligatorio"

#### Scenario: Un texto con valores
- **WHEN** un usuario con `language` `es` intenta borrar una cuenta que tiene 1 movimiento programado
- **THEN** recibe 409 `RESOURCE_IN_USE` y la `description` contiene "1 movimiento programado", como hoy

### Requirement: Todo texto de error existe en los dos idiomas

Cada texto de error del API SHALL existir en español y en inglés, con los mismos valores
intercalados. La suite MUST fallar si alguno falta en uno de los dos idiomas.

#### Scenario: Falta una traducción
- **WHEN** se agrega un error nuevo con su texto solo en español
- **THEN** `gradlew test` falla nombrando el texto que falta en inglés

### Requirement: Demasiadas peticiones responde 429 con Retry-After
Un límite de uso superado SHALL responder 429 con la forma común de los errores, el código
`TOO_MANY_REQUESTS` y la cabecera `Retry-After` con los segundos que faltan para reintentar, como
entero de 1 o más. La descripción SHALL salir en el idioma de la petición.

#### Scenario: Forma del 429
- **WHEN** una petición supera un límite de uso
- **THEN** la respuesta es 429 con `{"errors":[{code, description, field}]}`, `code` = `TOO_MANY_REQUESTS` y una cabecera `Retry-After` con un entero de 1 o más

#### Scenario: Menos de un segundo de espera
- **WHEN** falta menos de un segundo para poder reintentar
- **THEN** `Retry-After` vale 1

#### Scenario: En inglés
- **WHEN** el login responde 429 a una petición con `Accept-Language: en`
- **THEN** la descripción sale en inglés

#### Scenario: En español
- **WHEN** el login responde 429 a una petición sin `Accept-Language` o con `es`
- **THEN** la descripción sale en español

### Requirement: La espera de una conexión a la base tiene tope

Una petición que no consigue conexión de la base dentro del tope de espera SHALL fallar con el 500
`INTERNAL_SERVER_ERROR` sobre `server` de cualquier otro error no manejado, sin esperar más. El log
de ese 500 MUST decir que el motivo fue la falta de una conexión libre, y la respuesta MUST NOT
decirlo.

#### Scenario: El pool lleno pasa del tope
- **WHEN** todas las conexiones están ocupadas y una petición autenticada espera una más allá del tope de espera
- **THEN** recibe 500 `INTERNAL_SERVER_ERROR` sobre `server` con el texto genérico, y el log de ese 500 nombra la falta de conexión libre como motivo

#### Scenario: La conexión llega antes del tope
- **WHEN** una conexión se libera antes de que la petición que la espera llegue al tope
- **THEN** la petición la toma y responde como siempre

### Requirement: Una sentencia que pasa del tope se corta

La base SHALL cortar toda sentencia de la aplicación que pase del tope de duración, también la que
espera un bloqueo, y la petición SHALL responder el 500 `INTERNAL_SERVER_ERROR` sobre `server`. El
log de ese 500 MUST decir que el motivo fue el corte de la sentencia. Las conexiones MUST seguir
trabajando sobre el esquema `finance`.

#### Scenario: Una sentencia que espera un bloqueo
- **WHEN** una petición actualiza una fila que otra sesión tiene bloqueada más allá del tope de duración
- **THEN** recibe 500 `INTERNAL_SERVER_ERROR` sobre `server` con el texto genérico, y el log de ese 500 nombra el corte de la sentencia como motivo

#### Scenario: El esquema sigue siendo finance
- **WHEN** una conexión nueva arranca con el tope de duración
- **THEN** sus consultas sin esquema explícito resuelven contra `finance`

#### Scenario: El alta del lote más grande cabe en el tope
- **WHEN** un usuario da de alta un lote de 500 movimientos con el tope por defecto
- **THEN** recibe 201 con los 500 movimientos, sin corte

#### Scenario: Otro 500 conserva su log
- **WHEN** una petición falla con una excepción no manejada que no viene de ninguno de los dos topes
- **THEN** recibe el mismo 500 y el log no le atribuye ninguno de los dos motivos

### Requirement: Respuesta de respaldo si falla la serialización del 401

Cuando falla la serialización del cuerpo JSON de un rechazo 401 en las cadenas de seguridad, el backend SHALL registrar el error y completar la respuesta con status 401, la cabecera `WWW-Authenticate` configurada y un cuerpo JSON estático con `code` `UNAUTHENTICATED` y `field` `authorization`.

#### Scenario: Error de serialización al emitir un 401

- **WHEN** una petición sin autenticación válida dispara el entry point 401 y el serializador JSON lanza una excepción
- **THEN** el backend registra el fallo, responde con status 401, cabecera `WWW-Authenticate` del esquema correspondiente y un cuerpo JSON válido con `code` `UNAUTHENTICATED` y `field` `authorization`
