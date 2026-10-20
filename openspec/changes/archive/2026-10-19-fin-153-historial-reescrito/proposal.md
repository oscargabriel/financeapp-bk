# Proposal

Origen: FIN-153, del epic FIN-151 (*Repos públicos como portafolio*).

## Why

El repo se va a publicar como portafolio. Su historial, en todas las ramas y revisiones, tiene
commits firmados con dos correos que el epic retira, y archivos en `docs/`, `openspec/` y `.claude/`
con identificadores que permiten rastrear al autor, a su empleador o a terceros: rutas locales, el
sitio de Jira, el usuario del bot, URLs de Notion, nombres de empresas y clientes, y un nombre real
en los datos de prueba. Un commit nuevo solo limpia la última revisión. Hay que reescribir el
historial completo antes de crear el repo público.

## What Changes

- El change no cambia el código ni el comportamiento del sistema: lleva `skip_specs: true`. Lo que
  cambia es el historial que se publica.
- Se reescribe un clon nuevo, hecho fuera del repo de trabajo, que solo tiene `main` y `dev`. Las
  ramas `feature/*`, los tags y el remoto no pasan al clon. El repo de trabajo y el remoto actual no
  se tocan.
- Todos los commits quedan con un solo autor, el nombre y el correo `noreply` que define el epic.
- Los identificadores de la lista del epic se reemplazan en el contenido de todos los archivos y en
  los mensajes de todos los commits, incluida la última revisión.
- La lista de reemplazos, el mailmap y los patrones de verificación se guardan fuera del repo, en un
  directorio del usuario. Este change describe el procedimiento en términos genéricos y no repite
  ningún valor de la lista.
- La verificación corre sobre el clon reescrito: cero coincidencias de los patrones, `gitleaks` sin
  hallazgos, y `gradlew build` y `bru run` en verde sobre `main`.
- Un comentario del issue le deja al usuario los pasos que siguen: el repo nuevo, el trigger de
  Cloud Build, el clon nuevo de trabajo y la protección del correo.

Decisiones del epic que aplica, todas del 18-10-2026:

- Repo nuevo con el historial reescrito y solo `main` y `dev`. El actual se renombra, se archiva y
  queda privado.
- `git filter-repo` sobre un clon aparte, con un solo autor.
- La lista de reemplazos de contenido y de mensajes, que vive solo en el epic.
- Se mantienen el nombre del autor en `LICENSE` y en los commits, y el paquete `com.oscargabriel`.
- La URL de Cloud Run se cambia por `<servicio>.run.app` en la documentación.
- La configuración de agentes llega limpia desde la raíz antes del corte, sin tarea propia.

## Capabilities

### New Capabilities

Ninguna.

### Modified Capabilities

Ninguna: `skip_specs: true`.

## Fuera de alcance

- Crear el repo público, subirle las ramas, archivar el actual y reconectar Cloud Build. Son pasos
  del usuario, en su cuenta de GitHub y de Google Cloud, y quedan escritos en el comentario de
  notas.
- Limpiar la configuración de agentes (`.claude/`, `AGENTS.md`) en el repo de trabajo. Lo hace la
  raíz `1-finanzas` antes del corte. La reescritura cubre igual lo que quede en las revisiones.
- Escanear secretos con gitleaks en Cloud Build (fuera de alcance del epic).
- El análisis de mejoras de la configuración de agentes (fuera de alcance del epic).
- El historial del front: es FIN-154.

## Impact

- Código, API, base de datos y despliegue: sin cambios en el repo de trabajo.
- El clon reescrito cambia `docs/database/test-data.sql` (el nombre del usuario de prueba), pero
  ningún request de `bruno/` comprueba ese nombre.
- Los hashes de todos los commits cambian en el repo nuevo. Los PRs, las ramas y los enlaces a
  commits del repo actual solo siguen existiendo en el repo archivado.
- Lo que haya sin commit en el clon de trabajo actual no pasa al repo nuevo.
