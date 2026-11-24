## ADDED Requirements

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

## MODIFIED Requirements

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

### Requirement: El conteo de intentos tiene un tope de memoria
Tanto el conteo por par como el conteo por IP SHALL guardar como máximo el número de entradas
configurado. Al llegar al tope SHALL descartar primero las entradas vencidas y, si no alcanza, la
entrada con el fallo más antiguo. El tamaño de cada entrada MUST NOT depender del largo del correo ni
de la cabecera recibidos.

#### Scenario: Ráfaga de correos distintos
- **WHEN** fallan más correos distintos que el tope configurado
- **THEN** el conteo por par no guarda más entradas que el tope

#### Scenario: Ráfaga de IPs distintas
- **WHEN** fallan intentos desde más IPs distintas que el tope configurado
- **THEN** el conteo por IP no guarda más entradas que el tope

#### Scenario: Los vencidos salen primero
- **WHEN** un conteo está en el tope, con entradas vencidas y entradas vigentes, y falla una entrada nueva
- **THEN** se descartan las vencidas y las vigentes conservan sus fallos
