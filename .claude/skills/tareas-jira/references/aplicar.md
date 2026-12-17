# Retomar, implementar, verificar y archivar (pasos 5 a 7)

## Retomar un change aprobado

Es la entrada normal de la implementación: la sesión que propuso corta con el aprobado (paso 4 de
`proponer.md`) y esta arranca con «aplica fin-<n>-<slug>», «aplica FIN-n» o «retoma FIN-n». Sirve
igual para seguir un change que quedó a medias. Desde aquí, esta sesión coordina hasta la entrega.

1. `jira.ps1 buscar 'key = FIN-n' -Campos status,components`: tiene que estar `En curso` y ser
   `Backend`. Si no, no es un retomar: se sigue el ciclo desde el paso 1 (`proponer.md`). Si el
   usuario reporta algo de un issue en `Por revisar`, es *Corregir una tarea ya entregada*.
2. Tiene que existir `openspec/changes/fin-<n>-*/`, y la rama actual tiene que ser
   `feature/fin-<n>-<slug>` (`git branch --show-current`). Si es otra, `git checkout` a esa rama;
   si se niega por cambios del working tree, decirlo y parar.
3. Leer `tasks.md`, para partir los tramos y saber qué queda, y `proposal.md`. `design.md` y las
   deltas de `specs/` las lee el `aplicador`; aquí se leen solo si un reporte trae un bloqueo o un
   desvío que lo pida, y al archivar (paso 7), donde la skill de archivo ya las lee. No se relee el
   issue completo, ni el epic, ni el código explorado: lo que importa de ellos ya quedó en el
   change, y `tasks.md` dice qué archivos y métodos toca cada tarea.
4. Si `tasks.md` tiene casillas marcadas, se sigue desde la primera sin marcar.
5. Con `tasks.md` se revisa qué va a necesitar el change del entorno del usuario —Docker Desktop
   abierto, un update de `docs/database/update/` aplicado a mano, un puerto libre, un servicio
   externo— y se le pide todo junto antes de lanzar el primer tramo, no al llegar a la casilla:
   una casilla que espera al usuario deja la sesión parada a mitad del tramo.

Todo comando que el usuario tenga que copiar (los `!` que corre en esta sesión, como el de cerrar
procesos) va solo en su propio bloque de código, sin nada detrás: al final de una frase se copia
con el punto y falla.

## Corregir una tarea ya entregada

Entrada: «corrige FIN-n: <lo que vio>». El reporte es el pedido: no se espera aprobado. El issue sigue
en `Por revisar`: no pasa por `En curso`.

1. `jira.ps1 buscar 'key = FIN-n' -Campos status,components`: tiene que estar en `Por revisar` y ser
   `Backend`. Si es `Frontend`, se dice en chat: se corrige desde `financeapp-fr`. En `En curso` es un
   retomar, y en cualquier otro estado, el paso 10.
2. El defecto tiene que estar en el resultado del issue: sus criterios, su endpoint o una regresión
   suya. Si es otro resultado u otro endpoint, va por el paso 10.
3. Rama desde `dev`. Si ya hay una `feature/fin-<n>-correccion-*` con su change a medias, se sigue en
   ella, desde la primera casilla sin marcar:

   ```powershell
   git checkout dev; git pull --ff-only; git checkout -b feature/fin-<n>-correccion-<slug>
   ```

4. **Se reproduce primero.** La causa se busca con `java-debugging`, y lo reportado se comprueba con
   un request o con el `probador` si necesita la app levantada, antes de escribir el change. **Cada
   síntoma del reporte termina en una casilla de `tasks.md`.** Si el reporte admite más de una lectura
   o trae varios síntomas, se reproduce y se hace **una sola pregunta** antes de escribir el change:
   qué vio, dónde y qué le molesta. Si no se reproduce, se hace esa misma pregunta: no se corrige a
   ciegas.
