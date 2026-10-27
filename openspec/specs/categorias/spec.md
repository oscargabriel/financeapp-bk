# categorias Specification

## Purpose
Las categorías propias de cada usuario: las que le copió el registro y las que crea él mismo para
clasificar sus gastos e ingresos.

## Requirements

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

### Requirement: La categoría nueva va al final de la lista
La categoría creada SHALL quedar después de todas las categorías vivas que el usuario ya tenía en
el orden de `GET /api/categories`.

#### Scenario: Después de la semilla
- **WHEN** un usuario recién registrado crea una categoría y pide `GET /api/categories`
- **THEN** la categoría nueva es el último elemento de la lista

#### Scenario: Dos altas seguidas
- **WHEN** el usuario crea `Plantas` y luego `Bonos`
- **THEN** en `GET /api/categories` `Bonos` aparece después de `Plantas`, y las dos después de las que ya tenía

### Requirement: Formato del cuerpo del alta
Cada error de formato SHALL responder 400 con un error `VALIDATION_ERROR` sobre su campo, todos en
la misma respuesta, y MUST NOT crear la categoría.

#### Scenario: Nombre ausente o en blanco
- **WHEN** el cuerpo no trae `name`, o lo trae como `"   "`
- **THEN** la respuesta es 400 con un error `VALIDATION_ERROR` en el campo `name`

#### Scenario: Nombre demasiado largo
- **WHEN** `name` tiene 61 caracteres
- **THEN** la respuesta es 400 con un error `VALIDATION_ERROR` en el campo `name`

#### Scenario: appliesTo ausente
- **WHEN** el cuerpo no trae `appliesTo`
- **THEN** la respuesta es 400 con un error `VALIDATION_ERROR` en el campo `appliesTo`

#### Scenario: appliesTo fuera de los tres valores
- **WHEN** el cuerpo trae `"appliesTo": "GASTO"`
- **THEN** la respuesta es 400 con un error `VALIDATION_ERROR` en el campo `appliesTo`

#### Scenario: Icono o color en blanco
- **WHEN** el cuerpo trae `"icon": " "` y `"color": ""`
- **THEN** la respuesta es 400 con un error `VALIDATION_ERROR` en `icon` y otro en `color`

#### Scenario: Icono demasiado largo
- **WHEN** `icon` tiene 41 caracteres
- **THEN** la respuesta es 400 con un error `VALIDATION_ERROR` en el campo `icon`

#### Scenario: Color mal formado
- **WHEN** el cuerpo trae `"color": "rojo"` o `"color": "#12345"`
- **THEN** la respuesta es 400 con un error `VALIDATION_ERROR` en el campo `color`

#### Scenario: Varios errores a la vez
- **WHEN** el cuerpo es `{"appliesTo": "GASTO", "color": "rojo"}`
- **THEN** la respuesta es 400 con un error en `name`, otro en `appliesTo`, otro en `icon` y otro en `color`

#### Scenario: Cuerpo que no es JSON
- **WHEN** el cuerpo es `{name:`
- **THEN** la respuesta es 400 con un error `JSON_PARSING_ERROR`

### Requirement: Nombre único entre las categorías vivas
El nombre SHALL ser único entre las categorías no borradas del usuario, sin distinguir mayúsculas
y después de recortar los espacios del borde. Un nombre repetido SHALL responder 409 con un error
`DUPLICATE_RESOURCE` en el campo `name`. Un nombre que solo usan categorías borradas del usuario,
o categorías de otro usuario, SHALL poder crearse.

#### Scenario: Repite una categoría propia
- **WHEN** el usuario ya tiene `Plantas` y envía `{"name": " PLANTAS ", "appliesTo": "BOTH"}`
- **THEN** la respuesta es 409 con un error `DUPLICATE_RESOURCE` en el campo `name`, y no se crea nada

#### Scenario: Repite una categoría de la semilla
- **WHEN** el usuario envía `{"name": "mercado", "appliesTo": "EXPENSE"}` y tiene viva la `Mercado` de la semilla
- **THEN** la respuesta es 409 con un error `DUPLICATE_RESOURCE` en el campo `name`

