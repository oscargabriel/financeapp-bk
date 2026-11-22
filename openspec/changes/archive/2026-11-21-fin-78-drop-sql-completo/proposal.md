## Why

FIN-78, epic FIN-74 (Calidad y mantenimiento). Apareció en FIN-16 al revisar los scripts de
`docs/database/`.

`docs/database/drop.sql` se presenta como el inventario de lo que existe en el esquema `finance`,
pero solo lista lo de la línea base. Desde septiembre `schema.sql` creó diez tablas y siete
funciones que `drop.sql` no borra, y `transactions` y `expense_shares` quedaron con una FK en cada
sentido. El 13-10-2026, en una base desechable con el `schema.sql` de `dev`, el script falló en
`DROP TABLE finance.categories` por `recurrences_category_id_fkey` e
`installment_purchases_category_id_fkey`. Hoy el nivel 2 de «Reiniciar el estado» de
`docs/database/modelo-datos.md` no funciona.

## What Changes

- `drop.sql` borra todos los objetos que crea `schema.sql`, en un orden que respeta las
  dependencias:
  - las tres vistas primero;
  - la FK `transactions.share_id → expense_shares`, con `ALTER TABLE ... DROP CONSTRAINT`, para
    romper el ciclo con `expense_shares.source_transaction_id → transactions`;
  - las 18 tablas, de las que más dependen a las que menos: se agregan `expense_shares`,
    `affiliations`, `installment_purchases`, `recurrences`, `refresh_tokens`,
    `assistant_pending_groups`, `assistant_conversations`, `telegram_link_requests`,
    `telegram_updates` y `registration_allowlist`;
  - las 11 funciones, con su firma: se agregan `amount_in_currency`, `in_currency`, `usd_rate`,
    `committed_credit`, `scheduled_balance_delta`, `set_usd_equivalent` y `shift_account_balance`;
  - `DROP SCHEMA finance` sigue sin `CASCADE` y la consulta final de `objetos_restantes` queda.
- El encabezado de `drop.sql` nombra los cuatro scripts del nivel 2, con `cargar-datos-local.sql`,
  como `modelo-datos.md`.
- Un test de la suite, `DropSqlTest`, lee `schema.sql` y `drop.sql` del disco y falla si las tablas,
  vistas o funciones que crea uno no son las mismas que borra el otro, o si `DROP SCHEMA` lleva
  `CASCADE`. Así el desfase sale en `gradlew build` y no la próxima vez que alguien corre el script.
  Lo pidió el usuario al revisar la propuesta (21-11-2026).
- `drop.sql` sigue ignorado por git: es el script personal para reiniciar la base local (decisión
  del usuario, 21-11-2026). Su arreglo queda en el disco del usuario; el PR lleva `DropSqlTest` y
  el comentario del `.gitignore`, que deja de decir que `drop.sql` no coincide con `schema.sql`.
- Sin cambios de esquema, de código de producción, de contrato ni de `bruno/`.

Decisiones del epic que aplica: «`AGENTS.md` guarda reglas, no historia» (14-10-2026): el porqué
del orden y de la FK va en `design.md`, no en `AGENTS.md`.

## Capabilities

### New Capabilities

Ninguna.

### Modified Capabilities

Ninguna: es una `Tarea` con etiqueta `deuda-tecnica` que no cambia comportamiento observable de la
app ni el contrato (`skip_specs: true`). `drop.sql` es una herramienta de desarrollo local que
ninguna spec describe.

## Fuera de alcance

- Correr `drop.sql` en Neon. Descartado al proponer: allí la base no se recrea, cada promoción
  aplica los `update/` pendientes.
- `reset-data.sql`. Descartado al proponer: su `TRUNCATE ... CASCADE` ya alcanza las tablas nuevas
  que cuelgan de `users`, y conserva estructura y catálogo a propósito.

## Impact

- `docs/database/drop.sql`, ignorado por git: el cambio no sale en el PR.
- `.gitignore`: el comentario de `drop.sql` y `reset-data.sql`.
- `src/test/java/com/oscargabriel/financeapp/DropSqlTest.java`, nuevo. Se salta si falta
  `schema.sql` o `drop.sql`: en el CI, en el `docker build` y en un checkout limpio. Solo protege en
  la máquina del usuario.
- La verificación del nivel 2 borra y recrea el esquema de la base local `financeapp`: se pierden
  los datos que no recrea `cargar-datos-local.sql` (`prueba@`, `demo@`, `dev@` y lo de Bruno sí se
  recrean). El front solo lee, así que la recarga está permitida (`.claude/rules/base-de-datos.md`).