5. Change mínimo `fin-<n>-correccion-<slug>`, sin `design.md`: `proposal.md` —con los encabezados
   estructurales en inglés (`## Why`, `## What Changes`) que exige `openspec/config.yaml` para que
   `openspec archive` no avise—, abriendo con el reporte tal como llegó y diciendo la causa raíz, y
   `tasks.md`, cuyo primer grupo es el test o el request que falla por lo reportado. Lleva delta de
   spec si falta el escenario o cambia un requisito; si la spec ya lo decía, `skip_specs: true` en
   `.openspec.yaml`. `openspec validate` en verde.
6. Pasos 5 a 7 con ese change, y después `entregar.md`, con su apartado para correcciones.

## Validar una tarea

Entrada: «valida FIN-n». El usuario la probó y le sirve: si está en `Por revisar`,
`jira.ps1 transicion FIN-n 41` la pasa a `Listo`, sea del componente que sea. Sin eso, el estado no
distingue lo probado de lo pendiente. Solo con su palabra: un merge o un silencio no validan nada.

## 5. Implementar

Esta sesión no implementa: lanza el subagente `aplicador` (`.claude/agents/aplicador.md`; en
Antigravity, `.agents/agents/aplicador.md`) un tramo a la vez y verifica con el paso 6 al cerrar el
último. Los turnos de edición y de
tests quedan en el subagente; aquí quedan el change y las decisiones sobre lo que reporte. La
excepción es el *Ciclo reducido* de `proponer.md`, que edita desde esta sesión.

Si un subagente falla o no responde, se para y se le dice al usuario qué pasó: esta sesión no hace
su trabajo. En Antigravity, el lanzamiento, la espera y los comandos largos siguen
`.agents/rules/antigravity.md`.

### Por tramos

1. Las casillas sin marcar de los grupos de implementación de `tasks.md` van en tramos (normalmente
   1 a 3), en orden y sin partir un grupo. El grupo de verificación no va en ningún tramo: es el
   paso 6.
   - Hasta unas 8 casillas, un solo tramo.
   - Con más, se juntan grupos seguidos hasta unas 8 casillas por tramo.
   - Un grupo pesado va solo en su tramo, aunque tenga pocas casillas: cambios en lote sobre
     muchos archivos (`bruno/`, `docs/database/`), una migración, uno que crea muchos archivos
     nuevos, o uno que va a tocar más de unos 15 archivos. Estos se cuentan antes de lanzar: los
     que nombran sus casillas más los de su línea `Arrastra:` (paso 3.4 de `proponer.md`); sin
     esa línea, si el grupo cambia un record o una firma, `git grep -lw <Tipo> -- src | wc -l`,
     que cuenta sin listar. En FIN-266, dos tramos de unas 7 casillas tocaron ~30 archivos cada
     uno por un componente nuevo en un record (tests y constructores), y llegaron a 75 turnos y
     233k de contexto.
   - Más de unas 24 casillas es un change demasiado grande: se le dice al usuario antes de lanzar
     el primer tramo.

   Medido en Claude, cada tramo cuesta unos $0,40 fijos (arranque del aplicador, turnos de esta
   sesión) y un turno con mucho contexto cuesta apenas un 50% más que uno al principio:
   partir de más cuesta más de lo que ahorra. El corte sirve para no pasar de ~60 turnos por tramo.
2. Por cada tramo, se lanza el subagente `aplicador` con un prompt que abre con las skills de
   dominio que nombran los grupos del rango, sacadas de `tasks.md` por esta sesión («Skills:
   java-architect, bruno-cli», o «Skills: ninguna»), y sigue con el change y el rango
   («fin-<n>-<slug>, grupos 4 a 6»). Dejar que el aplicador las encuentre leyendo `tasks.md` no
   alcanzó: cargó todas las nombradas en 6 de cada 10 tramos. La convención de `bruno/` no va en
   el prompt: está en `AGENTS.md` (*Colección Bruno*), que el subagente carga. Desde el segundo
   tramo, lleva además en 2 a 4 líneas, sacadas de los reportes anteriores, lo que
   dejaron los tramos previos y este usa (clases o archivos creados, nombres de claves o códigos):
   así el aplicador no lo redescubre. Un tramo a la vez, nunca en paralelo: comparten el working
   tree y `tasks.md`.
