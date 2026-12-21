# Tasks

Sin cambios en `src/` ni `bruno/`: ningún grupo nombra skills de dominio. Las líneas citadas son las
de `dev` en `60b9045`. Los grupos 1 a 4 los puede llevar un `aplicador`; el 5 lo corre el usuario
contra Neon y esta sesión anota su salida. Docker Desktop abierto para 3.4 y para el paso 7 de
*Recrear la base*.

## 1. La línea base en archivo

- [x] 1.1 Sacar los 35 archivos de `docs/database/update/` con `git rm docs/database/update/*.sql`
      (`20260905_01_baseline.sql` a `20261113_02_indices_de_refresh_tokens.sql`). Verifica:
      `git status --short docs/database/update` lista 35 `D`.
- [x] 1.2 Crear `docs/database/update/20261122_01_linea_base.sql` desde Bash, sin pasar por
      PowerShell: un encabezado de comentarios SQL escrito con `Write` en el scratchpad y después
      `{ cat <scratchpad>/encabezado.sql; git show 60b9045:docs/database/schema.sql; git show 60b9045:docs/database/seed.sql; } > docs/database/update/20261122_01_linea_base.sql`.
      El encabezado dice (design D1): que es la línea base desde FIN-312 (22-11-2026); que sale del
      `schema.sql` y el `seed.sql` de `dev` en `60b9045`, el mismo `docs/database/` que `main` en
      `cce04d3` (PR #72), copiados tal cual debajo; que con ella Neon se recreó (fecha que se
      completa en 5.2); que no se edita; que se aplica solo sobre una base vacía (`drop.sql` antes);
      y que cada update posterior lleva su archivo `AAAAMMDD_NN_…` en esta carpeta y su cambio en
      `schema.sql`. Verifica: `diff <(tail -n +<líneas del encabezado + 1> docs/database/update/20261122_01_linea_base.sql) <(cat docs/database/schema.sql docs/database/seed.sql)`
      sin salida, y `Get-ChildItem docs/database/update` lista un solo archivo.

## 2. `docs/database/modelo-datos.md`

- [x] 2.1 Enlaces que quedan rotos: líneas 647-649 (`20261027_01_idioma_del_usuario.sql`) y
      673-675 (`20261102_01_formatos_del_usuario.sql`). Quedan como nombre en código sin enlace, con
      «(en el historial de git desde FIN-312; hoy está en la línea base)». Verifica:
      `git grep -n "](update/" docs/database/modelo-datos.md` sin salida.
- [x] 2.2 *Construcción y versionado*: en el árbol (línea 914-915) `20261122_01_linea_base.sql`
      con «línea base: schema.sql y seed.sql copiados (FIN-312)»; el párrafo de las líneas 925-929
      agrega que la carpeta empieza en la línea base y que lo anterior a ella está en el historial
      de git. En *Por qué no hay Flyway*, la viñeta de las líneas 940-943 queda como estaba y se le
      agrega una frase: desde FIN-312 la línea base sí copia el DDL, porque es una copia congelada
      que no se mantiene (design D1). Verifica: `git grep -n "baseline" docs/database/modelo-datos.md`
      solo devuelve esa viñeta histórica.
- [x] 2.3 *Comprobar que `schema.sql` y `update/` no han divergido* (líneas 961-1002): sin `$base`
      ni `git show`. Camino 2 toma el archivo de línea base con D2 (exactamente uno de
      `docs/database/update/*_linea_base.sql`, o `SIN COMPARACIÓN: no hay un único archivo de línea
      base` y no sigue) y aplica encima los updates de nombre mayor, en orden. Todo `psql -f` con
      `-X -q -v ON_ERROR_STOP=1`, los que fallan en `$fallos`; `$ruido` con
      `Dumped from database version`; `SIN COMPARACIÓN` si hay fallos o un volcado vacío (D3). El
      párrafo de la línea 1000-1002 agrega la corrida de 3.4. Verifica en 3.4.

## 3. `docs/despliegue.md`

- [x] 3.1 Estado (líneas 6-15): la frase de Neon dice que se recreó el 22-11-2026 con la línea
      base de FIN-312 (fecha que confirma 5.2) y que desde ahí recibe los `update/`. *Crear la base
      desde cero* (líneas 53-56): agregar que el usuario hizo una excepción el 22-11-2026 (FIN-312),
      como las de FIN-134, FIN-142 y la del 31-10-2026, con el procedimiento en *Recrear la base*, y
      que la regla para las promociones siguientes no cambia. Líneas 69-70: el registro se reinicia
      con la línea base cargada, no con un commit.
- [x] 3.2 Sección nueva `### Recrear la base` después de *Crear la base desde cero* (antes de *La
      demo en Neon*), con los pasos de design D4 en un bloque `powershell` por paso que lo necesite:
      snapshot, conectarse y `Remove-Item env:PGOPTIONS`, `drop.sql`, la línea base, los comandos de
      *La demo en Neon* (se nombra la sección, no se copian), la comprobación de datos de prueba con
      `$env:PGOPTIONS = '-c default_transaction_read_only=on'` de vuelta, *Comparar Neon con el
      esquema esperado* con `$hasta = '20261122_01'`, y estos conteos para el registro:
      `psql -X -A -t -c "SELECT (SELECT count(*) FROM finance.users), (SELECT count(*) FROM finance.exchange_rates), (SELECT count(*) FROM finance.accounts), (SELECT count(*) FROM finance.transactions)"`.
      Dice qué se pierde (riesgo ítem 1: la cuenta real, sus sesiones, su vinculación de Telegram y
      `registration_allowlist`), que el servicio falla mientras corre, y qué hacer si `drop.sql`
      falla (D4).
