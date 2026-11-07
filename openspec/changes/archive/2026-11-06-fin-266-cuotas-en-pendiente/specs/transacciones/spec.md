## MODIFIED Requirements

### Requirement: Modificación parcial de un movimiento
`PATCH /api/transactions/{id}` SHALL aceptar cualquier subconjunto de `type`, `accountId`,
`destinationAccountId`, `categoryId`, `amount`, `description`, `occurredAt` y
`plannedInstallmentCount`. Un campo ausente o en `null` SHALL conservar su valor. La respuesta SHALL
ser 200 con el movimiento completo tal como quedó, con `occurredAt` en UTC.

#### Scenario: Cambiar monto y descripción
- **WHEN** el usuario envía `PATCH /api/transactions/{id}` sobre un gasto propio con `{"amount": 45000, "description": "Mercado del mes"}`
- **THEN** la respuesta es 200 con `amount` 45000 y la descripción nueva, y `type`, `accountId`, `categoryId` y `occurredAt` iguales a los que tenía

#### Scenario: Cambiar la fecha
- **WHEN** el parche trae `{"occurredAt": "2026-09-20T10:15:00-05:00"}`
- **THEN** la respuesta es 200 con `"occurredAt": "2026-09-20T15:15:00Z"`

#### Scenario: Campo en null
- **WHEN** el parche trae `{"description": "Taxi", "categoryId": null}` sobre un gasto con categoría
- **THEN** la respuesta es 200, la descripción cambia y la categoría sigue siendo la misma

#### Scenario: Las notas no cambian
- **WHEN** se modifica un movimiento que tiene `notes`
- **THEN** la respuesta conserva el mismo `notes`

#### Scenario: Cuotas en null
- **WHEN** el parche trae `{"description": "Taxi", "plannedInstallmentCount": null}` sobre un gasto pendiente a 3 cuotas
- **THEN** la respuesta es 200, la descripción cambia y `plannedInstallmentCount` sigue en 3

## ADDED Requirements

### Requirement: Cuotas de un gasto pendiente
Un gasto pendiente propio SHALL poder guardar su número de cuotas con `plannedInstallmentCount` en
`PATCH /api/transactions/{id}`, un entero de 1 a 48. Un valor de 2 a 48 SHALL guardarse en el
pendiente, que sigue `PENDING` y no mueve saldos ni cupo. El valor 1 SHALL dejarlo en una cuota: se
guarda `null` y la respuesta trae `"plannedInstallmentCount": null`. El valor 1 no SHALL evaluar las
reglas de las cuotas.

#### Scenario: Pendiente a tres cuotas
- **WHEN** el usuario envía `{"plannedInstallmentCount": 3}` sobre un gasto pendiente propio de 300000 en una tarjeta `CREDIT` con día de corte y de pago, con fecha de ayer
- **THEN** la respuesta es 200 con `"plannedInstallmentCount": 3` y `"status": "PENDING"`, y el `currentBalance` y el `availableCredit` de la tarjeta no cambian

#### Scenario: Volver a una cuota
- **WHEN** el usuario envía `{"plannedInstallmentCount": 1}` sobre un gasto pendiente a 3 cuotas
- **THEN** la respuesta es 200 con `"plannedInstallmentCount": null`

#### Scenario: Una cuota sobre un movimiento confirmado
- **WHEN** el usuario envía `{"plannedInstallmentCount": 1}` sobre un gasto confirmado
- **THEN** la respuesta es 200 con `"plannedInstallmentCount": null` y el movimiento no cambia

### Requirement: Validación de las cuotas de un pendiente
`PATCH /api/transactions/{id}` SHALL responder 400 `VALIDATION_ERROR` en `plannedInstallmentCount`, sin
modificar el movimiento, cuando el valor no es un entero de 1 a 48, o cuando el movimiento que resulta
del parche queda con 2 cuotas o más y: no es un gasto `PENDING`; su cuenta no es `CREDIT` o no tiene
día de corte o día de pago; su `occurredAt` es posterior al momento actual; o su `amount` es menor que
las cuotas por la unidad mínima de la moneda de la cuenta (1 en COP, 0.01 en USD). Las reglas SHALL
mirarse sobre el movimiento resultante: un parche que solo cambia la cuenta, el tipo, la fecha o el
monto de un pendiente con cuotas y lo deja fuera de esas reglas SHALL responder igual, salvo que traiga
`"plannedInstallmentCount": 1`. Un pendiente que otra persona compartió SHALL seguir respondiendo 409
`INVALID_STATE` en `status` antes de mirar las cuotas.

#### Scenario: Cero o más de 48 cuotas
- **WHEN** el parche trae `{"plannedInstallmentCount": 0}` o `{"plannedInstallmentCount": 49}`
- **THEN** la respuesta es 400 con `VALIDATION_ERROR` en `plannedInstallmentCount`