3. Con el reporte:
   - **Bloqueos**: si el diseño no alcanza, esta sesión corrige el change con `/opsx:update` y
     relanza el tramo; sigue desde la primera casilla sin marcar.
   - **Desvíos**: uno que se aparta de lo aprobado se dice en chat; no se acepta en silencio.
     Cuentan también como desvío, y van todos al resumen para el usuario, sin agrupar ni
     atenuar: cada skill nombrada por el grupo y no cargada, cada edición hecha con un script
     (`sed`, `perl`, Python, PowerShell) y cada permiso negado que el aplicador intentó rodear.
     Las skills se cuentan cruzando **Skills cargadas** con la línea «Skills:» del prompt, no
     solo con lo que el reporte declara en **Desvíos**.
   - **Descubrimientos**: se deciden con el paso 10.
   - **Skills cargadas**: se anotan para el `## Skills cargadas` del PR.
   - **Procesos**: si quedó alguno abierto, se le da al usuario `! taskkill //F //T //PID <pid>`
     por cada uno antes de verificar.
4. En tramos intermedios basta la verificación focalizada que reporta el `aplicador` (los tests de
   las capas tocadas en verde): con eso se pasa al tramo siguiente, sin correr `verificador`. Al
   cerrar el último tramo de implementación corre el paso 6 completo (`verificador`), seguido de
   *Revisar antes de archivar* (donde el `verificador` vuelve a correr solo si el `revisor` dejó
   correcciones) y el paso 7. `verificar.ps1` tarda ~10 min por corrida: correrlo en cada tramo
   intermedio llevó FIN-317 a 4 corridas (~40 min) y FIN-319 a 3 (~30 min).

El trabajo queda en el working tree de la rama; no se commitea a medias.

### Dentro del tramo

Lo sigue el `aplicador`. `openspec-apply-change` recorre `tasks.md` y marca cada casilla, solo las
del rango del tramo. La disciplina dentro de cada tarea no la da OpenSpec: la da la guía de `apply`
de `openspec/config.yaml`, que también dice cómo leer y editar sin gastar de más, y estas skills:

- `java-testing` para el ciclo RED-GREEN-REFACTOR y la ubicación de los tests por capa hexagonal.
  El `aplicador` la trae precargada en su frontmatter (`skills:`), también en Antigravity.
- **Las de dominio que nombran los grupos del tramo, y solo esas**, cargadas antes de la primera
  tarea. Llegan en la primera línea del prompt («Skills: x, y»); con «Skills: ninguna» no
  se carga ninguna. Si al implementar aparece algo de
  una skill que el grupo no nombró —un `ErrorCodes` nuevo que nadie previó—, se carga en ese
  momento. Las reglas de la skill ceden ante `AGENTS.md` y `.claude/rules/` cuando chocan.
- Si el issue agrega o cambia endpoints, el request de `bruno/` con su bloque `runtime.assertions`
  se escribe **en el mismo ciclo RED**, fallando antes de que exista el endpoint, con la convención
  de `AGENTS.md` (*Colección Bruno*).
- Si el tramo agrega a `application.yaml` una propiedad sin default (`${NOMBRE}`), su valor local
  de prueba se agrega en el mismo change a `.claude/scripts/entorno-local.ps1`. De ahí lo toman
  `servidores.ps1`, `verificar-bruno.ps1` y el `servidores.ps1` del front, que levanta el back de
  `dev` para su probador. Un secreto no va en ese archivo: se reporta como bloqueo para el usuario.
  FIN-206 puso `TELEGRAM_BOT_USERNAME` solo en los dos scripts de este repo, y la tarea siguiente
  del front quedó parada porque su probador no pudo levantar el back.
