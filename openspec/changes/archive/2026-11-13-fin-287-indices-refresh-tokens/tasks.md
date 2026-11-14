# Tasks

Mapa:

- `docs/database/schema.sql`: `CREATE TABLE finance.refresh_tokens` (`:316-327`), sus `COMMENT ON`
  (`:329-332`) y `CREATE INDEX ix_refresh_tokens_family ON finance.refresh_tokens (family_id);`
  (`:334`). Los índices nuevos van justo después de esa línea.
- `docs/database/update/`: el último es `20261113_01_enlace_de_telegram.sql`; su encabezado (fecha ·
  número · título con la clave, qué hace, si modifica filas, antes o después del despliegue,
  rollback y la línea de `psql`) es el modelo. El de la tabla es `20261012_01_refresh_tokens.sql`.
- `docs/database/modelo-datos.md`: sección *Sesiones y refresh tokens* (`:733-744`); su último
  párrafo describe el borrado de vencidas (FIN-51). La comprobación de esquemas es *Comprobar que
  `schema.sql` y `update/` no han divergido* (`:952-993`).
- Consultas que los índices sirven, sin cambios:
  `core/infrastructure/adapter/out/persistence/SesionR2dbcAdapter.java`, `BORRAR_VENCIDAS`
  (`:66-67`, `DELETE FROM finance.refresh_tokens WHERE expires_at < :antesDe`), y el
  `ON DELETE CASCADE` de `user_id` hacia `finance.users`.

## 1. Los dos índices

Skills: `base-de-datos`.

- [x] 1.1 En `docs/database/schema.sql`, después de `ix_refresh_tokens_family`:
  `CREATE INDEX ix_refresh_tokens_expires ON finance.refresh_tokens (expires_at);` y
  `CREATE INDEX ix_refresh_tokens_user ON finance.refresh_tokens (user_id);`.
- [x] 1.2 Crear `docs/database/update/<AAAAMMDD>_<NN>_indices_de_refresh_tokens.sql` (fecha del día
  en que se escribe y el siguiente número libre de esa fecha): encabezado con FIN-287, que crea los
  dos índices, que **no** modifica filas ni reinicia los datos locales, que en Neon va antes o
  después del despliegue, y el rollback (`DROP INDEX finance.ix_refresh_tokens_expires;` y
  `DROP INDEX finance.ix_refresh_tokens_user;`). Cuerpo: `BEGIN;`, los dos `CREATE INDEX` de 1.1,
  `COMMIT;`, sin `CONCURRENTLY` ni `IF NOT EXISTS` (`design.md`).
- [x] 1.3 En `docs/database/modelo-datos.md`, al final del párrafo de *Sesiones y refresh tokens*:
  una frase que diga que `ix_refresh_tokens_expires` sirve el borrado de vencidas y
  `ix_refresh_tokens_user` el `ON DELETE CASCADE` al borrar un usuario (FIN-287).
- [x] 1.4 Aplicar el update a la base local:
  `psql -U postgres -d financeapp -v ON_ERROR_STOP=1 -f docs/database/update/<archivo>.sql`.
  Se verifica con `\d finance.refresh_tokens`: lista `ix_refresh_tokens_expires` e
  `ix_refresh_tokens_user`.
- [x] 1.5 Comprobar que los índices se pueden usar, en la base local y dentro de una transacción
  que se revierte: `BEGIN; SET LOCAL enable_seqscan = off;`
  `EXPLAIN DELETE FROM finance.refresh_tokens WHERE expires_at < now() - interval '7 days';`
  nombra `ix_refresh_tokens_expires`, y
  `EXPLAIN DELETE FROM finance.refresh_tokens WHERE user_id = '00000000-0000-0000-0000-000000000000';`
  nombra `ix_refresh_tokens_user`; `ROLLBACK;`. Anotar el resultado en el reporte.
- [x] 1.6 Correr la comprobación de *Comprobar que `schema.sql` y `update/` no han divergido* de
  `modelo-datos.md`: tiene que imprimir `sin diferencias` (criterio 1 de FIN-287). Anotar las
  líneas por lado.

## 2. Verificación

- [x] 2.1 `.\gradlew.bat build` en verde, con el conteo de tests.
- [x] 2.2 `pwsh -NoProfile -File .claude/scripts/verificar-bruno.ps1 -RecargarDatos` en verde: sale
  con 0, así que `check-saldos.sql` y `check-refresh-tokens.sql` no devolvieron filas (código 6 si
  la segunda las devuelve). Anotar los conteos de Bruno.
