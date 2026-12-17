# Crear un issue

Se crea con `jira.ps1 crear-lote`, que convierte el markdown a ADF (con `contentFormat: "markdown"`
Jira escapa `- [ ]` y los criterios quedan como texto), crea, enlaza y verifica en una llamada.

0. Resolver sus dependencias con *Dependencias y orden*, más abajo.
1. Escribir el issue en un `lote.md` del scratchpad, con una cabecera y la descripción:

   ```markdown
   === nuevo-1
   tipo: Historia
   summary: <qué queda hecho, en una frase>
   componente: Backend
   padre: FIN-<x>
   prioridad: Medium
   estado: pendiente
   etiquetas: lote-AAAA-MM-DD-bk
   bloqueada-por: FIN-<n>
   bloquea: FIN-<m>
   ---
   ## Contexto
   Parte del epic FIN-<x>: leer sus `## Decisiones` antes de proponer. <Por qué surgió, en qué
   issue apareció o el encargo tal como llegó, y las rutas de archivo que lo muestran.>
   Origen: <uso del usuario, probador o code-review>, en FIN-<n>.
   Reproducido: sí, por <agente o usuario>, con <cómo> | no
   Cuándo le pasa a un usuario: <la condición real en que aparece>
   Si no se hace: <qué pierde el usuario>
   ## Modelo de datos
   <solo si el issue crea o cambia una tabla, columna, índice o restricción>
   ## Contrato
   <solo en issues Backend que crean o cambian un endpoint, campo, valor de enum, nulabilidad o error>
   ## Contrato que consume
   <solo en issues Frontend que usan un campo o endpoint nuevo o cambiado>
   ## Depende de
   - FIN-<n> — <qué entrega que esta necesita>
   ## Riesgo
   Ítem <N> (<qué toca>)
   ## Criterios de aceptación
   - [ ] <comportamiento observable, verificable>
   - [ ] <verificación del repo>
   ## Validación del usuario
   Antes del pase:
   - <qué prueba el usuario en local>
   Después del pase:
   - <lo que solo se prueba desplegado: Telegram>
   ```

   - El `## Contexto` **no copia** las decisiones ni los pedidos del epic: los nombra por su clave.
     Una decisión que solo afecta a esta tarea sí va, como criterio.
   - Las líneas `Origen:`, `Reproducido:`, `Cuándo le pasa a un usuario:` y `Si no se hace:` van
     en todo issue que abre un agente o que nace de un hallazgo técnico diferido durante
     `aplicar.md` (paso 10), aunque el usuario diga «crea una tarea y luego lo solucionamos»; solo
     un encargo nuevo del usuario las omite.
   - `## Modelo de datos`, `## Contrato` y `## Contrato que consume` se omiten si el issue no crea
     ni cambia lo que nombran, y van como bullets `- <qué>: <valor>`: tabla y columnas con tipo,
     nulabilidad, default y restricciones, y lo que hace el update; o endpoints, campo, tipo, todos
     los valores con su significado, nulabilidad, errores y el archivo de `docs/api/`. Un bullet
     `- Por qué:` dice la alternativa que se descartó. No llevan el DDL ni el JSON completos: los
     escribe el change.
   - `## Depende de` lleva una línea por cada clave de `bloqueada-por`, y se omite si no
     hay dependencias.
   - `## Riesgo`, `## Validación del usuario` y la etiqueta `lote-…` van solo en los issues de un
     encargo nuevo del usuario (*Un lote que sale de un pedido*, abajo), que entran en `Por hacer`;
     un hallazgo técnico diferido durante `aplicar.md` (paso 10) va en `pendiente`, lleva sus cuatro
     líneas y omite `## Riesgo`, `## Validación del usuario` y `lote-…`.
   - **Frontera con `agent-kit`.** Si un hallazgo exige cambiar archivos generados por `agent-kit`
     (`.agents/rules/antigravity.md`, `.claude/scripts/guardia.ps1`) o configuración de usuario
     (`~/.gemini/antigravity-cli/settings.json`, `~/.claude/settings.json`), no se edita ni se
     resuelve en este repo: se anota para `agent-kit` y en Jira del repo solo se registra el trabajo
     propio del repo.
   - Tamaño: como máximo 6-7 criterios de comportamiento, sin contar el de verificación, y un
     resultado; si pasa, se parte. Es la regla de *Tamaño* de
     `../.claude/skills/crear-tareas/references/partir.md`, en la raíz. Varios arreglos pequeños
     van juntos solo si son de la misma pantalla o del mismo mecanismo, y el tipo `Error` es para
     lo que hoy falla. FIN-291 y FIN-293 salieron con 9 criterios, y FIN-299 juntó cinco arreglos
     sin relación como `Error`.
   - El último criterio es la verificación del repo. `Backend`: tests de la capa que toca,
     `gradlew build` y `bru run` en verde, y si toca endpoints, el archivo del recurso en
     `docs/api/`, su fila en `contrato-api.md` y `bruno/` al día.
     `Frontend`: tests de componente o servicio, `ng test`, `npm run test:proxy` y `ng build` en
     verde.
   - No lleva `## Notas de implementación`: este repo deja las notas en un comentario al cerrar
     (paso 9).
   - Cabecera: `componente` es el del repo donde se resuelve y `padre` el epic, **siempre**.
     `estado` es `pendiente` (por defecto) o `Por hacer`; `prioridad`, `Medium` por defecto. Una
     `Tarea` lleva su etiqueta (`etiquetas: deuda-tecnica`). `bloqueada-por` y `bloquea` llevan las
     claves separadas por comas, también hacia issues existentes; `## Depende de` repite las de
     `bloqueada-por`. El `summary` va sin prefijo: el script antepone `[BK] ` o `[FR] ` según el
     `componente`.
   - Varios issues van en el mismo lote, cada uno con su alias en minúsculas y terminado en
     `-<número>` (`bk-1`, `fr-2`): sin el número, `crear-lote` no lo toma como alias. El
     texto que cita a otro del lote lo nombra por su alias: el script pone la clave real y crea antes
     al citado.