- Si apply revela que el diseño no alcanza, se para y se reporta: el change lo corrige la sesión
  que lanzó el tramo. No se implementa algo distinto de lo aprobado sin decirlo.

### Verificaciones manuales

Si el change pide una verificación manual —el modelo real de `integracion-llm`, una sección de
`docs/verificaciones-manuales.md`, la app levantada en otro puerto, consultas a la base local—, se
hace **al final**, después del paso 6 en verde, con el subagente `probador`
(`.claude/agents/probador.md`; en Antigravity, `.agents/agents/probador.md`). El prompt lleva el change y
qué comprobar (los criterios o el grupo de verificación de `tasks.md`); la base local que comparte
con el front la describe `.claude/rules/base-de-datos.md`, que el subagente carga al leer `docs/database/` o
`bruno/`. Esta sesión
no corre esas comprobaciones: solo lee el reporte, y si el `probador` falla o no responde, para y
se lo dice al usuario.

Si el reporte trae fallas, se relanza el `aplicador` con el hallazgo, después el paso 6, y el
`probador` una sola vez más. Si sigue fallando, se para y se le dice al usuario qué falla. Lo que la
prueba encuentre no se corrige editando desde esta sesión, tampoco los datos de `docs/database/`.
Los bloqueos del reporte (la app que no arranca, sin clave del modelo) se le dicen al usuario. Si
trae procesos que quedaron abiertos, se le da al usuario el comando para cerrarlos
(`! taskkill //F //T //PID <pid>`) antes de seguir con *Revisar antes de archivar*.

## 6. Verificar

Al cerrar el último tramo de implementación (y de nuevo solo si el `probador` o el `revisor` dejaron
correcciones), con la skill `verificar`, que corre `.\gradlew.bat build` y
`verificar-bruno.ps1 -RecargarDatos` en el subagente `verificador` y devuelve los conteos. En los
tramos intermedios basta la verificación focalizada del `aplicador` (tests de las capas tocadas). La
sesión no corre esos comandos por su cuenta: el subagente, con un modelo más barato, le ahorra leer
sus salidas.
Bruno va **siempre**, no solo cuando el issue toca endpoints. Es la única capa que ejerce el SQL de
las vistas y la base real, así que un issue que cambie una consulta, el esquema o el escenario de
datos sin pasar por aquí se cierra sin verificar.

Si vuelve en rojo, la corrección es acotada:

1. Se relanza el `aplicador` sobre el mismo tramo, con el reporte de `verificar` en el prompt (qué
   falla, con su archivo y su aserción). Arregla todo lo reportado y se verifica una vez.
2. Si lo mismo sigue rojo, la segunda ronda es de esta sesión, con `java-debugging` (en Claude, sube
   el turno a Opus high), y se verifica una vez.
3. Si aun así sigue, se para y se le dice al usuario qué falla, qué se intentó y qué decisión hace
   falta.

No se itera hasta verde, y un fallo nuevo que aparezca en la re-verificación no abre otra ronda: se
reporta. Un bloqueo —`bru` fuera del PATH, la base que no es la local, la app que no levanta— se
reporta al usuario, no se omite.

Los conteos de la última corrida se anotan para el cuerpo del PR del paso 8. Este proyecto **no
tiene checkstyle ni linter**: no reportes un paso de lint que no corrió.

**Sin verde no se pasa al tramo siguiente (tests focalizados del `aplicador`) ni al paso 7 (paso 6
completo).** No se cierra un issue con tests rojos ni con una corrida de `bru` que no se ejecutó.
Para el paso 7, además, todas las casillas de `tasks.md` tienen que estar marcadas.

## Revisar antes de archivar

