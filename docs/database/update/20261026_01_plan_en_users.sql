-- =============================================================================
-- 2026-10-26 · 01 · El plan es un dato del usuario (FIN-176)
--
-- finance.users gana plan (FREE, COURTESY o PAID, por defecto FREE) y
-- plan_ends_at (instante exclusivo, nulo = sin fin), con ck_users_plan y
-- ck_users_plan_fin. Pasa cada fila de finance.courtesies a plan = 'COURTESY'
-- con su ends_at como plan_ends_at y borra finance.courtesies con su trigger.
-- Una cortesía vencida queda como COURTESY con plan_ends_at pasado: la app la
-- resuelve como FREE sin tocarla.
--
-- Modifica tablas: REINICIA LOS DATOS DE LA BASE LOCAL. Después de aplicarlo
-- en local, correr cargar-datos-local.sql. En producción se aplica ANTES de
-- desplegar la app de FIN-176: la app nueva lee el plan de finance.users y ya
-- no existe la tabla que leía la anterior. Mientras la app siga en pruebas no
-- se aplica en Neon: la promoción recrea el esquema con schema.sql (ver
-- docs/despliegue.md).
--
-- Rollback (los datos de courtesies se reconstruyen desde users, no se pierden):
--   BEGIN;
--   CREATE TABLE finance.courtesies (
--       user_id     UUID        PRIMARY KEY REFERENCES finance.users (id) ON DELETE CASCADE,
--       ends_at     TIMESTAMPTZ,
--       created_at  TIMESTAMPTZ NOT NULL DEFAULT now(),
--       updated_at  TIMESTAMPTZ NOT NULL DEFAULT now());
--   CREATE TRIGGER trg_courtesies_updated_at BEFORE UPDATE ON finance.courtesies
--       FOR EACH ROW EXECUTE FUNCTION finance.set_updated_at();
--   INSERT INTO finance.courtesies (user_id, ends_at)
--       SELECT id, plan_ends_at FROM finance.users WHERE plan <> 'FREE';
--   ALTER TABLE finance.users DROP CONSTRAINT ck_users_plan_fin,
--                             DROP CONSTRAINT ck_users_plan,
--                             DROP COLUMN plan_ends_at,
--                             DROP COLUMN plan;
--   COMMIT;
-- Los COMMENT ON TABLE/COLUMN de courtesies se vuelven a emitir desde el
-- update 20261025_01_cortesias.sql. Un usuario con plan PAID vuelve como
-- cortesía: el rollback no distingue entre las dos.
--
--   psql -U <usuario> -d financeapp -f 20261026_01_plan_en_users.sql
-- =============================================================================

BEGIN;

ALTER TABLE finance.users
    ADD COLUMN plan         VARCHAR(16) NOT NULL DEFAULT 'FREE',
    ADD COLUMN plan_ends_at TIMESTAMPTZ;

ALTER TABLE finance.users
    ADD CONSTRAINT ck_users_plan CHECK (plan IN ('FREE', 'COURTESY', 'PAID'));

-- Bajar a FREE deja plan_ends_at nulo en la misma sentencia (FIN-176).
ALTER TABLE finance.users
    ADD CONSTRAINT ck_users_plan_fin CHECK (plan_ends_at IS NULL OR plan <> 'FREE');

COMMENT ON COLUMN finance.users.plan IS 'Plan guardado (FIN-176): FREE, COURTESY o PAID. COURTESY es el acceso total asignado a mano con SQL; PAID lo escribirá el pago de la etapa 2, sobre este mismo campo. El alta lo deja en FREE. El plan efectivo lo calcula la app con plan_ends_at, no la base.';
COMMENT ON COLUMN finance.users.plan_ends_at IS 'Instante exclusivo en que deja de valer el plan guardado: vigente mientras sea nulo o posterior al momento de la consulta. Nulo = sin fin. Un plan vencido no se toca: la app lo resuelve como FREE.';

UPDATE finance.users u
   SET plan = 'COURTESY',
       plan_ends_at = c.ends_at
  FROM finance.courtesies c
 WHERE c.user_id = u.id;

DROP TABLE finance.courtesies;

COMMIT;
