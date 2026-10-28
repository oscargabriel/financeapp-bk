## Origen

FIN-191, del epic FIN-187 (Idioma: español e inglés).

## Why

Con FIN-188 el usuario guarda su idioma y con FIN-189 los errores salen en él, pero los catálogos
siguen respondiendo solo en español: un usuario en inglés arma sus formularios con «Tarjeta de
crédito» y «Peso colombiano». El front (FIN-193) necesita las etiquetas en el idioma del usuario.

Decisiones del epic que aplica:

- El idioma se guarda en el usuario (`es`/`en`); sin sesión, `Accept-Language` con `es` por
  defecto (26-10-2026). Los catálogos exigen Bearer, así que en la práctica manda el guardado.
- El back traduce los textos que expone; el front los muestra tal cual (26-10-2026, por analogía
  con la `description` de los errores).

## What Changes

- `GET /api/catalogs/account-types` y `transaction-types` devuelven `description` en el idioma de
  la petición, con la regla de FIN-189. En `es`, los valores de hoy; en `en`, los del contrato de la
  tarea.
- `GET /api/catalogs/currencies` devuelve `name` en el idioma de la petición: en `en`, el nombre en
  inglés de las nueve monedas de la semilla; una moneda sin traducción sale con su `name` guardado.
  En `es`, el `name` guardado, como hoy.
- Los textos en inglés van en el código del back, no en una columna nueva de `currencies`: los
  tipos no tienen tabla y así los tres catálogos quedan iguales (contrato de la tarea). Sin cambio
  de esquema.
- `docs/api/catalogos.md` documenta el idioma; `bruno/catalogs/` prueba los tres catálogos con un
  usuario en inglés.

El change aplica el `## Contrato` de FIN-191 sin cambios.

## Capabilities

### New Capabilities

### Modified Capabilities
- `catalogos`: los catálogos de tipos de cuenta, tipos de movimiento y monedas responden en el
  idioma de la petición.

## Fuera de alcance

- `GET /api/catalogs/categories`: las categorías son datos del usuario y no se traducen (decisión
  del epic).
- El asistente y el bot de Telegram siguen en español (fuera de alcance del epic).
- Una columna de traducción en `finance.currencies` o una tabla de textos por idioma.
- Las pantallas del front (FIN-193).

## Impact

- Código: `CatalogController`, `CatalogItemResponse`, `CurrencyResponse` (capa web del core).
- API: cambia el texto de `description` y `name` para usuarios en `en`; las claves y los `code` no
  cambian. Para usuarios en `es` la respuesta es idéntica.
- Tests: `CatalogControllerTest`; Bruno: `bruno/catalogs/`.
- Docs: `docs/api/catalogos.md`.
