## MODIFIED Requirements

### Requirement: Catálogo de tipos de cuenta
`GET /api/catalogs/account-types` SHALL devolver 200 con un elemento `{code, description}` por cada
tipo de cuenta que acepta el alta de cuentas, en el orden `CASH`, `DEBIT`, `CREDIT`, `SAVINGS`,
`INVESTMENT`, `OTHER`. `description` SHALL ser la etiqueta en el idioma de la petición, con la misma
regla que la `description` de los errores: con Bearer válido, el idioma guardado del usuario. En
`es`: Efectivo, Cuenta débito, Tarjeta de crédito, Cuenta de ahorros, Inversión, Otra. En `en`:
Cash, Debit account, Credit card, Savings account, Investment, Other. `code` MUST NOT cambiar con el
idioma.

#### Scenario: Lista completa con su etiqueta
- **WHEN** un usuario autenticado con idioma `es` pide `GET /api/catalogs/account-types`
- **THEN** la respuesta es 200 con seis elementos, el primero `{"code": "CASH", "description": "Efectivo"}` y el de `CREDIT` con `"description": "Tarjeta de crédito"`

#### Scenario: Lista completa en inglés
- **WHEN** un usuario autenticado con idioma `en` pide `GET /api/catalogs/account-types`
- **THEN** la respuesta es 200 con `[{"code": "CASH", "description": "Cash"}, {"code": "DEBIT", "description": "Debit account"}, {"code": "CREDIT", "description": "Credit card"}, {"code": "SAVINGS", "description": "Savings account"}, {"code": "INVESTMENT", "description": "Investment"}, {"code": "OTHER", "description": "Other"}]`

#### Scenario: Solo código y descripción
- **WHEN** un usuario autenticado pide `GET /api/catalogs/account-types`
- **THEN** cada elemento tiene exactamente las claves `code` y `description`

### Requirement: Catálogo de tipos de movimiento
`GET /api/catalogs/transaction-types` SHALL devolver 200 con un elemento `{code, description}` por
cada tipo de movimiento, en el orden `EXPENSE`, `INCOME`, `TRANSFER`, con la etiqueta en el idioma
de la petición (la misma regla que los tipos de cuenta). En `es`: Gasto, Ingreso, Transferencia. En
`en`: Expense, Income, Transfer.

#### Scenario: Lista completa con su etiqueta
- **WHEN** un usuario autenticado con idioma `es` pide `GET /api/catalogs/transaction-types`
- **THEN** la respuesta es 200 con `[{"code": "EXPENSE", "description": "Gasto"}, {"code": "INCOME", "description": "Ingreso"}, {"code": "TRANSFER", "description": "Transferencia"}]`

#### Scenario: Lista completa en inglés
- **WHEN** un usuario autenticado con idioma `en` pide `GET /api/catalogs/transaction-types`
- **THEN** la respuesta es 200 con `[{"code": "EXPENSE", "description": "Expense"}, {"code": "INCOME", "description": "Income"}, {"code": "TRANSFER", "description": "Transfer"}]`

### Requirement: Catálogo de monedas
`GET /api/catalogs/currencies` SHALL devolver 200 con las monedas activas del catálogo de monedas,
cada una como `{code, name, symbol}`, ordenadas por `code`. Una moneda inactiva MUST NOT aparecer.
`name` SHALL salir en el idioma de la petición (la misma regla que los tipos de cuenta): en `es`, el
nombre guardado de la moneda; en `en`, `COP` Colombian peso, `USD` US dollar, `EUR` Euro, `MXN`
Mexican peso, `VES` Venezuelan bolívar, `ARS` Argentine peso, `CLP` Chilean peso, `PEN` Peruvian sol
y `BRL` Brazilian real. Una moneda activa sin nombre en inglés SHALL salir con su nombre guardado.
`code` y `symbol` MUST NOT cambiar con el idioma.

#### Scenario: Monedas activas
- **WHEN** un usuario autenticado con idioma `es` pide `GET /api/catalogs/currencies` con la semilla cargada
- **THEN** la respuesta es 200, incluye `{"code": "COP", "name": "Peso colombiano", "symbol": "$"}` y los códigos salen en orden alfabético

#### Scenario: Monedas en inglés
- **WHEN** un usuario autenticado con idioma `en` pide `GET /api/catalogs/currencies` con la semilla cargada
- **THEN** la respuesta es 200 con las nueve monedas en orden alfabético, entre ellas `{"code": "COP", "name": "Colombian peso", "symbol": "$"}` y `{"code": "VES", "name": "Venezuelan bolívar", "symbol": "Bs."}`

#### Scenario: Moneda sin nombre en inglés
- **WHEN** existe la moneda activa `XTS` con nombre guardado `Moneda de prueba` y un usuario autenticado con idioma `en` pide `GET /api/catalogs/currencies`
- **THEN** el elemento de `XTS` es `{"code": "XTS", "name": "Moneda de prueba", ...}`

#### Scenario: Moneda inactiva
- **WHEN** existe la moneda `XTS` con `is_active` en falso y un usuario autenticado pide `GET /api/catalogs/currencies`
- **THEN** ningún elemento de la respuesta tiene `"code": "XTS"`