#### Scenario: Cuotas en un gasto confirmado
- **WHEN** el parche trae `{"plannedInstallmentCount": 3}` sobre un gasto confirmado de una tarjeta
- **THEN** la respuesta es 400 con `VALIDATION_ERROR` en `plannedInstallmentCount` y el movimiento no cambia

#### Scenario: Cuotas en un ingreso pendiente
- **WHEN** el parche trae `{"plannedInstallmentCount": 3}` sobre un ingreso pendiente
- **THEN** la respuesta es 400 con `VALIDATION_ERROR` en `plannedInstallmentCount`

#### Scenario: Cuotas en una cuenta de ahorros
- **WHEN** el parche trae `{"plannedInstallmentCount": 3}` sobre un gasto pendiente de una cuenta `SAVINGS`
- **THEN** la respuesta es 400 con `VALIDATION_ERROR` en `plannedInstallmentCount`

#### Scenario: Tarjeta sin día de corte
- **WHEN** el parche trae `{"plannedInstallmentCount": 3}` sobre un gasto pendiente de una tarjeta sin `statementDay`
- **THEN** la respuesta es 400 con `VALIDATION_ERROR` en `plannedInstallmentCount`

#### Scenario: Pendiente con fecha futura
- **WHEN** el parche trae `{"plannedInstallmentCount": 3}` sobre un gasto pendiente de tarjeta con fecha de mañana
- **THEN** la respuesta es 400 con `VALIDATION_ERROR` en `plannedInstallmentCount`

#### Scenario: Monto menor que las cuotas
- **WHEN** el parche trae `{"plannedInstallmentCount": 3}` sobre un gasto pendiente de 2 COP en una tarjeta
- **THEN** la respuesta es 400 con `VALIDATION_ERROR` en `plannedInstallmentCount`

#### Scenario: Cambiar la cuenta de un pendiente con cuotas
- **WHEN** el parche trae `{"accountId": <una cuenta de ahorros propia>}` sobre un gasto pendiente a 3 cuotas
- **THEN** la respuesta es 400 con `VALIDATION_ERROR` en `plannedInstallmentCount` y el pendiente no cambia

#### Scenario: Cambiar la cuenta y volver a una cuota
- **WHEN** el parche trae `{"accountId": <una cuenta de ahorros propia>, "plannedInstallmentCount": 1}` sobre un gasto pendiente a 3 cuotas
- **THEN** la respuesta es 200 con la cuenta nueva y `"plannedInstallmentCount": null`

#### Scenario: Pasar a ingreso un pendiente con cuotas
- **WHEN** el parche trae `{"type": "INCOME", "categoryId": <una de ingresos>}` sobre un gasto pendiente a 3 cuotas
- **THEN** la respuesta es 400 con `VALIDATION_ERROR` en `plannedInstallmentCount`

#### Scenario: Pasar a fecha futura un pendiente con cuotas
- **WHEN** el parche trae un `occurredAt` de mañana sobre un gasto pendiente a 3 cuotas
- **THEN** la respuesta es 400 con `VALIDATION_ERROR` en `plannedInstallmentCount`

#### Scenario: Pendiente compartido
- **WHEN** el parche trae `{"plannedInstallmentCount": 3}` sobre un pendiente que otra persona compartió con el usuario
- **THEN** la respuesta es 409 `INVALID_STATE` en `status`

### Requirement: Cuotas planeadas en la respuesta
Toda respuesta de un movimiento —alta, modificación, lista de pendientes, aprobación uno a uno, del
grupo y en lote— SHALL incluir `plannedInstallmentCount`: el número de cuotas de un gasto pendiente
que lo tiene, o `null` en todo lo demás. El cliente no lo envía en el alta: si llega en el cuerpo de
`POST /api/transactions`, se ignora.

#### Scenario: Pendiente con cuotas en la lista
- **WHEN** el usuario lista `GET /api/transactions/pending` con un gasto pendiente a 3 cuotas y otro sin cuotas
- **THEN** el primero trae `"plannedInstallmentCount": 3` y el segundo `"plannedInstallmentCount": null`

#### Scenario: Alta con cuotas en el cuerpo
- **WHEN** el usuario envía un elemento de `POST /api/transactions` con `"plannedInstallmentCount": 3`
- **THEN** la respuesta es 201 con `"plannedInstallmentCount": null`

### Requirement: Aprobar un pendiente con cuotas
Aprobar un gasto pendiente con cuotas —uno a uno, en lote o con su grupo— SHALL crear, en la misma
transacción de base que la aprobación, una compra en cuotas con la cuenta, la categoría, el `amount`
como total, la descripción y como `purchaseDate` el día de `occurredAt` en la zona del usuario, con
las reglas de fechas, capital, interés y cupo de `POST /api/installment-purchases`. El pendiente SHALL
pasar a ser la cuota 1 de esa compra con el mismo `id`, `CONFIRMED`, con el `amount` y el `occurredAt`
de la cuota y `plannedInstallmentCount` en `null`; las demás cuotas SHALL crearse como en el alta de
la compra. En la respuesta, en el lugar del pendiente, SHALL ir esa cuota 1 con su `installment`. Si
la aprobación falla, no SHALL quedar compra ni cuotas, y el pendiente SHALL seguir como estaba.

