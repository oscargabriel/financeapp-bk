## MODIFIED Requirements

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