#### Scenario: El nombre lo usa una categoría borrada
- **WHEN** el usuario borra su categoría `Huerta` y después crea otra con `{"name": "huerta", "appliesTo": "EXPENSE", "icon": "leaf", "color": "#558B2F"}`
- **THEN** la respuesta es 201 con un `id` distinto del de la borrada, y la categoría nueva aparece en `GET /api/categories`

#### Scenario: El nombre lo usa otro usuario
- **WHEN** un usuario recién registrado crea `Gimnasio`, que es una categoría propia del usuario del escenario de pruebas
- **THEN** la respuesta es 201

### Requirement: Alta autenticada con JWT
`POST /api/categories` SHALL exigir un Bearer válido. Sin credencial o con la credencial Basic
compartida SHALL responder 401 con un error `UNAUTHENTICATED` en el campo `authorization` y la
cabecera `WWW-Authenticate: Bearer`, sin crear nada.

#### Scenario: Sin credencial
- **WHEN** se envía `POST /api/categories` sin `Authorization`
- **THEN** la respuesta es 401 con `UNAUTHENTICATED` en `authorization` y `WWW-Authenticate: Bearer`

#### Scenario: Con el Basic compartido
- **WHEN** se envía `POST /api/categories` con la credencial Basic de `/auth/*` y `/status`
- **THEN** la respuesta es 401 con `UNAUTHENTICATED` en `authorization` y `WWW-Authenticate: Bearer`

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

### Requirement: Formato del parche de una categoría
Cada campo enviado SHALL cumplir las reglas de formato del alta y MUST NOT ir en blanco: el parche
no vacía ningún campo. Un parche sin ningún campo modificable SHALL responder 400 con un error
`VALIDATION_ERROR` en el campo `body`. Ningún error de formato SHALL modificar la categoría.

#### Scenario: Parche vacío
- **WHEN** el cuerpo es `{}` o solo trae campos en `null`
- **THEN** la respuesta es 400 con un error `VALIDATION_ERROR` en el campo `body`

#### Scenario: Icono o color en blanco
- **WHEN** el parche trae `{"icon": ""}` o `{"color": "  "}`
- **THEN** la respuesta es 400 con un error `VALIDATION_ERROR` en ese campo, y la categoría conserva el valor que tenía

#### Scenario: Nombre en blanco o demasiado largo
- **WHEN** el parche trae `"name": "   "` o un nombre de 61 caracteres
- **THEN** la respuesta es 400 con un error `VALIDATION_ERROR` en el campo `name`

#### Scenario: appliesTo fuera de los tres valores
- **WHEN** el parche trae `{"appliesTo": "GASTO"}`
- **THEN** la respuesta es 400 con un error `VALIDATION_ERROR` en el campo `appliesTo`

#### Scenario: Color mal formado o icono demasiado largo
- **WHEN** el parche trae `"color": "rojo"` o un `icon` de 41 caracteres
- **THEN** la respuesta es 400 con un error `VALIDATION_ERROR` en ese campo

#### Scenario: Varios errores a la vez
- **WHEN** el parche trae `{"name": " ", "appliesTo": "GASTO", "icon": "", "color": "rojo"}`
- **THEN** la respuesta es 400 con un error en `name`, otro en `appliesTo`, otro en `icon` y otro en `color`

### Requirement: Categoría a modificar
El `{id}` SHALL ser un UUID; si no lo es, la respuesta SHALL ser 400 con un error
`VALIDATION_ERROR` en el campo `id`. Una categoría que no existe, que está borrada o que es de otro
usuario SHALL responder 404 con un error `NOT_FOUND` en el campo `id`, sin distinguir entre los
tres casos y sin modificar nada.

#### Scenario: Id mal formado
- **WHEN** el usuario envía `PATCH /api/categories/abc`
- **THEN** la respuesta es 400 con un error `VALIDATION_ERROR` en el campo `id`

#### Scenario: Categoría inexistente
- **WHEN** el `{id}` es un UUID que no corresponde a ninguna categoría
- **THEN** la respuesta es 404 con un error `NOT_FOUND` en el campo `id`

#### Scenario: Categoría borrada
- **WHEN** el usuario del escenario de pruebas modifica su categoría borrada `Cigarrillos`
- **THEN** la respuesta es 404 con un error `NOT_FOUND` en el campo `id`

