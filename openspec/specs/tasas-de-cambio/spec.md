# tasas-de-cambio Specification

## Purpose
La tasa de cambio de un par de monedas en una fecha, calculada contra USD con las tasas guardadas en
`exchange_rates` y completada bajo demanda desde ExchangeRate-API. La expone
`GET /api/exchange-rates` y la usa la conversión de movimientos en otra moneda (FA-51).

## Requirements

### Requirement: Tasa de un par en una fecha
`GET /api/exchange-rates?from=&to=&date=` SHALL devolver 200 con `{from, to, date, rate, rateDate}`.
`rate` SHALL ser `(USD→to) / (USD→from)` redondeado a 10 decimales. Cada pata SHALL ser la fila
`USD→X` de `exchange_rates` con la `rate_date` más reciente menor o igual a `date`, sin límite de
antigüedad. Si no hay ninguna, SHALL ser la fila `USD→X` más antigua guardada. `USD→USD` vale 1.
`rateDate` SHALL ser la `rate_date` más vieja de las patas usadas. El mismo par SHALL dar `rate` 1 y
`rateDate` igual a `date`. Las filas directas entre dos monedas distintas de USD MUST NOT usarse.

#### Scenario: Tasa del día guardada
- **WHEN** existe `USD→COP` de hoy en 4100 y un usuario autenticado pide `GET /api/exchange-rates?from=USD&to=COP&date=<hoy>`
- **THEN** la respuesta es 200 con `rate` 4100, `rateDate` de hoy, `from` `USD`, `to` `COP` y `date` de hoy

#### Scenario: Tasa cruzada
- **WHEN** existen `USD→COP` 4100 y `USD→EUR` 0.8, las dos de hoy, y se pide `from=EUR&to=COP&date=<hoy>`
- **THEN** la respuesta es 200 con `rate` 5125

#### Scenario: Par inverso
- **WHEN** existe `USD→COP` de hoy en 4000 y se pide `from=COP&to=USD&date=<hoy>`
- **THEN** `rate` es 0.0002500000

#### Scenario: Tasa anterior sin límite de antigüedad
- **WHEN** la única fila `USD→COP` con `rate_date` ≤ hace 40 días es la de hace 45 días, en 3900, y se pide `from=USD&to=COP&date=<hace 40 días>`
- **THEN** la respuesta es 200 con `rate` 3900 y `rateDate` de hace 45 días

#### Scenario: Mismo par
- **WHEN** se pide `from=COP&to=COP&date=2026-01-15`
- **THEN** la respuesta es 200 con `rate` 1 y `rateDate` `2026-01-15`, sin buscar tasas ni consultar al proveedor

#### Scenario: Sin tasa para la fecha
- **WHEN** la fila `USD→COP` más antigua es la de hace 45 días, en 3900, y se pide `from=USD&to=COP&date=2000-01-01`
- **THEN** la respuesta es 200 con `rate` 3900 y `rateDate` de hace 45 días, sin consultar al proveedor

### Requirement: Consulta al proveedor bajo demanda
Si `date` es hoy o posterior, según la zona `app.timezone`, y a alguna pata le falta su fila con
`rate_date` de hoy, el sistema SHALL consultar una sola vez al proveedor de tasas, salvo que lo
impida el requisito *Límite de consultas al proveedor*. Tras la consulta
SHALL guardar una fila `USD→X` con `source = 'API'` y `rate_date` de hoy por cada moneda activa del
catálogo, distinta de USD, que traiga la respuesta, y después resolver la tasa. Una fila que ya
exista para ese par y esa fecha MUST NOT sobrescribirse. Una fecha anterior a hoy MUST NOT consultar
al proveedor.

#### Scenario: Falta la pata de hoy
- **WHEN** existe `USD→COP` de hoy pero no `USD→EUR` de hoy, el proveedor responde EUR 0.8, y se pide `from=EUR&to=COP&date=<hoy>`
- **THEN** el proveedor se consulta una vez, queda guardada `USD→EUR` de hoy en 0.8 con `source` `API`, y `rate` es `USD→COP` / 0.8

#### Scenario: Fila manual de hoy
- **WHEN** existe `USD→COP` de hoy en 4100 con `source` `MANUAL`, el proveedor responde COP 4000, y se le consulta por otra moneda
- **THEN** `USD→COP` de hoy sigue en 4100 con `source` `MANUAL`

