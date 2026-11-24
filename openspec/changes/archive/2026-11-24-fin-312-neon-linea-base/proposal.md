# Proposal

FIN-312, del epic FIN-13 (Despliegue y operación). Encargo del usuario del 22-11-2026, al cerrar la
promoción del PR #72: «quiero reinicio completo» de Neon y compactar los update, porque «ya todo eso
se implementó».

## Why

Los cuatro updates de la promoción del PR #72 (`20261106_01`, `20261107_01`, `20261113_01` y
`20261113_02`) se aplicaron en Neon el 22-11-2026 desde el editor SQL, sin snapshot ni comparación
de esquemas: nada prueba que Neon coincida con `schema.sql`. Recrear la base lo deja igual por
construcción. Con eso, los 35 archivos de `docs/database/update/` y la línea base `69d92e1` dejan de
describir a Neon, y la comparación sigue dependiendo de un hash de commit que una reescritura del
historial puede borrar, como pasó con `00c3b63` (FIN-159).

## What Changes

- `docs/database/update/` queda con un solo archivo, `20261122_01_linea_base.sql`: un encabezado que
  dice de dónde sale (el `schema.sql` y el `seed.sql` de `dev` en `60b9045`, el mismo árbol que
  `main` en `cce04d3`) seguido de esos dos archivos copiados tal cual. Es autocontenido: construir la
  línea base no necesita `git show` ni ningún hash. Los 35 updates anteriores salen de la carpeta y
  quedan en el historial de git.
- `docs/despliegue.md`:
  - Una sección nueva, *Recrear la base*, con los comandos que corre el usuario: snapshot, `drop.sql`,
    la línea base, la tasa USD→COP real, `demo-data.sql`, `check-saldos.sql`, la comprobación de
    datos de prueba y la comparación. Deja escrito que es una excepción del usuario (22-11-2026) a
    «la base de producción ya no se recrea», como las de FIN-134, FIN-142 y la del 31-10-2026; la
    regla para las promociones siguientes no cambia.
  - *Comparar Neon con el esquema esperado* parte del archivo de línea base, sin `$base`, más los
    updates posteriores hasta `$hasta`, y sale con `SIN COMPARACIÓN` si no encuentra exactamente un
    archivo de línea base, si un script falla o si un volcado queda vacío.
  - El registro de updates aplicados arranca de nuevo con dos filas: los cuatro updates del
    22-11-2026 y la recreación, con fecha, conteos y resultado de la comparación.
  - El estado del servicio, la nota de *Crear la base desde cero* y las menciones a updates
    concretos (`20261018_01`, `20261113_01`, los ejemplos de *Aplicar un `update/` nuevo` y el
    párrafo de registros anteriores) quedan al día.
- `docs/database/modelo-datos.md`: *Comprobar que `schema.sql` y `update/` no han divergido* parte
  del archivo de línea base con las mismas fallas visibles; el árbol de *Construcción y versionado*,
  el texto que lo sigue, la viñeta de `20260905_01_baseline.sql` en *Por qué no hay Flyway* y los
  enlaces a `20261027_01` y `20261102_01` (que quedarían rotos) quedan al día.
- `.claude/rules/base-de-datos.md` y su copia en `.agents/rules/base-de-datos.md`: la línea base en
  archivo y la excepción de esta recreación.
- `tareas-jira/references/aplicar.md`: su única mención (línea 22, «un update de
  `docs/database/update/` aplicado a mano») habla de cualquier update futuro y sigue valiendo; se
  revisa y no cambia.

Sin cambios de código, de API ni de comportamiento: `skip_specs: true`. Es una `Tarea` con etiqueta
`infra`, no `deuda-tecnica`; ninguna capacidad de `openspec/specs/` describe la operación de la base,
y una delta sería un requisito inventado. Lleva `design.md` por las decisiones de la línea base.

Decisión del epic FIN-13 que aplica: «Mientras la app siga en pruebas, Neon no recibe los `update/`
en las promociones: el usuario borra y recrea las tablas con `schema.sql`, `seed.sql`, una tasa
USD→COP y la demo» (17-10-2026). Desde el 02-11-2026 `docs/despliegue.md` la reemplazó por aplicar
updates; esta recreación es una excepción puntual y la regla del 02-11-2026 sigue para las próximas.

## Capabilities

### New Capabilities

Ninguna.

### Modified Capabilities

Ninguna.

## Impact

- **Datos irreversibles (ítem 1 del riesgo)**: la recreación borra todos los datos de Neon: la cuenta
  real de pruebas, sus sesiones, su vinculación de Telegram y `registration_allowlist`. La demo se
  recarga. El snapshot previo es la única vuelta atrás.
- **Despliegue (ítem 5)**: cambia el procedimiento de Neon de `docs/despliegue.md`.
- No requiere desplegar: el `schema.sql` de `dev` y el de `main` son el mismo. Mientras corre
  `drop.sql` y la línea base, el servicio responde con error.
- Sin cambios en `src/`, `bruno/` ni la base local: `cargar-datos-local.sql` no cambia.

## Fuera de alcance

- La skill genérica `base-de-datos` (`references/migraciones.md` y `references/postgres/validacion.md`)
  sigue describiendo la línea base por commit con marcadores (`<commit_base>`). Descartado al
  proponer: es la skill genérica del método, no nombra la línea base de este repo.
- FIN-159 (la comparación depende de un hash de commit) queda sin objeto con la línea base en
  archivo. FIN-159, que se descarta con el paso 11 al entregar si el usuario lo aprueba.
