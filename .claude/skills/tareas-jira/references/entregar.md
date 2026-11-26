# Entregar y cerrar (pasos 8 y 9)

Con los pasos 6 y 7 hechos, y la revisión de riesgo antes del 7 (*Revisar antes de archivar* de
`aplicar.md`), sin preguntar ni esperar revisión. Todo el paso 8 y el 9 salen en **una**
llamada a `entregar.ps1`; antes se preparan tres archivos.

## Antes del script

1. Si el issue tocó `bruno/`, leer en `bruno-personal/`, con `Glob` y `Read`, los requests que su
   `tasks.md` mandó replicar y compararlos con los de `bruno/` en ruta, cuerpo y autenticación. La
   shell sobre esa carpeta está negada a propósito, y un comando negado no se repite cambiando solo
   lo accesorio. Esa carpeta está en
   `.gitignore`: el PR no la muestra y nadie más va a notar que falta. No se ejecutan, porque
   apuntan a Neon.
2. Si la entrega toca `docs/api/` (`git status --porcelain -- docs/api`), aplicar *El contrato* de
   `crear-issue.md`: si el issue traía `## Contrato`, el diff de `docs/api/` tiene que coincidir con
   él. Lo que cambie además se dice en `## Contrato` del PR y en las notas de implementación, y sale
   el issue `Frontend` con ese delta. Los enlaces y el issue `Frontend` que salgan van en la sección
   `## Contrato` del cuerpo del PR.
3. **Riesgo.** La línea de riesgo y la revisión salieron de *Revisar antes de archivar*
   (`aplicar.md`); aquí no se corre `code-review`. Su resultado va a `## Riesgo` del PR: lo
   corregido y lo abierto. Lo abierto se decidió además con el paso 10 de `aplicar.md`, un issue
   por mecanismo (ver *En chat*): en el PR solo, nadie lo retoma. El *Ciclo reducido* de
   `proponer.md` no evalúa la lista: es `Riesgo: ninguno`.
4. Escribir en el scratchpad (*Scratchpad* en `AGENTS.md`) con la herramienta de edición, no con
   here-strings ni `Set-Content` desde la shell: el arnés bloquea esos comandos cuando llevan rutas.
   - `commit.txt`: el mensaje del commit. La primera línea es `FIN-<n> <qué entrega>` y es también
     el título del PR; al final, las líneas de atribución que pida la sesión.
   - `pr.md`: el cuerpo del PR, que es también el comentario de cierre en Jira. Se escribe una vez y
     no se repite en el chat. Solo con lo que entiende `md2adf.ps1` (`## `, `- `, `código`):

     ```markdown
     ## Change
     `openspec/changes/archive/<fecha>-fin-<n>-<slug>/`: <el porqué de su proposal.md, en una o dos líneas>
     ## Specs
     - `<capacidad>`: <requisito que se agregó o cambió>
     ## Criterios
     - <cada criterio de aceptación del issue, con su texto>: cubierto por `<test o request de Bruno>`, o «no cubierto: <por qué>»
     ## Riesgo
     - `Riesgo: ninguno` o `Riesgo: ítem <N> (<motivo>)`; con ítem, lo que encontró `code-review`, lo corregido y lo abierto
     ## Evidencia
     - `gradlew build`: <n> tests, 0 fallidos; cobertura de línea <x> %, de rama <y> %
     - `verificar-bruno.ps1`: <n> requests, <m> assertions, 0 fallidos; saldos cuadrados
     ## Fuera de alcance
     - <lo que quedó fuera>. <su destino: la clave del issue que lo recibe, «fuera de alcance del epic FIN-<e>» o «Descartado al proponer: <motivo>»>
     - <o, si no quedó nada fuera, una sola viñeta: «Nada.»>
     ## Skills cargadas
     - <las del paso 5, o «Ninguna de dominio.»>
     ```

     Los números se copian de la salida del paso 6, nunca estimados. `## Contrato` va solo si aplicó
     el punto 2. `## Criterios` lleva todos los del issue, en su orden: un criterio sin test que lo
     ejerza se dice, no se da por cubierto.

     Cada viñeta de `## Fuera de alcance` lleva el destino que se aprobó con el resumen del paso 4
     y quedó en `proposal.md`, copiado tal cual: la exclusión delante y el destino después. El
     script busca la frase literal «Descartado al proponer: <motivo>» («descartado: <motivo>» no
     pasa), y esa frase vale solo para lo que se aprobó así. Una
     exclusión sin destino, porque apareció después o porque el change no lo trae, se decide con el
     paso 10 de `aplicar.md` antes del script, que la rechaza. **Una viñeta rechazada no se borra,
     no se mueve a otra sección ni se cambia por «Nada.» para pasar**: en FIN-287, FIN-288 y
     FIN-207 el PR quedó diciendo «Nada» de algo que el change sí excluyó.

     `pr.md` se corrige reescribiéndolo entero con `Write`, no con `Edit`: al borrar una viñeta,
     `Edit` se lleva el salto de línea que sigue y deja el encabezado siguiente pegado
     (`FIN-307.## Skills cargadas`). El script falla con «Encabezado pegado a la línea anterior».
   - `notas.md`: las notas de implementación, que es donde la raíz lee qué se hizo de verdad cuando
     refina el epic:

     ```markdown
     ## Notas de implementación
     - <cada decisión de implementación que cambie algo general del tema: un contrato que otras
       tareas van a consumir, una regla que el resto del tema tiene que respetar, algo pedido que se
       hizo distinto. Si no hay ninguna: «Sin decisiones que cambien el tema.»>
     ```

     Se escriben siempre, aunque no haya decisiones: sin el comentario no se distingue «nada que
     reportar» de un olvido. Van en un comentario y no en la descripción: el MCP solo devuelve la
     descripción en markdown, y reescribirla desde ahí pierde las casillas (ver `design.md` de
     `fin-76-tareas-jira-epics-por-tema`).