#### Scenario: Todas las patas de hoy presentes
- **WHEN** existen `USD→COP` y `USD→EUR` de hoy y se pide `from=EUR&to=COP&date=<hoy>`
- **THEN** el proveedor no se consulta

#### Scenario: Fecha futura
- **WHEN** no hay `USD→COP` de hoy y se pide `from=USD&to=COP&date=<mañana>`
- **THEN** se consulta al proveedor, se guarda la fila de hoy y `rateDate` es hoy

#### Scenario: Solo monedas activas del catálogo
- **WHEN** el proveedor responde tasas de monedas que no están activas en el catálogo
- **THEN** solo se guardan las de las monedas activas

### Requirement: Fallo del proveedor
Un error, una respuesta no exitosa o un timeout del proveedor MUST NOT cortar la resolución. El
fallo SHALL quedar en el log con el status HTTP o el tipo de error, sin el cuerpo de la respuesta, y
la resolución SHALL seguir con las filas guardadas. Si alguna pata no tiene ninguna fila guardada,
la respuesta SHALL ser 404 `NOT_FOUND` en el campo `date`, sin detalle del proveedor.

#### Scenario: Proveedor caído con tasa anterior
- **WHEN** no hay `USD→COP` de hoy, existe la de ayer en 4050, el proveedor responde 500, y se pide `from=USD&to=COP&date=<hoy>`
- **THEN** la respuesta es 200 con `rate` 4050 y `rateDate` de ayer, y el log registra el status 500

#### Scenario: Proveedor caído sin tasa anterior
- **WHEN** no hay ninguna fila `USD→COP` y el proveedor no responde dentro del timeout
- **THEN** la respuesta es 404 `NOT_FOUND` en el campo `date`, y la descripción no menciona al proveedor

#### Scenario: Respuesta del proveedor inválida
- **WHEN** el proveedor responde 200 con `result` distinto de `success`, o con `base_code` distinto de `USD`
- **THEN** se trata como un fallo del proveedor y no se guarda ninguna fila

### Requirement: Proveedor configurable
La URL y el timeout del proveedor real SHALL salir de configuración (`tasas.exchangerate-api.url`,
`tasas.exchangerate-api.timeout`), nunca de la petición. `tasas.proveedor` SHALL elegir entre
`exchangerate-api`, el default, y `stub`, que responde tasas fijas. El `stub` MUST NOT existir con
el perfil `prod`.

#### Scenario: Stub fuera de prod
- **WHEN** la app arranca con `tasas.proveedor=stub` y un perfil distinto de `prod`
- **THEN** las consultas al proveedor responden las tasas fijas del stub sin salir a la red

### Requirement: Validación de la consulta
`from`, `to` y `date` SHALL ser obligatorios. `from` y `to` SHALL ser códigos de monedas activas del
catálogo, y `date` una fecha `AAAA-MM-DD`. Cada error SHALL salir como 400 `VALIDATION_ERROR` en el
campo del parámetro, con `description` resuelta en el idioma de la petición (`es` o `en`) sin
literales fijos.

#### Scenario: Falta un parámetro
- **WHEN** se pide `GET /api/exchange-rates?to=COP&date=2026-10-10`
- **THEN** la respuesta es 400 con un error `VALIDATION_ERROR` en el campo `from` y `description`
  traducida al idioma de la petición (`es` por defecto, `en` con `Accept-Language: en`)

#### Scenario: Falta to
- **WHEN** se pide `GET /api/exchange-rates?from=USD&date=2026-10-10`
- **THEN** la respuesta es 400 con un error `VALIDATION_ERROR` en el campo `to` y `description`
  traducida al idioma de la petición (`es` por defecto, `en` con `Accept-Language: en`)

#### Scenario: Falta date
- **WHEN** se pide `GET /api/exchange-rates?from=USD&to=COP`
- **THEN** la respuesta es 400 con un error `VALIDATION_ERROR` en el campo `date` y `description`
  traducida al idioma de la petición con la misma clave que los reportes por fecha

#### Scenario: Moneda inexistente o inactiva
- **WHEN** se pide `from=USD&to=XTS&date=2026-10-10` con `XTS` inactiva
- **THEN** la respuesta es 400 con un error `VALIDATION_ERROR` en el campo `to`

