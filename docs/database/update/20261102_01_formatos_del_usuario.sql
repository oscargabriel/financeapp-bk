-- =============================================================================
-- 2026-11-02 · 01 · Los formatos de fecha y de números son un dato del usuario (FIN-233)
--
-- finance.users gana date_format (dmy, mdy, iso o dmy-text, por defecto dmy)
-- con ck_users_date_format, y number_format (dot-comma o comma-dot, por defecto
-- dot-comma) con ck_users_number_format. Los usuarios existentes quedan en los
-- valores por defecto.
--
-- Modifica tablas: REINICIA LOS DATOS DE LA BASE LOCAL. Después de aplicarlo
-- en local, correr cargar-datos-local.sql. En producción se aplica ANTES de
-- desplegar la app de FIN-233: la app nueva lee finance.users.date_format y
-- number_format. Es el primer update que Neon recibe desde que dejó de
-- recrearse: es aditivo y no toca las filas existentes (ver docs/despliegue.md).
--
-- Rollback:
--   BEGIN;
--   ALTER TABLE finance.users
--       DROP CONSTRAINT ck_users_number_format,
--       DROP CONSTRAINT ck_users_date_format,
--       DROP COLUMN number_format,
--       DROP COLUMN date_format;
--   COMMIT;
--
--   psql -U <usuario> -d financeapp -f 20261102_01_formatos_del_usuario.sql
-- =============================================================================

BEGIN;

ALTER TABLE finance.users
    ADD COLUMN date_format   VARCHAR(10) NOT NULL DEFAULT 'dmy',
    ADD COLUMN number_format VARCHAR(10) NOT NULL DEFAULT 'dot-comma';

ALTER TABLE finance.users
    ADD CONSTRAINT ck_users_date_format CHECK (date_format IN ('dmy', 'mdy', 'iso', 'dmy-text')),
    ADD CONSTRAINT ck_users_number_format CHECK (number_format IN ('dot-comma', 'comma-dot'));

COMMENT ON COLUMN finance.users.date_format IS 'Formato de fecha de la persona (FIN-233): dmy (dd/MM/yyyy), mdy (MM/dd/yyyy), iso (yyyy-MM-dd) o dmy-text (dd/MMM/yyyy). Solo es de presentación: el API sigue enviando las fechas igual. El alta lo deja en dmy; los usuarios anteriores quedan en dmy.';
COMMENT ON COLUMN finance.users.number_format IS 'Formato de números de la persona (FIN-233): dot-comma (1.234.567,89) o comma-dot (1,234,567.89). Solo es de presentación: el API sigue enviando los montos igual. El alta lo toma del idioma (comma-dot si es en, dot-comma si no); los usuarios anteriores quedan en dot-comma.';

COMMIT;
