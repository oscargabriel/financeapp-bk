-- =============================================================================
-- financeapp-bk : datos semilla
-- Se ejecuta después de schema.sql y es idempotente: volver a correrlo no
-- duplica filas ni pisa ediciones manuales del catálogo.
--
-- Ejecutar:  psql -U <usuario> -d financeapp -f seed.sql
-- =============================================================================

SET search_path TO finance, public;


-- =============================================================================
-- MONEDAS
-- =============================================================================

INSERT INTO finance.currencies (code, name, symbol, decimal_places) VALUES
    ('COP', 'Peso colombiano',  '$',   0),
    ('USD', 'Dólar estadounidense', 'US$', 2),
    ('EUR', 'Euro',             '€',   2),
    ('MXN', 'Peso mexicano',    'MX$', 2),
    ('VES', 'Bolívar venezolano', 'Bs.', 2),
    ('ARS', 'Peso argentino',   'AR$', 2),
    ('CLP', 'Peso chileno',     'CL$', 0),
    ('PEN', 'Sol peruano',      'S/',  2),
    ('BRL', 'Real brasileño',   'R$',  2)
ON CONFLICT (code) DO NOTHING;


-- =============================================================================
-- CATEGORÍAS POR DEFECTO
--
-- Se copian a cada usuario al registrarse (ver la consulta al final del
-- archivo). Cambiar esta tabla no altera las categorías de usuarios ya creados.
-- =============================================================================

-- is_fallback marca las categorías de respaldo, una por tipo: no se borran ni
-- cambian de nombre o tipo, y el asistente registra ahí lo que no sabe
-- clasificar (FIN-144).
INSERT INTO finance.default_categories (name, applies_to, icon, color, sort_order, is_fallback, language) VALUES
    ('Mercado',          'EXPENSE', 'shopping-cart',  '#2E7D32',  10, FALSE, 'es'),
    ('Restaurantes',     'EXPENSE', 'utensils',       '#EF6C00',  20, FALSE, 'es'),
    ('Transporte',       'EXPENSE', 'car',            '#1565C0',  30, FALSE, 'es'),
    ('Vivienda',         'EXPENSE', 'home',           '#6A1B9A',  40, FALSE, 'es'),
    ('Servicios',        'EXPENSE', 'plug',           '#00838F',  50, FALSE, 'es'),
    ('Salud',            'EXPENSE', 'heart-pulse',    '#C62828',  60, FALSE, 'es'),
    ('Educación',        'EXPENSE', 'graduation-cap', '#283593',  70, FALSE, 'es'),
    ('Entretenimiento',  'EXPENSE', 'film',           '#AD1457',  80, FALSE, 'es'),
    ('Ropa',             'EXPENSE', 'shirt',          '#4E342E',  90, FALSE, 'es'),
    ('Tecnología',       'EXPENSE', 'laptop',         '#37474F', 100, FALSE, 'es'),
    ('Suscripciones',    'EXPENSE', 'repeat',         '#5E35B1', 110, FALSE, 'es'),
    ('Mascotas',         'EXPENSE', 'paw-print',      '#795548', 120, FALSE, 'es'),
    ('Viajes',           'EXPENSE', 'plane',          '#0277BD', 130, FALSE, 'es'),
    ('Regalos',          'EXPENSE', 'gift',           '#D81B60', 140, FALSE, 'es'),
    ('Impuestos',        'EXPENSE', 'landmark',       '#455A64', 150, FALSE, 'es'),
    ('Otros gastos',     'EXPENSE', 'ellipsis',       '#757575', 160, TRUE, 'es'),
    ('Salario',          'INCOME',  'wallet',         '#1B5E20', 200, FALSE, 'es'),
    ('Freelance',        'INCOME',  'briefcase',      '#33691E', 210, FALSE, 'es'),
    ('Ventas',           'INCOME',  'tag',            '#00695C', 220, FALSE, 'es'),
    ('Intereses',        'INCOME',  'trending-up',    '#004D40', 230, FALSE, 'es'),
    ('Reembolsos',       'INCOME',  'undo',           '#558B2F', 240, FALSE, 'es'),
    ('Otros ingresos',   'INCOME',  'ellipsis',       '#757575', 250, TRUE, 'es')
ON CONFLICT (language, name) DO NOTHING;

-- La misma semilla en inglés (FIN-188): una fila por idioma, con el mismo tipo,
-- icono, color, orden y marca de respaldo que su par en español.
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


-- =============================================================================
-- COPIA DE LA SEMILLA A UN USUARIO
--
-- Esto lo ejecuta la aplicación dentro de la misma transacción del registro.
-- Queda aquí como referencia y para poblar usuarios creados a mano.
-- Los UUID los genera la app (v7); en psql se usa gen_random_uuid().
--
--   INSERT INTO finance.categories
--       (id, user_id, name, applies_to, icon, color, sort_order, is_system, is_fallback)
--   SELECT gen_random_uuid(), :'user_id', d.name, d.applies_to,
--          d.icon, d.color, d.sort_order, TRUE, d.is_fallback
--     FROM finance.default_categories d
--    WHERE d.is_active AND d.language = 'es'  -- o el idioma del usuario
--   ON CONFLICT DO NOTHING;
-- =============================================================================
