## ADDED Requirements

### Requirement: El alta en lote es todo o nada
`POST /api/transactions` SHALL guardar todos los elementos del lote en una sola transacción o
ninguno. Si un elemento falla la validación, el saldo o la escritura, la respuesta SHALL ser el
error y ningún elemento del lote SHALL quedar guardado ni mover saldos.

#### Scenario: Un elemento inválido entre válidos
- **WHEN** el usuario envía un lote de cinco elementos donde solo `[0]` es válido
- **THEN** la respuesta es 400 `VALIDATION_ERROR` y el `currentBalance` de sus cuentas en `GET /api/accounts` no cambia

#### Scenario: Una referencia ajena
- **WHEN** el usuario envía un lote cuyo elemento `[0]` usa una cuenta de otro usuario
- **THEN** la respuesta es 400 con un único error `VALIDATION_ERROR` en `[0].accountId` y no se guarda ningún elemento

#### Scenario: Lote válido
- **WHEN** el usuario envía un lote de varios elementos válidos
- **THEN** la respuesta es 201 con todos los movimientos creados, en el orden del lote

### Requirement: Tamaño del lote
`POST /api/transactions` SHALL aceptar entre 1 y 500 elementos. Un arreglo vacío o de más de 500
SHALL responder 400 con un único error `VALIDATION_ERROR` en `body`, sin validar los elementos. Un
cuerpo que pase del tamaño máximo de lectura SHALL responder 413 `PAYLOAD_TOO_LARGE` en `body`.

#### Scenario: Lote vacío
- **WHEN** el usuario envía `[]`
- **THEN** la respuesta es 400 con un error `VALIDATION_ERROR` en `body`

#### Scenario: Lote de 501 elementos
- **WHEN** el usuario envía un arreglo de 501 elementos vacíos
- **THEN** la respuesta es 400 con un único error `VALIDATION_ERROR` en `body`, y ninguno por elemento

#### Scenario: Cuerpo de más de 1 MB
- **WHEN** el usuario envía un cuerpo de más de 1 MB
- **THEN** la respuesta es 413 con un error `PAYLOAD_TOO_LARGE` en `body`

### Requirement: Todos los errores del lote en una respuesta
`POST /api/transactions` SHALL validar el lote entero antes de escribir y SHALL devolver en el 400
los errores de todos los elementos, no el primero, cada uno con `field` prefijado por el índice del
elemento (`[3].amount`). Un elemento `null` SHALL ser un error de su índice, no del lote.

#### Scenario: Errores en varios elementos
- **WHEN** el usuario envía un lote con monto negativo en `[1]`, categoría en una transferencia en `[2]`, moneda mal formada en `[3]` y fecha sin offset en `[4]`
- **THEN** la respuesta es 400 con cuatro errores `VALIDATION_ERROR`, en `[1].amount`, `[2].categoryId`, `[3].currencyCode` y `[4].occurredAt`

#### Scenario: Un elemento nulo
- **WHEN** el lote trae un elemento válido y `null` en la posición 1
- **THEN** la respuesta es 400 con un único error `VALIDATION_ERROR` en `[1]` y no se guarda ningún elemento

### Requirement: El alta en lote no es idempotente
`POST /api/transactions` SHALL crear los movimientos de cada petición aunque otra anterior haya
traído el mismo cuerpo: no SHALL detectar ni descartar lotes repetidos.

#### Scenario: El mismo lote dos veces
- **WHEN** el usuario envía dos veces el mismo lote de un ingreso
- **THEN** las dos respuestas son 201, cada una con un movimiento de `id` distinto