## Riesgo

Un cambio es de riesgo cuando un error sería difícil de detectar o de deshacer, o llega más allá
del issue. Lo es si toca alguno de estos ítems:

1. **Datos o efectos irreversibles**: `schema.sql`, `update/`, cambiar o borrar datos guardados (no
   guardar registros nuevos).
2. **Seguridad**: autenticación, permisos, credenciales, secretos, CORS, `SecurityConfig`.
3. **Contratos que otros consumen**: cambiar o quitar un endpoint, campo o código de error de
   `docs/api/` (agregar un campo opcional no cuenta), o código compartido que usan comportamientos
   que el issue no menciona.
4. **Concurrencia**: orden de las cadenas reactivas, carreras, bloqueos, transacciones.
5. **Despliegue o entorno**: `deployment/`, perfiles, variables o secretos del servicio,
   dependencias de `build.gradle`.
6. **Nada detectaría una regresión**: lo que cambia no lo ejerce ningún test ni request de Bruno.

Antes de escribir `Riesgo: ninguno` se revisa si el diff cambia código que también usan
comportamientos que el issue no menciona (validaciones, mappers, helpers, consultas): si lo hace, es
el ítem 3.

## El script

```powershell
pwsh -NoProfile -File ../.claude/scripts/entregar.ps1 -Clave FIN-<n> `
  -Archivos <archivo>,<carpeta>,openspec/changes/archive/<fecha>-fin-<n>-<slug>,openspec/specs/<capacidad> `
  -Mensaje <scratchpad>/commit.txt -Cuerpo <scratchpad>/pr.md -Notas <scratchpad>/notas.md
```

Se corre con timeout de 600000 ms, o en segundo plano esperando la notificación: la espera del CI
pasa de los 2 min que corta una llamada por defecto.

`-Archivos` lleva **solo** los archivos y carpetas del issue, incluido todo `openspec/` que tocó: el
working tree suele tener cambios del usuario que no son de la entrega. Van separadas por comas, en
una variable array o sueltas. Se corre una vez, sin `-Simular`: antes de escribir nada valida lo
mismo que la simulación (los archivos de mensaje, cuerpo y notas, el `## Fuera de alcance`, la
rama, que el stage no tenga nada fuera de `-Archivos` y que cada ruta tenga cambios) y si algo falla
para sin tocar nada. Un `git mv` que pidió `tasks.md` entra si van su origen y su destino, o una
carpeta que los contenga. Un change archivado va por su ruta de `archive/`: si se nombra la de
`openspec/changes/`, el script dice cuál. Lo que entra se mira antes, con `git status --short` de
esas rutas, si una carpeta puede llevar cambios del usuario.

