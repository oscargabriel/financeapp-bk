-- =============================================================================
-- 2026-11-13 · 02 · Los índices de refresh_tokens (FIN-287)
--
-- Crea ix_refresh_tokens_expires, que sirve el borrado de las filas vencidas que
-- se corre al abrir cada sesión, e ix_refresh_tokens_user, que sirve el
-- ON DELETE CASCADE de refresh_tokens.user_id al borrar físicamente un usuario
-- (solo los scripts de datos locales; la app usa deleted_at). Hasta ahora
-- ambos recorrían la tabla entera.
--
-- NO modifica filas y NO reinicia los datos de la base local. En Neon se aplica
-- ANTES o DESPUÉS del despliegue de la app, indistintamente: la app no depende de
-- los índices. Se construyen con CREATE INDEX normal: la tabla solo guarda las
-- sesiones vigentes y las vencidas de los últimos 7 días, así que el bloqueo de
-- escritura dura milisegundos.
--
-- Rollback:
--   BEGIN;
--   DROP INDEX finance.ix_refresh_tokens_expires;
--   DROP INDEX finance.ix_refresh_tokens_user;
--   COMMIT;
--
--   psql -U <usuario> -d financeapp -v ON_ERROR_STOP=1 -f 20261113_02_indices_de_refresh_tokens.sql
-- =============================================================================

BEGIN;

CREATE INDEX ix_refresh_tokens_expires ON finance.refresh_tokens (expires_at);
CREATE INDEX ix_refresh_tokens_user ON finance.refresh_tokens (user_id);

COMMIT;