#### Scenario: Fecha mal formada
- **WHEN** se pide `from=USD&to=COP&date=10-10-2026`
- **THEN** la respuesta es 400 con un error `VALIDATION_ERROR` en el campo `date`

### Requirement: Tasas autenticadas con JWT
`GET /api/exchange-rates` SHALL exigir el JWT de la cadena de la API.

#### Scenario: Sin credenciales
- **WHEN** se pide `GET /api/exchange-rates?from=USD&to=COP&date=2026-10-10` sin `Authorization`
- **THEN** la respuesta es 401 con un error `UNAUTHENTICATED`

#### Scenario: Con la credencial Basic
- **WHEN** se pide con la credencial Basic compartida
- **THEN** la respuesta es 401 con un error `UNAUTHENTICATED`

### Requirement: Límite de consultas al proveedor
Tras una consulta exitosa, el sistema MUST NOT volver a consultar al proveedor ese día, según la
zona `app.timezone`. Tras una consulta fallida, MUST NOT volver a consultarlo hasta que pase el
intervalo `tasas.reintento-tras-fallo`, de 1 hora por defecto. Mientras no consulte, SHALL resolver
con las filas guardadas, con las mismas reglas que tras un fallo del proveedor. El límite SHALL
valer para toda resolución que consulte al proveedor, sea del endpoint o del alta de movimientos.

#### Scenario: Reintento dentro del intervalo
- **WHEN** a las 10:00 el proveedor falló, existe `USD→COP` de ayer en 4050 y no la de hoy, y a las 10:30 se pide `from=USD&to=COP&date=<hoy>` con el intervalo en 1 hora
- **THEN** el proveedor no se consulta, y la respuesta es 200 con `rate` 4050 y `rateDate` de ayer

#### Scenario: Reintento pasado el intervalo
- **WHEN** a las 10:00 el proveedor falló, sigue sin haber `USD→COP` de hoy, y a las 11:00 se pide `from=USD&to=COP&date=<hoy>` con el intervalo en 1 hora
- **THEN** el proveedor se consulta otra vez

#### Scenario: Moneda que el proveedor no trae
- **WHEN** a las 10:00 el proveedor respondió sin `VES`, existe `USD→VES` de ayer en 190 y no la de hoy, y a las 15:00 se pide `from=USD&to=VES&date=<hoy>`
- **THEN** el proveedor no se consulta, y la respuesta es 200 con `rate` 190 y `rateDate` de ayer

#### Scenario: Día siguiente tras una consulta exitosa
- **WHEN** el proveedor respondió ayer, y hoy a una pata le falta la fila de hoy
- **THEN** el proveedor se consulta otra vez

#### Scenario: Alta de movimientos tras un fallo
- **WHEN** el proveedor falló hace 10 minutos con el intervalo en 1 hora, y se crea un movimiento en una moneda sin fila de hoy
- **THEN** el proveedor no se consulta, y el movimiento se convierte con la tasa anterior guardada

### Requirement: Deduplicación de consultas concurrentes al proveedor
Mientras haya un refresco de tasas en curso, las peticiones concurrentes que requieran actualizar las tasas de hoy SHALL compartir esa misma consulta en vuelo y MUST NOT disparar llamadas adicionales al proveedor. Al completarse o fallar el refresco, la consulta en vuelo SHALL liberarse para que una petición posterior pueda reintentar según las reglas de límite de consultas.

#### Scenario: Peticiones concurrentes comparten una sola llamada al proveedor
- **WHEN** varias peticiones simultáneas solicitan tasas de hoy sin fila guardada para ese día
- **THEN** el proveedor se consulta una sola vez, todas las peticiones esperan ese refresco y resuelven con las tasas guardadas

#### Scenario: Fallo del proveedor libera el vuelo y permite reintento posterior
- **WHEN** varias peticiones simultáneas comparten un refresco cuyo proveedor falla
- **THEN** todas resuelven con la tasa anterior guardada, la consulta en vuelo queda liberada y una petición posterior vuelve a consultar al proveedor una vez cumplido `tasas.reintento-tras-fallo`

#### Scenario: Error al guardar libera el vuelo y permite reintento inmediato
- **WHEN** el refresco en vuelo falla al persistir las tasas en base de datos
- **THEN** la consulta en vuelo queda liberada sin activar el intervalo de reintento y una petición posterior vuelve a consultar al proveedor
