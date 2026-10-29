# Retomar, implementar, verificar y archivar (pasos 5 a 7)

## Retomar un change aprobado

Es la entrada normal de la implementación: la sesión que propuso corta con el aprobado (paso 4 de
`proponer.md`) y esta arranca con «aplica fin-<n>-<slug>», «aplica FIN-n» o «retoma FIN-n». Sirve
igual para seguir un change que quedó a medias. Desde aquí, esta sesión coordina hasta la entrega.

1. `jira.ps1 buscar 'key = FIN-n' -Campos status,components`: tiene que estar `En curso` y ser
   `Backend`. Si no, no es un retomar: se sigue el ciclo desde el paso 1 (`proponer.md`).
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

## 5. Implementar

Esta sesión no implementa: lanza el subagente `aplicador` (`.claude/agents/aplicador.md`, Sonnet
high) un tramo a la vez y verifica con el paso 6 al cerrar cada uno. Los turnos de edición y de
tests quedan en el subagente; aquí quedan el change y las decisiones sobre lo que reporte.

### Por tramos

1. Las casillas sin marcar de los grupos de implementación de `tasks.md` van en tramos (normalmente
   1 a 3), en orden y sin partir un grupo. El grupo de verificación no va en ningún tramo: es el
   paso 6.
   - Hasta unas 8 casillas, un solo tramo.
   - Con más, se juntan grupos seguidos hasta unas 8 casillas por tramo.
   - Un grupo pesado va solo en su tramo: cambios en lote sobre muchos archivos (`bruno/`,
     `docs/database/`), una migración, o uno que crea muchos archivos nuevos.
   - Más de unas 24 casillas es un change demasiado grande: se le dice al usuario antes de lanzar
     el primer tramo.

   Cada tramo cuesta unos $0,40 fijos (arranque del aplicador, turnos de esta sesión, `verificar`) y
   un turno con mucho contexto cuesta apenas un 50% más que uno al principio: partir de más cuesta
   más de lo que ahorra. El corte sirve para verificar temprano y no pasar de ~60 turnos por tramo.
2. Por cada tramo, `Agent` con `subagent_type: aplicador` y un prompt con el change y el rango
   («fin-<n>-<slug>, grupos 4 a 6»). Si el tramo toca `bruno/`, el prompt lleva también lo que dice
   la memoria `convencion-coleccion-bruno`: el subagente no carga las memorias de la sesión. Desde
   el segundo tramo, lleva además en 2 a 4 líneas, sacadas de los reportes anteriores, lo que
   dejaron los tramos previos y este usa (clases o archivos creados, nombres de claves o códigos):
   así el aplicador no lo redescubre. Un tramo a la vez, nunca en paralelo: comparten el working
   tree y `tasks.md`.
3. Con el reporte:
   - **Bloqueos**: si el diseño no alcanza, esta sesión corrige el change con `/opsx:update` y
     relanza el tramo; sigue desde la primera casilla sin marcar.
   - **Desvíos**: uno que se aparta de lo aprobado se dice en chat; no se acepta en silencio.
   - **Descubrimientos**: se deciden con el paso 10.
   - **Skills cargadas**: se anotan para el `## Skills cargadas` del PR.
   - **Procesos**: si quedó alguno abierto, se le da al usuario `! taskkill //F //T //PID <pid>`
     por cada uno antes de verificar.
4. Paso 6 sobre el tramo. Con verde, el tramo siguiente; tras el último, el paso 7.

El trabajo queda en el working tree de la rama; no se commitea a medias.

### Dentro del tramo

Lo sigue el `aplicador`. `openspec-apply-change` recorre `tasks.md` y marca cada casilla, solo las
del rango del tramo. La disciplina dentro de cada tarea no la da OpenSpec: la da la guía de `apply`
de `openspec/config.yaml`, que también dice cómo leer y editar sin gastar de más, y estas skills:

- `java-testing` para el ciclo RED-GREEN-REFACTOR y la ubicación de los tests por capa hexagonal.
- **Las de dominio que nombra cada grupo de `tasks.md`, y solo esas**, con `Skill` antes de su
  primera tarea. Un grupo que no nombra ninguna no carga ninguna. Si al implementar aparece algo de
  una skill que el grupo no nombró —un `ErrorCodes` nuevo que nadie previó—, se carga en ese
  momento. Las reglas de la skill ceden ante `AGENTS.md` y `.claude/rules/` cuando chocan.
- Si el issue agrega o cambia endpoints, el request de `bruno/` con su bloque `runtime.assertions`
  se escribe **en el mismo ciclo RED**, fallando antes de que exista el endpoint, con la convención
  de la memoria `convencion-coleccion-bruno` que trae el prompt.
- Si apply revela que el diseño no alcanza, se para y se reporta: el change lo corrige la sesión
  que lanzó el tramo. No se implementa algo distinto de lo aprobado sin decirlo.

### Verificaciones manuales

