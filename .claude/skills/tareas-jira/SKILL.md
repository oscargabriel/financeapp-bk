---
name: tareas-jira
description: "Trigger: «siguiente tarea», «qué sigue», «toma FIN-n», «aplica/retoma FIN-n», «implementa en continuo FIN-a, FIN-b…», «corrige FIN-n», «valida FIN-n», «cierra la tarea», o un encargo o pendiente de financeapp-bk. Lleva el issue de Jira por OpenSpec hasta la entrega y el cierre."
---

# Tareas en Jira — financeapp-bk

El tablero vive en Jira y es la fuente de verdad de **qué falta**. Cada issue se resuelve a través
de un change de OpenSpec: `openspec/specs/` dice qué hace el sistema y el change archivado guarda el
porqué. El flujo completo, sin detalles de herramienta, está en `AGENTS.md` (sección *Flujo de
trabajo*); este skill es su versión operativa para los agentes de código.

Este archivo es el núcleo: el tablero, los estados, `jira.ps1` y por dónde entrar. Cada etapa del
ciclo está en su referencia y se lee al llegar a ella, no antes: proponer no carga la entrega. Una
tarea se lleva en dos sesiones: la que propone corta con el aprobado del paso 4, y la que coordina
la implementación entra con «aplica fin-<n>-<slug>» y no carga la propuesta. Un encargo con varias
tareas se lleva igual, una por una: la sesión no pregunta el ritmo ni ofrece seguirlas sin parar.
El modo continuo (`references/continuo.md`) entra solo cuando el usuario lo pide con sus palabras.

## Por dónde entrar

| Entrada | Leer | Pasos |
|---|---|---|
| «siguiente tarea», «qué sigue», «toma la FIN-n», un encargo suelto | `references/proponer.md` | 1 Consumir · 2 Tomar · 3 Proponer · 4 Aprobar |
| «implementa en continuo FIN-a, FIN-b…», «todas seguidas», «una tras otra», «sin parar», dicho por el usuario | `references/continuo.md` | Varias tareas en una sesión, sin esperar el aprobado de cada una |
| «aplica fin-<n>-<slug>», «aplica FIN-n», «retoma FIN-n» | `references/aplicar.md` | Retomar · 5 Implementar · 6 Verificar · 7 Archivar · 10 Descubrimientos |
| «corrige FIN-n: <lo que vio>», un issue en `Por revisar` | `references/aplicar.md` | Corregir una tarea ya entregada |
| «valida FIN-n» | `references/aplicar.md` | Validar una tarea |
| Los pasos 6 y 7 en verde | `references/entregar.md` | 8 Entregar · 9 Cerrar |
| Hay que crear un issue (encargo suelto, descubrimiento, el issue `Frontend` de *El contrato*) o decidir sus dependencias | `references/crear-issue.md` | |
| Un issue queda obsoleto o sustituido (paso 11) | `references/descartar.md` | |
| `jira.ps1` o el MCP fallan, o una escritura expira | `references/jira-falla.md` | |
| Aparece una `FA-n` o una etiqueta `notion-FA-n` | `references/notion.md` | |

«siguiente tarea» y «qué sigue» solo eligen entre los issues en `Por hacer`. «toma FIN-n» sobre uno
en `pendiente` no lo toma: muestra sus líneas `Origen:`, `Cuándo le pasa a un usuario:` y
`Si no se hace:` del `## Contexto` y pregunta si se toma. Si el issue no trae esas líneas (por
ejemplo, un issue creado desde la raíz para una etapa futura), muestra su `## Contexto` tal cual y
pregunta si se toma, sin reportarlo como formato incompleto. Si el usuario responde que sí en el chat,
se sigue con el paso 1, y en el paso 2 se toma con `jira.ps1 tomar FIN-n -Pendiente`, que lo pasa
por `Por hacer` (21) antes de `En curso`. Un
issue que abrió un agente queda en `pendiente` hasta esa revisión (paso 10 de
`references/aplicar.md`).

## Dónde está el tablero

Proyecto `FIN`.

Todas las llamadas al MCP `atlassian` llevan el `cloudId` del sitio, que no se versiona: sale de la
variable de entorno de usuario `JIRA_CLOUD_ID`, junto a `JIRA_EMAIL` y `JIRA_API_TOKEN`
(`[Environment]::GetEnvironmentVariable('JIRA_CLOUD_ID', 'User')`). Si está vacía, lo devuelve
`getAccessibleAtlassianResources` del mismo MCP; se pide una vez por sesión.
Cada issue tiene una clave `FIN-n`. Úsala al referirte a una tarea en el chat, en la rama y en los
mensajes de commit.

El tablero es compartido con el front, que vive en su propio repo, `financeapp-fr`. Tiene dos capas:

