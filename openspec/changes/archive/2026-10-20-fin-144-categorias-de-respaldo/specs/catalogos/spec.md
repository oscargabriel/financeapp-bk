## MODIFIED Requirements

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
