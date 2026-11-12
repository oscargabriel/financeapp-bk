# Spec Delta

## ADDED Requirements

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
El conteo SHALL llevarse por el correo normalizado (sin espacios alrededor y en minúsculas) y la IP del
cliente, juntos. El mismo correo desde otra IP, y otro correo desde la misma IP, MUST NOT quedar
bloqueados. Un correo sin cuenta SHALL contar igual que uno registrado: ni el 401 ni el 429 dicen si el
correo existe.

#### Scenario: El mismo correo desde otra IP
- **WHEN** un correo está bloqueado desde una IP y hace login con su contraseña desde otra
- **THEN** la respuesta es 200 con su sesión

#### Scenario: Otro correo desde la misma IP
- **WHEN** un correo está bloqueado desde una IP y otro correo falla la contraseña desde esa misma IP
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
La IP del cliente SHALL ser el último valor de la cabecera `X-Forwarded-For`, que es el que agrega la
plataforma, y la dirección remota de la conexión si la cabecera no viene. Los valores anteriores de la
cabecera, que el cliente puede escribir, MUST NOT cambiar el par.

#### Scenario: Cabecera con valores del cliente
- **WHEN** llegan cinco fallos del mismo correo con `X-Forwarded-For` de primer valor distinto cada vez y el mismo último valor, y un sexto intento
- **THEN** el sexto recibe 429

#### Scenario: Sin la cabecera
- **WHEN** llegan cinco fallos del mismo correo sin `X-Forwarded-For` desde la misma conexión, y un sexto intento
- **THEN** el sexto recibe 429

### Requirement: El conteo de intentos tiene un tope de memoria
El conteo SHALL guardar como máximo el número de pares configurado. Al llegar al tope SHALL descartar
primero los pares vencidos y, si no alcanza, el par con el fallo más antiguo. El tamaño de cada entrada
MUST NOT depender del largo del correo recibido.

#### Scenario: Ráfaga de correos distintos
- **WHEN** fallan más correos distintos que el tope configurado
- **THEN** el conteo no guarda más pares que el tope

#### Scenario: Los vencidos salen primero
- **WHEN** el conteo está en el tope, con pares vencidos y pares vigentes, y falla un par nuevo
- **THEN** se descartan los vencidos y los vigentes conservan sus fallos