Si el change pide una verificación manual —el modelo real de `integracion-llm`, una sección de
`docs/verificaciones-manuales.md`, la app levantada en otro puerto, consultas a la base local—, se
hace **al final**, después del paso 6 en verde, con `Agent` `subagent_type: probador`
(`.claude/agents/probador.md`, Sonnet high). El prompt lleva el change, qué comprobar (los criterios
o el grupo de verificación de `tasks.md`) y lo que dice la memoria `front-usa-base-local`: el
subagente no carga las memorias de la sesión. Esta sesión no corre esas comprobaciones: solo lee el
reporte.

Si el reporte trae fallas, se relanza el `aplicador` con el hallazgo, después el paso 6, y el
`probador` una sola vez más. Si sigue fallando, se para y se le dice al usuario qué falla. Lo que la
prueba encuentre no se corrige editando desde esta sesión, tampoco los datos de `docs/database/`.
Los bloqueos del reporte (la app que no arranca, sin clave del modelo) se le dicen al usuario. Si
trae procesos que quedaron abiertos, se le da al usuario el comando para cerrarlos
(`! taskkill //F //T //PID <pid>`) antes de seguir con el paso 7.

## 6. Verificar

Al cerrar cada tramo, con la skill `verificar`, que corre `.\gradlew.bat build` y
`verificar-bruno.ps1 -RecargarDatos` en el subagente `verificador` (Haiku) y devuelve los conteos.
La sesión no corre esos comandos por su cuenta: el subagente le ahorra a Opus leer sus salidas.
Bruno va **siempre**, no solo cuando el issue toca endpoints. Es la única capa que ejerce el SQL de
las vistas y la base real, así que un issue que cambie una consulta, el esquema o el escenario de
datos sin pasar por aquí se cierra sin verificar.

Si vuelve en rojo, la corrección es acotada:

1. Se relanza el `aplicador` sobre el mismo tramo, con el reporte de `verificar` en el prompt (qué
   falla, con su archivo y su aserción). Arregla todo lo reportado y se verifica una vez.
2. Si lo mismo sigue rojo, la segunda ronda es de esta sesión, con `java-debugging` (sube el turno
   a Opus high), y se verifica una vez.
3. Si aun así sigue, se para y se le dice al usuario qué falla, qué se intentó y qué decisión hace
   falta.

No se itera hasta verde, y un fallo nuevo que aparezca en la re-verificación no abre otra ronda: se
reporta. Un bloqueo —`bru` fuera del PATH, la base que no es la local, la app que no levanta— se
reporta al usuario, no se omite.

Los conteos de la última corrida se anotan para el cuerpo del PR del paso 8. Este proyecto **no
tiene checkstyle ni linter**: no reportes un paso de lint que no corrió.

**Sin verde no se pasa al tramo siguiente ni al paso 7.** No se cierra un issue con tests rojos ni
con una corrida de `bru` que no se ejecutó. Para el paso 7, además, todas las casillas de `tasks.md`
tienen que estar marcadas.

## 7. Archivar

`/opsx:archive fin-<n>-<slug>` (skill `openspec-archive-change`) **en la misma rama**, antes del PR:
la delta se fusiona en `openspec/specs/` y el change pasa a
`openspec/changes/archive/<fecha>-fin-<n>-<slug>/`. Se archiva dentro del PR porque aquí el merge a
`dev` es inmediato; esperar al merge, como recomienda OpenSpec, no protegería nada.

Revisar el diff de `openspec/specs/`: es lo que va a leer el siguiente. Si la delta toca una
capacidad que describía una memoria de Claude (`contrato-alta-lote`, por ejemplo), esa memoria se
borra en este paso y su índice se actualiza: la spec la reemplaza.

Después, seguir con `entregar.md`, en la misma sesión.

## 10. Descubrimientos — un issue, un resultado

**Nunca agrandes el issue en curso.** Si durante la implementación aparece algo que sus criterios de
aceptación no cubren —parametrizar los mensajes del bot, un filtro de seguridad contra inyección,
cualquier pieza que sea un feature en sí misma— se crea un issue nuevo, no se mete en este.

El discriminador es una sola pregunta:

> **¿Puedo dejar este issue en verde y cerrado sin eso?**

- **Sí** → issue nuevo en `pendiente` (ver `crear-issue.md`): componente del repo donde se resuelve,
  tipo correspondiente, prioridad `Medium` salvo que sea un bug o una urgencia, y bajo
  `## Contexto` **por qué surgió y en qué issue apareció**. El epic es el de la tarea en curso,
  también cuando el issue es del otro repo o es un bug. Si de verdad es de otro tema, se usa el epic
  de ese tema; si ninguno encaja, el issue no se crea, porque este repo no crea epics: va como
  viñeta de **Pendiente para ti** (*En chat* de `entregar.md`) para `crear-tareas` de la raíz,
  igual que un hallazgo de revisión. Sus dependencias
  se resuelven con *Dependencias y orden* antes de crearlo: haber surgido del issue en curso no es
  una dependencia.
- **No** —el código no compila, la suite no pasa, el endpoint queda roto sin eso— es parte del issue
  actual, y se dice explícitamente en el comentario de cierre.

Decir siempre en chat qué issues se crearon, con el orden de ejecución que queda. Que un tema crezca
mientras se implementa es la regla funcionando, no un desvío.

Un mock o stub acordado se registra igual: el issue en Jira es el registro. En la memoria solo va
la decisión de diseño, si la hubo.
