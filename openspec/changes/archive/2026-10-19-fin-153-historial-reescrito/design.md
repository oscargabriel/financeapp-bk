# Design

## Context

El remoto tiene `main`, `dev` y unas 127 ramas `feature/*` ya integradas, y ningún tag. Los commits
tienen tres identidades de autor: el `noreply` de GitHub, que firma los merges de PR hechos desde la
web, y los dos correos que el epic retira. En esos merges, el committer es `GitHub <noreply@github.com>`.

Los identificadores de la lista aparecen en `.claude/` (skills, evals, reglas), en
`openspec/changes/archive/` y en `docs/database/test-data.sql`. Ninguno está en un nombre de archivo,
y en los mensajes de commit no aparece ninguno salvo las líneas de autor. Uno de los términos es
también prefijo de identificadores legítimos del código (una constante de `UuidV7`). Un reemplazo
por subcadena rompería la compilación.

La configuración de agentes que la raíz está limpiando todavía no está en `dev`: hoy está sin commit
en el árbol de trabajo.

## Goals / Non-Goals

**Goals:**

- Un procedimiento repetible: el mismo comando, con los mismos archivos de entrada, da el mismo
  historial. Así el ensayo vale como prueba del corte.
- Una verificación más amplia que los reemplazos, para que una variante no prevista (otra
  separación de ruta, otro escape) aparezca como coincidencia y no pase sin ser vista.

**Non-Goals:**

- Cambiar algún archivo del repo de trabajo para limpiarlo. La reescritura cubre también la última
  revisión.
- Reescribir las ramas `feature/*` o conservarlas.

## Decisions

### Archivos de entrada fuera del repo

En un directorio del home del usuario, fuera de cualquier repo, quedan cuatro archivos:

- `reemplazos.txt`, en el formato de `--replace-text` de filter-repo. Sirve también para
  `--replace-message`.
- `mailmap`.
- `patrones.txt`, con lo que se busca al verificar.
- `reescribir.ps1`, que clona, reescribe y verifica.

FIN-154 reutiliza el mismo directorio para el front.

Reglas de `reemplazos.txt`:

