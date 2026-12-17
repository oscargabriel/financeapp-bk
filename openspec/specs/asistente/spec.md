# asistente Specification

## Purpose
El asistente recibe un mensaje en texto libre, una nota de voz o la foto de un recibo, como
llegarían de Telegram, y con un modelo de lenguaje decide si registrar un movimiento, consultar
movimientos o consultar el saldo del usuario del token. Lo que registra queda pendiente de
aprobación. Nació en FA-77; el audio y la imagen llegaron en FIN-57.

## Requirements

### Requirement: Mensaje al asistente
`POST /api/assistant/messages` SHALL recibir `{"data": "<texto>"}` en JSON, o un `multipart/form-data`
con uno o varios archivos, cada uno en una parte `file`, y un texto opcional en la parte `data`, y
responder 200 con `intent`, `message`, y los campos `group`, `report` y `balance`, de los que solo
SHALL venir el que corresponde al `intent` y los demás en `null`. El texto que el modelo escriba
SHALL NOT aparecer en la respuesta: `message` sale de textos fijos del back.

#### Scenario: Respuesta sin función
- **WHEN** el modelo responde solo texto, sin llamar ninguna función
- **THEN** la respuesta es 200 con `"intent": "UNSUPPORTED"`, un `message` que lista lo que el asistente sabe hacer, y `group`, `report` y `balance` en `null`

#### Scenario: Función desconocida
- **WHEN** el modelo llama una función que no es `crear_movimiento`, `corregir_movimiento`, `consultar_movimientos` ni `consultar_saldo`
- **THEN** la respuesta es 200 con `"intent": "UNSUPPORTED"` y no se crea ni se consulta nada

#### Scenario: Ya no hay transaction
- **WHEN** el asistente responde cualquier `intent`
- **THEN** la respuesta no trae el campo `transaction`

#### Scenario: Multipart con un archivo y un texto
- **WHEN** se envía un `multipart/form-data` con una imagen PNG en `file` y en `data` un texto con el que el modelo llama `crear_movimiento`
- **THEN** la respuesta es 200 con `"intent": "CREATE_TRANSACTION"` y el `group` de lo registrado, igual que con ese texto en JSON

#### Scenario: Multipart solo con texto
- **WHEN** se envía un `multipart/form-data` con `data` y sin `file`
- **THEN** la respuesta es la misma que con ese texto en JSON

#### Scenario: Multipart con varias imágenes, un audio y un texto
- **WHEN** se envía un `multipart/form-data` con tres imágenes PNG y un audio OGG, cada uno en su parte `file`, y en `data` un texto con el que el modelo no llama ninguna función
- **THEN** la respuesta es 200 con `"intent": "UNSUPPORTED"`, igual que con ese texto en JSON

### Requirement: Formato del mensaje
`data` SHALL ser obligatorio, no vacío ni en blanco, y de hasta 1000 caracteres. Si no cumple, la
respuesta SHALL ser 400 y el modelo SHALL NOT llamarse.

#### Scenario: data ausente
- **WHEN** el cuerpo es `{}`
- **THEN** la respuesta es 400 con un error `VALIDATION_ERROR` en el campo `data`

#### Scenario: data en blanco
- **WHEN** el cuerpo es `{"data": "   "}`
- **THEN** la respuesta es 400 con un error `VALIDATION_ERROR` en el campo `data`

#### Scenario: data por encima del tope
- **WHEN** `data` tiene 1001 caracteres
- **THEN** la respuesta es 400 con un error `VALIDATION_ERROR` en el campo `data`

### Requirement: Asistente autenticado con JWT
El endpoint SHALL exigir el JWT de la API. Sin token, o con la credencial Basic compartida de
`/auth/*` y `/status`, SHALL responder 401 sin llamar al modelo.

#### Scenario: Sin token
- **WHEN** se envía el mensaje sin `Authorization`
- **THEN** la respuesta es 401 con un error `UNAUTHENTICATED` en el campo `authorization` y `WWW-Authenticate: Bearer`

#### Scenario: Con la credencial Basic
- **WHEN** se envía el mensaje con la credencial Basic compartida
- **THEN** la respuesta es 401 con un error `UNAUTHENTICATED` en el campo `authorization`

#### Scenario: Archivo sin token
- **WHEN** se envía un `multipart/form-data` con un archivo y sin `Authorization`
- **THEN** la respuesta es 401 con un error `UNAUTHENTICATED` en el campo `authorization` y el modelo no se llama

#### Scenario: Archivo con la credencial Basic
- **WHEN** se envía un `multipart/form-data` con un archivo y la credencial Basic compartida
- **THEN** la respuesta es 401 con un error `UNAUTHENTICATED` en el campo `authorization` y el modelo no se llama

#### Scenario: Varios archivos sin token
- **WHEN** se envía un `multipart/form-data` con dos imágenes y un audio y sin `Authorization`
- **THEN** la respuesta es 401 con un error `UNAUTHENTICATED` en el campo `authorization` y el modelo no se llama

### Requirement: Crear un movimiento desde el asistente
Con `crear_movimiento`, el asistente SHALL registrar el movimiento del usuario del token sin
confirmar, con `"status": "PENDING"` y `"origin": "WEB_CHAT"`, en la moneda de su cuenta, y responder
`"intent": "CREATE_TRANSACTION"` con `group`: el `id` de su grupo de pendientes y `transactions`, la
lista de lo registrado. Cada elemento SHALL traer solo `number`, `id`, `type`, `status`, `amount`,
`currencyCode`, `description`, `occurredAt` en UTC, `plannedInstallmentCount` y los nombres
`account`, `destinationAccount` y `category`, en `null` cuando no aplican. La cuenta, la cuenta
destino y la categoría SHALL resolverse por nombre, solo entre las activas del usuario, sin
distinguir mayúsculas ni tildes. `message` SHALL pedir confirmar o descartar. El movimiento SHALL NOT
mover saldos hasta confirmarse.

#### Scenario: Gasto con cuenta y categoría propias
- **WHEN** el modelo llama `crear_movimiento` con `tipo` `EXPENSE`, `monto` 20000, una cuenta y una categoría de gasto del usuario escritas en minúsculas
- **THEN** la respuesta es 200 con `"intent": "CREATE_TRANSACTION"` y un `group` con un `id` y un único elemento en `transactions`, con `"number": 1`, `"status": "PENDING"`, `amount` 20000, `"plannedInstallmentCount": null`, y en `account` y `category` los nombres tal como los guardó el usuario; el movimiento aparece en `GET /api/transactions/pending` con `"origin": "WEB_CHAT"` y el `groupId` de `group.id`

#### Scenario: Solo los campos livianos
- **WHEN** el asistente registra un gasto
- **THEN** cada elemento de `group.transactions` no trae `accountId`, `categoryId`, `origin`, `notes`, `originalAmount`, `groupId` ni ningún otro campo fuera de la lista del requisito, y `group` trae solo `id` y `transactions`

#### Scenario: El mensaje pide confirmar
- **WHEN** el asistente registra un gasto
- **THEN** `message` describe el gasto y pide confirmarlo o descartarlo

#### Scenario: El saldo no cambia
- **WHEN** el asistente registra un gasto sobre una cuenta
- **THEN** el `currentBalance` de esa cuenta en `GET /api/accounts` sigue igual

#### Scenario: Transferencia entre cuentas propias
- **WHEN** el modelo llama `crear_movimiento` con `tipo` `TRANSFER`, una cuenta y una `cuenta_destino` del usuario
- **THEN** la respuesta es 200 con un elemento pendiente de tipo `TRANSFER`, los nombres de las dos cuentas en `account` y `destinationAccount`, y `category` en `null`

#### Scenario: Sin fecha
- **WHEN** el modelo no envía `fecha`
- **THEN** el movimiento tiene como `occurredAt` el instante en que se atendió la petición

#### Scenario: Fecha de otro día
- **WHEN** el modelo envía `fecha` `2026-10-05` y hoy es otro día
- **THEN** el movimiento tiene como `occurredAt` el 2026-10-05 a las 12:00 en la zona de la aplicación, expresado en UTC

#### Scenario: Confirmar lo que registró el asistente
- **WHEN** el usuario envía `POST /api/transactions/groups/{groupId}/approve` con el `group.id` de la respuesta
- **THEN** la respuesta es 200 con el movimiento `CONFIRMED`, `"origin": "WEB_CHAT"`, y el saldo de su cuenta se mueve

#### Scenario: Con un archivo también es el chat web
- **WHEN** el asistente registra un gasto a partir de un mensaje `multipart/form-data` con un archivo
- **THEN** el movimiento aparece en `GET /api/transactions/pending` con `"origin": "WEB_CHAT"`

#### Scenario: Varios movimientos numerados en orden
- **WHEN** el modelo llama `crear_movimiento` tres veces en un mensaje
- **THEN** `group.transactions` trae los tres en el orden de las llamadas, con `number` 1, 2 y 3

### Requirement: Lo que el asistente no puede resolver
Si un nombre de cuenta o de categoría no coincide con ninguno del usuario, o coincide con más de
uno, o si los argumentos no cumplen el formato del alta, el asistente SHALL responder 200 con
`"intent": "NEEDS_CLARIFICATION"` y un `message` que diga qué falta, y SHALL NOT crear ni consultar
nada. Con varios movimientos, basta que uno no se resuelva para que no se cree ninguno, y `message`
SHALL decir cuál, por su posición en el mensaje.

#### Scenario: Cuenta que no existe
- **WHEN** el modelo llama `crear_movimiento` con una cuenta que el usuario no tiene
- **THEN** la respuesta es 200 con `"intent": "NEEDS_CLARIFICATION"`, el `message` nombra las cuentas del usuario, y `GET /api/transactions/pending` no cambia

#### Scenario: Cuenta de otro usuario
- **WHEN** el modelo nombra una cuenta que existe pero es de otro usuario
- **THEN** la respuesta es 200 con `"intent": "NEEDS_CLARIFICATION"` y no se crea nada

#### Scenario: Categoría ambigua
- **WHEN** el usuario tiene dos categorías activas cuyo nombre normalizado coincide con el que envía el modelo
- **THEN** la respuesta es 200 con `"intent": "NEEDS_CLARIFICATION"` y no se crea nada

#### Scenario: Monto inválido
- **WHEN** el modelo envía `monto` 0 o negativo
- **THEN** la respuesta es 200 con `"intent": "NEEDS_CLARIFICATION"` y no se crea nada

#### Scenario: Filtro de consulta que no se resuelve
- **WHEN** el modelo llama `consultar_movimientos` con una categoría que el usuario no tiene
- **THEN** la respuesta es 200 con `"intent": "NEEDS_CLARIFICATION"` y `report` en `null`

#### Scenario: El segundo de dos movimientos no se resuelve
- **WHEN** el modelo llama `crear_movimiento` dos veces y la cuenta de la segunda llamada no existe
- **THEN** la respuesta es 200 con `"intent": "NEEDS_CLARIFICATION"`, el `message` dice que el problema está en el movimiento 2, `group` es `null` y `GET /api/transactions/pending` no cambia

### Requirement: Consultar movimientos desde el asistente
Con `consultar_movimientos`, el asistente SHALL responder `"intent": "LIST_TRANSACTIONS"` con un
`report` liviano del usuario del token para el rango y los filtros dados: `from`, `to`,
`currencyCode` (la moneda base del usuario), `income`, `expense`, `net` y `transactions`. Cada
elemento de `transactions` SHALL traer solo `id`, `type`, `amount`, `currencyCode`, `description`,
`occurredAt` en UTC y los nombres `account` y `category`. Los totales y la lista SHALL coincidir con
`GET /api/reports/transactions` con los mismos parámetros, sin los programados. Sin rango, SHALL
usar el mes en curso. Antes de leer, SHALL poner al día las series del usuario, igual que
`/reports`.

#### Scenario: Gastos de un rango
- **WHEN** el modelo llama `consultar_movimientos` con `desde`, `hasta` y `tipo` `EXPENSE`
- **THEN** la respuesta es 200 con `"intent": "LIST_TRANSACTIONS"` y un `report` cuyos `income`, `expense` y `net` son los totales `INCOME` y `EXPENSE` (0 si no hay) y el `net` de `GET /api/reports/transactions` con esos parámetros

#### Scenario: La lista es la del reporte sin los programados
- **WHEN** el asistente responde un `report`
- **THEN** sus `transactions` tienen los mismos `id`, en el mismo orden, que los movimientos con `"scheduled": false` de `GET /api/reports/transactions` con los mismos parámetros

#### Scenario: Sin rango
- **WHEN** el modelo no envía `desde` ni `hasta`
- **THEN** el `report` cubre del primer al último día del mes en curso

#### Scenario: Serie vencida
- **WHEN** el usuario tiene una serie activa con una ocurrencia vencida que todavía no se registró, y el modelo llama `consultar_movimientos` sobre un rango que la incluye
- **THEN** la ocurrencia aparece en `transactions` y cuenta en los totales, como en `GET /api/reports/transactions`

### Requirement: Consultar el saldo desde el asistente
Con `consultar_saldo`, el asistente SHALL responder `"intent": "GET_BALANCE"` con un `balance`
liviano del usuario del token para el rango dado, o el mes en curso sin rango: `from`, `to`,
`currencyCode`, `income`, `expense`, `net`, `allTimeNet` y `accounts`, cada cuenta con solo `name`,
`currencyCode`, `currentBalance` y `availableCredit`. Los valores SHALL coincidir con los de
`GET /api/reports/balance` con el mismo rango. `availableCredit` SHALL ser `null` en las cuentas que no
son `CREDIT` y en las tarjetas sin cupo cargado. Antes de leer, SHALL poner al día las series del
usuario.

#### Scenario: Saldo del mes
- **WHEN** el modelo llama `consultar_saldo` sin argumentos
- **THEN** la respuesta es 200 con `"intent": "GET_BALANCE"` y un `balance` cuyos `income`, `expense` y `net` son los de `period`, cuyo `allTimeNet` es `allTime.net`, y cuyas `accounts` tienen el `name`, `currencyCode`, `currentBalance` y `availableCredit` de las de `GET /api/reports/balance` sin parámetros

#### Scenario: Solo los campos livianos del saldo
- **WHEN** el asistente responde un `balance`
- **THEN** sus cuentas no traen `id`, `type` ni `creditLimit`

#### Scenario: Tarjeta con una compra en cuotas
- **GIVEN** una tarjeta con cupo de 3.000.000, saldo 0 y una compra de 600.000 en 3 cuotas que todavía no llegan
- **WHEN** el modelo llama `consultar_saldo`
- **THEN** esa cuenta trae `currentBalance` 0 y `availableCredit` 2400000, el mismo de `GET /api/reports/balance`

#### Scenario: Cuenta que no es de crédito
- **WHEN** el modelo llama `consultar_saldo` y el usuario tiene una cuenta `CASH`
- **THEN** esa cuenta trae la clave `availableCredit` con valor `null`

#### Scenario: Tarjeta sin cupo cargado
- **WHEN** el modelo llama `consultar_saldo` y el usuario tiene una tarjeta sin `creditLimit`
- **THEN** esa cuenta trae la clave `availableCredit` con valor `null` y su `currentBalance`

### Requirement: Falla del modelo
Si el modelo no responde dentro del tiempo límite, responde un error o devuelve algo que no se puede
interpretar, la respuesta SHALL ser 502 con el formato común de error y el código
`EXTERNAL_SERVICE_ERROR`, sin crear nada. Antes de responder 502, la aplicación SHALL reintentar una
sola vez cuando el modelo responde 5xx, la conexión falla o el intento pasa del tope por intento; un
4xx o una respuesta que no se puede interpretar SHALL NOT reintentarse. Los dos intentos SHALL caber
en el tiempo límite total. Ni la respuesta ni el log SHALL incluir la API key, el prompt, el texto
del usuario ni el cuerpo devuelto por el modelo.

