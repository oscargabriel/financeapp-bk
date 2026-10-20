## ADDED Requirements

### Requirement: Categorías de respaldo
Cada usuario SHALL tener viva exactamente una categoría de respaldo de gasto, `Otros gastos`
(`EXPENSE`), y una de ingreso, `Otros ingresos` (`INCOME`). Toda categoría SHALL salir en
`GET /api/categories` y en las respuestas de `POST` y `PATCH /api/categories` con `isFallback`, que
SHALL ser `true` solo en esas dos. El registro, con contraseña o con Google, SHALL copiarlas marcadas.

#### Scenario: Usuario recién registrado
- **WHEN** un usuario recién registrado pide `GET /api/categories`
- **THEN** `Otros gastos` (`EXPENSE`) y `Otros ingresos` (`INCOME`) traen `isFallback` `true` e `isSystem` `true`, y todas las demás traen `isFallback` `false`

#### Scenario: Una categoría propia
- **WHEN** el usuario crea una categoría con `POST /api/categories`
- **THEN** la respuesta trae `isFallback` `false`

#### Scenario: Usuario del escenario de pruebas
- **WHEN** el usuario del escenario de pruebas pide `GET /api/categories`
- **THEN** solo `Otros gastos` y `Otros ingresos` traen `isFallback` `true`

### Requirement: Una categoría de respaldo no cambia de nombre ni de tipo
`PATCH /api/categories/{id}` sobre una categoría de respaldo que cambia `name` o `appliesTo` SHALL
responder 409 con un error `INVALID_STATE` en cada uno de esos campos que cambia, sin modificar
ningún campo del parche. Un valor igual al guardado, después de normalizarlo, no es un cambio.
`icon` y `color` SHALL modificarse como en cualquier categoría.

#### Scenario: Renombrar Otros gastos
- **WHEN** el usuario envía `{"name": "Varios"}` sobre su `Otros gastos`
- **THEN** la respuesta es 409 con un error `INVALID_STATE` en el campo `name`, y `Otros gastos` conserva su nombre en `GET /api/categories`

#### Scenario: Cambiar solo las mayúsculas
- **WHEN** el usuario envía `{"name": "OTROS GASTOS"}` sobre su `Otros gastos`
- **THEN** la respuesta es 409 con un error `INVALID_STATE` en el campo `name`

#### Scenario: Cambiar el tipo junto con el color
- **WHEN** el usuario envía `{"appliesTo": "BOTH", "color": "#000000"}` sobre su `Otros ingresos`
- **THEN** la respuesta es 409 con un error `INVALID_STATE` en el campo `appliesTo`, y la categoría conserva su tipo y su color

#### Scenario: Nombre y tipo a la vez
- **WHEN** el usuario envía `{"name": "Varios", "appliesTo": "INCOME"}` sobre su `Otros gastos`
- **THEN** la respuesta es 409 con un error `INVALID_STATE` en `name` y otro en `appliesTo`

#### Scenario: Mismo nombre y mismo tipo
- **WHEN** el usuario envía `{"name": " Otros gastos ", "appliesTo": "expense", "icon": "receipt"}` sobre su `Otros gastos`
- **THEN** la respuesta es 200 con `icon` `receipt`, el mismo `name` y `appliesTo`, e `isFallback` `true`

#### Scenario: Icono y color
- **WHEN** el usuario envía `{"icon": "circle-help", "color": "#607d8b"}` sobre su `Otros ingresos`
- **THEN** la respuesta es 200 con `icon` `circle-help`, `color` `#607D8B` e `isFallback` `true`

#### Scenario: Categoría de respaldo de otro usuario
- **WHEN** un usuario modifica el nombre de la `Otros gastos` de otro usuario
- **THEN** la respuesta es 404 con un error `NOT_FOUND` en el campo `id`, como cualquier categoría ajena

### Requirement: Una categoría de respaldo no se borra
`DELETE /api/categories/{id}` sobre una categoría de respaldo del usuario SHALL responder 409 con un
error `INVALID_STATE` en el campo `id`, y la categoría SHALL seguir en `GET /api/categories`. La
regla SHALL aplicarse antes que la de las series activas.

#### Scenario: Borrar Otros gastos
- **WHEN** el usuario envía `DELETE /api/categories/{id}` sobre su `Otros gastos`
- **THEN** la respuesta es 409 con un error `INVALID_STATE` en el campo `id`, y `Otros gastos` sigue en `GET /api/categories`

#### Scenario: Borrar Otros ingresos
- **WHEN** el usuario envía `DELETE /api/categories/{id}` sobre su `Otros ingresos`
- **THEN** la respuesta es 409 con un error `INVALID_STATE` en el campo `id`

#### Scenario: Categoría de respaldo de otro usuario
- **WHEN** un usuario borra la `Otros ingresos` de otro usuario
- **THEN** la respuesta es 404 con un error `NOT_FOUND` en el campo `id`

