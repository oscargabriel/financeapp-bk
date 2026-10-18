## ADDED Requirements

### Requirement: Aprobación de pendientes en lote
`POST /api/transactions/pending/approve` con `{"ids": [...]}` SHALL aprobar en una sola petición los
pendientes del usuario que se puedan aprobar y responder 200 con `{"approved": [...], "failed": [...]}`.
`approved` SHALL traer cada aprobado completo, con `"status": "CONFIRMED"` y la misma forma que la
respuesta de aprobar uno solo. `failed` SHALL traer, por cada id que no se aprobó, su `id` y sus
`errors`, cada uno con `code`, `description` y `field`. Las dos listas SHALL seguir el orden de la
petición. Cada aprobado SHALL tener el mismo efecto que `POST /api/transactions/{id}/approve` sin
cuerpo. Los ids SHALL poder ser de grupos distintos.

#### Scenario: Aprobar pendientes de grupos distintos
- **WHEN** A aprueba en lote dos pendientes propios con cuenta, cada uno de un grupo distinto
- **THEN** la respuesta es 200 con los dos en `approved`, en el orden de la petición y `CONFIRMED`, `failed` vacío, ninguno sale en `GET /api/transactions/pending` y el saldo de sus cuentas refleja los dos

#### Scenario: Lo que no se seleccionó
- **WHEN** A aprueba en lote dos de sus tres pendientes
- **THEN** el tercero sigue saliendo en la lista de pendientes

#### Scenario: Un pendiente del lote con fecha futura
- **WHEN** el lote trae un pendiente propio con fecha futura
- **THEN** sale en `approved` y no mueve el saldo vigente hasta su fecha, como al aprobarlo de a uno

### Requirement: La aprobación en lote no es todo o nada
Un pendiente del lote que no se puede aprobar SHALL seguir pendiente, sin mover saldos, y SHALL salir en
`failed` con sus errores. Los demás SHALL aprobarse. Un pendiente sin cuenta (un compartido) SHALL dar
`INVALID_STATE` en `accountId`. Uno que fallaría al aprobarlo de a uno SHALL dar los mismos errores,
con el mismo `field`: `INVALID_STATE` en `accountId` o `destinationAccountId` por cada cuenta
desactivada, `INVALID_STATE` en `categoryId` si su categoría se borró, y, solo sin errores
`INVALID_STATE`, `INSUFFICIENT_FUNDS` en `amount`.

#### Scenario: Un compartido en el lote
- **WHEN** A aprueba en lote un pendiente propio con cuenta y la parte de un gasto que B compartió con A
- **THEN** la respuesta es 200, el propio sale en `approved` y la parte sale en `failed` con su `id` y un error `INVALID_STATE` en `accountId`, y sigue pendiente

#### Scenario: Una cuenta desactivada
- **WHEN** el lote trae un pendiente cuya cuenta está desactivada y otro aprobable
- **THEN** el primero sale en `failed` con un error `INVALID_STATE` en `accountId` y sigue pendiente, y el segundo sale en `approved`

#### Scenario: Una categoría borrada
- **WHEN** el lote trae un gasto pendiente cuya categoría se borró y otro aprobable
- **THEN** el primero sale en `failed` con un error `INVALID_STATE` en `categoryId` y sigue pendiente, y el segundo sale en `approved`

#### Scenario: Saldo insuficiente
- **WHEN** el lote trae un gasto pendiente que dejaría en negativo una cuenta de ahorros y otro aprobable
- **THEN** el primero sale en `failed` con un error `INSUFFICIENT_FUNDS` en `amount` y sigue pendiente, el saldo de esa cuenta no cambia, y el segundo sale en `approved`

#### Scenario: Ninguno se puede aprobar
- **WHEN** todos los pendientes del lote fallan
- **THEN** la respuesta es 200 con `approved` vacío y uno en `failed` por cada id

### Requirement: El saldo del lote se acumula en el orden de la petición
El saldo SHALL validarse recorriendo el lote en el orden de `ids`: cada pendiente SHALL aprobarse solo
si, sumado a los aprobados antes que él en el mismo lote, no deja por debajo de cero una cuenta que no
es de crédito. Un pendiente que no se aprueba SHALL NOT contar para los que siguen. Solo SHALL fallar
un pendiente que baja el saldo de esa cuenta.

#### Scenario: El segundo gasto ya no cabe
- **WHEN** una cuenta de ahorros tiene 100 y el lote trae, en ese orden, dos gastos pendientes de 70 sobre ella
- **THEN** el primero sale en `approved`, el segundo en `failed` con `INSUFFICIENT_FUNDS` en `amount`, y el saldo queda en 30

#### Scenario: Un ingreso posterior no rescata un gasto anterior
- **WHEN** una cuenta de ahorros tiene 100 y el lote trae, en ese orden, un gasto pendiente de 150 y un ingreso pendiente de 100 sobre ella
- **THEN** el gasto sale en `failed` con `INSUFFICIENT_FUNDS` en `amount` y el ingreso sale en `approved`

#### Scenario: Un ingreso anterior cubre un gasto posterior
- **WHEN** una cuenta de ahorros tiene 100 y el lote trae, en ese orden, un ingreso pendiente de 100 y un gasto pendiente de 150 sobre ella
- **THEN** los dos salen en `approved` y el saldo queda en 50