Con el paso 6 en verde, todas las casillas marcadas y la verificación manual hecha si la hubo, se
decide la línea de riesgo según *Riesgo* de `entregar.md`, con `git diff dev...HEAD` y lo que queda
sin commit. Si nombra un ítem, `code-review high` sobre la rama:

1. Los hallazgos confirmados se corrigen en **una** tanda: se relanza el `aplicador` con ellos en el
   prompt (archivo, qué falla y cómo se reproduce). Si alguno cambia el comportamiento que dice la
   spec, antes `/opsx:update` (skill `openspec-update-change`) corrige la delta, `design.md` y
   `tasks.md`. Lo que comparte causa raíz con la tarea o lo introdujo este cambio entra en la tanda.
2. Se vuelve a `verificar` una vez, y la revisión no se repite.
3. Lo que quede abierto tiene dos salidas y ninguna más: el paso 10, que deja un issue en
   `pendiente` con sus cuatro líneas, o un riesgo aceptado, escrito en `## Riesgo` del PR con su
   motivo. «Sin issue» no es una salida. Las observaciones de una misma revisión que comparten
   mecanismo van en un solo issue. Lo corregido y lo abierto van a `## Riesgo` del PR.

Con `Riesgo: ninguno` no hay revisión; el *Ciclo reducido* de `proponer.md` es `Riesgo: ninguno`.
Se revisa antes de archivar porque después cada corrección obliga a editar a mano la spec
principal, la delta archivada, su `design.md` y `docs/api/`: en FIN-266 esa tanda costó 1,1M.

## 7. Archivar

Se archiva **en la misma rama**, antes del PR: la delta se fusiona en `openspec/specs/` y el change
pasa a `openspec/changes/archive/<fecha>-fin-<n>-<slug>/`. Se archiva dentro del PR porque aquí el
merge a `dev` es inmediato; esperar al merge, como recomienda OpenSpec, no protegería nada.

```powershell
openspec archive fin-<n>-<slug> --yes
```

Fusiona la delta en las specs principales, mueve el change y valida, en una orden. Un change con
`skip_specs: true` en su `.openspec.yaml` va con `--skip-specs`. No se lee la skill
`openspec-archive-change` ni se fusiona a mano: con seis changes ya archivados de bk y fr (ADDED,
MODIFIED, los dos juntos, una spec nueva y uno sin specs) la CLI dejó las mismas specs que el
archivado real, salvo que pone un requisito ADDED al final de la spec. Si la CLI falla, se archiva
con `/opsx:archive fin-<n>-<slug>` (skill `openspec-archive-change`) y se dice en el resumen para
el usuario.

Revisar el diff de `openspec/specs/`: es lo que va a leer el siguiente. Si la delta toca una
capacidad que describía una memoria del agente (`contrato-alta-lote`, por ejemplo), esa memoria se
borra en este paso y su índice se actualiza: la spec la reemplaza.

`openspec validate --specs` arrastra warnings de longitud de specs viejas. Se cuentan antes y
después de archivar (`openspec validate --specs 2>&1 | grep -c WARNING`): el conteo no puede
subir. Si sube, el requisito nuevo se acorta en la spec principal y en la delta archivada antes del
PR. El `tail` de esa salida no dice nada sobre la tarea.

Después, seguir con `entregar.md`, en la misma sesión.

## 10. Descubrimientos — un issue, un resultado

Lo que aparece al implementar o al revisar y los criterios no cubren se decide en este orden:

1. **¿Comparte causa raíz con la tarea, o lo introdujo este mismo cambio?** Se corrige aquí, y se dice
   en el comentario de cierre. Introducirlo incluye volver visible una incoherencia que ya existía.
   Si corregirla es una decisión de producto, se pregunta antes de archivar.
2. **¿Se puede dejar este issue en verde y cerrado sin eso?** Si no —el código no compila, la suite
   no pasa, el endpoint queda roto— también es parte de este issue, y se dice en el comentario de
   cierre.