- [x] 3.3 *Comparar Neon con el esquema esperado* (líneas 125-178): `$hasta = '20261122_01'`, sin
      `$base`, sin `git show` ni `$tmp`; la base `esperado` se arma con el archivo de línea base de
      D2 más los updates de nombre mayor que él y `-le $hasta`. Si no hay un único archivo de línea
      base, `SIN COMPARACIÓN` antes de levantar el contenedor. El párrafo de las líneas 174-178 dice
      que la línea base es el archivo y conserva el aviso de `SIN COMPARACIÓN`.
- [x] 3.4 Probar los dos bloques con Docker: el de `modelo-datos.md` tal cual contra el PostgreSQL
      local (`sin diferencias`), y el de Neon con `PGHOST`/`PGDATABASE`/`PGUSER`/`PGPASSWORD`
      apuntando a la base local `financeapp`, cargada desde el `schema.sql` de `dev` (`sin
      diferencias`). Después, los dos con el archivo de línea base movido al scratchpad: los dos
      imprimen `SIN COMPARACIÓN` y ninguno `sin diferencias`; el archivo vuelve a su lugar y
      `git status` no lo muestra cambiado. Anotar los conteos de líneas en el párrafo de 2.3.
- [x] 3.5 *Aplicar un `update/` nuevo` (líneas 192-208): los ejemplos se quedan y la frase que los
      introduce dice que esos archivos están en el historial de git desde FIN-312.
- [x] 3.6 *Registro de updates aplicados* (líneas 228-247): la tabla queda con dos filas. Primera:
      `20261106_01`, `20261107_01`, `20261113_01` y `20261113_02` (promoción del PR #72),
      22-11-2026, desde el editor SQL de Neon, sin snapshot ni comparación. Segunda: la recreación
      con `20261122_01_linea_base.sql`, que se completa en 5.2. Las líneas 238-247 se reemplazan por
      un párrafo: los registros anteriores y los 35 updates están en la historia de git, y desde
      FIN-312 la comparación parte del archivo de línea base.
- [x] 3.7 Líneas 612-618 y 621-626: `finance.assistant_conversations` y
      `finance.telegram_link_requests` (con el índice de `users.phone`) los crea `schema.sql`; se
      quita «que se aplica en Neon antes de desplegar» y lo que depende de ello. Verifica para todo
      el grupo: `git grep -n -E "69d92e1|update/2026" docs/despliegue.md` sin salida.

## 4. Reglas

- [x] 4.1 `.claude/rules/base-de-datos.md` líneas 11-12: el update va en `docs/database/update/`,
      que empieza en el archivo de línea base (`*_linea_base.sql`, FIN-312). Líneas 36-39: agregar
      que la recreación del 22-11-2026 fue una excepción del usuario y que la regla sigue. Mismo
      cuerpo en `.agents/rules/base-de-datos.md` (su frontmatter y el comentario «Se genera desde…»
      no se tocan). Verifica: el cuerpo de los dos archivos coincide desde `# Base de datos`
      (`diff <(sed -n '/^# Base de datos/,$p' .claude/rules/base-de-datos.md) <(sed -n '/^# Base de datos/,$p' .agents/rules/base-de-datos.md)`
      sin salida).
- [x] 4.2 `.claude/skills/tareas-jira/references/aplicar.md` línea 22 sigue valiendo (habla de
      cualquier update futuro): no se edita. Verifica:
      `git grep -n -E "69d92e1|baseline|20260905" -- .claude .agents AGENTS.md docs ':!.claude/skills/base-de-datos'`
      solo devuelve la viñeta histórica de 2.2.

## 5. Recreación en Neon (la corre el usuario)

- [x] 5.1 Pedir al usuario, en un solo mensaje, que corra *Recrear la base* de `docs/despliegue.md`
      desde esta rama y pegue la salida de `check-saldos.sql`, la comprobación de datos de prueba,
      la comparación y los conteos. Verifica: `check-saldos.sql` sin cuentas descuadradas, `0` datos
      de prueba y `sin diferencias` (criterios 1 y 3, riesgo ítem 1).
      Hecho el 24-11-2026 desde el editor SQL de Neon, sin snapshot: `0` descuadradas, `0` datos de
      prueba. La comparación (criterio 3) no se corrió: el usuario la dejó fuera del cierre.
- [x] 5.2 Completar con esa salida la segunda fila del registro (3.6), la fecha del estado (3.1) y
      la del encabezado de la línea base (1.2). Si la recreación es otro día, se corrige la fecha;
      el nombre del archivo no cambia. Verifica: la fila tiene fecha, conteos y resultado de la
      comparación (criterio 4).

## 6. Verificación

- [x] 6.1 `gradlew build` y `verificar-bruno.ps1 -RecargarDatos` con la skill `verificar`, con los
      conteos reales (criterio 6: la base local se carga con `cargar-datos-local.sql`, sin cambios).
- [x] 6.2 `openspec validate fin-312-neon-linea-base` en verde.
