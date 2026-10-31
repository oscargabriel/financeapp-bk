-- =============================================================================
-- 2026-10-27 · 01 · El idioma es un dato del usuario (FIN-188)
--
-- finance.users gana language (es o en, por defecto es; los usuarios existentes
-- quedan en es) con ck_users_language. finance.default_categories gana language
-- con su CHECK, su único pasa de (name) a (language, name) y cada categoría por
-- defecto gana su fila en inglés, con el mismo tipo, icono, color, orden y marca
-- de respaldo que su par en español.
--
-- Modifica tablas: REINICIA LOS DATOS DE LA BASE LOCAL. Después de aplicarlo
-- en local, correr cargar-datos-local.sql. En producción se aplica ANTES de
-- desplegar la app de FIN-188: la app nueva lee finance.users.language y
-- filtra la semilla por idioma. Mientras la app siga en pruebas no se aplica
-- en Neon: la promoción recrea el esquema con schema.sql (ver
-- docs/despliegue.md).
--
-- Rollback:
--   BEGIN;
--   DELETE FROM finance.default_categories WHERE language = 'en';
--   ALTER TABLE finance.default_categories
--       DROP CONSTRAINT ux_default_categories_language_name,
--       DROP CONSTRAINT ck_default_categories_language,
--       DROP COLUMN language;
--   ALTER TABLE finance.default_categories
--       ADD CONSTRAINT ux_default_categories_name UNIQUE (name);
--   ALTER TABLE finance.users
--       DROP CONSTRAINT ck_users_language,
--       DROP COLUMN language;
--   COMMENT ON TABLE finance.default_categories IS 'Categorías semilla que se copian a cada usuario al registrarse. Editar esta tabla NO afecta a los usuarios ya creados.';
--   COMMIT;
--
--   psql -U <usuario> -d financeapp -f 20261027_01_idioma_del_usuario.sql
-- =============================================================================

BEGIN;

ALTER TABLE finance.users
    ADD COLUMN language CHAR(2) NOT NULL DEFAULT 'es';

ALTER TABLE finance.users
    ADD CONSTRAINT ck_users_language CHECK (language IN ('es', 'en'));

COMMENT ON COLUMN finance.users.language IS 'Idioma de la persona (FIN-188): es o en. El alta lo toma de Accept-Language y elige la semilla de categorías de ese idioma; cambiarlo renombra solo las dos categorías de respaldo. Los usuarios anteriores quedan en es.';

ALTER TABLE finance.default_categories
    ADD COLUMN language CHAR(2) NOT NULL DEFAULT 'es';

ALTER TABLE finance.default_categories
    DROP CONSTRAINT ux_default_categories_name;

ALTER TABLE finance.default_categories
    ADD CONSTRAINT ux_default_categories_language_name UNIQUE (language, name);

ALTER TABLE finance.default_categories
    ADD CONSTRAINT ck_default_categories_language CHECK (language IN ('es', 'en'));

COMMENT ON TABLE finance.default_categories IS 'Categorías semilla que se copian a cada usuario al registrarse: una fila por categoría y por idioma (es, en), y el alta copia las del idioma del usuario. Editar esta tabla NO afecta a los usuarios ya creados.';
COMMENT ON COLUMN finance.default_categories.language IS 'Idioma de la semilla (FIN-188): es o en. Cada categoría tiene una fila por idioma, con el mismo icono, color, orden, tipo y marca de respaldo.';

-- La semilla en inglés (la de español ya existe y quedó en language = 'es').
INSERT INTO finance.default_categories (name, applies_to, icon, color, sort_order, is_fallback, language) VALUES
    ('Groceries',        'EXPENSE', 'shopping-cart',  '#2E7D32',  10, FALSE, 'en'),
    ('Restaurants',      'EXPENSE', 'utensils',       '#EF6C00',  20, FALSE, 'en'),
    ('Transportation',   'EXPENSE', 'car',            '#1565C0',  30, FALSE, 'en'),
    ('Housing',          'EXPENSE', 'home',           '#6A1B9A',  40, FALSE, 'en'),
    ('Utilities',        'EXPENSE', 'plug',           '#00838F',  50, FALSE, 'en'),
    ('Health',           'EXPENSE', 'heart-pulse',    '#C62828',  60, FALSE, 'en'),
    ('Education',        'EXPENSE', 'graduation-cap', '#283593',  70, FALSE, 'en'),
    ('Entertainment',    'EXPENSE', 'film',           '#AD1457',  80, FALSE, 'en'),
    ('Clothing',         'EXPENSE', 'shirt',          '#4E342E',  90, FALSE, 'en'),
    ('Technology',       'EXPENSE', 'laptop',         '#37474F', 100, FALSE, 'en'),
    ('Subscriptions',    'EXPENSE', 'repeat',         '#5E35B1', 110, FALSE, 'en'),
    ('Pets',             'EXPENSE', 'paw-print',      '#795548', 120, FALSE, 'en'),
    ('Travel',           'EXPENSE', 'plane',          '#0277BD', 130, FALSE, 'en'),
    ('Gifts',            'EXPENSE', 'gift',           '#D81B60', 140, FALSE, 'en'),
    ('Taxes',            'EXPENSE', 'landmark',       '#455A64', 150, FALSE, 'en'),
    ('Other expenses',   'EXPENSE', 'ellipsis',       '#757575', 160, TRUE, 'en'),
    ('Salary',           'INCOME',  'wallet',         '#1B5E20', 200, FALSE, 'en'),
    ('Freelance',        'INCOME',  'briefcase',      '#33691E', 210, FALSE, 'en'),
    ('Sales',            'INCOME',  'tag',            '#00695C', 220, FALSE, 'en'),
    ('Interest',         'INCOME',  'trending-up',    '#004D40', 230, FALSE, 'en'),
    ('Refunds',          'INCOME',  'undo',           '#558B2F', 240, FALSE, 'en'),
    ('Other income',     'INCOME',  'ellipsis',       '#757575', 250, TRUE, 'en')
ON CONFLICT (language, name) DO NOTHING;

COMMIT;