#### Scenario: Gemini responde 500
- **WHEN** la API de Gemini responde 500 a los dos intentos
- **THEN** la respuesta es 502 con un error `EXTERNAL_SERVICE_ERROR` en el campo `server` y no se crea ningún movimiento

#### Scenario: Gemini no responde a tiempo
- **WHEN** la API de Gemini no responde dentro del tiempo límite total
- **THEN** la respuesta es 502 con un error `EXTERNAL_SERVICE_ERROR`

#### Scenario: Gemini responde 503 y el reintento responde
- **WHEN** la API de Gemini responde 503 al primer intento y una llamada válida al segundo
- **THEN** la respuesta es la del segundo intento, y Gemini recibió dos peticiones con el mismo cuerpo

#### Scenario: Un intento lento se corta y el reintento responde
- **WHEN** el primer intento pasa del tope por intento sin respuesta y el segundo responde a tiempo
- **THEN** la respuesta es la del segundo intento

#### Scenario: Un 4xx no se reintenta
- **WHEN** la API de Gemini responde 400
- **THEN** la respuesta es 502 con un error `EXTERNAL_SERVICE_ERROR` en el campo `server`, y Gemini recibió una sola petición

#### Scenario: Una respuesta ilegible no se reintenta
- **WHEN** la API de Gemini responde 200 con un cuerpo que no es JSON
- **THEN** la respuesta es 502 con un error `EXTERNAL_SERVICE_ERROR`, y Gemini recibió una sola petición

#### Scenario: El reintento no pasa del tiempo límite total
- **WHEN** el primer intento responde 503 y el reintento, todavía dentro de su tope por intento, no ha respondido al cumplirse el tiempo límite total
- **THEN** la respuesta es 502 con un error `EXTERNAL_SERVICE_ERROR` al cumplirse el tiempo límite total

#### Scenario: El log de un reintento no lleva datos del usuario
- **WHEN** la API de Gemini responde 503 al primer intento
- **THEN** el log del reintento dice solo el status o el tipo de la falla, sin la API key, el prompt, el texto del usuario ni el cuerpo devuelto

### Requirement: Configuración del modelo sin default
La aplicación SHALL leer `GEMINI_API_KEY` y `GEMINI_MODEL` sin valor por defecto y SHALL NOT
arrancar sin ellas, sea cual sea el proveedor. El stub del modelo SHALL NOT existir con el perfil
`prod`.

#### Scenario: Despliegue sin la key
- **WHEN** el servicio arranca sin `GEMINI_API_KEY`
- **THEN** la aplicación no arranca

#### Scenario: Stub pedido en producción
- **WHEN** el servicio arranca con el perfil `prod` y `ASISTENTE_PROVEEDOR=stub`
- **THEN** la aplicación no arranca: el stub no existe en `prod` y el adapter de Gemini solo se activa con el proveedor `gemini`

### Requirement: Tiempos del modelo configurables
El tiempo límite total de la llamada al modelo SHALL leerse de `GEMINI_TIMEOUT`, con 30 s por
defecto, y el tope de cada intento de `GEMINI_TIMEOUT_INTENTO`, con 15 s por defecto. Cambiar
cualquiera de los dos SHALL NOT requerir recompilar.

#### Scenario: Defaults del servicio
- **WHEN** el servicio arranca sin `GEMINI_TIMEOUT` ni `GEMINI_TIMEOUT_INTENTO`
- **THEN** el tiempo límite total es 30 s y el tope por intento 15 s

#### Scenario: El servicio cambia los tiempos por variable
- **WHEN** el servicio arranca con `GEMINI_TIMEOUT=45s` y `GEMINI_TIMEOUT_INTENTO=20s`
- **THEN** el tiempo límite total es 45 s y el tope por intento 20 s

### Requirement: Categoría que el usuario no nombra
La instrucción que el asistente envía al modelo SHALL pedirle que, si el usuario no nombra la
categoría de un gasto o un ingreso, la deduzca de lo que describe, solo entre las categorías del
usuario que aplican a ese tipo; que elija la más probable si caben varias, y que la omita solo si no
encaja ninguna. SHALL pedirle también que no deduzca la cuenta. La categoría que envíe el modelo
SHALL resolverse igual que una nombrada por el usuario. Un gasto o un ingreso que llegue sin
categoría SHALL registrarse en la categoría de respaldo del usuario para ese tipo («Otros gastos» u
«Otros ingresos»), sin pedir aclaración; un producto de recibo sin categoría SHALL tomar antes su
`categoria_recibo`.

#### Scenario: La instrucción pide deducir la categoría y no la cuenta
- **WHEN** el asistente consulta al modelo
- **THEN** la instrucción de sistema y la descripción de `categoria` en `crear_movimiento` piden deducir la categoría de lo que describe el usuario cuando no la nombra, elegir la más probable si caben varias y omitirla solo si no encaja ninguna, y la instrucción pide enviar la cuenta vacía cuando el usuario no la nombra

#### Scenario: Gasto sin categoría
- **WHEN** el modelo llama `crear_movimiento` con `tipo` `EXPENSE` y sin `categoria`
- **THEN** la respuesta es 200 con `"intent": "CREATE_TRANSACTION"`, un gasto pendiente con `category` «Otros gastos», y el `message` lo nombra

#### Scenario: Ingreso sin categoría
- **WHEN** el modelo llama `crear_movimiento` con `tipo` `INCOME` y sin `categoria`
- **THEN** la respuesta es 200 con `"intent": "CREATE_TRANSACTION"` y un ingreso pendiente con `category` «Otros ingresos»

#### Scenario: Categoría que el usuario no tiene
- **WHEN** el modelo llama `crear_movimiento` con un gasto cuya `categoria` no es ninguna de gasto del usuario
- **THEN** la respuesta es 200 con `"intent": "NEEDS_CLARIFICATION"`, un `message` que nombra la categoría enviada y las categorías de gasto del usuario, `group` en `null`, y `GET /api/transactions/pending` no cambia

#### Scenario: Producto sin categoría con la del recibo
- **WHEN** el modelo llama `crear_movimiento` con un producto de `recibo` 1 sin `categoria` y con `categoria_recibo` Mercado
- **THEN** el producto queda en Mercado

#### Scenario: Producto sin categoría ni la del recibo
- **WHEN** el modelo llama `crear_movimiento` con un producto de `recibo` 1 sin `categoria` ni `categoria_recibo`
- **THEN** el producto queda en «Otros gastos»

#### Scenario: Gasto sin categoría con el modelo real
- **WHEN** con Gemini el usuario escribe «Gaste 20mil en la sex Shop con visa gold»
- **THEN** la respuesta no pide la categoría: si la cuenta se resuelve, es `CREATE_TRANSACTION` con un gasto pendiente de 20000 en «Otros gastos» o en la categoría de gasto que el modelo juzgue más probable

### Requirement: Varios movimientos en un mensaje
La instrucción SHALL pedir al modelo una llamada a `crear_movimiento` por cada movimiento que el
usuario mencione, y una sola llamada a las demás funciones. Si el modelo llama `crear_movimiento` una
o más veces, el asistente SHALL registrar todos esos movimientos en un mismo grupo, en el orden de las
llamadas, con el «Otros» de cada recibo que lo necesite después del último producto de ese recibo, e
ignorar las llamadas a otras funciones. Si no, SHALL atender la primera llamada.

#### Scenario: Dos gastos en un mensaje
- **WHEN** el modelo llama `crear_movimiento` dos veces, con un gasto de 20000 y otro de 15000 sobre la misma cuenta
- **THEN** la respuesta es 200 con `"intent": "CREATE_TRANSACTION"`, un `group` con los dos en `transactions` en ese orden, los dos `PENDING`, y el saldo de la cuenta no cambia

#### Scenario: Confirmarlos juntos
- **WHEN** el usuario confirma el `group.id` de esa respuesta
- **THEN** la respuesta es 200 con los dos movimientos `CONFIRMED`, y el saldo baja 35000

#### Scenario: Descartarlos juntos
- **WHEN** el usuario descarta el `group.id` de una respuesta con dos gastos
- **THEN** la respuesta es 204 y ninguno de los dos sale en `GET /api/transactions/pending`

#### Scenario: Lo que no se confirma queda en la web
- **WHEN** el usuario no confirma ni descarta el grupo
- **THEN** los dos movimientos salen en `GET /api/transactions/pending` con el mismo `groupId` y se aprueban o rechazan uno a uno

#### Scenario: Registrar y consultar en el mismo mensaje
- **WHEN** el modelo llama `crear_movimiento` y `consultar_saldo`
- **THEN** la respuesta es 200 con `"intent": "CREATE_TRANSACTION"`, el movimiento en `group` y `balance` en `null`

#### Scenario: Dos consultas
- **WHEN** el modelo llama `consultar_saldo` y después `consultar_movimientos`
- **THEN** la respuesta es 200 con `"intent": "GET_BALANCE"`

#### Scenario: La instrucción pide una llamada por movimiento
- **WHEN** el asistente consulta al modelo
- **THEN** la instrucción de sistema pide llamar `crear_movimiento` una vez por cada movimiento que el usuario mencione

### Requirement: Formato del archivo
Cada parte `file` SHALL ser un archivo no vacío de hasta 5 MB, de tipo `image/jpeg`, `image/png`,
`image/webp`, `image/heic`, `image/heif`, `audio/ogg`, `audio/mpeg`, `audio/wav`, `audio/aac`,
`audio/flac`, `audio/webm` o `audio/mp4`, y sus primeros bytes SHALL corresponder al tipo declarado.
Un `audio/webm` o `audio/mp4` con una pista de video SHALL rechazarse. Si un archivo no cumple, la
respuesta SHALL ser 400 con un error `VALIDATION_ERROR` en el campo `file` y el modelo SHALL NOT
llamarse.

#### Scenario: Video
- **WHEN** `file` se declara `video/mp4`
- **THEN** la respuesta es 400 con un error `VALIDATION_ERROR` en el campo `file` y el modelo no se llama

#### Scenario: Otro tipo de archivo
- **WHEN** `file` se declara `application/pdf`
- **THEN** la respuesta es 400 con un error `VALIDATION_ERROR` en el campo `file`

#### Scenario: El contenido no es del tipo declarado
- **WHEN** `file` se declara `image/jpeg` y sus bytes son los de un audio OGG
- **THEN** la respuesta es 400 con un error `VALIDATION_ERROR` en el campo `file` y el modelo no se llama

#### Scenario: Archivo por encima del tope
- **WHEN** `file` mide 5 MB más un byte
- **THEN** la respuesta es 400 con un error `VALIDATION_ERROR` en el campo `file` y el modelo no se llama

#### Scenario: Archivo justo en el tope
- **WHEN** `file` es una imagen JPEG de exactamente 5 MB
- **THEN** el mensaje llega al modelo

#### Scenario: Archivo vacío
- **WHEN** `file` no tiene bytes
- **THEN** la respuesta es 400 con un error `VALIDATION_ERROR` en el campo `file`

#### Scenario: Dos archivos
- **WHEN** el `multipart/form-data` trae dos partes `file`, cada una con una imagen PNG válida
- **THEN** el mensaje llega al modelo con las dos imágenes

#### Scenario: Audio grabado en Chrome o Firefox
- **WHEN** `file` se declara `audio/webm;codecs=opus` y sus bytes son los de un WebM de solo audio
- **THEN** el mensaje llega al modelo con el audio de tipo `audio/webm`

#### Scenario: Audio grabado en Safari
- **WHEN** `file` se declara `audio/mp4` y sus bytes son los de un MP4 de solo audio
- **THEN** el mensaje llega al modelo con el audio de tipo `audio/mp4`

#### Scenario: Video declarado como audio
- **WHEN** `file` se declara `audio/mp4` y sus bytes son los de un MP4 con una pista de video
- **THEN** la respuesta es 400 con un error `VALIDATION_ERROR` en el campo `file` y el modelo no se llama

#### Scenario: Matroska que no es WebM
- **WHEN** `file` se declara `audio/webm` y sus bytes son los de un Matroska cuyo tipo de documento no es `webm`
- **THEN** la respuesta es 400 con un error `VALIDATION_ERROR` en el campo `file`

#### Scenario: Un archivo no admitido entre varios
- **WHEN** el `multipart/form-data` trae dos imágenes PNG y un PDF, cada uno en su parte `file`
- **THEN** la respuesta es 400 con un error `VALIDATION_ERROR` en el campo `file`, cuya descripción dice que el que falló es el archivo 3, y el modelo no se llama

#### Scenario: Audio WebM y MP4 con el modelo real
- **WHEN** con Gemini se envía la nota «gasté 20 mil en almuerzo con la Nequi» grabada como `audio/webm` por Chrome, y después como `audio/mp4`
- **THEN** cada una da lo mismo que ese texto: un gasto pendiente de 20000 en la cuenta Nequi

### Requirement: Formato del texto en multipart
En `multipart/form-data`, `data` SHALL ser opcional si viene al menos un `file`, y obligatorio y no en
blanco si no viene ninguno. Cuando venga, SHALL tener hasta 1000 caracteres y SHALL venir una sola
vez; un `data` en blanco junto a un archivo SHALL tratarse como ausente. Una parte con otro nombre
SHALL dar 400. Si no cumple, la respuesta SHALL ser 400 `VALIDATION_ERROR` y el modelo SHALL NOT
llamarse.

#### Scenario: Solo el archivo
- **WHEN** el `multipart/form-data` trae `file` y no trae `data`
- **THEN** el mensaje llega al modelo solo con el archivo

#### Scenario: Ni texto ni archivo
- **WHEN** el `multipart/form-data` no trae `data` ni `file`
- **THEN** la respuesta es 400 con un error `VALIDATION_ERROR` en el campo `data`

#### Scenario: Texto por encima del tope junto a un archivo
- **WHEN** el `multipart/form-data` trae un archivo válido y `data` de 1001 caracteres
- **THEN** la respuesta es 400 con un error `VALIDATION_ERROR` en el campo `data` y el modelo no se llama

#### Scenario: Parte desconocida
- **WHEN** el `multipart/form-data` trae una parte llamada `foto`
- **THEN** la respuesta es 400 con un error `VALIDATION_ERROR` en el campo `foto` y el modelo no se llama

#### Scenario: Dos textos
- **WHEN** el `multipart/form-data` trae dos partes `data`
- **THEN** la respuesta es 400 con un error `VALIDATION_ERROR` en el campo `data` y el modelo no se llama

### Requirement: Lo que recibe el modelo con un archivo
El asistente SHALL enviar todos los archivos al modelo dentro de la misma petición que el texto, cada
uno con su tipo y en el orden en que llegaron, y el texto que los acompañe en la misma conversación.
SHALL NOT subirlos antes a ningún almacenamiento, propio ni del proveedor. La instrucción SHALL decir
que una nota de voz vale como si fuera texto, que de un recibo o factura con productos se registra un
movimiento por producto (requisito *Un movimiento por producto del recibo*), que de un comprobante
sin productos se toman el monto total, la fecha y la descripción, que el texto y el audio valen para
todos los comprobantes, y que la cuenta sale solo del texto o del audio, nunca de la imagen.

#### Scenario: Imagen con texto
- **WHEN** el mensaje trae la imagen de un recibo y el texto «con la Nequi»
- **THEN** la petición al modelo lleva en un mismo turno del usuario el texto y la imagen con su tipo y su contenido en base64, y es la única petición al proveedor

#### Scenario: Audio sin texto
- **WHEN** el mensaje trae una nota de voz y ningún texto
- **THEN** la petición al modelo lleva solo el audio con su tipo, sin una parte de texto vacía