2. `pwsh -NoProfile -File ../.claude/scripts/jira.ps1 crear-lote <ruta> -Simular` valida (campos,
   alias, ciclos, que las claves existan y que el padre sea un epic) sin escribir. Se corrige hasta
   que pase.
3. Lo mismo sin `-Simular`: imprime `nuevo-1 = FIN-n`, una línea por enlace y la línea de
   `verificar` de cada issue creado. Ninguna puede tener `ERROR` (criterios que no salieron como
   casillas, un `## Depende de` que no coincide con los `is blocked by`): si alguna lo tiene, se
   corrige con `descripcion` o `enlazar` y se vuelve a correr `verificar`. Si falla a mitad, el
   mismo comando retoma desde `<ruta>.hecho`.
4. Para enlazar el issue en curso con uno existente (al cerrar, por *El contrato*), basta
   `jira.ps1 enlazar <el que bloquea> <el bloqueado>`.
5. Decir en chat el orden de ejecución que queda, sacado de los enlaces y con las bloqueadoras de
   otros epics o del otro repo («en `financeapp-bk`: FIN-n; después, en `financeapp-fr`: FIN-m»).
   **Avisar si un issue en `Por hacer` quedó bloqueado por uno en `pendiente`**: no se
   puede tomar, y el usuario decide si sube la bloqueadora o baja
   la otra.
6. Si los issues salieron de un encargo del usuario, el chat cierra con el bloque **Para la raíz**
   (*Un lote que sale de un pedido*).

## Un lote que sale de un pedido

Los issues que salen de un mismo encargo nuevo del usuario son un lote, aunque sea uno solo: van en
`Por hacer` y llevan lo que `crear-tareas` le pone a los suyos desde la raíz (`lote-…`, `## Riesgo`
si aplica y `## Validación del usuario`). Un hallazgo técnico diferido durante `aplicar.md` (paso
10) no es de ningún lote aunque el usuario diga «crea una tarea y luego lo solucionamos»: va en
`pendiente`, lleva `Origen:`, `Reproducido:`, `Cuándo le pasa a un usuario:` y `Si no se hace:`, y
no lleva etiqueta `lote-…`.

- **Etiqueta.** Cada issue lleva en la cabecera `etiquetas: lote-AAAA-MM-DD-bk`, con la fecha del
  pedido; en una `Tarea`, junto a la suya (`etiquetas: deuda-tecnica, lote-AAAA-MM-DD-bk`). El lote
  se identifica por ella y no por el epic, porque cruza epics: *Validación del lote* de
  `entregar.md` la usa para juntar las pruebas.
- **El pedido literal va una sola vez**, en el primer issue del lote. Los demás dicen «Encargo del
  DD-MM-AAAA, registrado en <alias del primero>» y qué hallazgo de la revisión resuelven. En los lotes de
  FIN-285 a FIN-306 el dictado se copió tal cual en 16 de los 22 issues.
- **`## Riesgo`**: el ítem de *Riesgo* de `entregar.md` que el issue va a tocar, si ya se ve al
  crearlo (un esquema, la seguridad, un contrato que consume el front, el despliegue); si no se ve
  ninguno, la sección se omite. Un issue que cambia esquema o formato de datos dice ahí qué pasa
  con las filas que ya existen en Neon.