#### Scenario: Lo que falló no consume saldo
- **WHEN** una cuenta de ahorros tiene 100 y el lote trae, en ese orden, un gasto de 70 sobre ella con la categoría borrada y otro gasto de 70 sobre ella
- **THEN** el primero sale en `failed` con `INVALID_STATE` en `categoryId` y el segundo sale en `approved`

### Requirement: Ids del lote que no son pendientes propios
Un id que no existe, ya se rechazó o es de otro usuario SHALL salir en `failed` con un solo error
`NOT_FOUND` en `id`, la misma respuesta para los tres. Un movimiento propio confirmado SHALL salir en
`failed` con `INVALID_STATE` en `status`. Ninguno de los dos SHALL invalidar la petición ni cambiar
nada, y los demás pendientes del lote SHALL aprobarse.

#### Scenario: Un id de otro usuario
- **WHEN** A envía en el lote un pendiente propio aprobable y el id de un pendiente de B
- **THEN** la respuesta es 200, el de A sale en `approved` y el de B sale en `failed` con un error `NOT_FOUND` en `id`, y sigue pendiente para B

#### Scenario: Un id que no existe
- **WHEN** el lote trae un UUID que no corresponde a ningún movimiento
- **THEN** sale en `failed` con un error `NOT_FOUND` en `id`, igual que el id de otro usuario

#### Scenario: Un movimiento confirmado
- **WHEN** el lote trae un movimiento propio confirmado
- **THEN** sale en `failed` con un error `INVALID_STATE` en `status`, y el movimiento no cambia

#### Scenario: Aprobar el lote dos veces
- **WHEN** A repite el mismo lote después de que se aprobaron todos
- **THEN** la respuesta es 200 con `approved` vacío y cada id en `failed` con `INVALID_STATE` en `status`

### Requirement: Aprobación en lote con otra petición en medio
Si otra petición aprueba o rechaza un pendiente del lote mientras se aprueba el lote, ese pendiente
SHALL salir en `failed` con `NOT_FOUND` en `id`, y los demás SHALL aprobarse. Ningún pendiente SHALL
quedar aprobado dos veces ni mover el saldo dos veces.

#### Scenario: Otro request aprueba uno en medio
- **WHEN** entre la lectura y la escritura del lote otra petición aprueba uno de sus pendientes
- **THEN** ese sale en `failed` con un error `NOT_FOUND` en `id`, los demás salen en `approved`, y el saldo refleja una sola vez cada aprobado

### Requirement: Formato del cuerpo de la aprobación en lote
`ids` SHALL ser obligatorio, con entre 1 y 100 elementos, sin repetidos. Si no, SHALL responder 400
`VALIDATION_ERROR` en `ids`. Un elemento `null` o que no es UUID SHALL responder 400
`VALIDATION_ERROR` en `ids[i]`. Un cuerpo que no es JSON SHALL responder 400 `JSON_PARSING_ERROR` en
`body`. Ninguno SHALL aprobar nada.

#### Scenario: Sin ids al aprobar
- **WHEN** el cuerpo es `{}` o `{"ids": []}`
- **THEN** la respuesta es 400 con un error `VALIDATION_ERROR` en el campo `ids`

#### Scenario: Más de 100 al aprobar
- **WHEN** el cuerpo trae 101 ids
- **THEN** la respuesta es 400 con un error `VALIDATION_ERROR` en el campo `ids`

#### Scenario: Id repetido al aprobar
- **WHEN** el cuerpo trae dos veces el mismo id de un pendiente propio
- **THEN** la respuesta es 400 con un error `VALIDATION_ERROR` en el campo `ids`, y el pendiente sigue pendiente

#### Scenario: Id mal formado al aprobar
- **WHEN** el cuerpo es `{"ids": ["<pendiente propio>", "abc"]}`
- **THEN** la respuesta es 400 con un error `VALIDATION_ERROR` en `ids[1]`, y el pendiente sigue pendiente

#### Scenario: Elemento nulo al aprobar
- **WHEN** el cuerpo es `{"ids": [null]}`
- **THEN** la respuesta es 400 con un error `VALIDATION_ERROR` en `ids[0]`

#### Scenario: Cuerpo que no es JSON al aprobar
- **WHEN** el cuerpo es `{ids:`
- **THEN** la respuesta es 400 con un error `JSON_PARSING_ERROR` en el campo `body`

### Requirement: Aprobación en lote autenticada con JWT
La aprobación en lote SHALL exigir un Bearer JWT válido. Sin credencial, o con la credencial Basic
compartida, SHALL responder 401 sin aprobar nada.

#### Scenario: Aprobación en lote sin credencial
- **WHEN** se envía `POST /api/transactions/pending/approve` sin cabecera `Authorization`
- **THEN** la respuesta es 401 con un error `UNAUTHENTICATED` en el campo `authorization` y `WWW-Authenticate: Bearer`

#### Scenario: Aprobación en lote con la credencial Basic compartida
- **WHEN** se envía `POST /api/transactions/pending/approve` con el Basic válido de `/auth/*`
- **THEN** la respuesta es 401 con un error `UNAUTHENTICATED` en el campo `authorization`
