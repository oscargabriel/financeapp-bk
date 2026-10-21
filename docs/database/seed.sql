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
INSERT INTO finance.default_categories (name, applies_to, icon, color, sort_order, is_fallback) VALUES
    ('Mercado',          'EXPENSE', 'shopping-cart',  '#2E7D32',  10, FALSE),
    ('Restaurantes',     'EXPENSE', 'utensils',       '#EF6C00',  20, FALSE),
    ('Transporte',       'EXPENSE', 'car',            '#1565C0',  30, FALSE),
    ('Vivienda',         'EXPENSE', 'home',           '#6A1B9A',  40, FALSE),
    ('Servicios',        'EXPENSE', 'plug',           '#00838F',  50, FALSE),
    ('Salud',            'EXPENSE', 'heart-pulse',    '#C62828',  60, FALSE),
    ('Educación',        'EXPENSE', 'graduation-cap', '#283593',  70, FALSE),
    ('Entretenimiento',  'EXPENSE', 'film',           '#AD1457',  80, FALSE),
    ('Ropa',             'EXPENSE', 'shirt',          '#4E342E',  90, FALSE),
    ('Tecnología',       'EXPENSE', 'laptop',         '#37474F', 100, FALSE),
    ('Suscripciones',    'EXPENSE', 'repeat',         '#5E35B1', 110, FALSE),
    ('Mascotas',         'EXPENSE', 'paw-print',      '#795548', 120, FALSE),
    ('Viajes',           'EXPENSE', 'plane',          '#0277BD', 130, FALSE),
    ('Regalos',          'EXPENSE', 'gift',           '#D81B60', 140, FALSE),
    ('Impuestos',        'EXPENSE', 'landmark',       '#455A64', 150, FALSE),
    ('Otros gastos',     'EXPENSE', 'ellipsis',       '#757575', 160, TRUE),
    ('Salario',          'INCOME',  'wallet',         '#1B5E20', 200, FALSE),
    ('Freelance',        'INCOME',  'briefcase',      '#33691E', 210, FALSE),
    ('Ventas',           'INCOME',  'tag',            '#00695C', 220, FALSE),
    ('Intereses',        'INCOME',  'trending-up',    '#004D40', 230, FALSE),
    ('Reembolsos',       'INCOME',  'undo',           '#558B2F', 240, FALSE),
    ('Otros ingresos',   'INCOME',  'ellipsis',       '#757575', 250, TRUE)
ON CONFLICT (name) DO NOTHING;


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
--    WHERE d.is_active
--   ON CONFLICT DO NOTHING;
-- =============================================================================
