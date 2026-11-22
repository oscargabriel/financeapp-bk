## MODIFIED Requirements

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

## ADDED Requirements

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
