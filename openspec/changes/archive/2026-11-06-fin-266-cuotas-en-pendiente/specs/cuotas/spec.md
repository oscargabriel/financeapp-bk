## ADDED Requirements

### Requirement: Compra en cuotas desde un pendiente
Una compra en cuotas SHALL nacer también al aprobar un gasto pendiente con `plannedInstallmentCount`
(ver `transacciones`), con las mismas reglas de fechas, capital, interés y cupo que el alta: la tarjeta
del pendiente, su categoría, su `amount` como total, su descripción, `purchaseDate` el día de su
`occurredAt` en la zona del usuario e `installmentCount` el del pendiente. Su cuota 1 SHALL ser el
movimiento del pendiente, con su mismo `id`, y las demás cuotas SHALL llevar el `origin` del pendiente. Una vez creada, SHALL listarse, editarse y cancelarse como
cualquier otra compra.

#### Scenario: La compra de un pendiente en la lista
- **WHEN** el usuario aprueba un gasto pendiente de 300000 a 3 cuotas en una tarjeta con tasa 2, con fecha de ayer
- **THEN** `GET /api/installment-purchases` trae una compra de 300000 a 3 cuotas con `"monthlyInterestRate": 2`, `purchaseDate` la fecha de ayer y `nextInstallment.transactionId` el `id` del pendiente

#### Scenario: Las cuotas de un pendiente del bot
- **WHEN** el usuario aprueba un gasto pendiente con `"origin": "TELEGRAM"` a 3 cuotas
- **THEN** las tres cuotas de la compra tienen `"origin": "TELEGRAM"`

#### Scenario: Cancelar la compra de un pendiente
- **WHEN** el usuario cancela con `DELETE /api/installment-purchases/{id}` la compra que nació de un pendiente
- **THEN** la respuesta es 204 y se borran sus cuotas futuras, también la que fue el pendiente si su fecha aún no llega