Después de validar, en este orden: `git add` de esas rutas, commit, push, `gh pr create --base dev`,
`merge-pr-dev.ps1` (espera hasta 8 min a que el check del PR termine y no mergea si no pasa o no
termina a tiempo; después, merge con merge commit, vuelta a `dev` con `pull --ff-only`, apartando y
reponiendo los cambios locales, y borrado en el remoto y en local de las `feature/*` que ya llegaron
a `main`: están entregadas y no se vuelve a ellas), comentario de notas, transición a `Por revisar` (51) y comentario de
cierre con el commit, el PR y el cuerpo del PR. Imprime una línea por paso y, al final, `Enlaces:`
con el del issue y el del PR. No usar `gh pr merge`
directo: el permiso del proyecto autoriza los scripts, no el comando suelto. Los PRs contra `main`
**no** se mergean nunca: `merge-pr-dev.ps1` los rechaza. El usuario revisa los PRs después en
GitHub; esto reemplaza en este repo al skill global `entregar`, que nunca mergea.

Una corrección (*Corregir una tarea ya entregada* de `aplicar.md`) usa el mismo script. Lo reconoce
por la rama `feature/fin-<n>-correccion-<slug>`: no transiciona, porque el issue sigue en
`Por revisar`, y el comentario abre con `## Corrección` en vez de `## Cierre`. Si el issue está en otro
estado, falla en la validación: una tarea normal no usa un slug que empiece por `correccion-`. La
primera línea de `commit.txt` es `FIN-<n> Corrección: <qué corrige>`, y `## Criterios` de `pr.md` lleva lo reportado
con el test que lo cubre, no todos los criterios del issue.

Si falla, dice en qué paso y qué quedó hecho. Lo que falta se termina a mano en el mismo orden, con
`git`, `gh pr create --base dev --title "<primera línea>" --body-file pr.md`,
`.claude/scripts/merge-pr-dev.ps1 <número>` y `jira.ps1 comentar`/`transicion`; nada de lo hecho
se repite.

Si para en `merge-pr-dev.ps1`, su commit y su PR ya existen. Si el check falló, se corrige en la
misma rama y se hace push; si la espera se agotó o falló la red, no hace falta nada. Después se
retoma con el mismo timeout, sin `-Archivos` ni `-Mensaje`: sigue desde el merge (desde las notas
si el PR ya quedó mergeado) y el cierre lleva todos los commits del PR.

```powershell
pwsh -NoProfile -File ../.claude/scripts/entregar.ps1 -Clave FIN-<n> -Retomar <número> `
  -Cuerpo <scratchpad>/pr.md -Notas <scratchpad>/notas.md
```

Si para después del merge, se termina a mano lo que falte de esto (sin la transición si es una
corrección):

```powershell
pwsh -NoProfile -File ../.claude/scripts/jira.ps1 comentar FIN-<n> -Archivo <scratchpad>/notas.md
pwsh -NoProfile -File ../.claude/scripts/jira.ps1 transicion FIN-<n> 51
pwsh -NoProfile -File ../.claude/scripts/jira.ps1 comentar FIN-<n> -Archivo <scratchpad>/cierre.md
```

`cierre.md` es el texto que arma el script, con el commit de la corrección también si la hubo:

```markdown
## Cierre

**Commit** — `<sha>` · PR #<número>: <url>