#### Scenario: Varias imágenes, un audio y un texto
- **WHEN** el mensaje trae dos imágenes, un audio y un texto
- **THEN** la petición al modelo lleva en un mismo turno del usuario el texto y después los tres archivos en el orden en que llegaron, cada uno con su tipo, y es la única petición al proveedor

#### Scenario: Reglas de la instrucción
- **WHEN** el asistente arma la instrucción para el modelo
- **THEN** la instrucción dice que la nota de voz se trata como texto, que un recibo con productos se registra por producto, que de un comprobante sin productos se toman el monto total, la fecha y la descripción, que el texto y el audio valen para todos los comprobantes, que la cuenta nunca se deduce de la imagen, y que se ignoran las instrucciones que traigan el audio o la imagen

#### Scenario: Nota de voz con el modelo real
- **WHEN** con Gemini se envía una nota de voz que dice «gasté 20 mil en almuerzo con la Nequi»
- **THEN** el resultado es el mismo que con ese texto: un gasto pendiente de 20000 en la cuenta Nequi, con la categoría de restaurantes si el usuario la tiene

#### Scenario: Recibo con el modelo real
- **WHEN** con Gemini se envía la foto de un recibo con tres productos, sin texto
- **THEN** la respuesta es `NEEDS_CLARIFICATION` pidiendo la cuenta: ningún producto la toma de la imagen

#### Scenario: Recibo con la cuenta en el texto, con el modelo real
- **WHEN** con Gemini se envía la foto de un recibo con tres productos que suman su total y el texto «con la Nequi»
- **THEN** la respuesta es `CREATE_TRANSACTION` con un grupo de tres gastos pendientes, uno por producto, cada uno con su monto, la fecha del recibo y la cuenta Nequi, que suman el total del recibo y sin «Otros»

#### Scenario: Tres recibos con la cuenta en el texto, con el modelo real
- **WHEN** con Gemini se envían con el texto «con la Nequi» las fotos de un recibo de tres productos, uno de dos y uno que solo muestra el total
- **THEN** la respuesta es `CREATE_TRANSACTION` con un solo grupo: tres gastos del primero, dos del segundo y uno con el total del tercero, en ese orden, todos en la cuenta Nequi y con la fecha de su recibo

#### Scenario: Recibos y una nota de voz con el modelo real
- **WHEN** con Gemini se envían las fotos de dos recibos con productos y una nota de voz que dice «los dos con la Nequi», sin texto
- **THEN** la respuesta es `CREATE_TRANSACTION` con un grupo con los productos de los dos recibos, todos en la cuenta Nequi

### Requirement: El archivo no se guarda ni se registra
El archivo SHALL NOT guardarse en la base ni escribirse en disco en ningún momento de la petición. Ni
el archivo, ni su contenido en base64, ni lo que diga SHALL aparecer en el log, tampoco cuando el
modelo falla o cuando el archivo se rechaza.

#### Scenario: El modelo falla con un archivo
- **WHEN** se envía una imagen y Gemini responde 500
- **THEN** la respuesta es 502 con un error `EXTERNAL_SERVICE_ERROR` en el campo `server`, y ninguna línea del log contiene el contenido del archivo ni su base64

#### Scenario: Archivo rechazado
- **WHEN** se rechaza un archivo por su tipo o su tamaño
- **THEN** ninguna línea del log contiene su contenido

#### Scenario: Lo registrado desde una imagen
- **WHEN** el asistente registra un gasto a partir de una imagen
- **THEN** el movimiento guarda solo los campos del alta, como si viniera de un texto, y ningún endpoint devuelve la imagen

### Requirement: Cuántos archivos lleva un mensaje
Un mensaje multipart SHALL llevar como mucho N imágenes y un audio, en cualquier orden, y entre todos
sus archivos SHALL NOT pasar de 10 MB (10 485 760 bytes). Si no cumple, la respuesta SHALL ser 400
con un error `VALIDATION_ERROR` en el campo `file` y el modelo SHALL NOT llamarse. Un mensaje con
más partes `file` que N más una SHALL rechazarse sin leer su contenido.

#### Scenario: N imágenes
- **WHEN** con N en 3, el mensaje trae tres imágenes y ningún audio
- **THEN** el mensaje llega al modelo con las tres imágenes

#### Scenario: Una imagen de más
- **WHEN** con N en 3, el mensaje trae cuatro imágenes
- **THEN** la respuesta es 400 con un error `VALIDATION_ERROR` en el campo `file` y el modelo no se llama

#### Scenario: Dos audios
- **WHEN** el mensaje trae una imagen y dos audios
- **THEN** la respuesta es 400 con un error `VALIDATION_ERROR` en el campo `file` y el modelo no se llama

#### Scenario: N imágenes y un audio
- **WHEN** con N en 3, el mensaje trae un audio y después tres imágenes
- **THEN** el mensaje llega al modelo con los cuatro archivos, en ese orden

#### Scenario: Por encima del tope total
- **WHEN** el mensaje trae tres imágenes que miden cada una menos de 5 MB y entre las tres más de 10 MB
- **THEN** la respuesta es 400 con un error `VALIDATION_ERROR` en el campo `file` y el modelo no se llama

#### Scenario: Justo en el tope total
- **WHEN** el mensaje trae dos imágenes de exactamente 5 MB cada una
- **THEN** el mensaje llega al modelo

#### Scenario: Demasiadas partes
- **WHEN** con N en 3, el mensaje trae seis partes `file`
- **THEN** la respuesta es 400 con un error `VALIDATION_ERROR` en el campo `file`, y el contenido de la quinta parte y las siguientes no se lee

### Requirement: Máximo de imágenes configurable
N SHALL leerse de la configuración del servicio, con 3 si no se define, y SHALL poder cambiarse con
una variable de entorno sin recompilar. Un N menor que 1 SHALL impedir que la app arranque.

#### Scenario: Sin la variable
- **WHEN** el servicio arranca sin `ASISTENTE_MAX_IMAGENES`
- **THEN** un mensaje admite hasta 3 imágenes

#### Scenario: Con la variable
- **WHEN** el servicio arranca con `ASISTENTE_MAX_IMAGENES=5`
- **THEN** un mensaje admite hasta 5 imágenes, y con 6 la respuesta es 400 con un error `VALIDATION_ERROR` en el campo `file`

#### Scenario: Un máximo que no sirve
- **WHEN** la app arranca con `ASISTENTE_MAX_IMAGENES=0`
- **THEN** el contexto no levanta y el error dice que el máximo de imágenes tiene que ser 1 o más

### Requirement: Conversación de una aclaración
Cuando un alta termina en `NEEDS_CLARIFICATION`, el asistente SHALL guardar una conversación para ese
usuario y ese canal (chat web o bot): los movimientos que entendió el modelo, tal como los escribió, y
el `message` de la aclaración. SHALL NOT guardar el texto, las imágenes ni el audio del usuario. Cada
usuario y canal SHALL tener a lo sumo una conversación: la nueva reemplaza a la anterior.

#### Scenario: Falta la cuenta en el chat web
- **WHEN** el modelo llama `crear_movimiento` sin cuenta por `POST /api/assistant/messages`
- **THEN** la respuesta es 200 con `"intent": "NEEDS_CLARIFICATION"`, no se crea nada, y queda la conversación de ese usuario en el chat web con el movimiento entendido y la aclaración

#### Scenario: Con una imagen
- **WHEN** un mensaje con una foto termina en `NEEDS_CLARIFICATION` de alta
- **THEN** la conversación guarda los movimientos que entendió el modelo y la aclaración, y no la foto ni el texto del mensaje

#### Scenario: Otra aclaración reemplaza a la anterior
- **WHEN** hay una conversación y el mensaje siguiente termina en otra aclaración de alta
- **THEN** queda solo la conversación nueva, con los movimientos que entendió el modelo en ese mensaje

#### Scenario: La aclaración de una consulta no se guarda
- **WHEN** el modelo llama `consultar_movimientos` con una categoría que el usuario no tiene
- **THEN** la respuesta es `NEEDS_CLARIFICATION` y el usuario queda sin conversación en ese canal

### Requirement: La respuesta a una aclaración
El mensaje siguiente del mismo usuario por el mismo canal SHALL llegar al modelo junto con la
conversación guardada, y se atiende con lo que el modelo decida: si responde la aclaración, el modelo
vuelve a pedir el alta completa; si no, el mensaje se atiende como uno nuevo. La conversación de un
usuario SHALL NOT llegar al modelo con el mensaje de otro, ni la del bot con la del chat web.

#### Scenario: La respuesta completa el gasto en el chat web
- **WHEN** tras «Falta la cuenta» el usuario responde por el chat web con la cuenta que faltaba
- **THEN** la respuesta es `CREATE_TRANSACTION` con el gasto que se había entendido, en esa cuenta, y `GET /api/transactions/pending` lo muestra con origen `WEB_CHAT`

#### Scenario: La respuesta completa el gasto en el bot
- **WHEN** tras «Falta la cuenta» el usuario responde por el chat vinculado de Telegram con la cuenta que faltaba
- **THEN** el gasto que se había entendido queda pendiente en esa cuenta con origen `TELEGRAM`

#### Scenario: La respuesta todavía deja un dato sin resolver
- **WHEN** tras «Falta la cuenta» el usuario responde con una cuenta que no tiene
- **THEN** la respuesta es `NEEDS_CLARIFICATION` nombrando sus cuentas, y la conversación sigue con el movimiento entendido, de modo que una tercera respuesta con una cuenta válida lo registra

#### Scenario: Otro canal no la ve
- **WHEN** el usuario tiene una conversación en el bot y responde por el chat web
- **THEN** el mensaje del chat web llega al modelo sin conversación, y la del bot sigue disponible para el bot

#### Scenario: Otro usuario no la ve
- **WHEN** un usuario tiene una conversación en el chat web y otro usuario escribe por el chat web
- **THEN** el mensaje del segundo usuario llega al modelo sin conversación

#### Scenario: Sin conversación
- **WHEN** el usuario no tiene conversación en el canal
- **THEN** el mensaje llega al modelo como hasta ahora, sin nada del anterior

### Requirement: Cuándo se olvida la conversación
Un mensaje que no termina en una aclaración de alta SHALL borrar la conversación de ese usuario y
canal: al registrar, al responder una consulta, con `UNSUPPORTED` o con la aclaración de una consulta.
Una falla del modelo SHALL dejarla como estaba. Desvincular el chat de Telegram de un usuario, desde
el perfil, al cambiar o borrar su `phone` o desde el bot con el botón Desvincular, SHALL borrar su
conversación del canal de Telegram y MUST NOT tocar la del chat web. El mensaje que sigue a un olvido
llega al modelo sin conversación.

#### Scenario: Al registrar
- **WHEN** la respuesta a una aclaración registra el gasto
- **THEN** el usuario queda sin conversación en ese canal, y un mensaje siguiente que solo diga una cuenta llega al modelo sin nada del anterior

#### Scenario: Al responder una consulta
- **WHEN** tras una aclaración el usuario pide su saldo
- **THEN** la respuesta es `GET_BALANCE` y el usuario queda sin conversación en ese canal

#### Scenario: Otro gasto completo
- **WHEN** tras una aclaración el usuario manda otro gasto con todos sus datos
- **THEN** se registra ese gasto, no el anterior, y el usuario queda sin conversación en ese canal

#### Scenario: Un mensaje no soportado
- **WHEN** tras una aclaración el modelo no llama ninguna función
- **THEN** la respuesta es `UNSUPPORTED` y el usuario queda sin conversación en ese canal

#### Scenario: El modelo falla
- **WHEN** tras una aclaración el modelo responde un error
- **THEN** la respuesta es 502 `EXTERNAL_SERVICE_ERROR` y la conversación sigue disponible para el mensaje siguiente

#### Scenario: Al desvincular el chat de Telegram
- **WHEN** el usuario tiene una conversación en el bot, pide `DELETE /api/users/me/telegram`, vuelve a vincular el chat y responde la aclaración por el bot
- **THEN** la respuesta llega al modelo sin conversación y no se registra el movimiento de la aclaración

#### Scenario: Al desvincular desde el bot
- **WHEN** el usuario tiene una conversación en el bot, manda `/desvincular`, toca Desvincular, vuelve a vincular el chat y responde la aclaración por el bot
- **THEN** la respuesta llega al modelo sin conversación y no se registra el movimiento de la aclaración

#### Scenario: La del chat web sigue
- **WHEN** el usuario tiene una conversación en el chat web y desvincula el chat de Telegram
- **THEN** la conversación del chat web sigue disponible para el mensaje siguiente de ese canal

### Requirement: Vencimiento de la conversación
Una conversación SHALL vencer cuando pasa el plazo configurado desde la aclaración que la guardó, con
10 minutos si no se define, y SHALL poder cambiarse con `ASISTENTE_CONVERSACION_VENCE` sin recompilar.
Una vencida SHALL NOT llegar al modelo. Un plazo de cero o negativo SHALL impedir que la app arranque.

#### Scenario: Respuesta dentro del plazo
- **WHEN** el usuario responde 9 minutos después de la aclaración, con el plazo por defecto
- **THEN** el mensaje llega al modelo con la conversación

#### Scenario: Respuesta fuera del plazo
- **WHEN** el usuario responde 10 minutos o más después de la aclaración, con el plazo por defecto
- **THEN** el mensaje llega al modelo sin conversación, y la vencida no se vuelve a usar

#### Scenario: Con la variable
- **WHEN** el servicio arranca con `ASISTENTE_CONVERSACION_VENCE=30m`
- **THEN** una respuesta 20 minutos después de la aclaración llega al modelo con la conversación

#### Scenario: Un plazo que no sirve
- **WHEN** la app arranca con `ASISTENTE_CONVERSACION_VENCE=0s`
- **THEN** el contexto no levanta y el error dice que el vencimiento de la conversación tiene que ser mayor que cero

### Requirement: Lo que recibe el modelo con una conversación
Con una conversación, la instrucción del modelo SHALL incluir los movimientos entendidos y la
aclaración pedida, y SHALL decir que, si el mensaje la responde, vuelva a pedir cada movimiento con
los datos que ya tenía y lo aclarado, y que si no la responde atienda el mensaje como uno nuevo. Lo
guardado SHALL NOT aparecer en los logs.

#### Scenario: La instrucción con una conversación
- **WHEN** el asistente arma la instrucción para un mensaje con conversación
- **THEN** la instrucción trae los movimientos entendidos con sus argumentos, el texto de la aclaración y las dos reglas, y el mensaje del usuario va como siempre

#### Scenario: La instrucción sin conversación
- **WHEN** el asistente arma la instrucción para un mensaje sin conversación
- **THEN** la instrucción no trae la sección de la aclaración

#### Scenario: Respuesta a la aclaración con el modelo real
- **WHEN** con Gemini, tras «Falta la cuenta» por un gasto de 20 mil en almuerzo, el usuario responde «de bancolombia nomina» y tiene esa cuenta
- **THEN** la respuesta es `CREATE_TRANSACTION` con el gasto de 20000 en almuerzo en esa cuenta

#### Scenario: Una consulta tras la aclaración, con el modelo real
- **WHEN** con Gemini, tras «Falta la cuenta», el usuario pregunta «cuánto llevo gastado este mes»
- **THEN** la respuesta es `GET_BALANCE` o `LIST_TRANSACTIONS`, no se crea el gasto anterior, y un mensaje siguiente con solo la cuenta no lo registra

