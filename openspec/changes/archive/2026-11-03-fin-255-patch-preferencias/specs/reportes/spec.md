# Spec Delta

## MODIFIED Requirements

### Requirement: Montos en la moneda de la persona
Estos montos SHALL estar en la moneda base de la persona (`currencyCode`):
- `amountBase` de cada movimiento del reporte;
- los totales de `reports/transactions` y de `reports/balance`;
- `totalSpent` y `totalIncome` de `monthly-spending`.

Cada movimiento SHALL aportar su `amount` si su moneda es la de la persona. Si no, SHALL aportar su
equivalente en USD multiplicado por la tasa `USD→moneda de la persona` de su fecha local, elegida con
la regla de `tasas-de-cambio`, a 4 decimales. Cambiar la moneda de la persona MUST NOT requerir
reescribir movimientos.

#### Scenario: Persona en COP con movimientos en COP
- **WHEN** el usuario del escenario, con moneda COP, pide sus reportes
- **THEN** los totales son la suma de los `amount` de sus movimientos en COP, sin diferencias de redondeo

#### Scenario: Persona en USD con movimientos en COP
- **WHEN** una persona con moneda USD tiene en una cuenta COP un gasto de 41000 de hoy (tasa 4100) y uno de 39000 de hace 50 días (antes de la tasa más antigua, 3900), y pide `reports/transactions` de hace 50 días a hoy
- **THEN** la respuesta trae `currencyCode` USD, `amountBase` 10 en cada gasto y el total de gastos en 20

#### Scenario: Movimiento en otra moneda con la tasa de su fecha
- **WHEN** el usuario del escenario, con moneda COP, tiene en el mes una transferencia de 100 USD y la tasa `USD→COP` de esa fecha es 4100
- **THEN** su `amountBase` en el reporte es 410000

#### Scenario: Gasto mensual en la moneda de la persona
- **WHEN** la persona con moneda USD pide `monthly-spending` del mes en curso
- **THEN** `currencyCode` es USD y `totalSpent` incluye el gasto de hoy como 10

#### Scenario: Ingresos del gasto mensual en la moneda de la persona
- **WHEN** la persona con moneda USD tiene en su cuenta COP un ingreso de 82000 de hoy (tasa 4100) y otro de 39000 de hace 100 días (antes de la tasa más antigua, 3900)
- **THEN** `monthly-spending` trae `totalIncome` 20 en el mes en curso y 10 en el mes de hace 100 días

#### Scenario: Después de cambiar la moneda base
- **WHEN** una persona con moneda COP cambia su moneda base a EUR desde `PATCH /api/users/me/preferences` y pide `reports/balance`
- **THEN** la respuesta trae `currencyCode` EUR, y sus movimientos conservan `amount`, `amount_base` y `exchange_rate`

### Requirement: Conversión del total débito a la moneda base
Cada aporte a `debitBalance` SHALL convertirse con la tasa de su propia fecha, elegida con la regla de `tasas-de-cambio`, nunca con la de hoy:
- el saldo inicial de la cuenta, con la tasa de la fecha local en que se creó;
- cada movimiento confirmado y ya ocurrido, con la regla de *Montos en la moneda de la persona*;
- lo que entra por una transferencia en otra moneda, su `destinationAmount` con la tasa de su fecha.

Lo que ya está en la moneda base MUST sumar su monto tal cual.

#### Scenario: Saldo inicial con la tasa del día en que se creó la cuenta
- **WHEN** «Débito dólares» se creó hace 50 días con saldo inicial 100 USD, la tasa `USD→COP` más antigua es 3900 (de hace 45 días) y la de hoy 4100
- **THEN** su saldo inicial aporta 390000 a `debitBalance`, no 410000

#### Scenario: Movimiento en otra moneda con la tasa de su fecha
- **WHEN** «Débito dólares» tiene un gasto de 10 USD de hace 40 días, cuando regía la tasa 3900
- **THEN** ese gasto resta 39000 de `debitBalance`