### Requirement: Los usuarios existentes reciben sus categorías de respaldo
El update del cambio SHALL marcar como de respaldo la `Otros gastos` y la `Otros ingresos` vivas de
cada usuario existente, comparando el nombre sin distinguir mayúsculas y dejándoles el nombre y el
tipo de la semilla. Al usuario que no tenga viva alguna de las dos, porque la borró o la renombró,
SHALL crearle la que falta con el icono, el color y el orden de la semilla.

#### Scenario: Usuario con las dos
- **WHEN** se aplica el update sobre un usuario que conserva `Otros gastos` y `Otros ingresos`
- **THEN** las dos quedan con `isFallback` `true`, con el mismo `id` y sin cambiar su icono ni su color

#### Scenario: Usuario que la borró
- **WHEN** se aplica el update sobre un usuario que borró su `Otros gastos`
- **THEN** el usuario tiene una `Otros gastos` viva nueva con `isFallback` `true`, y la borrada sigue borrada con sus movimientos

#### Scenario: Usuario que la renombró
- **WHEN** se aplica el update sobre un usuario que renombró `Otros ingresos` a `Extras`
- **THEN** `Extras` sigue igual con `isFallback` `false`, y el usuario tiene una `Otros ingresos` nueva con `isFallback` `true`

## MODIFIED Requirements

### Requirement: Alta de una categoría
`POST /api/categories` SHALL crear una categoría del usuario del token con `name`, `appliesTo`,
`icon` y `color` obligatorios, y responder 201 con
`{id, name, appliesTo, icon, color, isSystem, isFallback}`, el mismo contrato de
`GET /api/categories`. El `id` SHALL ser un UUID v7, e `isSystem` e `isFallback` SHALL ser `false`.

#### Scenario: Alta completa
- **WHEN** el usuario envía `{"name": "  Plantas  ", "appliesTo": "expense", "icon": "sprout", "color": "#7cb342"}`
- **THEN** la respuesta es 201 con un `id` UUID v7, `name` `Plantas`, `appliesTo` `EXPENSE`, `icon` `sprout`, `color` `#7CB342`, `isSystem` `false` e `isFallback` `false`

#### Scenario: Icono con espacios en el borde
- **WHEN** el usuario envía `{"name": "Bonos", "appliesTo": "INCOME", "icon": " gift ", "color": "#ad1457"}`
- **THEN** la respuesta es 201 con `icon` `gift` y `color` `#AD1457`

#### Scenario: Sin icono ni color
- **WHEN** el usuario envía `{"name": "Sin adornos", "appliesTo": "INCOME"}`
- **THEN** la respuesta es 400 con un error `VALIDATION_ERROR` en `icon` y otro en `color`, y no se crea nada

#### Scenario: Aparece en el listado
- **WHEN** después del alta el mismo usuario pide `GET /api/categories`
- **THEN** la categoría nueva aparece con los mismos datos de la respuesta del alta

### Requirement: Modificación parcial de una categoría
`PATCH /api/categories/{id}` SHALL aceptar cualquier subconjunto de `name`, `appliesTo`, `icon` y
`color`, normalizados como en el alta. Un campo ausente o en `null` SHALL conservar su valor. La
respuesta SHALL ser 200 con `{id, name, appliesTo, icon, color, isSystem, isFallback}` tal como
quedó. Una categoría de respaldo solo admite cambiar `icon` y `color`.

#### Scenario: Cambiar nombre, icono y color
- **WHEN** el usuario envía `PATCH /api/categories/{id}` sobre su categoría `Plantas` con `{"name": " Huerta ", "icon": "leaf", "color": "#558b2f"}`
- **THEN** la respuesta es 200 con `name` `Huerta`, `icon` `leaf`, `color` `#558B2F` y el mismo `id` y `appliesTo`

#### Scenario: Campo en null
- **WHEN** el parche trae `{"color": "#33691E", "icon": null}` sobre una categoría con icono
- **THEN** la respuesta es 200, el color cambia y el icono sigue siendo el mismo

#### Scenario: Una categoría de la semilla
- **WHEN** el usuario modifica el color de su `Mercado`, copiada de la semilla
- **THEN** la respuesta es 200 con el color nuevo, `isSystem` en `true` e `isFallback` en `false`

#### Scenario: El listado refleja el cambio
- **WHEN** después de modificar una categoría el usuario pide `GET /api/categories`
- **THEN** la categoría aparece con los datos de la respuesta del PATCH y en la misma posición que tenía

### Requirement: Borrado lógico de una categoría
`DELETE /api/categories/{id}` SHALL borrar lógicamente la categoría del usuario del token y
responder 204 sin cuerpo. La categoría SHALL dejar de aparecer en `GET /api/categories`. Se SHALL
poder borrar una categoría con movimientos y una copiada de la semilla, salvo las de respaldo.

#### Scenario: Categoría con movimientos
- **WHEN** el usuario borra su categoría `Huerta`, que tiene un gasto
- **THEN** la respuesta es 204 sin cuerpo, y `Huerta` ya no aparece en `GET /api/categories`

#### Scenario: Categoría de la semilla
- **WHEN** el usuario borra su `Mercado`, copiada de la semilla
- **THEN** la respuesta es 204, y `Mercado` ya no aparece en `GET /api/categories`