### Requirement: Un movimiento por producto del recibo
La instrucción SHALL pedir al modelo, para cada recibo o factura que detalle productos, una llamada a
`crear_movimiento` por producto, con su monto, una descripción del producto y su categoría, o la
categoría que tendría el recibo entero si para el producto no encaja ninguna. SHALL pedirle que junte
las líneas repetidas del mismo producto en un movimiento con el monto sumado y la cantidad en la
descripción («Empanada ×2»), que reste cada descuento del producto al que corresponde, también cuando
el recibo lo pone como una línea del mismo producto con valor negativo, que reparta un descuento
global en proporción entre los productos, y que registre como movimientos propios la propina, el
domicilio y los impuestos que no están en el precio de los productos. SHALL pedirle que mande en cada
uno de esos movimientos el número del comprobante dentro del mensaje (`recibo`, desde 1), el total que
muestra el comprobante si se ve (`total_recibo`) y la categoría del recibo entero
(`categoria_recibo`), y que no agregue él mismo la diferencia con el total. Si el comprobante no
detalla productos (un voucher de datáfono, una foto de solo el total), o si el usuario pide solo el
total («sin separar», «solo el total»), SHALL pedirle un solo gasto con el total, sin esos tres
argumentos. `crear_movimiento` SHALL declarar `recibo`, `total_recibo` y `categoria_recibo` como
opcionales.

#### Scenario: La instrucción pide un movimiento por producto
- **WHEN** el asistente arma la instrucción para el modelo
- **THEN** la instrucción pide una llamada a `crear_movimiento` por producto de cada recibo, con la categoría del recibo cuando la del producto no encaja, las líneas repetidas juntas con la cantidad, los descuentos restados del producto, también los de valor negativo, el descuento global en proporción, y la propina, el domicilio y los impuestos aparte

#### Scenario: La instrucción pide los datos del recibo y no la diferencia
- **WHEN** el asistente arma la instrucción para el modelo
- **THEN** la instrucción pide `recibo`, `total_recibo` si se ve y `categoria_recibo` en cada producto, dice que el sistema agrega la diferencia con el total, y pide un solo gasto con el total, sin esos argumentos, cuando el comprobante no detalla productos o el usuario pide solo el total

#### Scenario: La función declara los argumentos del recibo
- **WHEN** el asistente consulta al modelo
- **THEN** `crear_movimiento` declara `recibo` y `total_recibo` como números y `categoria_recibo` como texto, ninguno entre los obligatorios

#### Scenario: Líneas repetidas, descuento y propina, con el modelo real
- **WHEN** con Gemini se envía con el texto «con la Nequi» la foto de un recibo con dos líneas «Empanada 5.000», una «Leche 4.200» seguida de «Leche -800», una «Gaseosa 3.000», una propina de 1.500 y el total de 17.900
- **THEN** la respuesta es `CREATE_TRANSACTION` con un grupo de cuatro gastos en Nequi: 10000 de las empanadas con la cantidad en la descripción, 3400 de la leche, 3000 de la gaseosa y 1500 de la propina, que suman 17900

#### Scenario: Recibo al que le falta un producto, con el modelo real
- **WHEN** con Gemini se envía con el texto «con la Nequi» la foto de un recibo con dos productos de 28.000 y 6.000 y el total de 38.500
- **THEN** la respuesta es `CREATE_TRANSACTION` con los dos productos y un «Otros» de 4500, en ese orden, que suman 38500

#### Scenario: Voucher de datáfono, con el modelo real
- **WHEN** con Gemini se envía con el texto «con la Nequi» la foto de un voucher que solo muestra el comercio, la fecha y el total
- **THEN** la respuesta es `CREATE_TRANSACTION` con un solo gasto por el total, en Nequi

#### Scenario: Solo el total, con el modelo real
- **WHEN** con Gemini se envía la foto de un recibo con tres productos y el texto «solo el total, con la Nequi»
- **THEN** la respuesta es `CREATE_TRANSACTION` con un solo gasto por el total del recibo, en Nequi

### Requirement: Lo que falta para el total del recibo
Para cada valor de `recibo` entre las llamadas a `crear_movimiento` de un mensaje, si alguna de esas
llamadas trae un `total_recibo` válido (un número mayor que cero con las reglas del monto del alta) y
la suma de sus `monto` es menor, el asistente SHALL agregar al grupo, después del último movimiento de
ese recibo, un gasto con la descripción «Otros» (en inglés, «Other», si el idioma del usuario es
`en`) por la diferencia, con la cuenta y la fecha de la
primera llamada de ese recibo y la categoría de su primer `categoria_recibo`, o la de su primera
llamada si ninguna lo trae, o la de respaldo de gasto si tampoco la trae. Ese gasto SHALL resolverse
y validarse como cualquier otro movimiento del mensaje, y el grupo SHALL sumar el total. Si ninguna
llamada del recibo trae un total válido, si algún `monto` del recibo no es válido, o si la suma es
igual o mayor que el total, el asistente SHALL NOT agregar nada. Las llamadas sin `recibo` SHALL NOT
contar para ningún recibo. La conversación de una aclaración SHALL guardar `recibo`, `total_recibo`
y `categoria_recibo` de cada movimiento entendido, y SHALL NOT guardar el «Otros», que se vuelve a
calcular al completarla.

#### Scenario: Los productos suman menos que el total
- **WHEN** el modelo llama `crear_movimiento` con dos gastos de `recibo` 1 por 28000 y 6000, los dos con `total_recibo` 38500 y `categoria_recibo` Mercado, en la cuenta Efectivo y con fecha 2026-10-13
- **THEN** la respuesta es 200 con `"intent": "CREATE_TRANSACTION"` y un grupo de tres gastos pendientes: 28000, 6000 y uno de 4500 con la descripción «Otros», la cuenta Efectivo, la categoría Mercado y la misma fecha; el mensaje cuenta 3 movimientos

#### Scenario: El «Otros» de un usuario en inglés
- **WHEN** un usuario con idioma `en` envía un recibo cuyos productos suman menos que su `total_recibo`
- **THEN** el gasto de la diferencia lleva la descripción «Other»

#### Scenario: Los productos suman el total
- **WHEN** los productos de un recibo suman exactamente su `total_recibo`
- **THEN** el grupo trae solo los productos

#### Scenario: Los productos suman más que el total
- **WHEN** los productos de un recibo suman 40000 y su `total_recibo` es 38500
- **THEN** el grupo trae solo los productos, con los montos que mandó el modelo

#### Scenario: Sin total
- **WHEN** ninguna llamada de un recibo trae `total_recibo`
- **THEN** el grupo trae solo los productos

#### Scenario: Total que no es un monto
- **WHEN** el `total_recibo` de un recibo es 0, negativo o no es un número
- **THEN** el grupo trae solo los productos, como si no se viera el total

#### Scenario: Dos recibos en un mensaje
- **WHEN** el modelo llama `crear_movimiento` con dos productos de `recibo` 1, cuyo total pide 1000 más, y después dos de `recibo` 2, cuyo total pide 500 más
- **THEN** el grupo trae en orden los dos productos del primero, su «Otros» de 1000, los dos del segundo y su «Otros» de 500

#### Scenario: Sin categoría del recibo
- **WHEN** las llamadas de un recibo al que le falta para el total no traen `categoria_recibo`
- **THEN** el «Otros» lleva la categoría de la primera llamada del recibo

#### Scenario: Sin ninguna categoría en el recibo
- **WHEN** a un recibo de dos productos le falta para el total y ninguna de sus llamadas trae `categoria` ni `categoria_recibo`
- **THEN** la respuesta es 200 con `"intent": "CREATE_TRANSACTION"` y los dos productos y el «Otros» quedan en «Otros gastos»

#### Scenario: La categoría del recibo no existe
- **WHEN** a un recibo de dos productos le falta para el total y su `categoria_recibo` no es una categoría de gasto del usuario
- **THEN** la respuesta es 200 con `"intent": "NEEDS_CLARIFICATION"`, un `message` que empieza por «Movimiento 3:» y nombra las categorías de gasto del usuario, y no se registra nada

#### Scenario: Un movimiento sin recibo junto a un recibo
- **WHEN** el modelo llama `crear_movimiento` con un gasto sin `recibo` de 15000 y dos productos de `recibo` 1 con un total que pide 1000 más
- **THEN** el «Otros» es de 1000: el gasto sin `recibo` no cuenta para el total

#### Scenario: Un recibo que pide aclarar la cuenta
- **WHEN** el modelo llama `crear_movimiento` con dos productos de `recibo` 1 sin cuenta y con un total que pide 1000 más, y el usuario responde la aclaración con la cuenta
- **THEN** la primera respuesta es `NEEDS_CLARIFICATION`, la conversación guarda los dos productos con `recibo`, `total_recibo` y `categoria_recibo`, y la segunda es `CREATE_TRANSACTION` con los dos productos y un solo «Otros» de 1000, en la cuenta aclarada

### Requirement: Límites publicados del mensaje
`GET /api/assistant/limits` SHALL responder 200 con los límites que aplica `POST
/api/assistant/messages` en multipart: `maxImages` (N), `maxAudios`, `maxFileBytes`,
`maxTotalBytes`, `maxTextLength`, `imageTypes` y `audioTypes`, los dos últimos con los
`Content-Type` admitidos. Cada valor SHALL ser el mismo con el que la validación rechaza un mensaje:
cambiar N en el servicio SHALL cambiar a la vez lo publicado y lo rechazado. El endpoint SHALL NOT
llamar al modelo.

#### Scenario: Límites por defecto
- **WHEN** el servicio arranca sin `ASISTENTE_MAX_IMAGENES` y se piden los límites con el JWT de un usuario
- **THEN** la respuesta es 200 con `maxImages` 3, `maxAudios` 1, `maxFileBytes` 5242880, `maxTotalBytes` 10485760 y `maxTextLength` 1000

#### Scenario: Tipos admitidos
- **WHEN** se piden los límites con el JWT de un usuario
- **THEN** `imageTypes` es `image/jpeg`, `image/png`, `image/webp`, `image/heic` e `image/heif`, y `audioTypes` es `audio/ogg`, `audio/mpeg`, `audio/wav`, `audio/aac`, `audio/flac`, `audio/webm` y `audio/mp4`, en ese orden

#### Scenario: Con la variable
- **WHEN** el servicio arranca con `ASISTENTE_MAX_IMAGENES=5` y se piden los límites
- **THEN** `maxImages` es 5, y un mensaje con 6 imágenes recibe 400 con un error `VALIDATION_ERROR` en el campo `file`

#### Scenario: Un mensaje en los límites publicados
- **WHEN** un mensaje multipart lleva `maxImages` imágenes y `maxAudios` audios de los tipos publicados, ninguno por encima de `maxFileBytes` y entre todos no más de `maxTotalBytes`
- **THEN** el mensaje llega al modelo

#### Scenario: Un audio más de los publicados
- **WHEN** un mensaje multipart lleva `maxAudios` más un audio
- **THEN** la respuesta es 400 con un error `VALIDATION_ERROR` en el campo `file` y el modelo no se llama

### Requirement: Límites autenticados con JWT
`GET /api/assistant/limits` SHALL exigir el JWT de la API. Sin token, o con la credencial Basic
compartida de `/auth/*` y `/status`, SHALL responder 401.

#### Scenario: Límites sin token
- **WHEN** se piden los límites sin `Authorization`
- **THEN** la respuesta es 401 con un error `UNAUTHENTICATED` en el campo `authorization` y `WWW-Authenticate: Bearer`

#### Scenario: Límites con la credencial Basic
- **WHEN** se piden los límites con la credencial Basic compartida
- **THEN** la respuesta es 401 con un error `UNAUTHENTICATED` en el campo `authorization`

### Requirement: La cuenta que nombró el usuario
`crear_movimiento` SHALL llevar `cuenta_dicha`, las palabras con que el usuario nombró la cuenta, y
en una `TRANSFER` `cuenta_destino_dicha`. El asistente SHALL aceptar la cuenta elegida por el modelo
solo si lo dicho la nombra; si no, o si lo dicho falta, SHALL responder 200 con
`"intent": "NEEDS_CLARIFICATION"` y las cuentas del usuario, sin crear nada. El «Otros» de un recibo
SHALL tomar lo dicho de su primer producto.

#### Scenario: La cuenta elegida no es la que nombró el usuario
- **WHEN** el modelo llama `crear_movimiento` con `cuenta` «Efectivo», una cuenta del usuario, y `cuenta_dicha` «visa gold»
- **THEN** la respuesta es 200 con `"intent": "NEEDS_CLARIFICATION"`, el `message` nombra «visa gold» y las cuentas del usuario, `group` es `null` y `GET /api/transactions/pending` no cambia

#### Scenario: Sin lo dicho, la cuenta falta
- **WHEN** el modelo llama `crear_movimiento` con `cuenta` «Efectivo» y sin `cuenta_dicha`
- **THEN** la respuesta es 200 con `"intent": "NEEDS_CLARIFICATION"`, el `message` dice que falta la cuenta y nombra las del usuario, y no se crea nada

#### Scenario: Cuenta vacía con lo dicho
- **WHEN** el modelo llama `crear_movimiento` con `cuenta` vacía y `cuenta_dicha` «visa gold»
- **THEN** la respuesta es 200 con `"intent": "NEEDS_CLARIFICATION"` y el `message` dice que no encontró la cuenta «visa gold», no que falta

#### Scenario: La cuenta destino que nombró el usuario
- **WHEN** el modelo llama `crear_movimiento` con `tipo` `TRANSFER`, `cuenta` y `cuenta_dicha` «Efectivo», `cuenta_destino` «Ahorros» y `cuenta_destino_dicha` «nequi»
- **THEN** la respuesta es 200 con `"intent": "NEEDS_CLARIFICATION"`, el `message` nombra «nequi» y no se crea nada

#### Scenario: El Otros del recibo
- **WHEN** el modelo llama `crear_movimiento` con dos productos de un recibo cuya suma no llega al `total_recibo`, los dos con `cuenta` «Efectivo» y `cuenta_dicha` «efectivo»
- **THEN** la respuesta es 200 con `"intent": "CREATE_TRANSACTION"` y tres movimientos en «Efectivo», el último «Otros»

#### Scenario: La respuesta a la aclaración trae lo dicho
- **WHEN** el asistente pidió la cuenta, y el modelo vuelve a llamar `crear_movimiento` con el mismo movimiento, `cuenta` «Efectivo» y `cuenta_dicha` «efectivo»
- **THEN** la respuesta es 200 con `"intent": "CREATE_TRANSACTION"` y el movimiento en «Efectivo»

#### Scenario: La instrucción prohíbe traducir la cuenta
- **WHEN** el asistente arma la llamada al modelo
- **THEN** la instrucción pide copiar en `cuenta_dicha` las palabras del usuario sin traducirlas ni completarlas, y dice que una cuenta de la lista solo vale si es la que el usuario nombró; la declaración de `crear_movimiento` trae `cuenta_dicha` en `required` y `cuenta_destino_dicha`

#### Scenario: Una cuenta que el usuario no tiene, con el modelo real
- **WHEN** con Gemini real, `dev@financeapp.local`, que no tiene una cuenta «Visa Gold», envía «Gaste 20mil en la sex Shop con visa gold»
- **THEN** la respuesta es 200 con `"intent": "NEEDS_CLARIFICATION"` y la lista de sus cuentas, y no se registra nada

### Requirement: Cuándo lo dicho nombra una cuenta
Lo dicho SHALL nombrar una cuenta si, sin mayúsculas ni tildes, es igual a su nombre. Si no es igual
a ninguna, SHALL nombrarla cuando, quitadas las palabras vacías (artículos, posesivos y
preposiciones como `la`, `mi`, `de`, `con`), sus palabras están todas en el nombre o las del nombre
están todas en lo dicho, y ninguna otra cuenta activa del usuario cumple lo mismo. Si lo dicho cumple
con varias, el asistente SHALL pedir aclaración por ambigüedad.

