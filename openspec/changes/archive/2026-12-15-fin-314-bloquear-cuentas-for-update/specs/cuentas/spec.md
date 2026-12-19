# Spec Delta

## MODIFIED Requirements

### Requirement: Saldo no negativo en las cuentas que no son de crédito
Una petición que baja el `currentBalance` de una cuenta `CASH`, `DEBIT`, `SAVINGS`, `INVESTMENT` u `OTHER` SHALL rechazarse si lo deja bajo cero, incluso bajo peticiones concurrentes. SHALL responder 409 con un error `INSUFFICIENT_FUNDS` por cuenta afectada, cuya `description` nombra la cuenta y el saldo resultante, sin cambiar nada. Una petición que no baja el saldo no SHALL rechazarse por esta regla, y una cuenta `CREDIT` no tiene tope.

#### Scenario: Gasto mayor que el saldo de una cuenta de débito
- **WHEN** la cuenta `DEBIT` `Nómina`, con `currentBalance` 100000, recibe un gasto de 150000 con fecha de hoy
- **THEN** la respuesta es 409 con un error `INSUFFICIENT_FUNDS` cuya `description` nombra `Nómina` y el saldo -50000, y el `currentBalance` de `Nómina` sigue en 100000

#### Scenario: Gasto que deja la cuenta exactamente en cero
- **WHEN** la misma cuenta, con `currentBalance` 100000, recibe un gasto de 100000
- **THEN** el gasto se registra y el `currentBalance` queda en 0

#### Scenario: Tarjeta de crédito sin tope
- **WHEN** una cuenta `CREDIT` con `currentBalance` 0 recibe un gasto de 500000
- **THEN** el gasto se registra y el `currentBalance` queda en -500000

#### Scenario: Dos gastos concurrentes que juntos superan el saldo
- **WHEN** la cuenta `DEBIT` `Nómina`, con `currentBalance` 100000, recibe simultáneamente dos gastos de 70000 con fecha de hoy
- **THEN** exactamente uno se confirma dejando el `currentBalance` en 30000 y el otro responde 409 con un error `INSUFFICIENT_FUNDS` en `[0].amount`, sin que el saldo quede negativo

#### Scenario: Transferencias simultáneas en sentido opuesto entre las mismas cuentas
- **WHEN** una cuenta `A` y una cuenta `B` reciben simultáneamente una transferencia de `A` hacia `B` y otra de `B` hacia `A`
- **THEN** ambas operaciones adquieren el bloqueo de las cuentas en orden determinístico por `id` sin producir deadlock y respetan la regla de saldo no negativo