#### Scenario: Categoría de otro usuario
- **WHEN** un usuario recién registrado modifica una categoría del usuario del escenario de pruebas
- **THEN** la respuesta es 404 con un error `NOT_FOUND` en el campo `id`, y la categoría ajena no cambia

### Requirement: Nombre único al modificar
El nombre nuevo SHALL ser único entre las otras categorías no borradas del usuario, sin distinguir
mayúsculas. Un nombre repetido SHALL responder 409 con un error `DUPLICATE_RESOURCE` en el campo
`name` sin modificar nada. Cambiar solo las mayúsculas del nombre de la propia categoría SHALL
permitirse.

#### Scenario: Repite otra categoría viva
- **WHEN** el usuario tiene `Huerta` y `Bonos` y renombra `Huerta` a `BONOS`
- **THEN** la respuesta es 409 con un error `DUPLICATE_RESOURCE` en el campo `name`, y `Huerta` conserva su nombre

#### Scenario: Cambia solo las mayúsculas del propio nombre
- **WHEN** el usuario renombra `Huerta` a `HUERTA`
- **THEN** la respuesta es 200 con `name` `HUERTA`

### Requirement: Alcance compatible con los movimientos de la categoría
Cambiar `appliesTo` a `EXPENSE` cuando la categoría tiene movimientos de ingreso, o a `INCOME`
cuando tiene movimientos de gasto, SHALL responder 409 con un error `RESOURCE_IN_USE` en el campo
`appliesTo`, sin modificar ningún campo del parche. Cambiar a `BOTH` SHALL permitirse siempre.

#### Scenario: Gasto registrado y cambio a ingreso
- **WHEN** la categoría `Huerta` (`EXPENSE`) tiene un gasto y el parche trae `{"appliesTo": "INCOME", "color": "#000000"}`
- **THEN** la respuesta es 409 con un error `RESOURCE_IN_USE` en el campo `appliesTo`, y la categoría conserva su alcance y su color

#### Scenario: Ampliar a ambos tipos
- **WHEN** la misma categoría con un gasto recibe `{"appliesTo": "BOTH"}`
- **THEN** la respuesta es 200 con `appliesTo` `BOTH`

#### Scenario: Sin movimientos
- **WHEN** una categoría `EXPENSE` sin movimientos recibe `{"appliesTo": "INCOME"}`
- **THEN** la respuesta es 200 con `appliesTo` `INCOME`

### Requirement: Modificación autenticada con JWT
`PATCH /api/categories/{id}` SHALL exigir un Bearer válido. Sin credencial o con la credencial
Basic compartida SHALL responder 401 con un error `UNAUTHENTICATED` en el campo `authorization` y la
cabecera `WWW-Authenticate: Bearer`, sin modificar nada.

#### Scenario: Sin credencial
- **WHEN** se envía `PATCH /api/categories/{id}` sin `Authorization`
- **THEN** la respuesta es 401 con `UNAUTHENTICATED` en `authorization` y `WWW-Authenticate: Bearer`

#### Scenario: Con el Basic compartido
- **WHEN** se envía `PATCH /api/categories/{id}` con la credencial Basic de `/auth/*` y `/status`
- **THEN** la respuesta es 401 con `UNAUTHENTICATED` en `authorization` y `WWW-Authenticate: Bearer`

### Requirement: Toda categoría tiene icono y color
Toda categoría del usuario SHALL tener `icon` y `color`: `GET /api/categories` MUST NOT devolver
ninguno de los dos en `null`. Las categorías que existían sin ellos SHALL quedar con el icono
`ellipsis` y el color `#757575`.

#### Scenario: Listado del escenario
- **WHEN** el usuario del escenario de pruebas pide `GET /api/categories`
- **THEN** ninguna categoría trae `icon` ni `color` en `null`, incluida `Ajustes`

#### Scenario: Categoría vieja sin icono ni color
- **WHEN** se aplica el update del cambio sobre una base con una categoría sin icono ni color
- **THEN** la categoría queda con `icon` `ellipsis` y `color` `#757575`, y las que ya tenían valor no cambian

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

### Requirement: Categoría a borrar
El `{id}` SHALL ser un UUID; si no lo es, la respuesta SHALL ser 400 con un error
`VALIDATION_ERROR` en el campo `id`. Una categoría que no existe, que ya está borrada o que es de
otro usuario SHALL responder 404 con un error `NOT_FOUND` en el campo `id`, sin distinguir entre
los tres casos y sin borrar nada.

