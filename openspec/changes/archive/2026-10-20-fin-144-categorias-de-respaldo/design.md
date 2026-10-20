# Design

## Context

Las categorías de un usuario viven en `finance.categories` y nacen de copiar
`finance.default_categories` en el registro (`UserR2dbcAdapter.COPIAR_CATEGORIAS`, con `uuidv7()`), y
en los scripts de datos (`test-data.sql`, `demo-data.sql`) con la misma consulta escrita a mano.
`is_system` dice que la fila vino de la semilla y el comentario del esquema lo declara «solo
informativo». `CategoryUseCase.update` lee la categoría, le aplica el parche y la guarda;
`CategoryUseCase.delete` no la lee: cuenta las series activas y hace un `UPDATE` filtrado por
usuario, donde cero filas es 404.

## Goals / Non-Goals

**Goals:**
- Una marca en la base que FIN-145 pueda usar para encontrar la categoría de respaldo de cada tipo
  sin depender del nombre.
- Que la regla viva en el caso de uso y la base solo la respalde.

**Non-Goals:**
- Cambiar `is_system` o su significado en el contrato.
- Proteger la semilla en general o hacer configurable cuáles son de respaldo desde el API.

## Decisions

### Una columna `is_fallback`, no el nombre ni `is_system`

`is_fallback BOOLEAN NOT NULL DEFAULT FALSE` en `default_categories` y en `categories`. La semilla
marca «Otros gastos» y «Otros ingresos», y la copia del registro la lleva con el resto
(`d.is_fallback`).

- *Reconocerlas por el nombre*: descartado. Funciona mientras nadie las renombre, pero ata la regla a
  un texto en español repetido en Java, en SQL y en el asistente, y un usuario puede tener una propia
  llamada «Otros gastos» después de borrar la de la semilla.
- *Usar `is_system`*: descartado. La decisión del epic deja las demás de la semilla como están.
- *Un enum `kind` (`SYSTEM`, `FALLBACK`, `CUSTOM`)*: descartado. Cambiaría `isSystem`, que el front ya
  lee, por algo que hoy solo necesita dos valores más.

En el contrato el campo se llama `isFallback`, al lado de `isSystem`, y sale también en
`GET /api/catalogs/categories`, el que usan los selectores de movimientos: el criterio pide decidir
la marca en los dos, y es un campo más en un record que ya existe.

### Una de respaldo viva por usuario y tipo, y no se puede borrar, también en la base

- `CREATE UNIQUE INDEX ux_categories_user_fallback ON finance.categories (user_id, applies_to) WHERE is_fallback AND deleted_at IS NULL`:
  garantiza a FIN-145 que la búsqueda por usuario y tipo da una sola fila.
- `CONSTRAINT ck_categories_fallback_viva CHECK (NOT is_fallback OR deleted_at IS NULL)`: un script
  a mano no puede borrarla lógicamente. El caso de uso la rechaza antes, así que el `CHECK` nunca
  llega a ser un 500 desde el API.

Descartado: un trigger que rechace cambiar `name` o `applies_to` de una de respaldo. La regla de
«mismo valor no es cambio» ya está en el caso de uso, y repetirla en PL/pgSQL sería otra copia que
mantener sin que nada la pruebe en la suite.

### El error: 409 `INVALID_STATE`

El PATCH responde un error `INVALID_STATE` por cada campo bloqueado que cambia (`name`,
`appliesTo`), y el DELETE uno en `id`. `generalidades.md` define `INVALID_STATE` como «el recurso no
está en el estado que la acción exige»: una categoría de respaldo no admite esa acción.

- *Un código nuevo (`PROTECTED_RESOURCE`)*: descartado. El front no necesita distinguirlo, porque con
  `isFallback` no ofrece la acción (FIN-146); un código nuevo solo agregaría una fila más al enum y
  al contrato.
- *`RESOURCE_IN_USE`*: descartado. Dice que el cambio dejaría inconsistentes otros datos, y aquí no
  hay datos que lo impidan.
- *403*: descartado. El usuario es el dueño; no es un problema de permisos.

### Mismo valor no es cambio

El caso de uso compara el valor normalizado del parche (`trim`, y `toUpperCase` para `appliesTo`)
con el guardado, con `equals`. Así el front puede mandar el formulario completo con el nombre sin
tocar. Cambiar solo las mayúsculas sí es un cambio: es otro nombre visible.

Los errores de respaldo se evalúan después del 404 y antes del nombre repetido y del alcance
incompatible, y no se consulta la base para ellos: salen de la fila ya leída.

### El borrado lee la categoría antes

`delete` pasa a leer con `findActiveByIdAndUser`: vacía es 404, de respaldo es 409 `INVALID_STATE`, y
solo después cuenta series y hace el `UPDATE`. Es una consulta más en una operación poco frecuente.

Descartado: añadir `AND NOT is_fallback` al `UPDATE` y leer solo si no afecta filas. Ahorra la
lectura, pero el conteo de series va antes del `UPDATE`, así que una de respaldo usada por una serie
respondería `RESOURCE_IN_USE` en vez de `INVALID_STATE`, y la spec pone la regla de respaldo primero.

### El update reconoce las existentes por nombre

Para los usuarios que ya existen no hay otra forma que el nombre: el update marca la viva cuyo
`lower(name)` coincide con la de la semilla, y le deja el nombre y el tipo de la semilla. Al que no
tenga viva una de las dos le inserta una con `uuidv7()`, `is_system` y `is_fallback` en `TRUE`, y el
icono, el color y el `sort_order` de la semilla. Incluye a los usuarios borrados lógicamente: así
el índice y la regla valen para toda fila de `users` sin excepciones.

## Risks / Trade-offs

- [Una «Otros gastos» viva con tipo `BOTH` y movimientos de ingreso pasa a `EXPENSE` en el update]
  → Aceptado: la base local se recarga después del update y la de Neon se recrea en la próxima
  promoción. El update lo dice en su encabezado.
- [El update reinicia los datos locales del front] → Su encabezado y el PR lo destacan, como pide
  `AGENTS.md`.
- [La app nueva lee `is_fallback`, que no existe antes del update] → El encabezado dice que va
  **antes** del despliegue.

## Migration Plan

1. Local: aplicar `docs/database/update/20261020_01_categorias_de_respaldo.sql` y después
   `cargar-datos-local.sql`.
2. Neon: la próxima promoción borra y recrea el esquema con el `schema.sql` del commit (decisión
   del epic FIN-13), así que no se aplica el update ahí.
3. Rollback: revertir el commit; las columnas nuevas tienen default y la app anterior no las lee.
