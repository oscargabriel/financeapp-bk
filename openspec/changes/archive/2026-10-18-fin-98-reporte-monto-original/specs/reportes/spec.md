## MODIFIED Requirements

### Requirement: Cada movimiento del reporte
Cada elemento de `transactions` SHALL traer `id`, `type`, `accountId`, `destinationAccountId`,
`categoryId`, `categoryName`, `amount`, `currencyCode`, `amountBase`, `destinationAmount`,
`originalAmount`, `originalCurrencyCode`, `description`, `notes`, `occurredAt` en UTC, `scheduled`,
`recurrenceId`, `installment`, `sharedBy`, `sharedFrom` y `shares`. `categoryId` y
`categoryName` SHALL ir en null en las transferencias, y `destinationAccountId` en null en gastos e
ingresos. `destinationAmount` SHALL ser lo que entró a la cuenta destino, en la moneda de esa cuenta, en
una `TRANSFER` entre cuentas de monedas distintas, y null en todo otro movimiento. `originalAmount` y
`originalCurrencyCode` SHALL ser el monto y la moneda en que llegó un movimiento que se registró en otra
moneda que la de su cuenta y se convirtió, tal como llegaron aunque `amount` se haya ajustado antes de
aprobarlo, y null los dos en todo otro movimiento. `scheduled` SHALL
ser `true` si `occurredAt` es posterior al momento en que se atiende la petición. `recurrenceId` SHALL
ser el id de la serie de la que el movimiento es ocurrencia, o null si no pertenece a ninguna.
`installment` SHALL ser `{purchaseId, number, count}` si el movimiento es una cuota de una compra en
cuotas, o null si no lo es. `sharedBy`, `sharedFrom` y `shares` SHALL tener la forma y el sentido que
tienen en la respuesta de un movimiento (ver `compartidos`).

#### Scenario: Gasto y transferencia en el mismo reporte
- **WHEN** el reporte incluye un gasto de Mercado y una transferencia
- **THEN** el gasto trae `categoryName` "Mercado" y `destinationAccountId` null, y la transferencia trae `categoryId` y `categoryName` null y su `destinationAccountId`

#### Scenario: Transferencia entre monedas distintas
- **WHEN** el reporte incluye el cambio de dólares, en el que salen 100 USD de Ahorros USD y entran 410.000 COP a Bancolombia
- **THEN** esa transferencia trae `amount` 100, `currencyCode` USD y `destinationAmount` 410000

#### Scenario: Transferencia en la misma moneda
- **WHEN** el reporte incluye el retiro de cajero de Bancolombia a Efectivo, las dos en COP
- **THEN** esa transferencia trae `destinationAmount` null

#### Scenario: Gastos e ingresos sin monto de destino
- **WHEN** el reporte incluye gastos e ingresos
- **THEN** todos traen `destinationAmount` null

#### Scenario: Un gasto convertido y aprobado
- **WHEN** el usuario registró un gasto de 41000 COP sobre su cuenta en USD, que se convirtió a 10 USD, lo aprobó, y pide un reporte que lo incluye
- **THEN** ese gasto trae `amount` 10, `currencyCode` USD, `originalAmount` 41000 y `originalCurrencyCode` COP

#### Scenario: Movimientos sin convertir
- **WHEN** el reporte incluye un gasto registrado en la moneda de su cuenta, un ingreso y una transferencia entre monedas distintas
- **THEN** los tres traen `originalAmount` y `originalCurrencyCode` null

#### Scenario: Un movimiento programado en la lista
- **WHEN** el rango incluye un gasto con fecha posterior al momento actual
- **THEN** ese gasto aparece en `transactions` con `"scheduled": true`, y los demás con `"scheduled": false`

#### Scenario: Ocurrencias de una serie en la lista
- **WHEN** el rango incluye las ocurrencias de una serie y un gasto suelto
- **THEN** las ocurrencias traen el `recurrenceId` de su serie y el gasto suelto `"recurrenceId": null`

#### Scenario: Cuotas de una compra en la lista
- **WHEN** el rango incluye las cuotas 1 y 2 de una compra a 3 cuotas y un gasto suelto
- **THEN** las cuotas traen `installment` con el `purchaseId` de la compra, `number` 1 y 2 y `count` 3, y el gasto suelto `"installment": null`

#### Scenario: Un gasto compartido en la lista
- **WHEN** el rango incluye un gasto de A compartido con B, con la parte de B pendiente, y un gasto sin compartir
- **THEN** el gasto compartido trae `shares` con la parte de B y `"status": "PENDING"`, y el otro trae `"shares": null`, `"sharedBy": null` y `"sharedFrom": null`

#### Scenario: Una parte pagada en la lista de quien debe
- **WHEN** B aprobó su parte del gasto de A y pide un reporte que la incluye
- **THEN** su gasto trae `sharedBy` con el correo de A y `sharedFrom` con la descripción y el total del gasto de A

### Requirement: Totales del reporte
`totalsByType` SHALL traer una entrada por cada tipo consultado —los tres sin filtro de tipo, en el
orden `EXPENSE`, `INCOME`, `TRANSFER`—, con `total` (suma de `amountBase`) y `count`, en cero si no
hubo movimientos. `totalsByCategory` SHALL traer una entrada por categoría con movimientos, con
`categoryId`, `categoryName`, `total` y `count`, ordenada por `total` descendente. Los dos SHALL
contar solo los movimientos de la lista con `scheduled` en `false`. `destinationAmount`,
`originalAmount` y `originalCurrencyCode` SHALL NOT entrar en ningún total.

#### Scenario: Totales del mes
- **WHEN** el reporte del mes trae gastos, ingresos y transferencias
- **THEN** cada `total` de `totalsByType` es la suma de `amountBase` de los movimientos de ese tipo en la lista con `scheduled` en `false`, y `count` su cantidad

#### Scenario: Las transferencias no entran en los totales por categoría
- **WHEN** el reporte incluye transferencias
- **THEN** `totalsByCategory` no tiene ninguna entrada por ellas, y la suma de sus `total` es la de gastos más ingresos

#### Scenario: Totales con filtro de tipo
- **WHEN** el usuario filtra por `type=EXPENSE`
- **THEN** `totalsByType` trae una sola entrada, la de `EXPENSE`

#### Scenario: Los programados no suman
- **WHEN** el rango trae un gasto vigente de 30000 y un gasto programado de 40000 en la misma categoría
- **THEN** el total de `EXPENSE` es 30000 con `count` 1, y la categoría trae `total` 30000 y `count` 1

#### Scenario: Rango con solo programados
- **WHEN** el usuario pide un rango futuro en el que solo tiene un gasto programado
- **THEN** `transactions` trae ese gasto, `totalsByType` trae los tres tipos en cero y `totalsByCategory` va vacía

#### Scenario: Lo recibido de un gasto convertido no suma
- **WHEN** el reporte incluye un gasto convertido de 10 USD que llegó como 41000 COP, en un usuario con moneda base COP y la tasa USD→COP en 4100
- **THEN** el total de `EXPENSE` y el de la categoría del gasto son la suma de `amountBase` de sus gastos en la lista, y el `originalAmount` del gasto convertido no se suma aparte