<contenido de pr.md>
```

## En chat

En este orden, sin nada antes del primer punto ni después de la última línea: lo que va debajo, el
usuario no lo lee. La evidencia y el relato de lo hecho ya están en el issue y en el PR, y no se
repiten en el chat: ni tabla de comandos y conteos, ni párrafos de apertura.

1. El enlace del issue y el del PR, en una línea, copiados de la línea `Enlaces:` con la que
   termina `entregar.ps1`. Si la entrega se terminó a mano, el del issue sale de
   `jira.ps1 url FIN-<n>` y el del PR de la salida de `gh pr create`. Un enlace no se escribe de
   memoria: seis de nueve entregas enlazaron a un sitio de Jira que ninguna herramienta había
   devuelto.
2. Solo si algo se hizo distinto de lo aprobado o de lo que pide el ciclo, un bloque
   `**Desvíos (N)**` con una viñeta de una línea por cosa: qué se aprobó o pedía el paso y qué se
   hizo. Entran los desvíos del change, los que reportó el `aplicador` (*Por tramos* de
   `aplicar.md`) y los pasos hechos de otra forma o sin hacer. Aquí va lo que solo informa; lo que
   además pide una acción o una decisión del usuario va en el bloque siguiente, no en los dos.
3. Lo que el usuario tiene que hacer o decidir, en un bloque `**Pendiente para ti (N)**` con una
   viñeta por punto: cambios que quedaron sin commit, hallazgos de revisión no corregidos,
   verificaciones que no se pudieron hacer, acciones en Cloud Run o GitHub, problemas fuera del
   alcance que no tienen issue, y cada issue que se creó con sus líneas `Origen:`,
   `Cuándo le pasa a un usuario:` y `Si no se hace:` (paso 10 de `aplicar.md`), para que el
   usuario decida si lo toma, espera o descarta. Si es el último issue del lote, además las pruebas
   del lote (*Validación del lote*, abajo). Si no hay ninguno, en su lugar va `Sin pendientes.`: sin
   esa línea no se distingue «nada pendiente» de un olvido.
4. Última línea:

   > Al probarla: `corrige FIN-<n>: <lo que viste>` o `valida FIN-<n>`. Antes de 1 h, en esta sesión;
   > después, en una nueva (`/clear`). La siguiente tarea, siempre en una nueva.

La hora sale de medir: una pausa de 60 min o más reescribe el 87 % del contexto, que al cierre ronda
los 138k, y una menor, el 2 %. Pasada la hora, tampoco conviene `/resume`.

Un hallazgo de revisión no corregido sale con clave: un issue en `pendiente` por *Descubrimientos*
(paso 10 de `aplicar.md`), uno por mecanismo, y su viñeta la lleva. La otra salida es un riesgo
aceptado, con su motivo en `## Riesgo` del PR. Una viñeta «sin corregir y sin issue» no es una
salida: así cerró el front cinco observaciones de `code-review` en FIN-297 y FIN-298. Si ningún
epic encaja, su viñeta lo deja para `crear-tareas` de la raíz, con lo necesario para crear el issue.

### Validación del lote

El lote son los issues que salieron de un mismo pedido del usuario, los haya creado `crear-tareas`
desde la raíz o un repo (*Un lote que sale de un pedido* de `crear-issue.md`): comparten la
etiqueta `lote-AAAA-MM-DD-<raiz|bk|fr>`, y los que el usuario puede probar llevan
`## Validación del usuario` en la descripción. Los que abren los agentes no llevan ninguna de las
dos. El lote se busca por la etiqueta y no por el epic, porque cruza epics y repos: el de FIN-285
a FIN-295 tocó cinco. Al cerrar un issue que tiene la sección, se lee su etiqueta
(`jira.ps1 buscar 'key = FIN-<n>' -Campos labels`):

1. `jira.ps1 buscar 'labels = "<etiqueta>" AND status in ("pendiente", "Por hacer", "En curso") AND text ~ "\"Validación del usuario\""' -Campos summary,components`.
   Si devuelve alguno, el lote no terminó y no se hace nada más. Entra `pendiente` porque un lote
   también deja ahí issues que esperan una decisión.
2. Si no, `jira.ps1 buscar 'labels = "<etiqueta>" AND status = "Por revisar" AND text ~ "\"Validación del usuario\""' -Campos summary`,
   y de todos los que devuelva, en una llamada, `jira.ps1 leer FIN-a FIN-b -Campos description`,
   para leer su `## Validación del usuario`. La frase va entre comillas escapadas para que Jira la busque
   exacta: con palabras sueltas entraría un issue de agente que las mencione.
3. Una viñeta de **Pendiente para ti** junta las listas `Antes del pase`, por issue, y le recuerda
   al usuario que las pruebe en local antes de tomar los issues en `pendiente` que dejaron los
   agentes. Otra junta las listas `Después del pase`, para el cuerpo del PR hacia `main`, que abre
   el usuario.

Un issue con la sección y sin etiqueta `lote-…` es anterior al 11-11-2026: sus dos consultas usan
`parent = FIN-<epic>` en lugar de `labels = "<etiqueta>"`.

En el lote de FIN-266 el usuario usó Telegram por primera vez al final, y los nueve issues que abrieron
los agentes se hicieron antes de que usara la función.