3. Si no es ninguno de los dos, es otro resultado (parametrizar los mensajes del bot, un filtro de
   seguridad contra inyección, cualquier pieza que sea un feature en sí misma): no entra aquí y sigue
   las reglas de abajo.

**Antes de crear, se busca un issue abierto del mismo mecanismo**:
`project = FIN AND issuetype != Epic AND statusCategory != Done AND text ~ "<palabra clave>"`, que
incluye al otro repo. Si lo hay, el caso va en un comentario allí y no se crea otro.

**Un mecanismo, un issue.** Si el hallazgo es un mecanismo general, un solo issue cubre todos los
casos: su `## Contexto` los nombra y un criterio pide investigar la causa raíz y resolver el
mecanismo. Varios hallazgos del mismo mecanismo no son varios issues.

**Un caso del mismo mecanismo que el issue en curso se le pregunta al usuario**: si entra en este
issue o queda como issue nuevo en `pendiente`, con las líneas de abajo. No se deja fuera de alcance
por cuenta propia, tampoco si el change ya lo excluyó al proponer: FIN-277 se abrió como «el mismo
mecanismo de FIN-274», que lo había dejado en su `## Fuera de alcance`.

**El issue nuevo** (ver `crear-issue.md`) lleva el componente del repo donde se resuelve, el tipo
correspondiente, prioridad `Medium` salvo que sea un bug o una urgencia, y bajo `## Contexto` por qué
surgió y cuatro líneas, para que el usuario decida en un minuto si lo toma, espera o lo descarta:

```markdown
Origen: <uso del usuario, probador o code-review>, en FIN-<n>.
Reproducido: sí, por <agente o usuario>, con <cómo> | no
Cuándo le pasa a un usuario: <la condición real; «solo al redimensionar la ventana de escritorio a móvil con un diálogo abierto»>
Si no se hace: <qué pierde el usuario>
```

El epic es el de la tarea en curso, también cuando el issue es del otro repo o es
un bug. Si de verdad es de otro tema, se usa el epic de ese tema; si ninguno encaja, el issue no se
crea, porque este repo no crea epics: va como viñeta de **Pendiente para ti** (*En chat* de
`entregar.md`) para `crear-tareas` de la raíz, igual que un hallazgo de revisión. Sus dependencias se
resuelven con *Dependencias y orden* antes de crearlo: haber surgido del issue en curso no es una
dependencia.

**Su estado** es `pendiente` hasta que el usuario lo revise, aunque se haya reproducido y aunque el
usuario diga «crea una tarea y luego lo solucionamos» durante `aplicar.md` (sigue siendo un hallazgo
diferido con sus cuatro líneas y sin etiqueta `lote-…`, no un encargo nuevo). Solo uno de seguridad
o de integridad de datos va en `Por hacer`. En el lote de FIN-266 seis issues pasaron a `Por hacer`
porque los reprodujo el probador, y el usuario los tomó sin revisarlos.

**Frontera con `agent-kit`.** Si un hallazgo exige cambiar archivos generados por `agent-kit`
(`.agents/rules/antigravity.md`, `.claude/scripts/guardia.ps1`) o configuración de usuario
(`~/.gemini/antigravity-cli/settings.json`, `~/.claude/settings.json`), no se edita ni se resuelve
en este repo: se anota para `agent-kit` (como viñeta de **Pendiente para ti** en `entregar.md`), y
en Jira del repo solo se registra el trabajo propio del repo.

Decir siempre en chat qué issues se crearon o qué issue recibió el caso, con el orden de ejecución
que queda. En **Pendiente para ti** (*En chat* de `entregar.md`) cada issue creado va con sus líneas
`Origen:`, `Cuándo le pasa a un usuario:` y `Si no se hace:`.

Un mock o stub acordado se registra igual: el issue en Jira es el registro. En la memoria solo va
la decisión de diseño, si la hubo.
