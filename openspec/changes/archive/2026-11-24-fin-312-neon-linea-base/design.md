# Design

## Context

Ver proposal.md - Why. Hoy hay dos comparaciones de esquemas que construyen la línea base con
`git show 69d92e1:docs/database/schema.sql` y `seed.sql` y le aplican los updates en orden:
*Comprobar que `schema.sql` y `update/` no han divergido* (`docs/database/modelo-datos.md`, línea
~961) compara contra el `schema.sql` del día; *Comparar Neon con el esquema esperado*
(`docs/despliegue.md`, línea ~125) compara contra Neon hasta `$hasta`. La primera no detecta fallos:
un `git show` que falla deja la base migrada vacía, sin `ON_ERROR_STOP`. La segunda sí los detecta
desde el 04-11-2026.

`main` (`cce04d3`, merge del PR #72) y `dev` (`60b9045`) tienen el mismo `docs/database/`.

## Goals / Non-Goals

**Goals:**
- Que construir la línea base no dependa de un commit.
- Que las dos comparaciones fallen con un mensaje visible cuando no pueden construir alguno de los
  lados.

**Non-Goals:**
- Cambiar la regla de las promociones siguientes: siguen aplicando sus `update/` sobre la línea base
  nueva.
- Automatizar la recreación: la corre el usuario a mano, con psql.

## Decisions

### D1. La línea base es un archivo autocontenido

`docs/database/update/20261122_01_linea_base.sql` lleva un encabezado de comentarios (de dónde sale,
cuándo se cargó en Neon, que no se edita y que no se aplica sobre una base con datos) y, debajo, el
`schema.sql` y el `seed.sql` de `60b9045` copiados byte a byte. Se genera con `git show` desde Bash
(`{ cat encabezado; git show 60b9045:docs/database/schema.sql; git show 60b9045:docs/database/seed.sql; } > …`),
que no pasa por la decodificación de PowerShell, y se comprueba con
`git diff --no-index` contra la concatenación de los dos archivos actuales sin el encabezado.

Descartadas:
- **Un archivo que solo nombre el commit y que las comparaciones lean de ahí**: sigue dependiendo
  de un hash, que es justo lo que rompió FIN-159 al reescribir el historial en FIN-153.
- **`\ir ../schema.sql` y `\ir ../seed.sql`**: `schema.sql` cambia con cada update, así que la línea
  base dejaría de estar fija.
- **Dos archivos (`linea_base_schema.sql` y `linea_base_seed.sql`)**: el criterio pide un solo
  archivo, y uno solo se aplica con un solo `psql -f`.

El precio es duplicar unas 1290 líneas que ya están en `schema.sql` y `seed.sql`. Era el argumento
del 14-09-2026 para que la línea base no duplicara el DDL, pero ese argumento era contra Flyway; aquí
la copia está congelada y no hay que mantenerla. La viñeta de *Por qué no hay Flyway* que lo dice se
actualiza para no contradecir el archivo.

### D2. Cómo se encuentra la línea base

Las dos comparaciones toman `Get-ChildItem docs/database/update/*_linea_base.sql`. Si no hay
exactamente uno, salen con `SIN COMPARACIÓN: no hay un único archivo de línea base` y no siguen.
Los updates que se aplican encima son los de nombre mayor que el de la línea base (y, en la de Neon,
hasta `$hasta`), en orden. Así una línea base futura se reemplaza borrando la anterior, sin tocar los
bloques.

Descartado: seguir excluyendo por `*baseline*` con el archivo viejo en la carpeta; el criterio pide
un solo archivo.

### D3. Fallas visibles en la comprobación de `modelo-datos.md`

Se le agrega lo que ya tiene el bloque de Neon: cada `psql -f` con `-X -v ON_ERROR_STOP=1`, los que
fallan en `$fallos`, y `SIN COMPARACIÓN` si hay alguno o si un volcado queda vacío. Las dos bases
desechables se borran igual al final. `$ruido` pasa a incluir `Dumped from database version`, como
en el bloque de Neon.

### D4. La recreación usa `drop.sql` y la línea base

La sección nueva *Recrear la base* de `docs/despliegue.md` va después de *Crear la base desde cero*:

1. Snapshot en la consola de Neon (las recreaciones anteriores no lo tuvieron; cuesta un clic y es
   la única forma de recuperar la cuenta real si algo sale mal).
2. Conectarse y quitar la solo lectura.
3. `psql -X -v ON_ERROR_STOP=1 -f docs/database/drop.sql`.
4. `psql -X -v ON_ERROR_STOP=1 -f docs/database/update/20261122_01_linea_base.sql`.
5. La tasa, `demo-data.sql` y `check-saldos.sql` de *La demo en Neon*.
6. La comprobación de datos de prueba (`0`), con la solo lectura de vuelta.
7. *Comparar Neon con el esquema esperado* con `$hasta = '20261122_01'`: `sin diferencias`.
8. Contar usuarios, tasas, cuentas y movimientos para el registro.

`drop.sql` en vez de `DROP SCHEMA finance CASCADE`: falla de forma visible si Neon tiene un objeto
que `schema.sql` no crea (FIN-78), dentro de su transacción y sin borrar nada. Si falla, se lee el
error antes de decidir; el `CASCADE` queda como salida, no como primer paso.

La línea base en lugar de `schema.sql` y `seed.sql` sueltos: hoy son lo mismo, pero cargar el
archivo que la comparación usa deja el `sin diferencias` garantizado por construcción.

No hace falta desplegar ni esperar una promoción: Neon ya tiene el esquema de `main`, que es el de
`dev`. El usuario la corre desde la rama del change, con los documentos ya editados y antes de
archivar, para que el PR lleve el registro completo con la fila de la recreación.

### D5. El registro arranca de nuevo

La tabla queda con dos filas: los cuatro updates del 22-11-2026 (aplicados desde el editor SQL, sin
snapshot ni comparación) y la recreación. El párrafo de registros anteriores se reduce a decir que
están en la historia de git de `docs/despliegue.md` y que, desde FIN-312, la comparación parte del
archivo de línea base. Los conteos y el resultado de la comparación de la segunda fila los da la
salida que el usuario pega en la sesión; no se escriben antes.

### Transiciones de estado

No aplica: el change no toca la app ni agrega transiciones.

## Risks / Trade-offs

- **Pérdida de datos de Neon** → snapshot en el paso 1 de *Recrear la base*, y la validación del
  usuario después del pase (allowlist, registro, vinculación de Telegram) recupera lo que se usa.
- **El servicio falla mientras se recrea** (entre `drop.sql` y la línea base, segundos) → un solo
  usuario y escala a 0; Telegram reintenta los updates que reciban error.
- **`drop.sql` falla en Neon por un objeto inesperado** → no borra nada; el error dice qué objeto
  hay de más y se decide con él a la vista.
- **Ejemplos de *Aplicar un `update/` nuevo` que nombran archivos que ya no están en la carpeta** →
  se dejan como ejemplos del criterio de momento, con la nota de que están en el historial de git.
