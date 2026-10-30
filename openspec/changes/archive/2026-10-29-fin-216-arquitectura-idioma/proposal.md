# Proposal

Origen: FIN-216, del epic FIN-187 (Idioma: español e inglés).

## Why

`docs/arquitectura.md` no menciona el idioma. El back traduce por dos vías que no se parecen: claves
en `messages*.properties` resueltas en el borde con `TextoDeErrorPort` (errores, asistente y bot) y
`switch` sin `default` en los DTOs de los catálogos de tipos y monedas. Cada vía tiene su guardia
—`TextosDeErrorTest` para las claves, el compilador para los `switch`— y hay sitios que ninguna de
las dos cubre: un tercer idioma los tocaría todos con costes distintos, y eso no está escrito.

Documenta lo que dejaron FIN-188, FIN-189, FIN-191, FIN-200 y FIN-201, que aplican las decisiones
del epic:

- 26-10-2026: el idioma se guarda en el usuario (`es`/`en`); sin sesión el API usa
  `Accept-Language`, con `es` por defecto.
- 26-10-2026: el back traduce la `description` de los errores.
- 26-10-2026: las categorías son datos del usuario y cambiar de idioma no las traduce, salvo las dos
  de respaldo, que el back renombra; si el nombre nuevo choca con otra categoría viva, la de
  respaldo conserva el suyo.
- 28-10-2026: el asistente responde en el idioma guardado del usuario, y los textos fijos del bot
  siguen el idioma del usuario vinculado o, sin vincular, el `language_code` de Telegram.
- 28-10-2026: los datos no se traducen (descripciones, nombres de cuentas y categorías).
- 28-10-2026: los montos del `message` del asistente siguen `es-CO` / `en-US`.

## What Changes

- `docs/arquitectura.md` gana una sección `## Idioma`, entre `## Seguridad` y `## Configuración`,
  que explica:
  - De dónde sale el idioma de la petición: el guardado del usuario en la cadena JWT, si no
    `Accept-Language`, si no `es`; y que el asistente y el bot no usan ese resolver.
  - Las dos vías de traducción, con sus clases, y la guardia de cada una.
  - Por qué los catálogos usan `switch` (design de FIN-191).
  - Que los datos del usuario no se traducen, salvo el renombre de las dos categorías de respaldo.
  - Qué toca agregar un idioma, separando lo que el compilador o la suite señalan de lo que cae en
    español sin avisar.
- `AGENTS.md` enlaza la sección desde la regla de los textos de error, para que no quede huérfana.

No cambia código, ni el contrato, ni `bruno/`: `skip_specs: true`.

## Capabilities

### New Capabilities

Ninguna.

### Modified Capabilities

Ninguna: es documentación de lo que ya existe.

## Impact

- `docs/arquitectura.md`
- `AGENTS.md` (una línea)

## Fuera de alcance

- Renombrar `TextoDeErrorPort` y `TextoDeErrorMessageSourceAdapter`: es FIN-218, que esta tarea
  bloquea. La sección los nombra como se llaman hoy y FIN-218 la actualiza.
- Agregar un tercer idioma o cerrar los huecos que la sección lista: solo se documentan.
- El contrato que ve el cliente (`docs/api/generalidades.md`, *El idioma de `description`*): ya está
  escrito; la sección lo enlaza.
- La capa de idioma del front: es FIN-214.
