# Tasks

## 1. Contrato

Sin skills de dominio: el grupo solo edita documentación.

- [x] 1.1 En `docs/api/reportes.md`, línea 435, cambiar «salen en el formato del idioma del usuario» por «salen en el `numberFormat` del usuario». La regla ya está comprobada contra `TextosDelResumen.grafica` y `GraficaDelResumen.ejeY`. Se verifica con una búsqueda de `formato del idioma` en `docs/api/reportes.md`, sin resultados.
- [x] 1.2 En `docs/api/reportes.md`, líneas 452 a 454, envolver el párrafo sin cambiar el texto: `Los formatos se leen del perfil en` / `cada petición: un PATCH /api/users/me se ve en el siguiente PDF, con el mismo token. Los nombres` / `de categorías y cuentas y las descripciones salen como están guardados, y las categorías y cuentas` / `borradas conservan el nombre.`, con la sangría de dos espacios y los backticks actuales. Se verifica con `git diff --word-diff`, que no muestra palabras cambiadas en ese párrafo.
- [x] 1.3 En `docs/api/telegram.md`, líneas 57 y 58, envolver sin cambiar el texto: `punto). Sin usuario, ... salvo en en. Las` / `tablas de abajo muestran los textos en español; los ingleses están en` / `[Textos en inglés](#textos-en-inglés).`. Se verifica con `git diff --word-diff`, que no muestra palabras cambiadas en ese párrafo.

## 2. Verificación

- [x] 2.1 `gradlew build` y `bru run . -r --env local`, con los conteos reales. Cubre el criterio «Solo cambia documentación; `gradlew build` en verde»; `git diff --stat dev` muestra solo archivos de `docs/api/` y `openspec/`.

## Workflow follow-up

- Archivar el change en la misma rama, antes de abrir el PR.
