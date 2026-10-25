-- =============================================================================
-- 2026-10-25 · 01 · Cortesías: acceso total asignado a mano (FIN-31)
--
-- Crea finance.courtesies, una fila por usuario con fecha de fin opcional, y da
-- cortesía sin fin a los usuarios no borrados que ya existen. No altera la
-- estructura de ninguna tabla existente.
--
-- Modifica tablas: REINICIA LOS DATOS DE LA BASE LOCAL. Después de aplicarlo
-- en local, correr cargar-datos-local.sql: test-data.sql y demo-data.sql
-- siembran sus propias cortesías. En producción se aplica ANTES de desplegar la
-- app de FIN-31, que lee la tabla. Mientras la app siga en pruebas no se aplica
-- en Neon: la promoción recrea el esquema con schema.sql (ver
-- docs/despliegue.md).
--
-- Rollback: DROP TABLE finance.courtesies; (borra las cortesías dadas; la app
-- anterior no la lee).
--
--   psql -U <usuario> -d financeapp -f 20261025_01_cortesias.sql
-- =============================================================================

BEGIN;

CREATE TABLE finance.courtesies (
    user_id     UUID        PRIMARY KEY REFERENCES finance.users (id) ON DELETE CASCADE,
    ends_at     TIMESTAMPTZ,
    created_at  TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at  TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE TRIGGER trg_courtesies_updated_at
    BEFORE UPDATE ON finance.courtesies
    FOR EACH ROW EXECUTE FUNCTION finance.set_updated_at();

COMMENT ON TABLE  finance.courtesies IS 'Acceso total asignado a mano a un usuario (FIN-31), una fila por usuario. Se da, se renueva y se quita con SQL. El plan efectivo (FREE o PAID) lo calcula la app, no la base.';
COMMENT ON COLUMN finance.courtesies.ends_at IS 'Instante exclusivo en que la cortesía deja de valer: vigente mientras ends_at sea nulo o posterior al momento de la consulta. Nulo = sin fin. Una vencida no se borra: la app la ignora.';

-- Los usuarios que existen al desplegar quedan con acceso total; los borrados no
-- pueden entrar.
INSERT INTO finance.courtesies (user_id)
SELECT id FROM finance.users WHERE deleted_at IS NULL;

COMMIT;