#### Scenario: Transferencia entre cuentas débito de monedas distintas
- **WHEN** hoy sale una transferencia de 410000 COP de «Débito pesos» que entra como 100 USD a «Débito dólares», con la tasa de hoy en 4100
- **THEN** resta 410000 de la cuenta en pesos, suma 410000 a la cuenta en dólares: su efecto neto sobre `debitBalance` es 0

#### Scenario: Montos en la moneda base sin pasar por el dólar
- **WHEN** «Débito pesos» tiene saldo inicial 1000000 COP, un ingreso de 500000, un gasto de 200000, la transferencia a «Débito dólares» y una de 100000 a «Efectivo saldo», todo en COP
- **THEN** la cuenta aporta exactamente 790000, sin diferencias de redondeo

#### Scenario: Pendientes y programados no cuentan
- **WHEN** «Débito pesos» tiene además un gasto pendiente de 50000 y un gasto programado de 70000 para el mes siguiente
- **THEN** `debitBalance` sigue en 1551000

#### Scenario: Después de cambiar la moneda base
- **WHEN** `saldo@financeapp.local` cambia su moneda base a USD desde `PATCH /api/users/me/preferences` y pide la consulta de saldo
- **THEN** la respuesta trae `currencyCode` USD y `debitBalance` 382.6829, y los movimientos y las cuentas conservan sus montos guardados

### Requirement: Formatos del resumen general
Las fechas del rango y del detalle SHALL salir en el formato de fecha del usuario, y los montos, los
porcentajes y la cantidad de movimientos en su formato de números. Los formatos SHALL leerse del perfil
en cada petición, sin depender del idioma ni del token. El contrato del endpoint no cambia.

#### Scenario: Idioma y formatos cruzados en inglés
- **WHEN** un usuario con idioma `en`, `dateFormat` `dmy` y `numberFormat` `dot-comma` pide el resumen de octubre de 2026
- **THEN** los rótulos salen en inglés, el rango es `01/10/2026 – 31/10/2026`, el detalle trae fechas como `15/10/2026`, los montos son como `1.200.500,75 COP` y los porcentajes como `96,7%`

#### Scenario: Idioma y formatos cruzados en español
- **WHEN** un usuario con idioma `es`, `dateFormat` `mdy` y `numberFormat` `comma-dot` pide el resumen de octubre de 2026
- **THEN** los rótulos salen en español, el rango es `10/01/2026 – 10/31/2026`, el detalle trae fechas como `10/15/2026`, los montos son como `1,200,500.75 COP` y los porcentajes como `96.7%`

#### Scenario: Formato iso
- **WHEN** un usuario con `dateFormat` `iso` pide el resumen de octubre de 2026
- **THEN** el rango es `2026-10-01 – 2026-10-31` y el detalle trae fechas como `2026-10-15`

#### Scenario: Formato dmy-text en español
- **WHEN** un usuario con idioma `es` y `dateFormat` `dmy-text` pide el resumen de octubre de 2026
- **THEN** el rango es `01/oct/2026 – 31/oct/2026` y el detalle trae fechas como `15/oct/2026`

#### Scenario: Formato dmy-text en inglés
- **WHEN** un usuario con idioma `en` y `dateFormat` `dmy-text` pide el resumen de octubre de 2026
- **THEN** el rango es `01/Oct/2026 – 31/Oct/2026` y el detalle trae fechas como `15/Oct/2026`

#### Scenario: La fecha más ancha cabe en su columna
- **WHEN** el detalle trae una fecha como `28/sept/2026` o `28/may/2026`
- **THEN** la fecha ocupa una sola línea y no se pega a la columna del tipo

#### Scenario: Un cambio de formato se ve en el siguiente PDF
- **WHEN** el usuario cambia `dateFormat` con `PATCH /api/users/me/preferences` y vuelve a pedir el resumen con el mismo token
- **THEN** el PDF sale con el formato nuevo
