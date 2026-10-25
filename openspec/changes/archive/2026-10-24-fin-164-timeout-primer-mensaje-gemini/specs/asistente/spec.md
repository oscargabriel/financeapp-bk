## MODIFIED Requirements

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

## ADDED Requirements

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