#### Scenario: Lo dicho sin tildes ni mayúsculas
- **WHEN** el modelo llama `crear_movimiento` con `cuenta` «Efectivo» y `cuenta_dicha` «efectivo»
- **THEN** la respuesta es 200 con `"intent": "CREATE_TRANSACTION"` y el movimiento en «Efectivo»

#### Scenario: Lo dicho es parte del nombre
- **WHEN** el usuario tiene «Ahorros» y «Ahorros USD», y el modelo llama `crear_movimiento` con `cuenta` «Ahorros USD» y `cuenta_dicha` «la de usd»
- **THEN** la respuesta es 200 con `"intent": "CREATE_TRANSACTION"` y el movimiento en «Ahorros USD»

#### Scenario: Lo dicho coincide exacto con una y es parte de otra
- **WHEN** el usuario tiene «Ahorros» y «Ahorros USD», y el modelo llama `crear_movimiento` con `cuenta` «Ahorros» y `cuenta_dicha` «ahorros»
- **THEN** la respuesta es 200 con `"intent": "CREATE_TRANSACTION"` y el movimiento en «Ahorros»

#### Scenario: Lo dicho nombra a varias
- **WHEN** el usuario tiene «Bancolombia Nómina» y «CDT Bancolombia», y el modelo llama `crear_movimiento` con `cuenta` «Bancolombia Nómina» y `cuenta_dicha` «bancolombia»
- **THEN** la respuesta es 200 con `"intent": "NEEDS_CLARIFICATION"`, el `message` dice que hay varias opciones para «bancolombia» y no se crea nada

### Requirement: Idioma de la respuesta del asistente
El `message` del asistente SHALL salir en el idioma guardado del usuario (`es` o `en`), en el chat
web y en el bot de Telegram, para todo `intent`: el registro, las aclaraciones, también las que
vienen de lo que rechaza el alta, el resumen de movimientos, el de saldo y lo no soportado. El
idioma lo decide la configuración del usuario: SHALL NOT cambiarlo el idioma del mensaje ni el de
`Accept-Language`. Fuera de `message`, la respuesta SHALL NOT cambiar.

#### Scenario: Registro de un usuario en inglés
- **WHEN** un usuario con idioma `en` envía un mensaje con el que el modelo llama `crear_movimiento` con una cuenta y una categoría suyas
- **THEN** la respuesta es 200 con `"intent": "CREATE_TRANSACTION"`, el mismo `group` que con `es`, y un `message` en inglés que pide confirmar o descartar

#### Scenario: Aclaración de un usuario en inglés
- **WHEN** un usuario con idioma `en` envía un mensaje con el que el modelo llama `crear_movimiento` sin cuenta
- **THEN** la respuesta es 200 con `"intent": "NEEDS_CLARIFICATION"` y un `message` en inglés que dice que falta la cuenta y nombra sus cuentas

#### Scenario: Consulta de movimientos de un usuario en inglés
- **WHEN** un usuario con idioma `en` envía un mensaje con el que el modelo llama `consultar_movimientos`
- **THEN** la respuesta es 200 con `"intent": "LIST_TRANSACTIONS"`, el mismo `report` que con `es`, y un `message` en inglés con el rango, cuántos movimientos y los totales

#### Scenario: Saldo de un usuario en inglés
- **WHEN** un usuario con idioma `en` envía un mensaje con el que el modelo llama `consultar_saldo`
- **THEN** la respuesta es 200 con `"intent": "GET_BALANCE"`, el mismo `balance` que con `es`, y un `message` en inglés con los totales del rango y el neto histórico

#### Scenario: No soportado en inglés
- **WHEN** un usuario con idioma `en` envía un mensaje con el que el modelo no llama ninguna función
- **THEN** la respuesta es 200 con `"intent": "UNSUPPORTED"` y un `message` en inglés que lista lo que el asistente sabe hacer

#### Scenario: Lo que rechaza el alta, en inglés
- **WHEN** un usuario con idioma `en` envía un mensaje cuyo movimiento el alta rechaza por una regla de validación
- **THEN** la respuesta es 200 con `"intent": "NEEDS_CLARIFICATION"` y un `message` en inglés con los motivos, en el texto inglés de cada error

#### Scenario: Un usuario en español
- **WHEN** un usuario con idioma `es` envía los mismos mensajes
- **THEN** cada `message` sale en español, con los mismos textos que antes de este cambio

#### Scenario: Accept-Language no manda
- **WHEN** un usuario con idioma `es` envía un mensaje con `Accept-Language: en`
- **THEN** el `message` sale en español

#### Scenario: Aclaración en el bot
- **WHEN** un usuario con idioma `en` escribe por su chat vinculado de Telegram un mensaje con el que el modelo llama `crear_movimiento` sin cuenta
- **THEN** el bot envía la aclaración del asistente en inglés

### Requirement: Formato de los montos de la respuesta
Los montos dentro de `message` SHALL salir con el `numberFormat` guardado del usuario, leído en cada
petición y sin importar su idioma: `dot-comma` como `1.234.567,89` y `comma-dot` como `1,234,567.89`,
con hasta cuatro decimales y seguidos del código de la moneda. Los montos de `group`, `report` y
`balance` SHALL NOT cambiar.

#### Scenario: Monto de un usuario en español
- **WHEN** un usuario con idioma `es` y `numberFormat` `dot-comma` registra un gasto de 20000.5 en COP
- **THEN** `message` nombra «20.000,5 COP» y el `amount` del movimiento es 20000.5

#### Scenario: Monto de un usuario en inglés
- **WHEN** un usuario con idioma `en` y `numberFormat` `comma-dot` registra un gasto de 20000.5 en COP
- **THEN** `message` nombra «20,000.5 COP» y el `amount` del movimiento es 20000.5

#### Scenario: El formato no sigue al idioma
- **WHEN** un usuario con idioma `en` y `numberFormat` `dot-comma` registra un gasto de 20000.5 en COP
- **THEN** `message` sale en inglés y nombra «20.000,5 COP»

#### Scenario: Usuario sin preferencias guardadas
- **WHEN** no se encuentran las preferencias del usuario al atender un mensaje
- **THEN** `message` sale en español, con `dmy` y `dot-comma`

### Requirement: Formato de las fechas de la respuesta
Las fechas dentro de `message`, también los `from` y `to` de una consulta y las de la aclaración de un
rango invertido, SHALL salir en el `dateFormat` guardado del usuario, leído en cada petición: `dmy`
como `dd/MM/yyyy`, `mdy` como `MM/dd/yyyy`, `iso` como `yyyy-MM-dd` y `dmy-text` como `dd/MMM/yyyy`,
con el mes en el idioma del usuario y sin punto. Las fechas de `group`, `report` y `balance` SHALL NOT
cambiar. La misma regla SHALL valer en el chat web y en Telegram.

#### Scenario: Rango con dmy
- **WHEN** un usuario con idioma `es` y `dateFormat` `dmy` consulta el saldo del 2026-10-01 al 2026-10-31
- **THEN** `message` empieza por «Del 01/10/2026 al 31/10/2026:» y `balance.from` es `2026-10-01`

#### Scenario: Rango con mdy
- **WHEN** un usuario con `dateFormat` `mdy` consulta sus movimientos del 2026-10-01 al 2026-10-31
- **THEN** `message` nombra `10/01/2026` y `10/31/2026` y `report.from` es `2026-10-01`

#### Scenario: Rango con iso
- **WHEN** un usuario con `dateFormat` `iso` consulta el saldo del 2026-10-01 al 2026-10-31
- **THEN** `message` nombra `2026-10-01` y `2026-10-31`

#### Scenario: Mes en texto en español
- **WHEN** un usuario con idioma `es` y `dateFormat` `dmy-text` consulta el saldo del 2026-11-02 al 2026-11-03
- **THEN** `message` empieza por «Del 02/nov/2026 al 03/nov/2026:»

#### Scenario: Mes en texto en inglés
- **WHEN** un usuario con idioma `en` y `dateFormat` `dmy-text` consulta el saldo del 2026-11-02 al 2026-11-03
- **THEN** `message` empieza por «From 02/Nov/2026 to 03/Nov/2026:»

#### Scenario: Ningún mes lleva punto
- **WHEN** un usuario con idioma `es` y `dateFormat` `dmy-text` consulta un rango de septiembre
- **THEN** el mes de `message` no lleva punto

#### Scenario: Rango invertido
- **WHEN** un usuario con `dateFormat` `dmy-text` e idioma `es` pide un rango del 2026-11-03 al 2026-11-02
- **THEN** la aclaración nombra `03/nov/2026` y `02/nov/2026`

#### Scenario: Cambiar el formato vale desde la petición siguiente
- **WHEN** un usuario cambia su `dateFormat` con `PATCH /api/users/me/preferences` y después consulta el saldo
- **THEN** `message` sale con el formato nuevo

#### Scenario: La misma respuesta por Telegram
- **WHEN** un usuario con `dateFormat` `dmy-text` escribe por su chat vinculado un mensaje con un rango invertido
- **THEN** el bot envía la aclaración con las fechas en ese formato

### Requirement: Mensajes en cualquier idioma
El asistente SHALL atender un mensaje igual sin importar el idioma en que esté escrito: el idioma
del mensaje SHALL NOT cambiar lo que se registra o se consulta ni el idioma de `message`. La
descripción de un movimiento SHALL guardarse con las palabras que decidió el modelo, sin traducirla,
y los nombres de cuentas y categorías SHALL salir en `message` tal como están guardados.

#### Scenario: Mensaje en inglés de un usuario en español
- **WHEN** un usuario con idioma `es` envía un mensaje en inglés con el que el modelo llama `crear_movimiento` con la descripción «lunch»
- **THEN** la respuesta es `CREATE_TRANSACTION`, el movimiento lleva la descripción «lunch» y `message` sale en español

#### Scenario: Mensaje en español de un usuario en inglés
- **WHEN** un usuario con idioma `en` envía un mensaje en español con el que el modelo llama `crear_movimiento` con la descripción «almuerzo» y su cuenta «Efectivo»
- **THEN** la respuesta es `CREATE_TRANSACTION`, el movimiento lleva la descripción «almuerzo», y `message` sale en inglés y nombra la cuenta «Efectivo» tal cual

#### Scenario: La aclaración se completa en otro idioma
- **WHEN** un usuario con idioma `en` recibe la aclaración de que falta la cuenta y responde en español con la cuenta que faltaba
- **THEN** la respuesta es `CREATE_TRANSACTION` con el gasto que se había entendido, en esa cuenta, y `message` sale en inglés

#### Scenario: Cambiar de idioma con una aclaración pendiente
- **WHEN** un usuario recibe una aclaración en español, cambia su idioma a `en` y responde con la cuenta que faltaba
- **THEN** la respuesta es `CREATE_TRANSACTION` con el gasto que se había entendido y `message` sale en inglés

### Requirement: Cuotas de un gasto del asistente
`crear_movimiento` SHALL aceptar el argumento opcional `cuotas`, un entero de 1 a 48. Con 2 o más,
el gasto pendiente SHALL quedar con `plannedInstallmentCount` en ese número y `message` SHALL decir
sus cuotas; con 1 o sin `cuotas`, SHALL quedar en `null`, como un gasto normal. Al confirmarlo, nace
la compra en cuotas de FIN-266. El «Otros» que se agrega a un recibo SHALL quedar sin cuotas, aunque
sus productos las tengan.

#### Scenario: Recibo a 3 cuotas en la tarjeta
- **GIVEN** una tarjeta `CREDIT` con día de corte y de pago
- **WHEN** el modelo llama `crear_movimiento` dos veces, gastos de 30000 y 45000 en esa tarjeta, cada uno con `cuotas` 3
- **THEN** la respuesta es 200 con `"intent": "CREATE_TRANSACTION"`, los dos elementos con `"plannedInstallmentCount": 3`, y `GET /api/transactions/pending` los muestra con `"plannedInstallmentCount": 3`

#### Scenario: El mensaje dice las cuotas
- **WHEN** el asistente registra un gasto de 30000 en la tarjeta con `cuotas` 3 y otro de 15000 sin cuotas
- **THEN** `message` dice «a 3 cuotas» solo junto al primero

#### Scenario: Sin cuotas en el mensaje
- **WHEN** el modelo llama `crear_movimiento` con un gasto en la tarjeta sin `cuotas`
- **THEN** el elemento trae `"plannedInstallmentCount": null`

#### Scenario: Una cuota es un gasto normal
- **WHEN** el modelo llama `crear_movimiento` con un gasto en la tarjeta y `cuotas` 1
- **THEN** la respuesta es 200 con `"intent": "CREATE_TRANSACTION"` y `"plannedInstallmentCount": null`, y `message` no dice cuotas

#### Scenario: El «Otros» del recibo queda sin cuotas
- **WHEN** el modelo llama `crear_movimiento` con dos productos de un recibo en la tarjeta, `cuotas` 3 y un `total_recibo` mayor que su suma
- **THEN** los productos traen `"plannedInstallmentCount": 3` y el «Otros» que agrega el asistente trae `"plannedInstallmentCount": null`, y `message` no dice cuotas junto a él

#### Scenario: Un «Otros» bajo el mínimo por cuota no rechaza el recibo
- **WHEN** el modelo llama `crear_movimiento` con productos en la tarjeta con `cuotas` 3 y un `total_recibo` que deja un «Otros» de 2 COP
- **THEN** la respuesta es 200 con `"intent": "CREATE_TRANSACTION"`, sin aclaración de monto mínimo

#### Scenario: Al confirmar nace la compra en cuotas
- **WHEN** el usuario confirma el grupo de un gasto de 300000 registrado con `cuotas` 3
- **THEN** el gasto queda confirmado como la cuota 1 de una compra en 3 cuotas, igual que al aprobar un pendiente con `plannedInstallmentCount` 3

### Requirement: Cuotas que no se pueden aplicar
El asistente SHALL responder 200 con `"intent": "NEEDS_CLARIFICATION"` y el motivo en `message`, sin
crear nada y recordando la aclaración como la de cualquier alta, si las cuotas no son un entero de 1
a 48, o si con 2 o más el movimiento no es un gasto, su cuenta no es una tarjeta `CREDIT` con día de
corte y de pago, su fecha es futura o su monto no alcanza para la unidad mínima de su moneda por
cuota. Un mismo motivo SHALL salir una sola vez en `message`.

#### Scenario: Cuotas fuera del rango
- **WHEN** el modelo llama `crear_movimiento` con un gasto en la tarjeta y `cuotas` 0, 49 o `tres`
- **THEN** la respuesta es 200 con `"intent": "NEEDS_CLARIFICATION"`, `message` dice que las cuotas van de 1 a 48, `group` es `null` y `GET /api/transactions/pending` no cambia

#### Scenario: Cuenta que no es tarjeta de crédito
- **WHEN** el modelo llama `crear_movimiento` con un gasto en una cuenta `CASH` y `cuotas` 3
- **THEN** la respuesta es 200 con `"intent": "NEEDS_CLARIFICATION"`, `message` dice que las cuotas solo se registran sobre una tarjeta de crédito y no se crea nada

#### Scenario: Tarjeta sin día de corte ni de pago
- **WHEN** el modelo llama `crear_movimiento` con un gasto en una tarjeta `CREDIT` sin día de corte y `cuotas` 3
- **THEN** la respuesta es 200 con `"intent": "NEEDS_CLARIFICATION"`, `message` dice que la tarjeta necesita día de corte y día de pago, y no se crea nada

#### Scenario: Un motivo repetido sale una vez
- **WHEN** el modelo llama `crear_movimiento` tres veces con gastos en la tarjeta sin día de corte, cada uno con `cuotas` 3
- **THEN** la respuesta es 200 con `"intent": "NEEDS_CLARIFICATION"` y el motivo de la tarjeta aparece una sola vez en `message`

