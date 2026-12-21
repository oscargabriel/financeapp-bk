# `jira.ps1`

## `jira.ps1`

`1-finanzas/.claude/scripts/jira.ps1` habla con la API REST de Jira: devuelve una línea por issue
(`clave | tipo | estado | prioridad | componente | epic | [etiquetas] | summary | bloqueada por … |
bloquea …`, solo con los campos pedidos), el issue en markdown con `leer` y una línea `ok` por
escritura. Se llama con
`pwsh -NoProfile -File .claude/scripts/jira.ps1 …` desde la raíz y con
`pwsh -NoProfile -File ../.claude/scripts/jira.ps1 …` desde un repo. `-Archivo` acepta el markdown
(`.md`) tal cual: lo convierte a ADF con `md2adf.ps1`, que vive al lado.

| Para | Argumentos |
|---|---|
| Estado de pocas claves | `estado FIN-59 FIN-60` |
| Leer un issue entero | `leer FIN-60`: summary, tipo, estado, prioridad, componente, etiquetas y padre, y después la descripción, los enlaces (con el estado y el summary del otro issue) y los comentarios en markdown. `-Campos description,labels` trae solo esos; con varias claves, una tras otra |
| El enlace de un issue, para el chat | `url FIN-60`. No se escribe de memoria |
| Buscar, o revisar dependencias | `buscar '<JQL>' -Campos summary,status -Max 5`, solo con los campos del propósito; sin `-Campos` trae `summary`, `status`, `components`, `parent` e `issuelinks` |
| Transicionar | `transicion FIN-60 21` |
| Tomar un issue | `tomar FIN-60`: lo pasa a `En curso` (31) si nadie más tiene en curso uno de su componente; si lo hay, lo nombra y no transiciona. Desde `pendiente`, `-Pendiente`, que pasa antes por `Por hacer` (21); con otro del componente en curso y el sí del usuario, `-Forzar` |
| Agregar o quitar etiquetas, conservando las demás | `etiquetas FIN-60 -Agregar descartada` / `-Quitar descartada` |
| Reescribir una descripción | `descripcion FIN-60 -Archivo <carpeta>/FIN-60.md` |
| Comentar | `comentar FIN-60 -Archivo <carpeta>/comentario.md` |
| Enlazar dos issues existentes | `enlazar FIN-59 FIN-60`: FIN-59 bloquea a FIN-60 |
| Crear issues, enlazarlos y reescribir epics en una llamada | `crear-lote <carpeta>/lote.md`, primero con `-Simular`. El formato está donde se crea: paso 6 de `crear-tareas` y `references/crear-issue.md` de cada repo |
| Comprobar issues creados o editados | `verificar FIN-126 FIN-127`: componente, epic, casillas, enlaces y si `## Depende de` coincide con los `is blocked by`. Marca `ERROR` lo que falla |

El markdown que entiende `md2adf.ps1`: `## `, `> `, `- [ ]`, `- [x]`, `- `, párrafos, `código`,
`**negrita**` y URLs; nada más. Un error de Jira sale como
`HTTP <código> en <método> <ruta>. <mensaje de Jira>` y se corrige como cualquier error. El MCP
`atlassian` es el respaldo: si el script dice que faltan `JIRA_EMAIL` o `JIRA_API_TOKEN` (variables
de entorno de usuario), o falla por otra cosa que no es un HTTP de Jira, se sigue con el MCP como
dice `references/jira-falla.md` y se avisa en chat.

Los archivos que se le pasan (`lote.md`, comentarios, mensaje de commit, cuerpo del PR) se escriben
en el scratchpad de la sesión, fuera del repo, y no hace falta borrarlos.