- **`## Validación del usuario`** va en cada issue que el usuario puede probar, y se omite en los
  demás. Son dos listas cortas: `Antes del pase` (en local, antes de pasar a `main`) y
  `Después del pase` (lo que solo se prueba desplegado, como Telegram). Una lista vacía se escribe
  `- ninguna`.
- **Más de tres issues** se muestran en chat y esperan el visto bueno antes de `crear-lote` (*Un
  encargo que llega suelto* de `proponer.md`).
- **Para la raíz.** Al terminar de crear, el chat cierra con un bloque **Para la raíz**: por epic,
  las claves nuevas en orden y las decisiones del usuario con su fecha, listo para pegar en una
  sesión de la raíz, que es la que edita `## Decisiones`, `## Flujo` y `## Pedidos`. Sin ese
  bloque las decisiones viven solo en las tareas, como cinco del lote de FIN-285 a FIN-306, y
  ningún epic nombra los issues.

Los epics vigentes salen de `project = FIN AND issuetype = Epic AND statusCategory != Done` (campos
`summary` y `labels`).

## Dependencias y orden

Antes de redactar un issue, se cruza con las tareas abiertas de su epic
(`parent = FIN-x AND statusCategory != Done`) y con las de otros epics que toquen lo mismo
(`project = FIN AND issuetype != Epic AND statusCategory != Done AND text ~ "<palabra clave>"`, una
consulta por palabra clave: la ruta, la tabla, el archivo), con `summary`, `status` y `components`.
Las coincidencias se leen antes de decidir, todas en una llamada, con
`jira.ps1 leer FIN-a FIN-b -Campos description,issuelinks`, que trae su texto y sus enlaces. Las
dos consultas incluyen los issues del otro repo.

**Es dependencia** —enlace `Blocks` y línea en `## Depende de`— cuando el issue:

- consume un endpoint, campo, código de error, tabla, función o script que otro crea o cambia;
- usa una parte del contrato que otro reescribe, **aunque sea solo texto** (ver *El contrato*);
- necesita algo que otro decide (una tarea de definición) o deja listo (despliegue, secreto,
  variable, dominio);
- cambia el mismo archivo o tabla que otro y supone el estado que ese deja.

**No es dependencia** el origen («surgió en FIN-n»), una mención de contexto ni dos issues del
mismo tema que se pueden cerrar en cualquier orden.

- **Si no está claro si hay dependencia, se pregunta.** Nunca se escribe que un issue «no bloquea»
  a otro ni se omite el enlace por suponerlo: así se perdió la dependencia de FIN-50 hacia FIN-49.
- La dependencia va en los dos sentidos: un issue nuevo —o, al cerrar, el que está en curso—
  puede bloquear a uno existente, también del otro repo. Se crea el enlace y se dice en chat. Enlazar no cuenta como modificar ese issue:
  su descripción no se toca, así que su `## Depende de` queda sin la línea nueva. Se dice en chat
  para que la raíz la agregue en *Revisar dependencias* de `crear-tareas`. Ver `design.md` de
  `fin-81-tareas-jira-dependencias`.
- Se revisa que los enlaces no formen un ciclo.

### El contrato

Un issue que cambia un archivo de `docs/api/`, aunque sea solo texto, **bloquea a los issues
`Frontend` abiertos que usan esa parte**: la copia `financeapp-fr/docs/api/` tiene que reflejarla.
Para saber si el front la usa:

1. `project = FIN AND component = Frontend AND statusCategory != Done AND text ~ "<ruta>"`.
2. Si `../financeapp-fr` existe, buscar la ruta en su `src/`, solo leyendo.
3. Si con eso no se puede decidir, se pregunta.

Si el front la usa y no hay ningún issue `Frontend` abierto que la cubra, se crea con este mismo
procedimiento el issue `Frontend` que trae la copia con `npm run sincronizar-contrato` y ajusta lo
que use la parte que cambió, en el epic del issue del back, en `pendiente` y bloqueado por él.

**Salvo que el cambio sea solo de texto**: sin campos, tipos, valores ni códigos nuevos, y sin que
el front tenga que mostrar algo distinto. Entonces no se crea el issue `Frontend`: la sincronización
va como comentario en el siguiente issue `Frontend` abierto del epic, o, si no hay ninguno, como
viñeta de **Pendiente para ti** (*En chat* de `entregar.md`). FIN-276 y FIN-280 solo trajeron la
copia y fijaron con tests lo que el chat ya hacía.

Se aplica al crear, si el issue ya dice qué parte del contrato cambia, y otra vez al cerrar (paso
9), si el change terminó tocando el contrato.
