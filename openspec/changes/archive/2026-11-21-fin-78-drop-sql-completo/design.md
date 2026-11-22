# Design

## Context

`schema.sql` crea hoy 18 tablas, 3 vistas y 12 funciones en `finance`; `drop.sql` lista 8, 3 y 4.
Las dependencias que fijan el orden:

- Las vistas llaman a `in_currency`, `amount_in_currency` y `balance_delta`: van antes que las
  funciones.
- `recurrences`, `installment_purchases`, `transactions` y `budgets` referencian `categories` y
  `accounts`; `transactions` además referencia `recurrences` e `installment_purchases`.
- `transactions.share_id → expense_shares (id)` (agregada con `ALTER TABLE` después de crear
  `expense_shares`, sin nombre explícito) y `expense_shares.source_transaction_id → transactions (id)`:
  ninguna de las dos tablas se puede borrar primero sin `CASCADE`.
- Los triggers dependen de sus funciones y caen con la tabla. Las funciones `LANGUAGE sql` sin
  `BEGIN ATOMIC` y las `plpgsql` no registran dependencias entre sí, así que su orden es libre una
  vez borradas tablas y vistas; se borran de las que llaman a las que son llamadas por legibilidad.

## Goals / Non-Goals

**Goals:** que `drop.sql` siga siendo el inventario explícito del esquema y que falle de forma
visible ante un objeto que no está en `schema.sql`.

**Non-Goals:** que `drop.sql` se genere solo a partir de `schema.sql`, o que el test compruebe el
orden de borrado: el orden lo prueba correr el script contra una base real.

## Decisions

**Romper el ciclo con `ALTER TABLE finance.transactions DROP CONSTRAINT IF EXISTS
transactions_share_id_fkey`.** El nombre es el que Postgres genera (`<tabla>_<columna>_fkey`) para
la FK sin nombre de `schema.sql` y del update `20261013_01_finanzas_compartidas.sql`; la
verificación en la base desechable lo confirma. Descartado:

- `DROP TABLE finance.expense_shares CASCADE`: borraría en silencio cualquier otra dependencia que
  aparezca, justo lo que el listado explícito existe para evitar.
- Borrar las dos tablas en un mismo `DROP TABLE finance.transactions, finance.expense_shares`:
  funciona, porque Postgres resuelve las dependencias internas de un mismo `DROP`, pero esconde el
  ciclo; el `ALTER` lo deja escrito y con un comentario.

**Mantener el listado en vez de `DROP SCHEMA finance CASCADE`.** Es lo que documentan el
encabezado de `drop.sql` y `modelo-datos.md`, y el issue pide `drop.sql` con todos los objetos.

**`IF EXISTS` en todo.** Permite correr el script sobre una base a medio crear o a medio borrar,
como ya hacía.

**`DropSqlTest` compara los dos archivos como texto.** Quita los comentarios (`--` hasta fin de
línea) y extrae con expresiones regulares `CREATE [OR REPLACE] TABLE|VIEW|FUNCTION finance.<nombre>`
de `schema.sql` y `DROP TABLE|VIEW|FUNCTION IF EXISTS finance.<nombre>` de `drop.sql`; los dos
conjuntos de «tipo + nombre» tienen que ser iguales, así que falla tanto por un objeto sin borrar
como por uno que ya no existe. Otro test exige `DROP SCHEMA IF EXISTS finance;` sin `CASCADE` fuera
de los comentarios. Índices y triggers no se comparan: caen con su tabla. Lee del disco con rutas
relativas a la raíz del proyecto, como `CloudRunConfigTest`, y va en el paquete raíz
`com.oscargabriel.financeapp`, junto a `ArquitecturaTest`, porque no prueba ninguna clase.
Descartado:

- Levantar Postgres y correr los scripts en la suite: la suite no usa base ni Docker por decisión
  (`AGENTS.md`, *Tests*).
- Solo comprobar que cada objeto de `schema.sql` está en `drop.sql`: un objeto quitado del esquema
  dejaría en `drop.sql` un borrado muerto que nadie nota.

**`drop.sql` sigue fuera de git.** Es el script personal del usuario para reiniciar la base local
(decisión del usuario, 21-11-2026); el `.gitignore` lo ignora desde FIN-43. Solo cambia su
comentario, que decía que `drop.sql` no coincide con `schema.sql`. Descartado: versionarlo, que
haría correr el test también en el CI.

**El test se salta con `Assumptions.assumeTrue` si falta `docs/database/schema.sql` o
`docs/database/drop.sql`.** `drop.sql` no está en el CI ni en un checkout limpio, y en el
`docker build` tampoco está `docs/`: el contexto solo deja pasar `src/`, el wrapper y los `.gradle`
(`.dockerignore`). Descartado: agregar `docs/database/` a la lista del `.dockerignore`, que metería
archivos ajenos a la imagen.

**Verificar primero en una base desechable.** `createdb financeapp_fin78`, `schema.sql`,
`seed.sql`, `cargar-datos-local.sql` y `drop.sql`; después el nivel 2 completo contra `financeapp`.
Si falla, la base local no queda a medias: `drop.sql` corre en una transacción.

## Risks / Trade-offs

- [El próximo objeto de `schema.sql` vuelve a quedar fuera de `drop.sql`] → `DropSqlTest` falla en
  `gradlew build` y lo nombra, solo en la máquina del usuario.
- [En el CI el test se salta porque `drop.sql` no está] → el desfase solo lo detecta un
  `gradlew build` local; es lo que cuesta que `drop.sql` siga personal.
- [Un objeto nuevo crea un ciclo de FK o cambia el orden necesario] → el test no lo ve; lo detecta
  `drop.sql` al correr, que falla dentro de su transacción sin dejar la base a medias.
- [Un `CREATE` escrito con otra forma (sin `finance.`, entre comillas) escapa a la expresión
  regular] → `schema.sql` califica todo con `finance.` sin comillas; el test cuenta además que
  encuentre al menos un objeto de cada tipo, para que una expresión rota no pase en vacío.
- [El nivel 2 contra la base local borra los datos que no recrea `cargar-datos-local.sql`] → el
  front solo lee y la recarga está permitida (`.claude/rules/base-de-datos.md`); el resumen de la
  entrega lo dice.
