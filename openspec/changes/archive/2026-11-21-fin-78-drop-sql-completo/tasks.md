# Tasks

## 1. `drop.sql` con todo el esquema

Sin skills de dominio: no toca nada de la tabla de `tareas-jira`.

- [x] 1.1 Crear `src/test/java/com/oscargabriel/financeapp/DropSqlTest.java` (JUnit, sin Spring),
  con lo que decide `design.md`: lee `docs/database/schema.sql` y `docs/database/drop.sql` con
  `Files.readString(Path.of(...))`, se salta con `Assumptions.assumeTrue` si `schema.sql` no existe,
  y quita los comentarios `--` antes de buscar. Dos tests:
  `borraLasMismasTablasVistasYFuncionesQueCreaElEsquema` (conjuntos «tipo + nombre» iguales con
  `containsExactlyInAnyOrderElementsOf`, para que el mensaje liste lo que sobra y lo que falta, y
  al menos un objeto de cada tipo en `schema.sql`) y `borraElEsquemaSinCascade`
  (`DROP SCHEMA IF EXISTS finance;` presente y ninguna sentencia con `CASCADE`). Se ve en rojo con
  `.\gradlew.bat test --tests "*DropSqlTest"`: el primero falla y nombra las 10 tablas y las 7
  funciones que faltan; el segundo ya pasa con el `drop.sql` de hoy.
- [x] 1.2 Reescribir el cuerpo de `docs/database/drop.sql` dentro de su `BEGIN`/`COMMIT`, en este
  orden y todo con `IF EXISTS`: las tres vistas (`v_account_balance_in_base`,
  `v_monthly_spending_by_category`, `v_monthly_spending`, como hoy); `ALTER TABLE
  finance.transactions DROP CONSTRAINT IF EXISTS transactions_share_id_fkey` con un comentario que
  nombre el ciclo con `expense_shares.source_transaction_id`; las 18 tablas en este orden:
  `budgets`, `expense_shares`, `affiliations`, `transactions`, `installment_purchases`,
  `recurrences`, `categories`, `default_categories`, `accounts`, `refresh_tokens`,
  `assistant_pending_groups`, `assistant_conversations`, `telegram_link_requests`,
  `telegram_updates`, `registration_allowlist`, `users`, `exchange_rates`, `currencies`; las 11
  funciones con su firma exacta de `schema.sql`: `committed_credit(UUID)`,
  `scheduled_balance_delta(UUID)`, `set_usd_equivalent()`, `sync_account_balances()`,
  `shift_account_balance()`, `seed_account_balance()`,
  `amount_in_currency(TEXT, TEXT, NUMERIC, DATE)`,
  `in_currency(TEXT, TEXT, NUMERIC, NUMERIC, DATE)`, `usd_rate(TEXT, DATE)`,
  `balance_delta(VARCHAR, NUMERIC)`, `set_updated_at()`. `DROP SCHEMA IF EXISTS finance` sigue sin
  `CASCADE`, y la consulta final de `objetos_restantes` queda igual. `DropSqlTest` pasa a verde
  (`.\gradlew.bat test --tests "*DropSqlTest"`). El orden se verifica en una base
  desechable: `createdb -U postgres financeapp_fin78`, y contra ella con
  `psql -U postgres -d financeapp_fin78 -v ON_ERROR_STOP=1 -f` en orden `schema.sql`, `seed.sql`,
  `cargar-datos-local.sql` y `drop.sql`; `drop.sql` termina sin error y con `objetos_restantes` 0.
  Después, `dropdb -U postgres financeapp_fin78`. Si el nombre de la FK no fuera
  `transactions_share_id_fkey`, se lee con `\d finance.transactions` en esa base y se corrige.
- [x] 1.3 En el encabezado de `drop.sql`, la línea «Ejecutar:» lista los cuatro scripts del nivel 2
  de «Reiniciar el estado» de `docs/database/modelo-datos.md`, con `cargar-datos-local.sql` al
  final. Se verifica leyendo el encabezado contra el bloque de esa sección.
- [x] 1.4 `drop.sql` sigue ignorado por git (`design.md`): `DropSqlTest` se salta con
  `Assumptions.assumeTrue` también si falta `docs/database/drop.sql`, no solo `schema.sql`; y el
  comentario del `.gitignore` sobre `drop.sql` y `reset-data.sql` deja de decir que no coinciden
  con `schema.sql` y dice que son scripts personales para reiniciar la base local. Se verifica con
  `.\gradlew.bat test --tests "*DropSqlTest"` en verde y leyendo el `.gitignore`.

## 2. Verificación

- [x] 2.1 Nivel 2 de «Reiniciar el estado» contra la base local `financeapp`, de punta a punta y con
  `-v ON_ERROR_STOP=1`: `drop.sql` (con `objetos_restantes` 0), `schema.sql`, `seed.sql` y
  `cargar-datos-local.sql`, sin error; después
  `psql -U postgres -d financeapp -v ON_ERROR_STOP=1 -f docs/database/check-saldos.sql` sin cuentas
  descuadradas. Cubre el segundo criterio del issue.
- [x] 2.2 `.\gradlew.bat build` y
  `pwsh -NoProfile -File .claude/scripts/verificar-bruno.ps1 -RecargarDatos` en verde, con los
  conteos reales de tests y requests; el reporte de JUnit incluye los dos de `DropSqlTest`.

## Workflow follow-up

- Archivar el change en la rama `feature/fin-78-drop-sql-completo` antes del PR.
- El PR destaca que la verificación recreó el esquema de la base local y que `drop.sql`, ignorado
  por git, no va en él.