| Capa | Qué es | Reglas |
|---|---|---|
| **Epic** | Un tema de la app (Finanzas compartidas, Asistente y Telegram…). Cubre los dos repos | **Sin componente.** Guarda el objetivo, `## Decisiones`, `## Fuera de alcance`, `## Flujo` y `## Pedidos`. Lo mantiene el skill `crear-tareas` de la raíz `1-finanzas`: **este repo lo lee y no edita su descripción** |
| **Tarea** (`Historia`, `Error` o `Tarea`) | Un repo, un resultado | **Componente y `parent` obligatorios.** Nombra las decisiones del epic por su clave, no las copia |

El componente de cada tarea dice dónde se resuelve: `Backend` es este repo, `Frontend` el otro.
**Este skill solo toma y modifica tareas con componente `Backend`** —un enlace `Blocks` desde o
hacia un issue que crea o tiene en curso no cuenta como modificar, ver `references/crear-issue.md`—,
y toda tarea que cree lleva el componente y el epic puestos: sin componente no aparece en la consulta
de ningún repo, y sin epic la raíz no la ve al refinar el tema.

| Concepto | En Jira |
|---|---|
| Tipo | `Historia` (feature), `Error` (bug), `Tarea` (el resto, con etiqueta `deuda-tecnica`, `infra`, `cobertura` o `documentacion`) |
| Prioridad | `High`, `Medium`, `Low` |
| Tema | Epic, como `parent` de la tarea |
| Dependencia | Enlace `Blocks` y línea en `## Depende de`, también entre epics y entre repos |

Estados, con el id de la transición que lleva a cada uno:

| Estado | Transición | Significa |
|---|---|---|
| `pendiente` | 11 | Espera una próxima etapa o una decisión del usuario. Estado inicial al crear |
| `Por hacer` | 21 | Bien definida y sin decisiones pendientes: lista para tomarse |
| `En curso` | 31 | Lo tiene este repo o el otro |
| `Por revisar` | 51 | Entregado, espera la revisión del usuario |
| `Listo` | 41 | Cerrado por el usuario, o descartado (con la etiqueta `descartada`) |

No hay sprints: `Por hacer` no lleva etiqueta. Las tareas que todavía tienen `sprint-actual` se
dejan como están.

Cada campo de Jira llega con todo su objeto REST (URLs, íconos, el issue enlazado completo): se
piden solo los campos que dice cada paso. `createJiraIssue`, `editJiraIssue`,
`transitionJiraIssue` y `addCommentToJiraIssue` del MCP devuelven el issue o el comentario enteros:
toda lectura y escritura va con `jira.ps1` (un issue entero en markdown, con `jira.ps1 leer`), y el
MCP queda de respaldo (`references/jira-falla.md`).

### `jira.ps1`

Las consultas y escrituras van con `pwsh -NoProfile -File ../.claude/scripts/jira.ps1 …`, que
devuelve una línea por issue o una línea `ok` por escritura. Sus comandos y el markdown que
entiende `-Archivo` están en `references/jira.md`; leerlo antes del primer uso en la sesión.

## Prohibiciones

- **Nunca** pasar un issue a `Listo` salvo para descartarlo (paso 11) o porque el usuario lo validó
  («valida FIN-n»). Cerrar es del usuario.
- **Nunca** borrar un issue. Lo obsoleto se descarta con el paso 11, que es reversible y localizable.
- **Nunca** modificar issues distintos del que está en curso. Cinco excepciones: crear nuevos;
  enlazar `Blocks` un issue nuevo, o el que está en curso, con uno existente, también del otro
  repo (`references/crear-issue.md`); corregir o validar uno en `Por revisar` a pedido del usuario;
  comentar un caso en el issue abierto de su mismo mecanismo (paso 10 de `references/aplicar.md`); y
  las operaciones de tablero que el usuario pida explícitamente —repriorizar un conjunto, descartar
  lo obsoleto, reordenar las tareas de un tema—, que se ejecutan y se reportan una por una.
- **Nunca** escribir que un issue «no bloquea» a otro ni omitir un enlace por suponerlo: si no está
  claro, se pregunta.
- **Nunca** crear un epic ni editar su descripción: los mantiene `crear-tareas` desde la raíz.
- **Nunca** crear una tarea sin componente o sin epic (`parent`).
- **Nunca** escribir en Notion: es histórico de solo lectura.
- **Nunca** inventar el resultado de una verificación que no se corrió.
- **Nunca** reintentar una escritura que expiró sin leer antes si se aplicó, ni implementar un
  issue que no se pudo leer (`references/jira-falla.md`).
- **Nunca** editar con `sed -i`, `perl -i` ni un script que reescriba archivos: las casillas de
  `tasks.md`, los deltas y cualquier otro archivo se editan con `Edit`, o con `Write` si el archivo
  es nuevo. `guardia.ps1` los niega; esta línea está para no gastar el turno.