- Cada ruta local va en sus variantes: `\`, `\\` (escapada en JSON o en Markdown) y `/`.
- Las entradas largas van antes que las cortas que contienen. Por ejemplo, la ruta de paquete del
  epic va antes que el nombre de la empresa, para que reciba su reemplazo propio.
- Un término que también es prefijo o parte de una palabra legítima se escribe como `regex:` con
  límites de palabra. Una ruta que contiene una palabra común solo se reemplaza como ruta completa.

`patrones.txt` lleva raíces más cortas que los reemplazos (fragmentos del usuario local, del sitio,
del bot, de los correos), sin distinguir mayúsculas donde no haga falta.

Se descartó guardar la lista en el repo, aunque fuera ignorada por git: el epic exige que viva
fuera, y un archivo ignorado igual queda al alcance de un `git add -f`.

### Clon con solo `main` y `dev`

El script clona desde el remoto con `--single-branch -b main` en un directorio nuevo, trae `dev`
como rama local (`fetch origin dev:dev`), quita el remoto y corre:

```
git filter-repo --force --mailmap <mailmap> --replace-text <reemplazos> --replace-message <reemplazos>
```

`--force` hace falta porque el `fetch` deja de hacer «fresco» el clon. Aquí no tiene riesgo: el clon
es desechable y el remoto no existe.

Al terminar, `git for-each-ref` tiene que listar solo `refs/heads/main` y `refs/heads/dev`.

Se descartaron dos alternativas:

- `--mirror` con filter-repo y después borrar las ramas: reescribe 127 ramas para tirarlas.
- `--refs main dev` sobre un clon completo: deja las demás referencias con el historial viejo.

### Un solo autor con mailmap

El mailmap lleva cada correo retirado al nombre y el correo del epic. Como se aplica por correo,
cubre tanto al autor como al committer.

El committer `GitHub <noreply@github.com>` de los merges se queda: no identifica a nadie, y el
criterio pide un único autor, no un único committer. filter-repo quita las firmas de GitHub de esos
merges, porque la firma ya no correspondería al commit reescrito.

### Verificación en el clon

Cuatro búsquedas con `patrones.txt`, que tienen que dar cero:

1. `git log -p --all`, que es el criterio del issue.
2. `git log --format=%B --all`, para los mensajes.
3. Todos los blobs del clon (`git cat-file --batch-all-objects --batch`), para cubrir lo que
   `git log -p` no muestra: los archivos binarios y lo que solo entra en la resolución de un merge.
4. Los nombres de archivo (`git log --all --name-only`).

Además:

- `git log --all --format='%an <%ae>'` tiene que dar una sola identidad.
- `gitleaks` corre sobre el historial completo del clon.

Si gitleaks reporta algo:

- Un fixture de prueba conocido, como el secreto JWT de `src/test/resources/application.yaml` o
  un hash bcrypt de `test-data.sql`, se excluye con una configuración de gitleaks guardada junto a
  los archivos de entrada, con el motivo de cada exclusión.
- Un secreto real detiene la tarea: hay que rotarlo y agregarlo a los reemplazos, y eso se le
  plantea al usuario.

`gradlew build` y `verificar-bruno.ps1 -RecargarDatos` corren dentro del clon, sobre `main`, con
`application-local.yaml` y `bruno/.env` copiados del repo de trabajo. Están ignorados por git, así
que no entran al historial. Si hay otra app en el 8080, se usa `-Puerto`.

### Ensayo y corte

El change tiene que quedar en el `dev` reescrito, pero se archiva con sus tareas marcadas, y eso
pasa antes de que exista el `dev` final. Por eso hay dos corridas del mismo script:

1. **Ensayo**, sobre el estado de `dev` de antes de este PR. Corre toda la verificación, incluidos
   el build y Bruno. Sus resultados son los que marcan `tasks.md`.
2. **Corte**, después de mergear el PR de este change en `dev`, al entregar. Es un clon nuevo con el
   mismo script. El árbol de `main` tiene que coincidir con el del ensayo (`git rev-parse
   main^{tree}`), porque el PR solo toca `dev`. Así el build y Bruno del ensayo siguen valiendo, y
   solo se repiten las búsquedas, el conteo de autores y gitleaks. El resultado del corte va en el
   comentario de evidencia del paso 8.

Se descartó correr una sola vez, después del merge. El change se archivaría con las tareas sin
marcar, o marcadas antes de correr la verificación.

Si entre el ensayo y el corte entra a `main` algo más que este PR, el árbol de `main` ya no
coincide, y el build y Bruno se repiten sobre el corte.

## Risks / Trade-offs

- [Un reemplazo que rompe código o un test] → El ensayo corre `gradlew build` y Bruno sobre el `main`
  reescrito antes del corte. Los términos que pueden ser parte de una palabra legítima van con
  límites de palabra.
- [Una variante de un identificador que no está en la lista] → La verificación busca raíces más
  cortas que los reemplazos, y también en blobs y nombres de archivo. Una coincidencia agrega su
  variante a `reemplazos.txt` y repite el ensayo.
- [El usuario sube a `dev` algo con identificadores después del corte] → El corte es lo último antes
  de crear el repo público. El comentario de notas pide no hacer commits en el repo viejo desde ese
  momento.
- [Trabajo sin commit en el clon de trabajo] → No pasa al repo nuevo. El comentario de notas lo
  advierte, y el ensayo comprueba antes que `git status` del repo de trabajo esté limpio, salvo lo
  ignorado.
- [`git filter-repo` y `gitleaks` no están instalados, o el modo automático bloquea su ejecución] →
  La primera tarea comprueba las dos herramientas. Si la ejecución queda bloqueada, el usuario corre
  el script con `!` y su salida queda en la conversación.
