# Consumir, tomar, proponer y aprobar (pasos 1 a 4)

Con el aprobado del paso 4 la sesión corta: la implementación sigue en una sesión nueva, con
`aplicar.md`.

## 1. Consumir

`jira.ps1 buscar 'project = FIN AND component = Backend AND issuetype != Epic AND status = "Por hacer" ORDER BY priority DESC, key ASC' -Campos summary,issuetype,priority,labels,parent -Max 5`.
Mostrar las candidatas con clave, título, tipo, prioridad y epic. Si el usuario pidió "la
siguiente", tomar la primera; si no, esperar a que elija.

La clave desempata dentro de un mismo nivel de prioridad, y hace falta porque la mayoría de los
issues comparten prioridad: sin ella, "la siguiente" no es una pregunta con una sola respuesta.

### Qué significa cada prioridad

| Nivel | Cuándo | Cuántas esperar |
|---|---|---|
| `High` | Sale primero: un bug, una corrección urgente, o que el usuario diga que esa va antes que las demás. | Pocas; lo normal es una |
| `Medium` | **El valor por defecto de todo issue nuevo.** El trabajo ordinario de cada tema. | La mayoría |
| `Low` | Accesorio. Se hace cuando no queda nada en `Medium`. | Las que sobran |

`Highest` y `Lowest` existen en Jira y no se usan, a propósito: un nivel nuevo se infla igual que el
anterior si no hay una regla de uso, y `High` con la regla escrita ya cubre el caso de "esta va
primero". Si la mayoría de los issues tomables acaba en `High`, la prioridad dejó de discriminar: se
recalibra, no se agregan niveles.

`jira.ps1 leer FIN-n` del elegido, para leer `## Contexto`, `## Criterios de aceptación`, sus
enlaces, su componente y sus comentarios. `getJiraIssue` (en markdown, con
`fields: ["summary", "description", "parent", "issuelinks", "components"]`) queda solo como respaldo,
cuando el script no puede correr (*Sin `jira.ps1`* de `jira-falla.md`).

**Si los criterios no permiten decidir cuándo el issue está hecho, no lo tomes.** Deja la duda en un
comentario (`jira.ps1 comentar`), mantén el estado en `Por hacer` y dilo en chat.

**Si el issue crea o cambia una tabla, un campo del API o un valor de enum y no trae
`## Modelo de datos` o `## Contrato`, o deja esa decisión para el change, tampoco lo tomes.** Se
hace lo mismo: comentario, estado y chat. El modelo y el contrato se deciden en la raíz con el
usuario; el change los implementa.

### El epic de la tarea

Después, `jira.ps1 leer FIN-e -Campos description,labels` del epic (`parent`), para leer sus
`## Decisiones`, `## Fuera de alcance`, `## Flujo` y `## Pedidos`. Ahí está lo acordado con el usuario para todo el
tema, y la tarea no lo repite. El flujo dice qué otras tareas del tema hay, en los dos repos, y en qué
orden; los pedidos, lo que dijo el usuario con sus palabras.

**Si un criterio de la tarea choca con una decisión del epic, no la tomes.** Deja un comentario que
cite el criterio y la decisión, con su fecha, mantén el estado y dilo en chat. Resolver el choque es
refinar el tema, y eso se hace desde la raíz, no aquí.

Un epic migrado de Notion puede no tener esas secciones, o tener la etiqueta `por-refinar`. Eso no
bloquea: sin decisiones no hay choque. Se menciona en el resumen del paso 4.

### Dependencias entre issues

El orden que da la consulta —prioridad, luego clave— no conoce las ataduras reales. Un issue declara
lo que tiene que estar cerrado antes con enlaces `is blocked by`, y lo repite como texto en su
`## Depende de`:

```markdown
## Depende de
- FIN-44 — confirma los parámetros de TLS que este archivo tiene que escribir
```

**Antes de tomar un issue, revisar los dos.** El estado de los que lo bloquean se pide en una sola
llamada, `jira.ps1 estado FIN-a FIN-b`, no con un `leer` por cada uno. Si alguno no está en
`Por revisar` o `Listo`, no lo tomes: dilo en chat y ofrece el que lo desbloquea. Una dependencia
escrita como "FA-n (entregada, queda en Notion)" ya está cumplida.