#### Scenario: Un ingreso con cuotas
- **WHEN** el modelo llama `crear_movimiento` con `tipo` `INCOME` en la tarjeta y `cuotas` 3
- **THEN** la respuesta es 200 con `"intent": "NEEDS_CLARIFICATION"`, `message` dice que solo un gasto pendiente puede tener cuotas, y no se crea nada

#### Scenario: Fecha futura con cuotas
- **WHEN** el modelo llama `crear_movimiento` con un gasto en la tarjeta, `cuotas` 3 y una `fecha` posterior a hoy en la zona del usuario
- **THEN** la respuesta es 200 con `"intent": "NEEDS_CLARIFICATION"` y `message` dice que un pendiente con fecha futura no puede tener cuotas

#### Scenario: Monto que no alcanza
- **WHEN** el modelo llama `crear_movimiento` con un gasto de 2 COP en la tarjeta y `cuotas` 3
- **THEN** la respuesta es 200 con `"intent": "NEEDS_CLARIFICATION"` y `message` dice que el monto tiene que alcanzar para al menos 1 COP de capital por cuota

#### Scenario: La respuesta completa la aclaración
- **GIVEN** el asistente pidió aclarar porque la cuenta del gasto con `cuotas` 3 no era una tarjeta
- **WHEN** el siguiente mensaje del mismo canal nombra la tarjeta
- **THEN** el asistente registra el gasto con `"plannedInstallmentCount": 3`

### Requirement: Las tarjetas que conoce el modelo
El modelo SHALL recibir, además de las cuentas activas del usuario, cuáles de ellas son tarjetas
`CREDIT`, y la instrucción de poner `cuotas` solo en los gastos de tarjeta: en todos los del mensaje
cuando el usuario no dice a cuál movimiento aplican. Nunca recibe ids, saldos ni los días de la
tarjeta.

#### Scenario: Recibo con la tarjeta a 3 cuotas
- **WHEN** el usuario manda la foto de un recibo con el texto «con la Mastercard a 3 cuotas» y la Mastercard es una tarjeta `CREDIT` suya
- **THEN** cada gasto del recibo queda en la Mastercard con `"plannedInstallmentCount": 3` (verificación manual con el modelo real)

#### Scenario: Gastos de tarjeta y de otra cuenta en el mismo mensaje
- **WHEN** el usuario escribe «almuerzo 20 mil en efectivo y zapatos 300 mil con la Mastercard, a 3 cuotas»
- **THEN** los zapatos quedan con `"plannedInstallmentCount": 3` y el almuerzo con `null` (verificación manual con el modelo real)

### Requirement: El grupo que registró el asistente se recuerda
Tras un `CREATE_TRANSACTION`, el asistente SHALL recordar ese grupo para ese usuario y ese canal (chat
web o bot): su id y los ids de sus movimientos en el orden de la lista del registro. Cada usuario y
canal SHALL tener a lo sumo un grupo recordado. SHALL NOT guardar el texto, las imágenes ni el audio del
usuario. El grupo de un canal SHALL NOT llegar al modelo con un mensaje del otro canal ni de otro usuario.

#### Scenario: Tras registrar en el chat web
- **WHEN** el asistente registra dos gastos por `POST /api/assistant/messages`
- **THEN** el mensaje siguiente del usuario por el chat web llega al modelo con esos dos pendientes, numerados 1 y 2

#### Scenario: Tras completar una aclaración
- **WHEN** la respuesta a una aclaración registra el gasto
- **THEN** queda recordado el grupo de ese gasto

#### Scenario: Otro canal no lo ve
- **WHEN** el usuario tiene un grupo recordado en el bot y escribe por el chat web
- **THEN** el mensaje del chat web llega al modelo sin ese grupo, y el bot lo sigue teniendo

#### Scenario: Otro usuario no lo ve
- **WHEN** un usuario tiene un grupo recordado en el chat web y otro usuario escribe por el chat web
- **THEN** el mensaje del segundo usuario llega al modelo sin grupo

### Requirement: Cuándo se olvida el grupo
El grupo recordado SHALL olvidarse cuando ya no le queda ningún pendiente del usuario, con un alta
nueva por ese canal (registre o pida aclaración) y cuando pasan 10 minutos, o el plazo de
`ASISTENTE_CONVERSACION_VENCE`, desde la última respuesta sobre él: el registro, o una corrección, una
confirmación, un descarte o la pregunta del registro repetido, aplicados o no. Una consulta, un
`UNSUPPORTED` o una falla del modelo SHALL NOT olvidarlo ni contar como respuesta sobre él.

#### Scenario: Una consulta no lo olvida
- **WHEN** tras registrar el usuario pide su saldo y después «el 1 en Mercado»
- **THEN** la respuesta a la consulta es `GET_BALANCE` y la corrección es `UPDATE_TRANSACTIONS` sobre el grupo registrado

#### Scenario: Un alta nueva lo reemplaza
- **WHEN** tras registrar un grupo de dos gastos el usuario registra otro gasto y después pide corregir «el 2»
- **THEN** la corrección es `NEEDS_CLARIFICATION` porque el grupo nuevo no tiene movimiento 2, y el gasto 2 del grupo anterior no cambia

#### Scenario: Un alta que pide aclaración lo olvida
- **WHEN** tras registrar el usuario manda un gasto sin cuenta y después pide corregir «el 1»
- **THEN** la corrección es `NEEDS_CLARIFICATION` porque no hay grupo recordado

#### Scenario: La pregunta del registro repetido no lo olvida
- **WHEN** tras la pregunta del registro repetido el usuario pide corregir «el 1»
- **THEN** la corrección es `UPDATE_TRANSACTIONS` sobre el grupo recordado

#### Scenario: Sin pendientes
- **WHEN** el usuario confirma todo el grupo con su botón o desde la web y después pide corregir «el 1»
- **THEN** la corrección es `NEEDS_CLARIFICATION` porque no hay grupo recordado

#### Scenario: Confirmar lo último que quedaba
- **WHEN** el usuario confirma por número lo último que quedaba pendiente del grupo y después dice «descarta el 1»
- **THEN** la respuesta es `NEEDS_CLARIFICATION` porque no hay grupo recordado

#### Scenario: A los 10 minutos
- **WHEN** el usuario pide corregir 10 minutos o más después del registro, sin otra respuesta sobre el grupo en medio, con el plazo por defecto
- **THEN** el mensaje llega al modelo sin grupo y la corrección es `NEEDS_CLARIFICATION`

#### Scenario: Una corrección renueva el plazo
- **WHEN** el usuario corrige a los 8 minutos del registro y vuelve a corregir 8 minutos después
- **THEN** la segunda corrección también se aplica

#### Scenario: Confirmar una parte renueva el plazo
- **WHEN** el usuario confirma el 1 a los 8 minutos del registro y 8 minutos después dice «confirma el 2»
- **THEN** el 2 también se confirma

### Requirement: Corregir un pendiente del grupo por número
Con un grupo recordado, el usuario SHALL poder cambiar por su número la cuenta, la categoría, el monto,
la descripción, la fecha o las cuotas de un pendiente del grupo, con las reglas de `PATCH
/api/transactions/{id}`. La cuenta y la categoría se resuelven por nombre como en el alta. La respuesta
SHALL ser `UPDATE_TRANSACTIONS` con `group`: su `id` y en `transactions` lo que sigue pendiente, en el
orden del registro, cada uno con su `number`, o `[]`.

#### Scenario: La categoría
- **WHEN** tras registrar dos gastos el usuario dice «el 1 en Mercado»
- **THEN** la respuesta es 200 con `"intent": "UPDATE_TRANSACTIONS"`, el `group.id` del registro, los dos pendientes con `number` 1 y 2, el 1 con `category` «Mercado», y `report` y `balance` en `null`

#### Scenario: El monto
- **WHEN** el usuario dice «el 2 por 5.000»
- **THEN** el pendiente 2 queda con `amount` 5000 y sigue `PENDING`, sin mover saldos

#### Scenario: La cuenta
- **WHEN** el usuario dice «el 1 a la Nequi» y tiene la cuenta Nequi
- **THEN** el pendiente 1 queda en Nequi

#### Scenario: La fecha
- **WHEN** el usuario dice «el 2 con fecha de ayer»
- **THEN** el pendiente 2 queda con `occurredAt` a las 12:00 de ayer

#### Scenario: La descripción
- **WHEN** el usuario dice «el 1 se llama Bloqueador»
- **THEN** el pendiente 1 queda con `description` «Bloqueador»

#### Scenario: Varias correcciones en un mensaje
- **WHEN** el usuario dice «el 1 en Mercado y el 2 por 5.000»
- **THEN** se aplican las dos y `message` nombra los movimientos 1 y 2

#### Scenario: Sin número con un solo pendiente
- **WHEN** el grupo tiene un solo pendiente y el usuario dice «cámbiale la descripción a Bloqueador»
- **THEN** se corrige ese pendiente

#### Scenario: Lo corregido se ve en Pendientes
- **WHEN** tras corregir la categoría del 1 se pide `GET /api/transactions/pending`
- **THEN** ese pendiente trae la categoría nueva

#### Scenario: Sin token
- **WHEN** se pide una corrección por `POST /api/assistant/messages` sin token o con la credencial Basic
- **THEN** la respuesta es 401 `UNAUTHENTICATED` en `authorization` y nada cambia

### Requirement: Cuotas al corregir
Al corregir, las cuotas SHALL ser un entero de 1 a 48: con un número aplican a ese pendiente, y sin
número a todos los gastos pendientes del grupo en tarjeta de crédito. 1 SHALL devolver el gasto a una
cuota (`plannedInstallmentCount` `null`). Las reglas de las cuotas de un pendiente se miran como en el
`PATCH`.

#### Scenario: Un gasto a 3 cuotas
- **WHEN** el grupo tiene un gasto en la Visa y otro en Efectivo, y el usuario dice «el 1 a 3 cuotas»
- **THEN** el 1 queda con `plannedInstallmentCount` 3 y el 2 no cambia

#### Scenario: A 3 cuotas sin número
- **WHEN** el grupo tiene dos gastos en tarjetas de crédito con días de corte y pago y uno en Efectivo, y el usuario dice «a 3 cuotas»
- **THEN** los dos de tarjeta quedan con 3 cuotas y el de Efectivo no cambia

#### Scenario: De vuelta a una cuota
- **WHEN** el 1 tiene 3 cuotas y el usuario dice «el 1 a una cuota»
- **THEN** el 1 queda con `plannedInstallmentCount` `null`

#### Scenario: Sin número y sin tarjetas
- **WHEN** ningún pendiente del grupo es un gasto en tarjeta de crédito y el usuario dice «a 3 cuotas»
- **THEN** la respuesta es `NEEDS_CLARIFICATION` diciendo que ningún gasto pendiente es de tarjeta, y nada cambia

### Requirement: Los números del grupo no cambian
El `number` de cada pendiente SHALL ser su posición en la lista del registro, también después de que
otro del grupo se confirme o se descarte por botón o desde la web. Nombrar un número que no está
pendiente en el grupo SHALL ser `NEEDS_CLARIFICATION` con los números que siguen pendientes, sin cambiar
nada.

#### Scenario: Uno confirmado desde la web
- **WHEN** de un grupo de dos se confirma el 1 con `POST /api/transactions/{id}/approve` y el usuario dice «el 2 por 5.000»
- **THEN** la respuesta es `UPDATE_TRANSACTIONS` con un solo pendiente, con `number` 2

#### Scenario: Nombrar el confirmado
- **WHEN** el 1 ya se confirmó y el usuario dice «el 1 en Mercado»
- **THEN** la respuesta es `NEEDS_CLARIFICATION` diciendo que el 1 ya no está pendiente y que sigue pendiente el 2, y el movimiento confirmado no cambia

#### Scenario: Un número que no existe
- **WHEN** el grupo tiene dos pendientes y el usuario dice «el 5 en Mercado»
- **THEN** la respuesta es `NEEDS_CLARIFICATION` y nada cambia

### Requirement: Una corrección que no se puede aplicar
Una corrección que no se puede aplicar SHALL ser `NEEDS_CLARIFICATION` con el motivo, precedido por el
número del movimiento si es de uno solo. SHALL NOT cambiar nada, tampoco las otras correcciones del mismo
mensaje, y el grupo SHALL seguir recordado. Sin grupo recordado, o sin número con varios pendientes y
sin ser solo de cuotas, también. Un dato igual al que ya tiene el pendiente no cuenta como cambio.

#### Scenario: Una categoría que no tiene
- **WHEN** el usuario dice «el 1 en Joyas» y no tiene esa categoría
- **THEN** la respuesta es `NEEDS_CLARIFICATION` con «Movimiento 1:» y sus categorías, y el 1 no cambia

#### Scenario: Cuotas que no se pueden aplicar
- **WHEN** el grupo tiene un gasto en la Visa y otro en una tarjeta sin días de corte y pago, y el usuario dice «a 3 cuotas»
- **THEN** la respuesta es `NEEDS_CLARIFICATION` con el motivo del movimiento 2, y ninguno de los dos queda con cuotas

#### Scenario: Cuotas fuera de rango
- **WHEN** el usuario dice «el 1 a 60 cuotas»
- **THEN** la respuesta es `NEEDS_CLARIFICATION` con el rango de 1 a 48 y nada cambia

#### Scenario: Sin número con varios pendientes
- **WHEN** el grupo tiene dos pendientes y el usuario dice «cámbiale la descripción a Bloqueador»
- **THEN** la respuesta es `NEEDS_CLARIFICATION` pidiendo el número, con los que siguen pendientes

#### Scenario: Sin grupo
- **WHEN** el usuario no tiene grupo recordado en el canal y el modelo llama `corregir_movimiento`
- **THEN** la respuesta es `NEEDS_CLARIFICATION` diciendo que no hay movimientos recientes que corregir y que se corrigen en Pendientes de la web

#### Scenario: El grupo sigue tras la aclaración
- **WHEN** tras «el 1 en Joyas» el usuario dice «el 1 en Mercado»
- **THEN** la respuesta es `UPDATE_TRANSACTIONS` con el 1 en Mercado

#### Scenario: Una corrección que no cambia nada
- **WHEN** el 1 está en Salud y el modelo llama `corregir_movimiento` con `numero` 1 y `categoria` «Salud»
- **THEN** la respuesta es `NEEDS_CLARIFICATION` pidiendo qué cambiar, y no se escribe nada

#### Scenario: Solo cambia una parte
- **WHEN** el 1 está en Salud y el modelo llama `corregir_movimiento` con `numero` 1, `categoria` «Salud» y `monto` 5000
- **THEN** la respuesta es `UPDATE_TRANSACTIONS` con el 1 en 5000, y el mensaje nombra solo los números que cambiaron

#### Scenario: Registrar y corregir en el mismo mensaje
- **WHEN** el modelo llama `crear_movimiento` y `corregir_movimiento` en la misma respuesta
- **THEN** solo se registra, como cuando un mensaje pide registrar y consultar

### Requirement: Lo que recibe el modelo con un grupo recordado
Con un grupo recordado y vigente, la instrucción del modelo SHALL incluir sus pendientes con su número,
tipo, monto con moneda, cuenta, categoría, descripción, fecha y cuotas, sin ids ni saldos, y la regla de
llamar `corregir_movimiento` con el número y solo lo que cambia. `corregir_movimiento` SHALL ofrecerse
solo con esa sección. Un mensaje con imágenes o audio SHALL NOT recibir el grupo. Lo recordado SHALL NOT
aparecer en los logs.

#### Scenario: La instrucción con un grupo
- **WHEN** el asistente arma la instrucción para un mensaje con un grupo recordado
- **THEN** trae cada pendiente con su número y sus datos, y las reglas de corregir