#### Scenario: Aprobar uno a tres cuotas
- **WHEN** el usuario aprueba con `POST /api/transactions/{id}/approve` un gasto pendiente de 300000 a 3 cuotas en una tarjeta con corte 20, pago 5 y tasa 2, con fecha de ayer
- **THEN** la respuesta es 200 con el mismo `id`, `"status": "CONFIRMED"`, `installment` `{"purchaseId": <la compra>, "number": 1, "count": 3}`, `"plannedInstallmentCount": null` y el `amount` y el `occurredAt` de la cuota 1 de la compra, y `GET /api/installment-purchases` trae la compra con las fechas, el interés y el cupo comprometido de una compra de 300000 a 3 cuotas de esa fecha

#### Scenario: Aprobar en lote un pendiente con cuotas
- **WHEN** el usuario aprueba con `POST /api/transactions/pending/approve` un gasto pendiente a 3 cuotas y uno sin cuotas
- **THEN** `approved` trae, en el lugar del primero, la cuota 1 con su `id` e `installment`, y el segundo como un gasto confirmado sin `installment`

#### Scenario: Confirmar el grupo de un pendiente con cuotas
- **WHEN** el usuario confirma con `POST /api/transactions/groups/{groupId}/approve` un grupo con un gasto a 3 cuotas y otro sin cuotas
- **THEN** la respuesta es 200 con dos movimientos en el orden en que entraron: la cuota 1 con el `id` del primero y su `installment`, y el segundo confirmado

#### Scenario: Aprobar un pendiente sin cuotas
- **WHEN** el usuario aprueba un gasto pendiente de tarjeta con `"plannedInstallmentCount": null`
- **THEN** la respuesta es 200 con `"installment": null` y no se crea ninguna compra en cuotas

### Requirement: Aprobar un pendiente con cuotas en una tarjeta sin sus días
Aprobar un gasto pendiente con cuotas cuya tarjeta ya no tiene día de corte o día de pago, o cuya
moneda ya no está activa, SHALL responder 409 `INVALID_STATE` en `plannedInstallmentCount`, junto con los demás errores `INVALID_STATE`
de la aprobación. El movimiento SHALL seguir pendiente con sus cuotas y no SHALL crearse ninguna
compra. En el lote, el error SHALL ir en el `failed` de ese pendiente, con `field`
`plannedInstallmentCount`, y los demás SHALL aprobarse; en el grupo, SHALL salir como
`[i].plannedInstallmentCount` y no SHALL confirmarse ninguno.

#### Scenario: Aprobar uno en una tarjeta sin día de corte
- **WHEN** el usuario aprueba un gasto pendiente a 3 cuotas de una tarjeta que ya no tiene `statementDay`
- **THEN** la respuesta es 409 con `INVALID_STATE` en `plannedInstallmentCount`, y `GET /api/transactions/pending` lo sigue trayendo con `"plannedInstallmentCount": 3`

#### Scenario: El lote con un pendiente en una tarjeta sin día de corte
- **WHEN** el usuario aprueba en lote ese pendiente y otro sin cuotas
- **THEN** la respuesta es 200 con el segundo en `approved` y el primero en `failed` con `INVALID_STATE` en `plannedInstallmentCount`

#### Scenario: El grupo con un pendiente en una tarjeta sin día de corte
- **WHEN** el usuario confirma el grupo de ese pendiente, que es el primero del grupo
- **THEN** la respuesta es 409 con `INVALID_STATE` en `[0].plannedInstallmentCount` y ningún pendiente del grupo se confirma

#### Scenario: Aprobar uno en una tarjeta con la moneda desactivada
- **WHEN** el usuario aprueba un gasto pendiente a 3 cuotas de una tarjeta cuya moneda se desactivó después de guardar las cuotas
- **THEN** la respuesta es 409 con `INVALID_STATE` en `plannedInstallmentCount` y el movimiento sigue pendiente con sus cuotas

### Requirement: Rechazar un pendiente con cuotas
Rechazar un gasto pendiente con cuotas, uno a uno, en lote o con su grupo, SHALL borrarlo como
cualquier pendiente, sin crear una compra en cuotas.

#### Scenario: Rechazar un pendiente a tres cuotas
- **WHEN** el usuario rechaza con `POST /api/transactions/{id}/reject` un gasto pendiente a 3 cuotas
- **THEN** la respuesta es 204, el pendiente deja de salir en `GET /api/transactions/pending` y `GET /api/installment-purchases` no trae una compra nueva