Las claves `FIN-n` de `## Depende de` y los `is blocked by` tienen que coincidir uno a uno. **Si no
coinciden, dilo en chat antes de transicionar**: qué claves están solo en el texto y cuáles solo en
los enlaces. Para decidir si el issue está bloqueado se usa la unión de los dos lados; si todos
están cerrados, se sigue. No se corrige ninguno de los dos lados: no se sabe cuál está mal, y lo
arregla la auditoría *Revisar dependencias* de `crear-tareas` desde la raíz.

### Un issue que no es de este repo

El filtro de la consulta no protege cuando el usuario nombra el issue por su clave ("toma la
FIN-n"), y el usuario puede equivocarse de número. **Antes de tomar cualquier issue, comprobar que su
componente sea `Backend`.** Si es `Frontend`, o no tiene componente, no se toma ni se toca: ni
estado, ni comentario, ni rama. Decirlo en chat —el issue es del front y se resuelve desde
`financeapp-fr`— y ofrecer las candidatas de backend. Aunque el usuario insista, desde aquí no se
resuelve: si en realidad necesita algo del API, lo que corresponde es un issue nuevo con componente
`Backend`, no tomar el del front.

Si la clave es de un epic, tampoco se toma: un epic no se implementa. Se ofrecen sus tareas de este
repo, con `parent = FIN-x AND component = Backend AND statusCategory != Done`.

### Un encargo que llega suelto

Si el usuario pide algo para este repo sin clave —un mensaje, lo que salió de una conversación—,
primero se registra como issue en `Por hacer`, con componente `Backend` y el epic de su tema como
`parent` (ver `crear-issue.md`). El texto **tal como llegó** va bajo `## Contexto`, después de la
línea que nombra el epic, y los criterios que se puedan deducir van bajo
`## Criterios de aceptación`. El epic se elige entre los vigentes. **Si ninguno encaja, se
pregunta**: este repo no crea epics, así que un tema nuevo se abre desde la raíz con `crear-tareas`.
Lo que no se pueda deducir también se pregunta antes de seguir. Sus dependencias se resuelven con
*Dependencias y orden* (`crear-issue.md`) antes de crearlo. Después se toma como cualquier otro.

Todo issue de un encargo del usuario lleva lo de *Un lote que sale de un pedido* de
`crear-issue.md`: la etiqueta del lote, `## Riesgo` y `## Validación del usuario`, y al terminar de
crear, el bloque **Para la raíz**.

**Si del pedido salen varios issues** —una revisión con «ejecuta todos», una lista de arreglos—, el
texto tal como llegó va una sola vez, en el primero. Si son más de tres, antes de `crear-lote` se
muestra en chat la tabla del lote (alias, `summary`, tipo, estado y de cuál depende) y, de los que
lo traen, su `## Contrato` y su `## Modelo de datos`, y se espera el visto bueno. Con tres o menos
se crean sin esa espera. Los lotes de FIN-285 a FIN-306 se crearon 3 y 6 minutos después de la
respuesta del usuario, sin mostrarlos.

Creado el lote, se dice el orden y se toma el primero con el flujo normal: proponer, aprobado, corte
y «aplica fin-<n>-<slug>» en sesión nueva. «Ejecuta todos» y «aplica todo» piden el trabajo, no
eligen cómo llevarlo: **la sesión no pregunta el ritmo ni propone seguir sin parar**, ni como
opción ni como recomendación. El modo continuo (`continuo.md`) entra solo si el usuario lo pide con
sus palabras; un «sí» a una opción que la sesión propuso no cuenta como ese pedido.

## 2. Tomar

```powershell
pwsh -NoProfile -File ../.claude/scripts/jira.ps1 tomar FIN-<n>
```

Lo pasa a `En curso`. Solo un issue de backend en curso a la vez: si hay otro, `tomar` lo nombra y
no transiciona; se avisa y se pregunta antes de tomar el nuevo, y con el sí se repite con `-Forzar`.
Un issue en `pendiente` que el usuario aceptó tomar va con `-Pendiente`, que lo pasa antes por
`Por hacer`.

La rama se crea desde `dev` en este paso, no al entregar: el change vive en la rama desde el primer
archivo. Una sola orden:

```powershell
pwsh -NoProfile -File ../.claude/scripts/rama-tarea.ps1 -Clave FIN-<n> -Slug <slug>
```

Pasa a `dev`, hace `pull --ff-only`, crea `feature/fin-<n>-<slug>` y el change vacío
`fin-<n>-<slug>` (`openspec new change`). Si `dev` tiene commits locales sin subir, los lista y para
con código 2 sin crear la rama, porque la rama los llevaría al PR de la tarea: se pregunta si van en
ese PR (se repite con `-ConLocales`) o si el usuario sube `dev` antes (se repite después). La
respuesta se anota para la entrega. En FIN-38 se detectó al entregar, con el trabajo hecho; en el
front, el PR de FIN-296 subió tres commits ajenos junto con el de la tarea.

## 3. Proponer

El change se llama igual que la rama sin el prefijo: `fin-<n>-<slug>`.

1. `/opsx:explore` (skill `openspec-explore`) es **obligatorio** ante un reporte de comportamiento
   ambiguo, un bug sin reproducir (`Reproducido: no`, o sin pasos en su `## Contexto`) o un issue con
   más de una lectura posible. En esos casos, la pregunta al usuario va antes de proponer: qué vio,
   dónde y qué le molesta. Fuera de ellos es opcional, si el área a tocar no es evidente: proponer ya
   lee el código.
2. `/opsx:propose fin-<n>-<slug>` (skill `openspec-propose`). El change ya existe vacío, de
   `rama-tarea.ps1`: la skill lo continúa, sin preguntar si se crea otro. La entrada es el `## Contexto`, el
   `## Modelo de datos`, el `## Contrato` y los `## Criterios de aceptación` de la tarea, más las
   `## Decisiones`, el `## Fuera de alcance` y los `## Pedidos` de su epic. Cada criterio termina como
   requisito con sus escenarios en la delta de spec, o queda explicado en `proposal.md` si no es
   comportamiento. Las decisiones del epic acotan el diseño, y lo que el epic deja fuera de alcance
   queda fuera del change. Un pedido que toca esta tarea y ningún criterio cubre se dice en el resumen
   del paso 4. El change aplica el modelo y el contrato de la tarea como ya decididos. Si al proponer
   aparece que hace falta otra forma, se para y se dice en chat: no se elige en `design.md`.
   **Un caso del mismo mecanismo que el issue no va al `Fuera de alcance` del change por cuenta
   propia**: en el paso 4 se pregunta si entra en este issue o queda como issue nuevo en `pendiente`
   (paso 10 de `aplicar.md`). FIN-278 salió del `Fuera de alcance` de FIN-275 y FIN-277 del de
   FIN-274.
3. **Lo que se aclare en el chat se escribe en los artefactos.** Un alcance que solo se dijo
   conversando —como el de FA-55, que no estaba en la tarea— no existe para el siguiente que lea.
4. **`tasks.md` lleva el mapa de archivos**: cada tarea nombra los archivos y los métodos que crea o
   toca, con lo que esta sesión ya exploró. Ni la sesión que coordina la implementación ni el
   `aplicador` vuelven a explorar: parten de ese mapa. Un grupo que cambia un record, un DTO o
   una firma usada en muchos archivos lleva bajo su encabezado `Arrastra: <Tipo>, usado en <N>
   archivos` (`git grep -lw <Tipo> -- src | wc -l`): los tests y constructores que arrastra no
   salen en el mapa uno por uno, y *Por tramos* de `aplicar.md` los cuenta para cortar.
5. **Transiciones de estado.** Si el change agrega o cambia una (aprobar, confirmar, convertir),
   `design.md` dice qué pasa en cuatro casos borde, una línea por caso o «no aplica» con el porqué:
   una escritura concurrente sobre la misma fila; una fecha comparada en la zona del usuario (por
   día local, no por instante); una referencia que se desactiva entre el guardado y la transición;
   un lote que falla a medias. Son los cuatro bugs que `code-review` encontró en FIN-266.
6. `openspec validate fin-<n>-<slug>` en verde y sin warnings. Un requirement que pasa de 500
   caracteres («Requirement text is very long») se acorta: sus ejemplos y casos borde pasan a
   escenarios, o se parte en varios requirements con una conducta cada uno. Un requirement
   MODIFIED también se acorta si termina en más de 500, aunque ya lo fuera: se está reescribiendo
   entero. `validate` no lo mide; se mide así, sobre el delta:

   ```bash
   awk '/^#+ /{if(s&&n>500)print n" "h; s=0} /^### Requirement:/{h=$0;n=0;s=1;next} s&&NF{n+=length($0)+1} END{if(s&&n>500)print n" "h}' openspec/changes/fin-<n>-<slug>/specs/*/spec.md
   ```

   Sin salida, ninguno pasa. Cuenta bytes, así que con tildes sobreestima un poco. El resto de la
   spec archivada no se toca.

**Sin deltas (`skip_specs: true` en `.openspec.yaml`) solo en tres casos**: el *Ciclo reducido*,
una corrección cuya spec ya decía el comportamiento (*Corregir una tarea ya entregada* de
`aplicar.md`), y una `Tarea` con etiqueta `deuda-tecnica` que no cambia ningún comportamiento
observable ni el contrato. Esta última lleva `design.md`, y el resumen del paso 4 lo dice con el
motivo. Si al implementar aparece un cambio observable, se completa la delta antes de archivar.
FIN-292 salió así sin que estuviera escrito: lo decidió la sesión.

Las reglas de cada artefacto están en `openspec/config.yaml`; no se repiten aquí.

**Se lee por sección.** `AGENTS.md` ya está cargada en la sesión: no se relee. Las specs
(`transacciones` mide 66k caracteres) se leen por partes: primero los encabezados
(`grep -n "^### Requirement"`, `grep -n "^#"`), después `Read` con `offset` y `limit` sobre la
sección que toca el issue. El código se ubica con `grep -n` antes de leerlo, y se lee el rango, no el
archivo con `cat -n`. Nunca varios archivos concatenados en un solo `cat`, ni un change archivado
entero. Todo lo que se lee aquí se paga en cada turno que queda de la sesión.

El contrato del API está en `docs/api/` del back: un archivo por recurso (`cuentas.md`,
`transacciones.md`…), `generalidades.md` con la autenticación, los errores, CORS y lo que el API
todavía no tiene, y `contrato-api.md` como índice, con una fila por endpoint y el archivo que lo
describe. Se busca la ruta en el índice (`grep -n "/api/accounts" docs/api/contrato-api.md`) y se
lee solo ese archivo; el más grande, `transacciones.md`, mide 24k. `docs/api/` del front es una
copia que se trae con `npm run sincronizar-contrato` y no se edita a mano.

### Skills de dominio por grupo

Cada grupo de `tasks.md` nombra las skills que la implementación tiene que cargar. Sus
descripciones se disparan con "diseñar" o "configurar", no con "implementar FIN-n", así que sin
esa línea no se leen: el constructor manual en todos los beans (corregido en el PR #16) salió de
ignorar `java-architect`, que pedía `@AllArgsConstructor` desde antes del primer commit.

| Si el grupo crea o cambia… | Nombrar |
|---|---|
| Un puerto, caso de uso, adapter, controlador, record de dominio o DTO nuevos, o su forma | `java-architect` |
| `ErrorCodes`, `ErrorCategory`, `DomainException`, `WebExceptionHandler` o errores en la cadena reactiva | `java-exceptions` |
| `SecurityConfig`, JWT, Basic, CORS o rutas protegidas | `java-security` |
| `LoggingFilter`, `ReactorMdcHook`, MDC o niveles de log | `java-logging` |
| Cualquier archivo de `bruno/` | `bruno-cli` |

Si el issue es un bug, su causa raíz se busca al proponer, con `java-debugging`, y queda en
`design.md`; el grupo arranca con el test que lo reproduce. Solo se omite la skill si el
`## Contexto` del issue ya trae la reproducción y la causa con su archivo: entonces la causa se cita
en `proposal.md` y el test de arranque la comprueba.

`java-testing` no se nombra: el `aplicador` la trae precargada. Una fila cuenta cuando el grupo
cambia algo de lo que la skill decide, no cuando solo mueve, renombra o junta lo que ya existe
siguiendo una regla de `AGENTS.md`: un refactor que fusiona ports por controller no nombra
`java-architect`, y uno que no toca errores no nombra `java-exceptions`. Si el grupo no toca nada
de la tabla, no nombra ninguna.

## 4. Aprobar

Mostrar en el chat un resumen de la propuesta —el porqué, las decisiones del epic que aplica, los
requisitos con sus escenarios, lo que queda fuera de alcance y la lista de tareas— con la ruta del
change, y **esperar la aprobación explícita del usuario**. Si el epic no tiene `## Decisiones` o
lleva `por-refinar`, decirlo aquí. Si la tarea trae `## Modelo de datos` o `## Contrato`, el
resumen confirma en una línea aparte que el change los aplica sin cambios. Los ajustes que pida se hacen con `/opsx:update` (skill
`openspec-update-change`) y se vuelve a mostrar lo que cambió.

**Cada cosa que queda fuera de alcance sale en el resumen con su destino**, y el usuario aprueba la
exclusión con él. Cada una va como «<lo que queda fuera>. <destino>», y el destino es uno de tres:

- la clave del issue que la recibe; si no existe, se crea con el paso 10 de `aplicar.md` cuando el
  usuario lo aprueba;
- «fuera de alcance del epic FIN-<e>», si lo dice el `## Fuera de alcance` del epic;
- «Descartado al proponer: <motivo>», cuando no deja trabajo pendiente. La frase va literal.

La viñeta queda escrita con esa misma forma en `proposal.md`: la sesión que entrega la copia tal
cual a `## Fuera de alcance` del PR, y `entregar.ps1` rechaza la que no trae una clave ni esa frase. En FIN-287 y
FIN-288 se aprobaron exclusiones sin destino, y al entregar se borraron o se cambiaron por «Nada.»
para pasar el script.

Única excepción: que el usuario haya aprobado de antemano en el mismo pedido ("propón e implementa
sin parar"). Aun así el resumen se muestra. Vale para una tarea; para varias seguidas, `continuo.md`.
La sesión no ofrece ninguna de las dos ni pregunta el ritmo: un «sí» a una opción que ella propuso
no cuenta como pedido del usuario.

**El aprobado es una respuesta al resumen**: «aprobado», «sí» o una opción elegida. Un «continúa» o
un «sigue» después de una pregunta cerrada sin responder, de una interrupción o de un corte no
aprueba: retoma hasta la espera pendiente y la vuelve a mostrar en una línea, con las preguntas que
quedaron abiertas. En FIN-291 un «continua» tras un corte por límite se tomó como aprobado y dio
por respondida una pregunta sobre el contrato.

Esta es la única espera del ciclo. La entrega del paso 8 sigue sin esperar revisión.

**Con el «aprobado», se corta.** Antes, comprobar que lo aclarado en el chat esté escrito en los
artefactos (paso 3.3): la sesión que sigue y el `aplicador` solo leen el change. Después, en chat:

> Aprobado. Abre una sesión nueva (`/clear`) y escribe `aplica fin-<n>-<slug>`.

Se corta siempre, también con una tarea pequeña: la sesión que coordina la implementación arranca
con el change (unos 60-80k) en vez de con todo lo explorado al proponer (unos 180k), y esa
diferencia se paga en cada uno de sus turnos. Además, si la aprobación tarda más de una hora, el
caché expira y el contexto entero se vuelve a escribir al doble de precio; una sesión nueva lo
evita. Con la excepción de arriba («propón e implementa sin
parar») o en el *Ciclo reducido* se sigue con el paso 5 de `aplicar.md` en la misma sesión.

## Ciclo reducido

Para documentación o sincronización sin código de producto. No se decide a juicio: entra solo si, al
tomarla, se cumple todo esto:

- El issue es `Tarea` con etiqueta `documentacion`.
- No trae `## Riesgo`, `## Modelo de datos` ni `## Contrato`.
- Todo lo que va a tocar está bajo `docs/`, sin `docs/database/`.

Cambia esto; lo demás sigue igual:

- **Paso 3**: el change es `proposal.md` y `tasks.md`, sin `design.md` ni deltas, con
  `skip_specs: true` en `.openspec.yaml`. `openspec validate` en verde y sin warnings.
- **Paso 4**: se aprueba igual, pero no se corta: la sesión tiene poco contexto y no hay `aplicador`.
- **Paso 5**: esta sesión edita y marca las casillas, sin `aplicador`.
- **Paso 6**: `verificar`, sin cambios, y sin `code-review` antes de archivar: es `Riesgo: ninguno`.
- **Paso 8**: con `Riesgo: ninguno`; `## Specs` de `pr.md` lleva «Sin cambios de
  spec.».

Si hace falta tocar algo fuera de esas rutas, se sale del ciclo reducido: se dice en chat, se completa
el change y se sigue el ciclo normal.
