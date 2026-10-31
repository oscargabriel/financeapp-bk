# catalogos Specification

## Purpose
Los valores válidos que el API expone bajo `/api/catalogs` para que un cliente arme sus formularios
sin copiar listas del contrato: tipos de cuenta, tipos de movimiento, monedas y categorías del
usuario.

## Requirements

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

### Requirement: Catálogo de categorías del usuario
`GET /api/catalogs/categories` SHALL devolver 200 con las categorías vivas del usuario del token,
cada una como `{id, name, isFallback}`, en el mismo orden y con el mismo filtro opcional `appliesTo`
que `GET /api/categories`. `isFallback` SHALL valer lo mismo que en `GET /api/categories`. Las
categorías de otro usuario y las borradas MUST NOT aparecer.

#### Scenario: Sin filtro
- **WHEN** el usuario del escenario de pruebas pide `GET /api/catalogs/categories`
- **THEN** la respuesta es 200 con los mismos `id`, en el mismo orden, que `GET /api/categories` del mismo usuario, cada elemento con exactamente `id`, `name` e `isFallback`, y sin la categoría borrada

#### Scenario: Con filtro
- **WHEN** el usuario pide `GET /api/catalogs/categories?appliesTo=EXPENSE`
- **THEN** la respuesta trae las categorías de gasto y las de ambos tipos, y ninguna de solo ingreso

#### Scenario: Filtro inválido
- **WHEN** el usuario pide `GET /api/catalogs/categories?appliesTo=GASTO`
- **THEN** la respuesta es 400 con un error `VALIDATION_ERROR` en el campo `appliesTo`

#### Scenario: Las de respaldo marcadas
- **WHEN** el usuario del escenario de pruebas pide `GET /api/catalogs/categories`
- **THEN** solo `Otros gastos` y `Otros ingresos` traen `isFallback` `true`

### Requirement: Catálogos autenticados con JWT
Las cuatro rutas de `/api/catalogs` SHALL exigir un Bearer válido. Sin credencial o con la
credencial Basic compartida, SHALL responder 401 con un error `UNAUTHENTICATED` en el campo
`authorization` y la cabecera `WWW-Authenticate: Bearer`.

#### Scenario: Sin credencial
- **WHEN** se pide cualquiera de las cuatro rutas de `/api/catalogs` sin `Authorization`
- **THEN** la respuesta es 401 con `UNAUTHENTICATED` en `authorization` y `WWW-Authenticate: Bearer`

#### Scenario: Con el Basic compartido
- **WHEN** se pide `GET /api/catalogs/currencies` con la credencial Basic de `/auth/*` y `/status`
- **THEN** la respuesta es 401 con `UNAUTHENTICATED`

#### Scenario: Fuera del base-path
- **WHEN** se pide `GET /catalogs/account-types` sin el prefijo `/api` con un Bearer válido
- **THEN** la respuesta es 404
