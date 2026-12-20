# Spec Delta

## ADDED Requirements

### Requirement: Saldo no negativo en el alta de series con ocurrencias vencidas
`POST /api/recurrences` SHALL validar el saldo no negativo sobre el efecto neto de las ocurrencias
con `occurredAt <= ahora`, dentro de la misma transacción que bloquea la cuenta y guarda la serie.
Si deja por debajo de cero una cuenta que no es `CREDIT`, SHALL responder 409 con
`INSUFFICIENT_FUNDS` en `amount`, sin crear la serie ni sus ocurrencias. Las cuentas `CREDIT` y las
series cuyas ocurrencias son todas futuras no SHALL rechazarse por saldo.

#### Scenario: Alta de serie de gastos con ocurrencias vencidas sin saldo suficiente
- **WHEN** el usuario envía `POST /api/recurrences` para una serie mensual de gastos de 60000 sobre la cuenta `CASH` `Bolsillo` (saldo 100000) con `startDate` hace dos meses (3 ocurrencias vencidas)
- **THEN** la respuesta es 409 con un error `INSUFFICIENT_FUNDS` en `amount` cuya `description` nombra `Bolsillo` y el saldo -80000, y ni la serie ni sus ocurrencias se crean

#### Scenario: Alta de serie de gastos con ocurrencias vencidas y saldo suficiente
- **WHEN** el usuario envía `POST /api/recurrences` para una serie mensual de gastos de 30000 sobre la cuenta `CASH` `Bolsillo` (saldo 100000) con `startDate` hace dos meses (3 ocurrencias vencidas)
- **THEN** la respuesta es 201 y el `currentBalance` de `Bolsillo` queda en 10000

#### Scenario: Alta de serie sobre tarjeta de crédito con ocurrencias vencidas
- **WHEN** el usuario envía `POST /api/recurrences` para una serie mensual de gastos de 60000 sobre una cuenta `CREDIT` (saldo 0) con `startDate` hace dos meses
- **THEN** la respuesta es 201 y el saldo de la tarjeta queda en -180000

#### Scenario: Alta de serie con inicio futuro y saldo en cero
- **WHEN** el usuario envía `POST /api/recurrences` para una serie de gastos de 60000 sobre una cuenta `CASH` con saldo 0 y `startDate` posterior a hoy
- **THEN** la respuesta es 201 y el saldo vigente de la cuenta sigue en 0

#### Scenario: Alta sin credencial
- **WHEN** se envía `POST /api/recurrences` sin cabecera `Authorization`
- **THEN** la respuesta es 401 con un error `UNAUTHENTICATED` en `authorization` y `WWW-Authenticate: Bearer`

### Requirement: Saldo no negativo en la edición de series con alcance ALL
`PATCH /api/recurrences/{id}` con `scope: ALL` SHALL validar el saldo no negativo sobre el efecto
neto en las ocurrencias existentes con `occurredAt <= ahora`, dentro de la misma transacción que
bloquea las cuentas afectadas y actualiza la serie. Si deja por debajo de cero una cuenta no
`CREDIT`, SHALL responder 409 con `INSUFFICIENT_FUNDS` en `amount` sin modificar la serie, sus
ocurrencias ni los saldos. Con `scope: FUTURE` no SHALL rechazarse por saldo.

#### Scenario: Subir el monto con scope ALL excediendo el saldo
- **WHEN** una serie de gastos de 30000 sobre la cuenta `CASH` `Bolsillo` (saldo vigente 20000) tiene 2 ocurrencias vencidas y el usuario envía `PATCH /api/recurrences/{id}` con `{"scope": "ALL", "amount": 50000}`
- **THEN** la respuesta es 409 con un error `INSUFFICIENT_FUNDS` en `amount` que nombra `Bolsillo` y el saldo -20000, la serie sigue en 30000 y ningún saldo cambia

#### Scenario: Cambiar la cuenta con scope ALL hacia una cuenta sin saldo suficiente
- **WHEN** una serie de gastos de 60000 con 2 ocurrencias vencidas en la cuenta `Nómina` recibe `PATCH /api/recurrences/{id}` con `{"scope": "ALL", "accountId": <Bolsillo con saldo 100000>}`
- **THEN** la respuesta es 409 con un error `INSUFFICIENT_FUNDS` en `amount` que nombra `Bolsillo` y el saldo -20000, y ninguna cuenta ni ocurrencia cambia

#### Scenario: Reducir un ingreso con scope ALL dejando la cuenta en negativo
- **WHEN** una serie de ingresos de 100000 con 1 ocurrencia vencida sobre `Bolsillo` (saldo vigente 20000) recibe `PATCH /api/recurrences/{id}` con `{"scope": "ALL", "amount": 50000}`
- **THEN** la respuesta es 409 con un error `INSUFFICIENT_FUNDS` en `amount` que nombra `Bolsillo` y el saldo -30000, y nada cambia

#### Scenario: Subir el monto con scope FUTURE sin saldo suficiente
- **WHEN** una serie de gastos sobre `Bolsillo` (saldo vigente 0) recibe `PATCH /api/recurrences/{id}` con `{"scope": "FUTURE", "amount": 50000}`
- **THEN** la respuesta es 200 con `amount` 50000 y el saldo vigente de `Bolsillo` sigue en 0

#### Scenario: Edición sin credencial
- **WHEN** se envía `PATCH /api/recurrences/{id}` sin cabecera `Authorization`
- **THEN** la respuesta es 401 con un error `UNAUTHENTICATED` en `authorization` y `WWW-Authenticate: Bearer`

### Requirement: La puesta al día automática no valida el saldo
Las ocurrencias vencidas que la puesta al día automática de series sin fin inserta durante una
lectura no SHALL rechazarse por saldo negativo, aunque dejen una cuenta no `CREDIT` por debajo de
cero.

#### Scenario: Serie sin fin atrasada cuya lectura deja la cuenta en negativo
- **WHEN** una serie sin fin de gastos de 60000 tiene una ocurrencia atrasada sobre `Bolsillo` (saldo 20000) y el usuario consulta `GET /api/accounts`
- **THEN** la respuesta es 200, la ocurrencia se inserta y el `currentBalance` de `Bolsillo` queda en -40000

## REMOVED Requirements

### Requirement: Las series no validan el saldo
**Reason**: Reemplazado por la decisión del 15-12-2026 del epic FIN-1: el alta con `startDate <= hoy` y la edición con `scope: ALL` ahora validan el saldo no negativo sobre el efecto neto de las ocurrencias con `occurredAt <= ahora`.
**Migration**: Los clientes que envían `POST /api/recurrences` o `PATCH /api/recurrences/{id}` con `scope: ALL` deben manejar el error `409 INSUFFICIENT_FUNDS` en `amount`.
