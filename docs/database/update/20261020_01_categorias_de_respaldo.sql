-- =============================================================================
-- 2026-10-20 · 01 · Las categorías de respaldo (FIN-144)
--
-- Agrega is_fallback a finance.default_categories y a finance.categories, y
-- marca «Otros gastos» y «Otros ingresos» como categorías de respaldo: no se
-- borran ni cambian de nombre o tipo, y cada usuario tiene viva una por tipo.
--
-- En los usuarios existentes marca la viva de cada una, reconocida por el
-- nombre sin distinguir mayúsculas, y le deja el nombre y el tipo de la
-- semilla: una «Otros gastos» de tipo BOTH pasa a EXPENSE aunque tenga
-- ingresos. Al que la borró o la renombró le crea una nueva con el icono, el
-- color y el orden de la semilla. Incluye a los usuarios borrados.
--
-- Modifica tablas: REINICIA LOS DATOS DE LA BASE LOCAL. Después de aplicarlo
-- en local, correr cargar-datos-local.sql. En producción se aplica ANTES de
-- desplegar la app de FIN-144: la app nueva lee is_fallback en cada consulta
-- de categorías. Mientras la app siga en pruebas no se aplica en Neon: la
-- promoción recrea el esquema con schema.sql (ver docs/despliegue.md).
--
--   psql -U <usuario> -d financeapp -f 20261020_01_categorias_de_respaldo.sql
-- =============================================================================

BEGIN;

ALTER TABLE finance.default_categories
    ADD COLUMN is_fallback BOOLEAN NOT NULL DEFAULT FALSE;

ALTER TABLE finance.categories
    ADD COLUMN is_fallback BOOLEAN NOT NULL DEFAULT FALSE;

COMMENT ON COLUMN finance.default_categories.is_fallback IS 'TRUE en las categorías de respaldo (Otros gastos, Otros ingresos): el registro las copia marcadas (FIN-144).';
COMMENT ON TABLE  finance.categories IS 'Categorías propias de cada usuario. Al registrarse se copian desde default_categories y desde ahí las edita libremente, salvo el nombre y el tipo de las de respaldo, que tampoco se borran.';
COMMENT ON COLUMN finance.categories.is_system IS 'TRUE si la fila nació de la semilla. Solo informativo: lo que protege a una categoría es is_fallback.';
COMMENT ON COLUMN finance.categories.is_fallback IS 'TRUE en las categorías de respaldo (Otros gastos, Otros ingresos): una viva por usuario y tipo, sin cambiar nombre ni tipo y sin borrarse (FIN-144).';

UPDATE finance.default_categories
   SET is_fallback = TRUE
 WHERE name IN ('Otros gastos', 'Otros ingresos');

UPDATE finance.categories c
   SET is_fallback = TRUE,
       name        = d.name,
       applies_to  = d.applies_to
  FROM finance.default_categories d
 WHERE d.is_fallback
   AND c.deleted_at IS NULL
   AND lower(c.name) = lower(d.name);

INSERT INTO finance.categories
    (id, user_id, name, applies_to, icon, color, sort_order, is_system, is_fallback)
SELECT uuidv7(), u.id, d.name, d.applies_to, d.icon, d.color, d.sort_order, TRUE, TRUE
  FROM finance.users u
 CROSS JOIN finance.default_categories d
 WHERE d.is_fallback
   AND NOT EXISTS (
        SELECT 1
          FROM finance.categories c
         WHERE c.user_id = u.id
           AND c.is_fallback
           AND c.applies_to = d.applies_to);

ALTER TABLE finance.categories
    ADD CONSTRAINT ck_categories_fallback_viva CHECK (NOT is_fallback OR deleted_at IS NULL);

CREATE UNIQUE INDEX ux_categories_user_fallback
    ON finance.categories (user_id, applies_to) WHERE is_fallback AND deleted_at IS NULL;

COMMIT;
