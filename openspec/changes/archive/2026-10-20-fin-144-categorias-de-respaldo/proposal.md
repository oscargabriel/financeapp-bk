# Proposal

FIN-144, del epic FIN-11 (Asistente y Telegram).

## Why

El asistente va a registrar en «Otros gastos» u «Otros ingresos» lo que no sabe clasificar (FIN-145),
así que todo usuario tiene que tener esas dos categorías siempre. Hoy son una categoría más de la
semilla: se renombran, cambian de tipo y se borran igual que las propias, e `isSystem` no las
distingue del resto de la semilla, así que el front tampoco sabe cuáles proteger (FIN-146).

Aplica la decisión del epic del 18-10-2026: «Otros gastos» y «Otros ingresos» son categorías de
respaldo, para que todo usuario las tenga; no se borran ni se les cambia el nombre ni el tipo; el
icono y el color sí. Las demás de la semilla siguen como hoy.

## What Changes

- Toda categoría sale con un campo nuevo, `isFallback`, en `GET /api/categories`, en las respuestas de
  `POST` y `PATCH /api/categories` y en `GET /api/catalogs/categories`. Vale `true` solo en las dos de
  respaldo. Es un campo agregado: los clientes que no lo lean no cambian.
- `PATCH /api/categories/{id}` sobre una categoría de respaldo que cambia `name` o `appliesTo` responde
  409 `INVALID_STATE` en el campo que intenta cambiar, sin modificar nada. Mandar el mismo valor que
  ya tiene no es un cambio y se acepta; `icon` y `color` se modifican como hoy.
- `DELETE /api/categories/{id}` sobre una categoría de respaldo responde 409 `INVALID_STATE` en `id`,
  y la categoría sigue en el listado.
- La semilla marca las dos de respaldo y el registro (con contraseña o con Google) las copia
  marcadas. Las demás de la semilla siguen con `isFallback` en `false`.
- Un update de `docs/database/update/` agrega la marca a la semilla y a las categorías, la pone en la
  «Otros gastos» y la «Otros ingresos» vivas de cada usuario y le crea la que le falte a quien la
  borró o la renombró. Los scripts de datos (`test-data.sql`, `demo-data.sql`) copian la marca.
- `docs/api/categorias.md`, `docs/api/catalogos.md`, `docs/api/generalidades.md` (la fila de
  `INVALID_STATE`) y la colección `bruno/` reflejan el contrato nuevo.

## Capabilities

### New Capabilities

Ninguna.

### Modified Capabilities

- `categorias`: requisito nuevo de las categorías de respaldo (marca, copia en el registro, PATCH y
  DELETE rechazados), el listado y las respuestas llevan `isFallback`, y el borrado de una de la
  semilla ya no vale para todas.
- `catalogos`: el catálogo de categorías devuelve `{id, name, isFallback}`.

## Fuera de alcance

- Que el asistente use las categorías de respaldo: es FIN-145.
- Que Mis Categorías oculte borrar, renombrar o cambiar el tipo de las de respaldo: es FIN-146, del
  front.
- Proteger cualquier otra categoría de la semilla: la decisión del epic dice que siguen como hoy.
- Una categoría de respaldo de tipo `BOTH`: hay una por tipo, gasto e ingreso.

## Impact

- Base: columna `is_fallback` en `finance.default_categories` y en `finance.categories`, índice único
  parcial de una de respaldo viva por usuario y tipo, y un `CHECK` que impide borrarla. Update nuevo
  en `docs/database/update/`, que **reinicia los datos de la base local** (se recarga con
  `cargar-datos-local.sql`). En Neon la próxima promoción recrea el esquema.
- Código del `core`: `Category`, `CategoryUseCase`, `CategoryR2dbcAdapter`, `UserR2dbcAdapter`
  (copia de la semilla), `CategoryResponse`, `CatalogCategoryResponse`, y sus tests.
- Contrato: campo agregado en categorías y catálogo, y dos errores 409 nuevos. El front lo consume
  en FIN-146.
