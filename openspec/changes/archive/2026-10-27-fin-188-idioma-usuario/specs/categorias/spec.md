## MODIFIED Requirements

### Requirement: Categorías de respaldo
Cada usuario SHALL tener viva exactamente una categoría de respaldo de gasto (`EXPENSE`) y una de
ingreso (`INCOME`), que se llaman `Otros gastos` y `Otros ingresos` en la semilla en español, y
`Other expenses` y `Other income` en la de inglés. Toda categoría SHALL salir en
`GET /api/categories` y en las respuestas de `POST` y `PATCH /api/categories` con `isFallback`, que
SHALL ser `true` solo en esas dos. El registro, con contraseña o con Google, SHALL copiarlas marcadas.

#### Scenario: Usuario recién registrado
- **WHEN** un usuario recién registrado con idioma `es` pide `GET /api/categories`
- **THEN** `Otros gastos` (`EXPENSE`) y `Otros ingresos` (`INCOME`) traen `isFallback` `true` e `isSystem` `true`, y todas las demás traen `isFallback` `false`

#### Scenario: Usuario recién registrado en inglés
- **WHEN** un usuario recién registrado con idioma `en` pide `GET /api/categories`
- **THEN** `Other expenses` (`EXPENSE`) y `Other income` (`INCOME`) traen `isFallback` `true` e `isSystem` `true`, y todas las demás traen `isFallback` `false`

#### Scenario: Una categoría propia
- **WHEN** el usuario crea una categoría con `POST /api/categories`
- **THEN** la respuesta trae `isFallback` `false`

#### Scenario: Usuario del escenario de pruebas
- **WHEN** el usuario del escenario de pruebas pide `GET /api/categories`
- **THEN** solo `Otros gastos` y `Otros ingresos` traen `isFallback` `true`

## ADDED Requirements

### Requirement: El registro copia la semilla del idioma del usuario
El registro, con contraseña o con Google, SHALL copiar al usuario nuevo solo las categorías por
defecto del idioma con que queda registrado. Toda categoría por defecto SHALL tener su versión en
inglés, con el mismo tipo, icono, color, orden y marca de respaldo que la de español.

#### Scenario: Alta en español
- **WHEN** un usuario se registra con idioma `es` y pide `GET /api/categories`
- **THEN** la lista trae `Mercado` y `Salario`, y no trae `Groceries` ni `Other expenses`

#### Scenario: Alta en inglés
- **WHEN** un usuario se registra con idioma `en` y pide `GET /api/categories`
- **THEN** la lista trae `Groceries` y `Salary`, y no trae `Mercado` ni `Otros gastos`

#### Scenario: Las dos semillas tienen las mismas categorías
- **WHEN** se registra un usuario con idioma `es` y otro con idioma `en`
- **THEN** los dos registros copian el mismo número de categorías, y cada una de la lista en inglés tiene en la de español una con el mismo tipo, icono, color, orden e `isFallback`

#### Scenario: Registro con Google en inglés
- **WHEN** un usuario se registra con Google con idioma `en` y pide `GET /api/categories`
- **THEN** la lista trae `Other expenses` y `Other income` con `isFallback` `true`, y no trae `Mercado` ni `Otros gastos`