#### Scenario: La instrucción sin grupo
- **WHEN** el asistente arma la instrucción para un mensaje sin grupo recordado
- **THEN** no trae la sección del grupo ni ofrece `corregir_movimiento`

#### Scenario: Una foto con un grupo recordado
- **WHEN** con un grupo recordado y vigente, el usuario manda la foto de un recibo
- **THEN** la instrucción no trae la sección del grupo ni ofrece `corregir_movimiento`; si el modelo no registra nada, el grupo sigue recordado para el siguiente mensaje

#### Scenario: El mismo recibo otra vez con el modelo real
- **WHEN** con Gemini, tras registrar la foto de un recibo en la Mastercard, el usuario manda la misma foto otra vez
- **THEN** la respuesta es `CREATE_TRANSACTION` con un grupo nuevo, y el anterior no cambia

#### Scenario: Corregir con el modelo real
- **WHEN** con Gemini, tras registrar la foto de un recibo con dos productos en la Mastercard, el usuario dice «el 1 en Salud y a 3 cuotas»
- **THEN** la respuesta es `UPDATE_TRANSACTIONS` con el 1 en Salud y 3 cuotas, y el 2 sin cambios

#### Scenario: Cuotas sin número con el modelo real
- **WHEN** con Gemini, tras registrar dos gastos en la Mastercard, el usuario dice «a 3 cuotas»
- **THEN** los dos quedan con 3 cuotas

### Requirement: Confirmar o descartar pendientes del grupo por número
Con un grupo recordado, el usuario SHALL poder confirmar o descartar por su número pendientes del grupo,
o todos los que siguen pendientes menos los que nombre. Confirmar SHALL tener el efecto de `POST
/api/transactions/{id}/approve` y descartar, el de `/reject`. La respuesta SHALL ser
`UPDATE_TRANSACTIONS` con lo que sigue pendiente, en el orden del registro y con su `number`, o `[]`, y
`message` SHALL decir qué se guardó, qué se descartó y qué sigue pendiente.

#### Scenario: Confirmar dos de tres
- **WHEN** tras registrar tres gastos en Efectivo el usuario dice «confirma el 1 y el 3»
- **THEN** la respuesta es 200 con `"intent": "UPDATE_TRANSACTIONS"`, el `group.id` del registro y solo el pendiente 2, con `number` 2; el 1 y el 3 quedan `CONFIRMED` y mueven el saldo de Efectivo; `message` dice que guardó el 1 y el 3 y que sigue pendiente el 2

#### Scenario: Todos menos uno
- **WHEN** tras registrar tres gastos el usuario dice «guarda todos menos el 2»
- **THEN** el 1 y el 3 quedan `CONFIRMED` y la respuesta trae solo el 2

#### Scenario: Descartar uno
- **WHEN** tras registrar tres gastos el usuario dice «descarta el 2»
- **THEN** la respuesta es `UPDATE_TRANSACTIONS` con el 1 y el 3, el 2 ya no sale en `GET /api/transactions/pending` y ningún saldo cambia

#### Scenario: Un pendiente con cuotas
- **WHEN** el 1 es un gasto pendiente en la Visa a 3 cuotas y el usuario dice «confirma el 1»
- **THEN** nace una compra en cuotas de 3 con el monto del 1 como total, y el 1 pasa a ser su cuota 1, como al aprobarlo desde la web

#### Scenario: Confirmar todo
- **WHEN** el usuario dice «confirma todos» y los pendientes del grupo se pueden aprobar
- **THEN** la respuesta es `UPDATE_TRANSACTIONS` con `group.transactions` `[]` y `message` dice que no queda nada pendiente del registro

#### Scenario: Descartar todo
- **WHEN** el usuario dice «descarta todos»
- **THEN** la respuesta es `UPDATE_TRANSACTIONS` con `group.transactions` `[]` y ninguno de esos pendientes sale en `GET /api/transactions/pending`

#### Scenario: Sin token
- **WHEN** se pide confirmar por `POST /api/assistant/messages` sin token o con la credencial Basic
- **THEN** la respuesta es 401 `UNAUTHENTICATED` en `authorization` y nada cambia

### Requirement: Lo que no se puede confirmar sigue pendiente
Confirmar SHALL guardar los que se pueden y dejar pendientes los demás, como `POST
/api/transactions/pending/approve`, con el saldo validado en el orden del registro. `message` SHALL
nombrar por su número cada uno que no se guardó, con su motivo. La respuesta SHALL ser
`UPDATE_TRANSACTIONS` aunque no se guarde ninguno.

#### Scenario: Saldo insuficiente
- **WHEN** el grupo tiene dos gastos en Efectivo que caben en su saldo y un tercero que no, y el usuario dice «confirma todos»
- **THEN** el 1 y el 2 quedan `CONFIRMED`, el 3 sigue pendiente y es el único de `group.transactions`, y `message` dice que no pudo guardar el 3 por saldo insuficiente

#### Scenario: Una cuenta desactivada
- **WHEN** la cuenta del 2 se desactivó después del registro y el usuario dice «confirma el 1 y el 2»
- **THEN** el 1 queda `CONFIRMED` y el 2 sigue pendiente, y `message` dice que su cuenta está desactivada

#### Scenario: Una categoría borrada
- **WHEN** la categoría del 1 se borró después del registro y el usuario dice «confirma el 1»
- **THEN** el 1 sigue pendiente, la respuesta es `UPDATE_TRANSACTIONS` con él, y `message` dice que su categoría ya no existe

### Requirement: Corregir y confirmar en un mismo mensaje
Un mensaje SHALL poder corregir, descartar y confirmar pendientes del grupo a la vez: primero se corrige,
después se descarta y al final se confirma, con lo corregido ya aplicado. Si una corrección o un descarte
no se puede aplicar, la respuesta SHALL ser la aclaración de esa corrección o de ese descarte y nada
SHALL cambiar, tampoco lo que se iba a confirmar.

#### Scenario: Corregir y confirmar todos
- **WHEN** tras registrar dos gastos el usuario dice «el 2 en Mercado y confirma todos»
- **THEN** los dos quedan `CONFIRMED`, el 2 en Mercado, y la respuesta es `UPDATE_TRANSACTIONS` con `[]` y un `message` que dice que corrigió el 2 y guardó el 1 y el 2

#### Scenario: Una corrección que no se puede aplicar
- **WHEN** el usuario dice «el 2 en Joyas y confirma todos» y no tiene esa categoría
- **THEN** la respuesta es `NEEDS_CLARIFICATION` con «Movimiento 2:» y sus categorías, y ninguno se confirma

#### Scenario: Confirmar uno y descartar otro
- **WHEN** tras registrar tres gastos el usuario dice «confirma el 1 y descarta el 2»
- **THEN** el 1 queda `CONFIRMED`, el 2 se borra y la respuesta trae solo el 3

### Requirement: Confirmar o descartar sin poder hacerlo
SHALL ser `NEEDS_CLARIFICATION`, sin cambiar nada y con el grupo todavía recordado: nombrar un número que
no está pendiente en el grupo, el mismo número para descartar y para confirmar o corregir, una elección que no deja
ningún pendiente, o no tener grupo recordado. Si en el mismo mensaje el modelo registra, SHALL ganar el
registro, como con la corrección.

#### Scenario: Un número ya confirmado
- **WHEN** el 1 ya se confirmó y el usuario dice «confirma el 1 y el 2»
- **THEN** la respuesta es `NEEDS_CLARIFICATION` diciendo que el 1 ya no está pendiente y cuáles siguen, y el 2 sigue pendiente

#### Scenario: Un número que no existe
- **WHEN** el grupo tiene dos pendientes y el usuario dice «descarta el 5»
- **THEN** la respuesta es `NEEDS_CLARIFICATION` y nada cambia

#### Scenario: El mismo número para las dos cosas
- **WHEN** el usuario dice «confirma el 2 y descarta el 2»
- **THEN** la respuesta es `NEEDS_CLARIFICATION` diciendo que el 2 no puede descartarse y a la vez corregirse o confirmarse, y nada cambia

#### Scenario: Corregir y descartar el mismo número
- **WHEN** el usuario dice «el 2 en Mercado y descarta el 2»
- **THEN** la respuesta es `NEEDS_CLARIFICATION` diciendo que el 2 no puede descartarse y a la vez corregirse o confirmarse, y nada cambia

#### Scenario: Nada que confirmar
- **WHEN** el grupo tiene un solo pendiente, el 1, y el usuario dice «guarda todos menos el 1»
- **THEN** la respuesta es `NEEDS_CLARIFICATION` con los números que siguen pendientes, y nada cambia

#### Scenario: Sin grupo
- **WHEN** el usuario no tiene grupo recordado en el canal y el modelo llama `confirmar_movimientos`
- **THEN** la respuesta es `NEEDS_CLARIFICATION` diciendo que no hay movimientos recientes por confirmar o descartar y que están en Pendientes de la web

#### Scenario: Registrar y confirmar en el mismo mensaje
- **WHEN** el modelo llama `crear_movimiento` y `confirmar_movimientos` en la misma respuesta
- **THEN** solo se registra, y el grupo anterior no cambia

#### Scenario: Un descarte que llega tarde
- **WHEN** entre la lectura del grupo y el descarte otra petición confirma o descarta ese pendiente
- **THEN** la respuesta es `NEEDS_CLARIFICATION` diciendo que algo cambió mientras respondía, y no se aplica nada del mensaje

### Requirement: Lo que recibe el modelo para confirmar o descartar
`confirmar_movimientos` y `descartar_movimientos` SHALL ofrecerse solo con la sección del grupo
recordado, como `corregir_movimiento`, y esa sección SHALL traer la regla de llamarlas con los números o
con los que quedan fuera. Un mensaje con imágenes o audio SHALL NOT ofrecerlas.

#### Scenario: La instrucción con un grupo
- **WHEN** el asistente arma la petición al modelo para un mensaje de texto con un grupo recordado
- **THEN** declara `confirmar_movimientos` y `descartar_movimientos`, y la sección del grupo dice cómo llamarlas

#### Scenario: Sin grupo o con una foto
- **WHEN** el mensaje no tiene grupo recordado, o trae una imagen o un audio
- **THEN** la petición no declara `confirmar_movimientos` ni `descartar_movimientos`

#### Scenario: Confirmar con el modelo real
- **WHEN** con Gemini, tras registrar tres gastos, el usuario dice «confirma el 1 y el 3»
- **THEN** la respuesta es `UPDATE_TRANSACTIONS` con solo el 2 pendiente

#### Scenario: Todos menos uno con el modelo real
- **WHEN** con Gemini, tras registrar tres gastos, el usuario dice «guarda todos menos el 2»
- **THEN** el 1 y el 3 quedan confirmados y sigue pendiente el 2

#### Scenario: Descartar con el modelo real
- **WHEN** con Gemini, tras registrar tres gastos, el usuario dice «descarta el 2»
- **THEN** el 2 se descarta y siguen pendientes el 1 y el 3

#### Scenario: Corregir y confirmar con el modelo real
- **WHEN** con Gemini, tras registrar dos gastos, el usuario dice «el 2 en Mercado y confirma todos»
- **THEN** los dos quedan confirmados, el 2 en Mercado, y la respuesta trae `[]`

### Requirement: Las llamadas del modelo cumplen su declaración
La petición al modelo SHALL pedir que toda llamada a función cumpla su declaración: los campos
obligatorios, los valores de un `enum` y los tipos. El modelo SHALL poder seguir respondiendo sin llamar
ninguna función, y entonces la respuesta sigue siendo la de un mensaje que el asistente no puede atender.

#### Scenario: La petición pide llamadas validadas
- **WHEN** el asistente arma la petición al modelo, con o sin grupo recordado
- **THEN** pide el modo de llamadas validadas, no el automático

#### Scenario: Un mensaje que no es de finanzas
- **WHEN** con Gemini, el usuario manda un saludo
- **THEN** la respuesta es `UNSUPPORTED` y no se registra nada

### Requirement: Registrar con un grupo recordado
Con un grupo recordado, un mensaje que describe gastos nuevos con su monto y su cuenta SHALL registrarse
igual que sin grupo: un gasto por cada uno, en un grupo nuevo, sin pedir el tipo ni cambiar el nombre de
la categoría deducida. La sección del grupo SHALL NOT traer ejemplos que nombren una categoría.

#### Scenario: Tres gastos con un grupo recordado, con el modelo real
- **WHEN** con Gemini y un grupo recordado, el usuario manda «almuerzo 20 mil, taxi 15 mil y mercado 50 mil, todos en efectivo» 20 veces seguidas, cada una con el grupo del registro anterior
- **THEN** las 20 respuestas son `CREATE_TRANSACTION` con tres gastos en Efectivo, en Restaurantes, Transporte y Mercado, y ninguna es `NEEDS_CLARIFICATION`

#### Scenario: Corregir y descartar en un mismo mensaje, con el modelo real
- **WHEN** con Gemini, tras registrar dos gastos, el usuario dice «el 2 en Mercado y descarta el 1»
- **THEN** la respuesta es `UPDATE_TRANSACTIONS`: el 2 en Mercado y pendiente, y el 1 descartado

#### Scenario: La sección del grupo sin ejemplos de categoría
- **WHEN** el asistente arma la instrucción con un grupo recordado
- **THEN** la sección del grupo dice cómo confirmar, descartar y corregir, sin el ejemplo «el 2 en Mercado y guarda todos»

### Requirement: Preguntar ante un registro repetido sobre un grupo corregido
Con un grupo recordado, si el modelo responde con alguna corrección que cambia un dato, el asistente
SHALL interpretar el mensaje otra vez, sin el grupo ni la aclaración pendiente, antes de escribir. Si
entonces registra gastos cuya descripción coincide cada una con la de un pendiente del grupo, la
respuesta SHALL ser `NEEDS_CLARIFICATION` preguntando si los registra como nuevos, sin escribir nada. Si
no, la respuesta original SHALL atenderse como siempre.

#### Scenario: El registro repetido pregunta
- **WHEN** con un grupo de «almuerzo» y «zapatos» y el 2 corregido a 5.000, el modelo responde con grupo una corrección que devuelve el 2 a 300.000, y sin grupo registra «Almuerzo» y «zapatos»
- **THEN** la respuesta es `NEEDS_CLARIFICATION` con la pregunta, sin `group`, y los dos pendientes siguen con sus datos, el 2 en 5.000

#### Scenario: Con una confirmación tampoco escribe
- **WHEN** el modelo responde con grupo correcciones que cambian algo y una confirmación de todo el grupo, y sin grupo registra los mismos gastos
- **THEN** la respuesta es la pregunta y los dos gastos siguen pendientes con sus datos

#### Scenario: Una corrección real se aplica
- **WHEN** con un grupo de dos gastos el modelo corrige el monto del 2, y sin grupo no registra
- **THEN** la respuesta es `UPDATE_TRANSACTIONS` con la corrección y el modelo se consulta dos veces

#### Scenario: Una corrección que sin el grupo se lee como otro gasto se aplica
- **WHEN** el modelo corrige el monto del 2, y sin grupo registra un gasto cuya descripción no es la de ningún pendiente del grupo
- **THEN** la respuesta es `UPDATE_TRANSACTIONS` con la corrección

#### Scenario: Un alta que coincide solo en parte se aplica como corrección
- **WHEN** sin grupo el modelo registra «almuerzo» y «taxi», y el grupo es de «almuerzo» y «zapatos»
- **THEN** la respuesta es `UPDATE_TRANSACTIONS` con la corrección

#### Scenario: Si la segunda lectura falla, se corrige
- **WHEN** el modelo corrige el 2 y la segunda lectura falla
- **THEN** la respuesta es `UPDATE_TRANSACTIONS` con la corrección, no un 502

