# Tasks

Ningún archivo de este change ni ningún commit de la rama lleva un valor de la lista de reemplazos.
La lista se lee del epic FIN-151 (`getJiraIssue`, `## Decisiones`) y se escribe solo en el
directorio de entrada, fuera del repo (design.md, *Archivos de entrada fuera del repo*).

El corte (design.md, *Ensayo y corte*) no es una tarea de este archivo. Se hace al entregar, después
de mergear el PR en `dev`, y su resultado va en el comentario de evidencia.

Ningún grupo nombra skills de dominio: no se toca código, ni la seguridad, ni `bruno/`.

## 1. Precondiciones del corte

- [x] 1.1 Confirmar con el usuario que la limpieza de la configuración de agentes de la raíz está
  en `origin/dev`. Hoy está sin commit en el árbol de trabajo: los `M` de `.claude/`, las dos
  bajas de `docs/superpowers/specs/` y `.claude/agents/`. No se commitea desde esta rama.
  Verificación: `git status --short` sin esos archivos, y `git log origin/dev` con su commit.
  Resultado: entró en `dev` con el PR #131. El usuario pidió que el último cambio que llegó
  después desde la raíz, en `.claude/skills/tareas-jira/SKILL.md`, vaya en el PR de este change.
- [x] 1.2 Comprobar que no queda trabajo sin integrar:
  - `git fetch --prune` y `git branch -r --no-merged origin/dev`, que solo puede listar `origin/main`.
  - `git log origin/dev..origin/main --no-merges`, que tiene que salir vacío.
  - `jira.ps1 buscar 'project = FIN AND component = Backend AND status = "En curso"'`, que solo
    puede devolver FIN-153.
- [x] 1.3 Comprobar que `git-filter-repo` y `gitleaks` estén instalados (`Get-Command`). Si falta
  alguno, proponer al usuario cómo instalarlo (`pip install git-filter-repo`,
  `winget install gitleaks`) y esperar su OK.

## 2. Archivos de entrada, fuera del repo

Van en un directorio del home del usuario. Cada archivo se crea con un solo Write.

- [x] 2.1 `mailmap`: los dos correos que el epic retira, y el nombre completo, llevados al nombre y
  al correo `noreply` del epic. Verificación: tarea 3.1, una sola identidad.
- [x] 2.2 `reemplazos.txt`, con los reemplazos de `## Decisiones` del epic en el formato de
  `--replace-text`, y con las reglas de design.md:
  - Las variantes de separador de cada ruta.
  - Las entradas largas antes que las cortas que las contienen.
  - `regex:` con límites de palabra para el término que también es prefijo de la constante
    `ALEATORIO` de `UuidV7`.
  - La ruta que lleva una palabra común, solo como ruta completa.

  Verificación: tareas 3.1 y 3.3.
- [x] 2.3 `patrones.txt`: raíces cortas de cada identificador, para la búsqueda. No incluye
  palabras comunes del proyecto como `notion`, que aparece en nombres de archivo legítimos. El
  término que es prefijo de `ALEATORIO` lleva límites de palabra también aquí.
  Verificación: corrido sobre el repo de trabajo, tiene que encontrar coincidencias. Es el control
  de que los patrones sí detectan algo.
- [x] 2.4 `reescribir.ps1 -Destino <dir>`:
  - Arma el clon como dice design.md: `clone --single-branch -b main`, `fetch origin dev:dev`,
    `remote remove origin` y `filter-repo --force --mailmap --replace-text --replace-message`.
  - Verifica, y sale con código distinto de 0 ante cualquier hallazgo:
    - `for-each-ref`: solo `main` y `dev`.
    - Identidades de autor: una sola.
    - Las cuatro búsquedas de `patrones.txt`: `log -p --all`, `log --format=%B --all`, todos los
      blobs y los nombres de archivo.
    - `gitleaks` sobre todo el historial.
  - Imprime los conteos y `main^{tree}`.
  - Si `Destino` ya existe, falla: nunca borra un directorio.

  Verificación: tarea 3.1.

## 3. Ensayo

- [x] 3.1 Correr `reescribir.ps1` en un destino nuevo. Mientras haya coincidencias, agregar la
  variante a `reemplazos.txt` y repetir en otro destino. Si los patrones no aplican al caso, corregir
  `patrones.txt` y anotar el porqué. Termina con:
  - Solo `main` y `dev`.
  - Un autor.
  - Cero coincidencias en las cuatro búsquedas.
- [x] 3.2 Revisar los hallazgos de gitleaks:
  - Un fixture de prueba se excluye en la configuración de gitleaks del directorio de entrada, con su
    motivo.
  - Un secreto real detiene la tarea y se le plantea al usuario (rotar y reemplazar).

  Verificación: `reescribir.ps1` termina con gitleaks en 0.
- [x] 3.3 En el clon del ensayo, sobre `main`:
  - Copiar `src/main/resources/application-local.yaml` y `bruno/.env` del repo de trabajo.
  - Correr `.\gradlew.bat build` y anotar tests y cobertura.

  Verificación: `BUILD SUCCESSFUL` con el conteo de tests.
- [x] 3.4 En el mismo clon, `pwsh -NoProfile -File .claude/scripts/verificar-bruno.ps1
  -RecargarDatos`, con `-Puerto` si el 8080 está ocupado. Verificación: código 0 y los conteos de
  requests y asserts.
- [x] 3.5 Anotar en el scratchpad de la sesión, para el corte: `main^{tree}` del ensayo, los
  conteos de 3.1 a 3.4 y la ruta del directorio de entrada.

## 4. Notas para el usuario

- [x] 4.1 Escribir en el scratchpad el comentario de notas, que se publica al entregar, con:
  - Dónde quedan los archivos de entrada y el clon del corte.
  - Desde el corte, no hacer commits en el repo viejo.
  - Renombrar y archivar el repo actual, y crear el público con el mismo nombre.
  - Subir `main` y `dev` desde el clon del corte, y dejar `main` como rama por defecto.
  - Reconectar el trigger de Cloud Build al repo nuevo.
  - Volver a clonar en `1-finanzas/`. Lo que haya sin commit en el clon viejo no pasa: copiar a
    mano `application-local.yaml`, `application-prod.yaml`, `bruno/.env` y `bruno-personal/`.
  - Configurar el correo `noreply` en el repo local (`git config user.email`).
  - Activar «Block command line pushes that expose my email» en GitHub.

  Verificación: el comentario cubre cada punto del criterio de notas de FIN-153.

## 5. Verificación

- [x] 5.1 En la rama del change, que solo agrega archivos de `openspec/`: `gradlew build` y
  `bru run . -r --env local` con la skill `verificar`. Anotar los conteos reales.
- [x] 5.2 `openspec validate fin-153-historial-reescrito` en verde.