#### Scenario: Id mal formado
- **WHEN** el usuario envía `DELETE /api/categories/abc`
- **THEN** la respuesta es 400 con un error `VALIDATION_ERROR` en el campo `id`

#### Scenario: Categoría inexistente
- **WHEN** el `{id}` es un UUID que no corresponde a ninguna categoría
- **THEN** la respuesta es 404 con un error `NOT_FOUND` en el campo `id`

#### Scenario: Categoría ya borrada
- **WHEN** el usuario borra otra vez su categoría `Huerta`
- **THEN** la respuesta es 404 con un error `NOT_FOUND` en el campo `id`

#### Scenario: Categoría de otro usuario
- **WHEN** un usuario recién registrado borra una categoría del usuario del escenario de pruebas
- **THEN** la respuesta es 404 con un error `NOT_FOUND` en el campo `id`, y la categoría ajena sigue en el listado de su dueño

### Requirement: Movimientos de una categoría borrada
Los movimientos de una categoría borrada SHALL conservar su categoría, y un PATCH que no cambie su
categoría ni su tipo SHALL aceptarse. Una categoría borrada MUST NOT asignarse a un movimiento: el
alta o el PATCH que la elijan SHALL responder 400 con un error `VALIDATION_ERROR` en el campo de la
categoría, como con una categoría que no existe.

#### Scenario: Modificar el monto de un gasto de la categoría borrada
- **WHEN** después de borrar `Huerta` el usuario cambia solo el `amount` de su gasto
- **THEN** la respuesta es 200 y el gasto conserva el `categoryId` de `Huerta`

#### Scenario: Alta con la categoría borrada
- **WHEN** el usuario envía un gasto con el `categoryId` de `Huerta` ya borrada
- **THEN** la respuesta es 400 con un error `VALIDATION_ERROR` en el campo `[0].categoryId`, y no se crea nada

### Requirement: Borrado autenticado con JWT
`DELETE /api/categories/{id}` SHALL exigir un Bearer válido. Sin credencial o con la credencial
Basic compartida SHALL responder 401 con un error `UNAUTHENTICATED` en el campo `authorization` y la
cabecera `WWW-Authenticate: Bearer`, sin borrar nada.

#### Scenario: Sin credencial
- **WHEN** se envía `DELETE /api/categories/{id}` sin `Authorization`
- **THEN** la respuesta es 401 con `UNAUTHENTICATED` en `authorization` y `WWW-Authenticate: Bearer`

#### Scenario: Con el Basic compartido
- **WHEN** se envía `DELETE /api/categories/{id}` con la credencial Basic de `/auth/*` y `/status`
- **THEN** la respuesta es 401 con `UNAUTHENTICATED` en `authorization` y `WWW-Authenticate: Bearer`

### Requirement: Solo se borra una categoría sin series activas
Una categoría del usuario con series activas —no canceladas y con ocurrencias por venir, como en
`GET /api/recurrences`— MUST NOT borrarse. La respuesta SHALL ser 409 con un error `RESOURCE_IN_USE`
en el campo `id` cuya `description` dice cuántas series la usan, y nada SHALL cambiar. Al cancelar
esas series o cambiarles la categoría, SHALL poder borrarse.

#### Scenario: Categoría de una serie sin fin
- **WHEN** el usuario borra su categoría `Club`, que usa una serie sin fin activa
- **THEN** la respuesta es 409 con un error `RESOURCE_IN_USE` en el campo `id` que dice que la usa 1 serie activa, y `Club` sigue en `GET /api/categories`

#### Scenario: Borrar tras cancelar la serie
- **WHEN** el usuario cancela con `DELETE /api/recurrences/{id}` la serie que usa `Club` y después borra la categoría
- **THEN** la respuesta es 204

#### Scenario: Una serie terminada no impide el borrado
- **WHEN** la única serie que usa la categoría es una con fin cuyas ocurrencias ya pasaron todas, y el usuario la borra
- **THEN** la respuesta es 204

#### Scenario: Categoría de otro usuario con series
- **WHEN** un usuario recién registrado borra una categoría de otro usuario que usa una serie activa
- **THEN** la respuesta es 404 con un error `NOT_FOUND` en el campo `id`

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