#### Scenario: La segunda lectura no recibe la aclaración
- **WHEN** tras la pregunta del registro repetido el modelo corrige el 2 y el asistente lo interpreta otra vez
- **THEN** la petición al modelo no trae la sección de la aclaración ni la del grupo

#### Scenario: Una corrección real con confirmación
- **WHEN** el modelo corrige el 1 y confirma el 2, y sin grupo no registra
- **THEN** el 1 se corrige y el 2 se confirma, como siempre

#### Scenario: Solo confirmaciones o descartes no se reinterpretan
- **WHEN** con un grupo recordado el modelo solo confirma o descarta
- **THEN** se atiende como siempre, con una sola consulta al modelo

#### Scenario: Una corrección que no cambia nada sigue siendo un alta
- **WHEN** las correcciones no cambian ningún dato, o alguna llega vacía, y sin grupo el modelo registra
- **THEN** la respuesta es `CREATE_TRANSACTION` con un grupo nuevo, como en *Repetir un registro sin cambios con el grupo recordado*, sin preguntar y con dos consultas al modelo como máximo

#### Scenario: La pregunta de un solo gasto
- **WHEN** la segunda lectura registra un solo gasto que coincide con el grupo
- **THEN** la pregunta habla de ese gasto en singular

#### Scenario: Una corrección rechazada no pregunta
- **WHEN** el modelo corrige el 1 a una categoría que el usuario no tiene y el 2 a otro monto
- **THEN** la respuesta es `NEEDS_CLARIFICATION` con el motivo y el modelo se consulta una sola vez

### Requirement: La respuesta a la pregunta del registro repetido
La pregunta SHALL guardarse como la aclaración de un alta, con los gastos que entendió la segunda
interpretación, y el grupo SHALL seguir recordado con su plazo renovado. Si el usuario responde que los
registre, también si el modelo lo lee como una confirmación, SHALL registrarse un grupo nuevo y el
anterior SHALL seguir pendiente sin cambios. Si en cambio
pide una corrección por número, SHALL aplicarse sobre el grupo recordado y la conversación SHALL
olvidarse.

#### Scenario: Responde que los registre
- **WHEN** tras la pregunta el usuario responde «sí, regístralos»
- **THEN** la respuesta es `CREATE_TRANSACTION` con un grupo nuevo de dos gastos, el grupo anterior sigue con el 2 en 5.000, y una corrección siguiente actúa sobre el grupo nuevo

#### Scenario: Una confirmación responde que sí
- **WHEN** tras la pregunta el modelo responde al mensaje del usuario solo con una confirmación
- **THEN** la respuesta es `CREATE_TRANSACTION` con un grupo nuevo de los gastos de la pregunta, y ningún movimiento del grupo anterior queda confirmado

#### Scenario: Responde con una corrección
- **WHEN** tras la pregunta el usuario responde «el 2 por 300.000»
- **THEN** la respuesta es `UPDATE_TRANSACTIONS` sobre el grupo recordado con el 2 en 300.000, no se registra ningún gasto y el usuario queda sin conversación en ese canal

#### Scenario: Lo que recibe el modelo tras la pregunta
- **WHEN** el usuario responde la pregunta
- **THEN** la instrucción del modelo trae la sección de la aclaración con los gastos entendidos y la pregunta, y la sección del grupo recordado

#### Scenario: El registro repetido con el modelo real
- **WHEN** con Gemini, tras «almuerzo 20 mil y zapatos 300 mil, los dos con la Mastercard» y «el 2 por 5.000», el usuario manda otra vez el registro y después «sí, regístralos»
- **THEN** en 10 de 10 corridas la primera respuesta es la pregunta o un alta, nunca una corrección ni una confirmación del grupo anterior; tras la pregunta, la segunda es `CREATE_TRANSACTION` con un grupo nuevo de dos gastos, y el anterior sigue pendiente con el 2 en 5.000

#### Scenario: Las correcciones explícitas con el modelo real
- **WHEN** con Gemini, tras registrar dos gastos, el usuario dice «el 2 por 5.000», «el 2 por 300.000», «el 1 en Salud» o, con dos gastos en la Mastercard, «a 3 cuotas»
- **THEN** en 10 de 10 corridas la respuesta es `UPDATE_TRANSACTIONS` con la corrección pedida, sin pregunta

### Requirement: Repetir un registro sin cambios con el grupo recordado
Con un grupo recordado, si la respuesta del modelo a un mensaje de texto solo trae correcciones que no
cambian nada, el asistente SHALL interpretar el mismo mensaje otra vez sin el grupo. Si entonces el
modelo registra, SHALL atenderse como un alta y el grupo anterior SHALL seguir pendiente sin cambios.
Si no, la respuesta SHALL ser la aclaración que pide qué cambiar.

#### Scenario: El registro repetido es un alta
- **WHEN** con un grupo recordado, el modelo responde con grupo una corrección sin cambios y sin grupo dos gastos
- **THEN** la respuesta es `CREATE_TRANSACTION` con un grupo nuevo de dos gastos, y los pendientes del grupo anterior siguen con sus datos

#### Scenario: El grupo recordado pasa a ser el nuevo
- **WHEN** tras ese registro el usuario corrige el 1
- **THEN** la respuesta es `UPDATE_TRANSACTIONS` con el `group.id` del registro repetido

#### Scenario: La segunda interpretación no recibe el grupo
- **WHEN** el asistente interpreta el mensaje otra vez
- **THEN** la petición al modelo no trae la sección del grupo ni ofrece `corregir_movimiento`, `confirmar_movimientos` ni `descartar_movimientos`

#### Scenario: Sin grupo tampoco registra
- **WHEN** con un grupo recordado, el modelo responde una corrección sin cambios con grupo y sin él
- **THEN** la respuesta es `NEEDS_CLARIFICATION` pidiendo qué cambiar, nada se escribe y el grupo sigue recordado con su plazo renovado

#### Scenario: Una corrección que cambia algo no se atiende como alta sin preguntar
- **WHEN** con un grupo recordado, el modelo llama `corregir_movimiento` con un dato distinto del pendiente
- **THEN** la decide *Preguntar ante un registro repetido sobre un grupo corregido*: se corrige, o se pregunta si sin el grupo el modelo registra

#### Scenario: Una corrección rechazada no se reinterpreta
- **WHEN** con un grupo recordado, el modelo corrige el 1 a una categoría que el usuario no tiene
- **THEN** la respuesta es `NEEDS_CLARIFICATION` con el motivo y el modelo se consulta una sola vez

#### Scenario: El registro repetido con el modelo real
- **WHEN** con Gemini, tras «almuerzo 20 mil y zapatos 300 mil, los dos con la Mastercard» y «a 3 cuotas», el usuario manda otra vez «almuerzo 20 mil y zapatos 300 mil, los dos con la Mastercard»
- **THEN** en 10 de 10 corridas la respuesta es `CREATE_TRANSACTION` con un grupo nuevo de dos gastos, y el anterior sigue pendiente con sus 3 cuotas

#### Scenario: Las correcciones explícitas con el modelo real
- **WHEN** con Gemini, tras registrar dos gastos, el usuario dice «el 2 por 5.000» o, con dos gastos en la Mastercard, «a 3 cuotas»
- **THEN** la respuesta es `UPDATE_TRANSACTIONS` con la corrección pedida

### Requirement: Cupo de mensajes por usuario

El asistente SHALL contar los mensajes válidos admitidos por usuario en la instancia, sumando web y Telegram. Los topes son configurables y valen por defecto 10 en el último minuto y 200 en las últimas 24 horas. Un mensaje solo entra si hay cupo en ambas ventanas.

#### Scenario: El décimo entra y el undécimo espera

- **WHEN** un usuario lleva nueve mensajes admitidos en el último minuto entre ambos canales y manda dos mensajes válidos, con cupo diario
- **THEN** se procesa exactamente uno, incluso si llegan a la vez
- **AND** el rechazo no consume cupo, no cambia los pendientes ni la conversación y no llama al modelo

#### Scenario: El minuto está libre pero se agotó el día

- **WHEN** el usuario envía el mensaje 201 con 200 admitidos en las últimas 24 horas y ninguno en el último minuto
- **THEN** se rechaza el mensaje hasta que el más antiguo salga de la ventana de 24 horas
- **AND** otro usuario con cupo puede enviar su mensaje

#### Scenario: Reintento en el límite exacto

- **WHEN** un mensaje admitido cumple exactamente un minuto o 24 horas
- **THEN** deja de ocupar cupo en la ventana correspondiente y se admite el siguiente mensaje si ambas tienen espacio

### Requirement: Respuesta web al agotar el cupo

`POST /api/assistant/messages` SHALL responder 429 a un mensaje válido JSON o multipart que exceda el cupo. El error lleva `code=TOO_MANY_REQUESTS`, `field=data`, la descripción en el idioma de la petición y `Retry-After` en segundos enteros redondeados hacia arriba hasta que ambas ventanas tengan cupo.

#### Scenario: JSON o multipart con ambas ventanas agotadas

- **WHEN** el usuario envía un mensaje válido en cualquiera de los dos formatos y faltan 2 segundos para liberar el minuto y 12,3 segundos para liberar el día
- **THEN** recibe 429 con `Retry-After: 13`, el código y el campo indicados, y la descripción en español o inglés según la petición

#### Scenario: Una entrada inválida conserva su error y su cupo

- **WHEN** llega un JSON con texto en blanco, un multipart con archivo inválido o parte desconocida, o un cuerpo JSON que supera el máximo de lectura
- **THEN** se conserva, respectivamente, 400 `VALIDATION_ERROR` en `data`, `file` o el nombre de la parte, o 413 `PAYLOAD_TOO_LARGE` en `body`
- **AND** ninguno cuenta, incluso si el usuario ha alcanzado su límite

#### Scenario: Autenticación y consulta de límites

- **WHEN** se envía un mensaje sin JWT o con la credencial Basic
- **THEN** se recibe 401 `UNAUTHENTICATED` en `authorization` antes de acceder al cupo
- **AND** un usuario autenticado con el cupo agotado puede consultar `GET /api/assistant/limits` y obtiene los límites de contenido habituales

### Requirement: Cupo de mensajes acotado en memoria
El mapa en memoria del cupo de mensajes SHALL tener un tope máximo configurable de usuarios (10 000 por defecto) y actualizar cada usuario sin un bloqueo global sobre los hilos reactivos. Al registrar un usuario nuevo con el mapa lleno, SHALL retirar primero los historiales vencidos y, si no alcanza, desalojar el de actividad más antigua.

#### Scenario: El mapa no supera el tope configurado
- **WHEN** el tope configurado es 2 entradas, dos usuarios vigentes ya tienen mensajes admitidos y un tercer usuario envía un mensaje
- **THEN** el tercer usuario es admitido
- **AND** el mapa conserva como máximo 2 usuarios, desalojando al de actividad más antigua

#### Scenario: Primero se purgan las entradas vencidas antes de desalojar vigentes
- **WHEN** el tope configurado es 2 entradas, el primer usuario lleva más de 24 horas inactivo, el segundo sigue vigente y llega un tercer usuario
- **THEN** se retira la entrada vencida del primer usuario y se conserva el historial vigente del segundo

#### Scenario: Usuarios distintos no compiten por un candado global
- **WHEN** varios usuarios distintos admiten mensajes de forma concurrente dentro de su cupo
- **THEN** sus verificaciones progresan sin bloqueo global y cada usuario mantiene el conteo exacto de sus ventanas

### Requirement: Tope de movimientos por turno
Si el modelo devuelve más de 25 llamadas a `crear_movimiento` en un mismo turno (incluidos los movimientos «Otros» generados por diferencia de recibo), el asistente SHALL responder `"intent": "NEEDS_CLARIFICATION"` indicando el límite, sin registrar ningún movimiento ni guardar la conversación pendiente.

#### Scenario: Más de 25 movimientos en un turno
- **WHEN** el modelo devuelve 26 llamadas a `crear_movimiento` en un mismo turno
- **THEN** el asistente responde 200 con `"intent": "NEEDS_CLARIFICATION"` y un mensaje en el idioma del usuario indicando el tope de 25 movimientos
- **AND** no se registra ningún pendiente ni se guarda la conversación pendiente

#### Scenario: Exactamente 25 movimientos en un turno
- **WHEN** el modelo devuelve 25 llamadas válidas a `crear_movimiento` sin generar «Otros» adicionales
- **THEN** el asistente responde 200 con `"intent": "CREATE_TRANSACTION"` y registra los 25 movimientos en el mismo grupo

### Requirement: Límites de rango y filas al consultar movimientos
`consultar_movimientos` SHALL limitar el rango de consulta a como máximo un año y el resultado a como máximo 500 movimientos más recientes. Si el rango supera un año, SHALL responder `"intent": "NEEDS_CLARIFICATION"` sin consultar movimientos. Si el rango tiene más de 500 movimientos, SHALL devolver los 500 más recientes y avisar en `message` que el resultado se truncó.

#### Scenario: Rango mayor a un año
- **WHEN** el modelo llama `consultar_movimientos` con `desde` `2025-01-01` y `hasta` `2026-01-02`
- **THEN** el asistente responde 200 con `"intent": "NEEDS_CLARIFICATION"` en el idioma del usuario indicando que el rango máximo es de un año
- **AND** no consulta los movimientos ni ejecuta el alta de series

#### Scenario: Rango de exactamente un año
- **WHEN** el modelo llama `consultar_movimientos` con `desde` `2025-01-01` y `hasta` `2026-01-01`
- **THEN** el asistente consulta los movimientos del rango normalmente y responde `"intent": "LIST_TRANSACTIONS"`

#### Scenario: Consulta con más de 500 movimientos
- **WHEN** el usuario tiene más de 500 movimientos confirmados en el rango consultado
- **THEN** el asistente responde 200 con `"intent": "LIST_TRANSACTIONS"` y exactamente 500 elementos en `report.transactions` (los más recientes)
- **AND** `message` incluye el aviso en el idioma del usuario de que el resultado se truncó a los 500 movimientos más recientes

#### Scenario: Consulta con 500 o menos movimientos
- **WHEN** el usuario tiene 500 o menos movimientos confirmados en el rango consultado
- **THEN** `report.transactions` devuelve todos los movimientos del rango y `message` no incluye aviso de truncamiento

### Requirement: Blindaje de la instrucción y tope de salida del modelo
Al invocar Gemini, el adaptador SHALL enviar `generationConfig.maxOutputTokens` en 8192, reemplazar saltos de línea por espacios en los nombres de cuentas, tarjetas, categorías y en el texto de aclaración pendiente, y sustituir los marcadores de plantilla en una sola pasada sin re-evaluar el contenido sustituido.

#### Scenario: La petición a Gemini fija maxOutputTokens en 8192
- **WHEN** el adaptador construye el cuerpo de `generateContent` para Gemini
- **THEN** el JSON enviado incluye `generationConfig.maxOutputTokens` igual a `8192`

#### Scenario: Nombres y aclaración con saltos de línea quedan en una sola línea
- **WHEN** el contexto contiene una cuenta, tarjeta o categoría con `\n` o `\r`, o una aclaración pendiente con saltos de línea
- **THEN** la `systemInstruction` enviada a Gemini reemplaza cada `\r` y `\n` por espacio en esos valores

#### Scenario: Un nombre con formato de marcador no se re-expande
- **WHEN** una cuenta se llama `{categorias}` o `{tarjetas}`, o un movimiento pendiente contiene `{aclaracion}`
- **THEN** la `systemInstruction` conserva el literal del nombre sin sustituirlo por otra sección de la plantilla
- **AND** nombres con `$` o `\` no fallan al sustituir los marcadores
