-- =============================================================================
-- financeapp-bk : escenario de pruebas
--
-- Re-ejecutable: borra el usuario de pruebas con todo lo suyo y lo vuelve a
-- crear desde cero. Correrlo dos veces seguidas deja exactamente el mismo
-- estado, así que sirve para probar el modelo mientras se construye.
--
-- Las fechas son relativas al mes en curso, no fijas: el escenario siempre
-- tiene movimientos de "este mes" y "el mes pasado".
--
-- Ejecutar:  psql -U postgres -d financeapp -f docs/database/test-data.sql
-- Verificar: psql -U postgres -d financeapp -f docs/database/test-checks.sql
-- =============================================================================

\set ON_ERROR_STOP on
SET search_path TO finance, public;

\set uid      '10000000-0000-7000-8000-000000000001'
\set inactivo '10000000-0000-7000-8000-000000000002'
\set cash     '20000000-0000-7000-8000-000000000001'
\set debit    '20000000-0000-7000-8000-000000000002'
\set credit   '20000000-0000-7000-8000-000000000003'
\set usd      '20000000-0000-7000-8000-000000000004'
\set nequi    '20000000-0000-7000-8000-000000000005'
\set davivienda '20000000-0000-7000-8000-000000000006'
\set cigarrillos '30000000-0000-7000-8000-000000000170'
\set pendientes          '10000000-0000-7000-8000-000000000003'
\set cuenta_pendientes   '20000000-0000-7000-8000-000000000007'
\set bolsillo_pendientes '20000000-0000-7000-8000-000000000008'
\set pendiente_gasto     '70000000-0000-7000-8000-000000000001'
\set pendiente_traslado  '70000000-0000-7000-8000-000000000002'
\set pendiente_rechazo   '70000000-0000-7000-8000-000000000003'
\set grupo_pendientes    '71000000-0000-7000-8000-000000000001'
\set grupo_rechazo       '71000000-0000-7000-8000-000000000002'
\set pendiente_correo    '70000000-0000-7000-8000-000000000004'
\set grupo_correo        '71000000-0000-7000-8000-000000000003'
\set series              '10000000-0000-7000-8000-000000000004'
\set cuenta_atrasada     '20000000-0000-7000-8000-000000000009'
\set cuenta_series       '20000000-0000-7000-8000-000000000010'
\set cuenta_series_otra  '20000000-0000-7000-8000-000000000011'
\set serie_atrasada      '80000000-0000-7000-8000-000000000001'
\set cuenta_desactivada  '20000000-0000-7000-8000-000000000016'
\set cuenta_borrada_s    '20000000-0000-7000-8000-000000000017'
\set cuenta_sin_categoria '20000000-0000-7000-8000-000000000018'
\set club_viejo          '30000000-0000-7000-8000-000000000171'
\set serie_desactivada   '80000000-0000-7000-8000-000000000002'
\set serie_cuenta_borrada '80000000-0000-7000-8000-000000000003'
\set serie_sin_categoria '80000000-0000-7000-8000-000000000004'
\set cuotas              '10000000-0000-7000-8000-000000000005'
\set visa                '20000000-0000-7000-8000-000000000012'
\set visa_31             '20000000-0000-7000-8000-000000000013'
\set visa_sin_corte      '20000000-0000-7000-8000-000000000014'
\set ahorros_cuotas      '20000000-0000-7000-8000-000000000015'
\set compra_ajena        '90000000-0000-7000-8000-000000000001'
\set visa_guardada       '20000000-0000-7000-8000-000000000019'
\set compra_guardada     '90000000-0000-7000-8000-000000000002'
\set telegram            '10000000-0000-7000-8000-000000000006'
\set borrado             '10000000-0000-7000-8000-000000000010'
\set borrado_perfil      '10000000-0000-7000-8000-000000000011'
\set billetera_telegram  '20000000-0000-7000-8000-000000000024'
\set telegram_gratis     '10000000-0000-7000-8000-000000000016'
\set billetera_gratis    '20000000-0000-7000-8000-000000000027'
\set telegram_uno        '10000000-0000-7000-8000-000000000018'
\set telegram_dos        '10000000-0000-7000-8000-000000000019'
\set telegram_cupo       '10000000-0000-7000-8000-0000000009f1'
\set saldo               '10000000-0000-7000-8000-000000000009'
\set gratis              '10000000-0000-7000-8000-000000000012'
\set cortesia_vencida    '10000000-0000-7000-8000-000000000013'
\set debito_pesos        '20000000-0000-7000-8000-000000000020'
\set debito_dolares      '20000000-0000-7000-8000-000000000021'
\set debito_apagada      '20000000-0000-7000-8000-000000000022'
\set efectivo_saldo      '20000000-0000-7000-8000-000000000023'
\set grupo_saldo         '71000000-0000-7000-8000-000000000004'
\set pausa               '10000000-0000-7000-8000-000000000014'
\set pausa_par           '10000000-0000-7000-8000-000000000015'
\set cuenta_pausa        '20000000-0000-7000-8000-000000000025'
\set cuenta_pausa_par    '20000000-0000-7000-8000-000000000026'
\set afiliacion_pausa    '40000000-0000-7000-8000-000000000001'
\set gasto_pausa_par     '73000000-0000-7000-8000-000000000001'
\set parte_pausa         '72000000-0000-7000-8000-000000000001'
\set pendiente_compartido '70000000-0000-7000-8000-000000000005'
\set pendiente_propio_1  '70000000-0000-7000-8000-000000000006'
\set pendiente_propio_2  '70000000-0000-7000-8000-000000000007'
\set grupo_compartido    '71000000-0000-7000-8000-000000000005'
\set grupo_propio_1      '71000000-0000-7000-8000-000000000006'
\set grupo_propio_2      '71000000-0000-7000-8000-000000000007'
\set pendientes_cuotas   '10000000-0000-7000-8000-000000000017'
\set pc_visa             '20000000-0000-7000-8000-000000000028'
\set pc_visa_sin_corte   '20000000-0000-7000-8000-000000000029'
\set pc_ahorros          '20000000-0000-7000-8000-000000000030'
\set p_tres              '70000000-0000-7000-8000-000000000008'
\set p_lote_cuotas       '70000000-0000-7000-8000-000000000009'
\set p_lote_normal       '70000000-0000-7000-8000-000000000010'
\set p_grupo_cuotas      '70000000-0000-7000-8000-000000000011'
\set p_grupo_normal      '70000000-0000-7000-8000-000000000012'
\set p_sin_corte         '70000000-0000-7000-8000-000000000013'
\set p_sin_corte_otro    '70000000-0000-7000-8000-000000000014'
\set p_rechazo           '70000000-0000-7000-8000-000000000015'
\set p_ahorros           '70000000-0000-7000-8000-000000000016'
\set p_futuro            '70000000-0000-7000-8000-000000000017'
\set p_ingreso           '70000000-0000-7000-8000-000000000018'
\set p_dos_pesos         '70000000-0000-7000-8000-000000000019'
\set p_sin_corte_libre   '70000000-0000-7000-8000-000000000020'
\set p_cambiar           '70000000-0000-7000-8000-000000000021'
\set g_tres              '71000000-0000-7000-8000-000000000008'
\set g_lote_cuotas       '71000000-0000-7000-8000-000000000009'
\set g_lote_normal       '71000000-0000-7000-8000-000000000010'
\set g_cuotas            '71000000-0000-7000-8000-000000000011'
\set g_sin_corte         '71000000-0000-7000-8000-000000000012'
\set g_rechazo           '71000000-0000-7000-8000-000000000013'
\set g_ahorros           '71000000-0000-7000-8000-000000000014'
\set g_futuro            '71000000-0000-7000-8000-000000000015'
\set g_ingreso           '71000000-0000-7000-8000-000000000016'
\set g_dos_pesos         '71000000-0000-7000-8000-000000000017'
\set g_sin_corte_libre   '71000000-0000-7000-8000-000000000018'
\set g_cambiar           '71000000-0000-7000-8000-000000000019'

BEGIN;

-- Borrado del escenario anterior. El resto cae en cascada desde users.
DELETE FROM finance.users
 WHERE email IN ('prueba@financeapp.local', 'inactivo@financeapp.local', 'pendientes@financeapp.local',
                 'series@financeapp.local', 'cuotas@financeapp.local', 'telegram@financeapp.local',
                 'telegram-par1@financeapp.local', 'telegram-par2@financeapp.local',
                 'telegram-gratis@financeapp.local', 'telegram-uno@financeapp.local',
                 'telegram-dos@financeapp.local', 'asistente-cupo-telegram@financeapp.local',
                 'saldo@financeapp.local', 'borrado@financeapp.local', 'borrado-perfil@financeapp.local',
                 'gratis@financeapp.local', 'cortesia-vencida@financeapp.local',
                 'afiliados-a@financeapp.local', 'afiliados-b@financeapp.local', 'afiliados-c@financeapp.local',
                 'compartidos-a@financeapp.local', 'compartidos-b@financeapp.local', 'compartidos-c@financeapp.local',
                 'saldos-a@financeapp.local', 'saldos-b@financeapp.local', 'saldos-c@financeapp.local',
                 'lote-a@financeapp.local', 'lote-b@financeapp.local', 'lote-c@financeapp.local',
                 'aprobar-a@financeapp.local', 'aprobar-b@financeapp.local',
                 'pausa@financeapp.local', 'pausa-par@financeapp.local',
                 'pendientes-cuotas@financeapp.local');

-- Los requests de alta de bruno/ crean un usuario nuevo en cada corrida: auth/ con el correo
-- registro-<timestamp>@bruno.local, monthly-spending/ con sin-datos-<timestamp>@bruno.local,
-- categories/ con categorias-<timestamp>@bruno.local, accounts/ con cuentas-<timestamp>@bruno.local,
-- transactions/ con transacciones-<timestamp>@bruno.local, reports/ con reportes-<timestamp>@bruno.local
-- y usd-<timestamp>@bruno.local. Las carpetas que afilian o comparten (affiliations/, shares/,
-- affiliate-balances/, pending-batch/ y pending-approve-batch/) ya no registran a nadie desde
-- FIN-170: entran con usuarios sembrados mas abajo.
-- Sus cuentas, movimientos y afiliaciones caen en cascada.
-- Recargar este escenario es lo que los limpia.
DELETE FROM finance.users WHERE email LIKE '%@bruno.local';

-- auth/registro-admitido-exacto lo registra en cada corrida: sin borrarlo, la siguiente daria 409.
DELETE FROM finance.users WHERE email = 'invitado@financeapp.local';

-- Lista de admitidos del alta (FA-103). El dominio deja registrar a todos los requests de alta de
-- bruno/, cuyo correo cambia en cada corrida; el correo exacto es el que prueba esa otra forma.
-- La demo agrega @front.local; la lista es compartida, por eso ON CONFLICT.
INSERT INTO finance.registration_allowlist (entry)
VALUES ('@bruno.local'), ('invitado@financeapp.local')
ON CONFLICT DO NOTHING;


-- -----------------------------------------------------------------------------
-- Usuario
-- -----------------------------------------------------------------------------
-- El hash es BCrypt cost 10 de la contrasena 'claveDePrueba123', y esta escrito aqui en vez
-- de generarse porque psql no sabe calcular BCrypt sin pgcrypto. Versionar el hash obliga a
-- documentar la clave en alguna parte, y este comentario es donde se busca; la copia que usan
-- los requests vive en bruno/.env como TEST_USER_PASSWORD para que ninguno la lleve incrustada.
-- Es un dato del escenario local, no una credencial: no abre nada fuera de esta base.
INSERT INTO finance.users
    (id, email, password_hash, first_name, last_name, phone, birth_date,
     telegram_chat_id, base_currency_code, timezone)
VALUES
    (:'uid'::uuid, 'prueba@financeapp.local',
     '$2a$10$a1kFiM14Uwu.ShxTcDB0seZDpwZFth4V8tIwytSj8jR46/UK1cAmy',
     'Ana', 'Prueba', '+573001234567', DATE '1995-03-14',
     123456789, 'COP', 'America/Bogota');


-- Misma contrasena que el usuario de arriba, y a proposito: lo unico que cambia entre los dos
-- es is_active, asi que un login que lo dejara entrar solo podria haber fallado en ese filtro.
-- Sin categorias ni movimientos: no existe para ningun otro request de la coleccion.
-- Su celular no lo ocupa: ux_users_phone solo cuenta a quien tiene el chat guardado, y bruno/auth/ lo
-- pide y recibe 201 (FIN-206).
INSERT INTO finance.users
    (id, email, password_hash, first_name, phone, base_currency_code, timezone, is_active)
VALUES
    (:'inactivo'::uuid, 'inactivo@financeapp.local',
     '$2a$10$a1kFiM14Uwu.ShxTcDB0seZDpwZFth4V8tIwytSj8jR46/UK1cAmy',
     'Cuenta', '+573009990005', 'COP', 'America/Bogota', FALSE);

-- Planes (FIN-31, FIN-176). Misma contrasena que prueba@. gratis@ tiene plan FREE: es el usuario del plan
-- gratis. cortesia-vencida@ tiene COURTESY con plan_ends_at vencido, que ejercita el mapeo de un plan_ends_at no nulo. Sin
-- celular ni categorias: solo bruno/users/ los usa, para leer su perfil.
INSERT INTO finance.users
    (id, email, password_hash, first_name, base_currency_code, timezone)
VALUES
    (:'gratis'::uuid, 'gratis@financeapp.local',
     '$2a$10$a1kFiM14Uwu.ShxTcDB0seZDpwZFth4V8tIwytSj8jR46/UK1cAmy',
     'Gratis', 'COP', 'America/Bogota'),
    (:'cortesia_vencida'::uuid, 'cortesia-vencida@financeapp.local',
     '$2a$10$a1kFiM14Uwu.ShxTcDB0seZDpwZFth4V8tIwytSj8jR46/UK1cAmy',
     'Vencida', 'COP', 'America/Bogota');

-- Usuarios borrados: su celular queda libre (FIN-147). Uno por carpeta para que ninguna dependa
-- del orden de la otra: bruno/auth/ registra el de borrado@ y bruno/users/ pone en un perfil el
-- de borrado-perfil@.
INSERT INTO finance.users
    (id, email, password_hash, first_name, phone, base_currency_code, timezone, deleted_at)
VALUES
    (:'borrado'::uuid, 'borrado@financeapp.local',
     '$2a$10$a1kFiM14Uwu.ShxTcDB0seZDpwZFth4V8tIwytSj8jR46/UK1cAmy',
     'Borrado', '+573009990004', 'COP', 'America/Bogota', now()),
    (:'borrado_perfil'::uuid, 'borrado-perfil@financeapp.local',
     '$2a$10$a1kFiM14Uwu.ShxTcDB0seZDpwZFth4V8tIwytSj8jR46/UK1cAmy',
     'Borrado', '+573009990006', 'COP', 'America/Bogota', now());


-- Refresh tokens que bruno/auth/ no puede conseguir con un login (FIN-47): uno vencido del usuario
-- de pruebas y uno vigente del inactivo. Los valores en claro son los que mandan esos requests; la
-- tabla guarda solo su SHA-256, como hace la aplicacion. Caen en cascada con sus usuarios.
-- Los tres -fin51 son del inactivo, que no puede hacer login: lo que se le borre lo borro el login
-- de otro. check-refresh-tokens.sql comprueba al final que la limpieza se llevo el vencido hace 8
-- dias y dejo el usado y el revocado de una sesion vigente.
INSERT INTO finance.refresh_tokens
    (id, user_id, family_id, token_hash, token_version, expires_at, created_at)
VALUES
    (gen_random_uuid(), :'uid'::uuid, gen_random_uuid(),
     encode(sha256(convert_to('refresh-vencido-de-pruebas-fin47', 'UTF8')), 'hex'),
     0, now() - INTERVAL '1 hour', now() - INTERVAL '25 hours'),
    (gen_random_uuid(), :'inactivo'::uuid, gen_random_uuid(),
     encode(sha256(convert_to('refresh-de-usuario-inactivo-fin47', 'UTF8')), 'hex'),
     0, now() + INTERVAL '23 hours', now() - INTERVAL '1 hour');

INSERT INTO finance.refresh_tokens
    (id, user_id, family_id, token_hash, token_version, expires_at, created_at, used_at, revoked_at)
VALUES
    (gen_random_uuid(), :'inactivo'::uuid, gen_random_uuid(),
     encode(sha256(convert_to('refresh-vencido-hace-8-dias-fin51', 'UTF8')), 'hex'),
     0, now() - INTERVAL '8 days', now() - INTERVAL '9 days', NULL, NULL),
    (gen_random_uuid(), :'inactivo'::uuid, gen_random_uuid(),
     encode(sha256(convert_to('refresh-usado-vigente-fin51', 'UTF8')), 'hex'),
     0, now() + INTERVAL '23 hours', now() - INTERVAL '1 hour', now() - INTERVAL '30 minutes', NULL),
    (gen_random_uuid(), :'inactivo'::uuid, gen_random_uuid(),
     encode(sha256(convert_to('refresh-revocado-vigente-fin51', 'UTF8')), 'hex'),
     0, now() + INTERVAL '23 hours', now() - INTERVAL '1 hour', NULL, now() - INTERVAL '10 minutes');


-- -----------------------------------------------------------------------------
-- Categorías: copia de la semilla, igual que hace el registro en la aplicación
-- -----------------------------------------------------------------------------
INSERT INTO finance.categories
    (id, user_id, name, applies_to, icon, color, sort_order, is_system, is_fallback)
SELECT gen_random_uuid(), :'uid'::uuid, d.name, d.applies_to, d.icon, d.color, d.sort_order, TRUE, d.is_fallback
  FROM finance.default_categories d
 WHERE d.is_active AND d.language = 'es';

-- Una categoría propia, para probar que conviven con las del sistema.
INSERT INTO finance.categories (id, user_id, name, applies_to, icon, color, sort_order)
VALUES (gen_random_uuid(), :'uid'::uuid, 'Gimnasio', 'EXPENSE', 'dumbbell', '#00695C', 300);

-- La semilla no trae ninguna BOTH: sin esta, el filtro de bruno/categories/ no tendria como
-- probar que pedir EXPENSE o INCOME tambien devuelve las que sirven para los dos.
INSERT INTO finance.categories (id, user_id, name, applies_to, icon, color, sort_order)
VALUES (gen_random_uuid(), :'uid'::uuid, 'Ajustes', 'BOTH', 'sliders-horizontal', '#607D8B', 260);

-- Borrada logicamente: GET /api/categories no la puede devolver. Id fijo para que
-- bruno/categories/ pueda pedirla y comprobar el 404 del PATCH.
INSERT INTO finance.categories (id, user_id, name, applies_to, icon, color, sort_order, deleted_at)
VALUES (:'cigarrillos'::uuid, :'uid'::uuid, 'Cigarrillos', 'EXPENSE', 'flame', '#BF360C', 170, now());


-- -----------------------------------------------------------------------------
-- Cuentas
-- -----------------------------------------------------------------------------
INSERT INTO finance.accounts (id, user_id, name, type, currency_code, initial_balance)
VALUES
    (:'cash'::uuid,  :'uid'::uuid, 'Efectivo',    'CASH',    'COP',  500000),
    (:'debit'::uuid, :'uid'::uuid, 'Bancolombia', 'DEBIT',   'COP', 2000000),
    (:'usd'::uuid,   :'uid'::uuid, 'Ahorros USD', 'SAVINGS', 'USD',    1200);

INSERT INTO finance.accounts
    (id, user_id, name, type, currency_code, initial_balance,
     credit_limit, statement_day, payment_due_day, monthly_interest_rate)
VALUES
    (:'credit'::uuid, :'uid'::uuid, 'Visa', 'CREDIT', 'COP', 0, 5000000, 15, 5, 2.1);

-- Desactivada: GET /api/accounts solo la devuelve con includeInactive=true. Sin movimientos, asi
-- que su saldo vigente es el inicial.
INSERT INTO finance.accounts (id, user_id, name, type, currency_code, initial_balance, is_active)
VALUES (:'nequi'::uuid, :'uid'::uuid, 'Nequi', 'DEBIT', 'COP', 80000, FALSE);

-- Borrada logicamente: GET /api/accounts no la devuelve nunca, ni con includeInactive=true. Id
-- fijo para que bruno/accounts/ pueda pedirla y comprobar el 404 del PATCH.
INSERT INTO finance.accounts (id, user_id, name, type, currency_code, initial_balance, deleted_at)
VALUES (:'davivienda'::uuid, :'uid'::uuid, 'Davivienda', 'SAVINGS', 'COP', 150000, now());


-- -----------------------------------------------------------------------------
-- Tasas de cambio
-- -----------------------------------------------------------------------------
-- La tabla no es por usuario y en la base local la llenan el stub de verificar-bruno.ps1 y el
-- proveedor real cuando la app se levanta a mano (FA-120). Se vacia entera para que bruno/exchange-rates/
-- no dependa de esas filas: una real de hace 15 dias cambiaria la tasa anterior que espera. "Hoy" es
-- el de Bogota, el mismo que usa la app con app.timezone.
--
-- Hace 35 dias vale lo mismo que hoy: todo el mes en curso cae despues, asi que el movimiento en USD
-- del mes vale 4100 por dolar en los reportes sea cual sea el dia (FA-122). La de hace 45 dias es la
-- mas antigua: la usa lo que tenga fecha anterior, y bruno/exchange-rates/ la pide como tasa anterior.
-- Van antes que los movimientos: trg_transactions_usd_equivalent las necesita para insertarlos.
DELETE FROM finance.exchange_rates;

INSERT INTO finance.exchange_rates (from_currency_code, to_currency_code, rate, rate_date)
SELECT 'USD', 'COP', t.rate, (now() AT TIME ZONE 'America/Bogota')::date - t.dias
  FROM (VALUES (4100.0000000000, 0), (4100.0000000000, 35), (3900.0000000000, 45)) AS t (rate, dias);


-- -----------------------------------------------------------------------------
-- Moneda inactiva
-- -----------------------------------------------------------------------------
-- La semilla solo trae monedas activas: sin esta, nada en bruno/catalogs/ probaria que
-- GET /api/catalogs/currencies filtra por is_active. XTS es el codigo que ISO 4217 reserva para
-- pruebas, y va aqui y no en seed.sql porque en Neon no debe existir.
INSERT INTO finance.currencies (code, name, symbol, decimal_places, is_active)
VALUES ('XTS', 'Moneda de prueba', 'XTS', 2, FALSE)
ON CONFLICT (code) DO UPDATE SET is_active = FALSE;


-- -----------------------------------------------------------------------------
-- Instante del mes en curso: el desfase desde el día 1 en hora de Bogotá,
-- recortado al pasado. Un movimiento con fecha futura estaría programado
-- (FA-106) y no contaría, así que sin el recorte los totales del escenario
-- dependerían del día del mes en que se cargue. El recorte deja cada fila
-- distinta, antes de now() y en el mismo orden del desfase: la que caería en el
-- futuro queda a (31 días - desfase) / 1000 antes de now(), menos de 45 minutos.
-- -----------------------------------------------------------------------------
CREATE OR REPLACE FUNCTION pg_temp.en_el_mes(desfase INTERVAL)
RETURNS TIMESTAMPTZ
LANGUAGE sql
STABLE
AS $$
    SELECT LEAST(date_trunc('month', now() AT TIME ZONE 'America/Bogota') + desfase,
                 (now() AT TIME ZONE 'America/Bogota') - (INTERVAL '31 days' - desfase) / 1000)
           AT TIME ZONE 'America/Bogota';
$$;


-- -----------------------------------------------------------------------------
-- Gastos e ingresos del mes en curso
-- -----------------------------------------------------------------------------
INSERT INTO finance.transactions
    (id, user_id, account_id, category_id, type, amount, currency_code,
     exchange_rate, amount_base, description, occurred_at, origin)
SELECT gen_random_uuid(), :'uid'::uuid, m.account_id, c.id, m.type, m.amount, 'COP',
       1, m.amount, m.description, pg_temp.en_el_mes(m.desfase), m.origin
  FROM (VALUES
        (:'debit'::uuid,  'Vivienda',        'EXPENSE', 1200000::numeric, 'Arriendo',            INTERVAL '0 day 8 hours',   'WEB'),
        (:'debit'::uuid,  'Salario',         'INCOME',  4500000::numeric, 'Salario quincena 1',  INTERVAL '0 day 9 hours',   'WEB'),
        (:'credit'::uuid, 'Mercado',         'EXPENSE',   85000::numeric, 'Carne y verduras',    INTERVAL '1 day 10 hours',  'TELEGRAM'),
        (:'credit'::uuid, 'Restaurantes',    'EXPENSE',   38000::numeric, 'Almuerzo',            INTERVAL '3 day 13 hours',  'TELEGRAM'),
        (:'cash'::uuid,   'Transporte',      'EXPENSE',   15000::numeric, 'Taxi',                INTERVAL '4 day 7 hours',   'TELEGRAM'),
        (:'debit'::uuid,  'Servicios',       'EXPENSE',  180000::numeric, 'Luz y agua',          INTERVAL '7 day 11 hours',  'WEB'),
        (:'cash'::uuid,   'Mercado',         'EXPENSE',   42500::numeric, 'Fruta',               INTERVAL '11 day 18 hours', 'TELEGRAM'),
        (:'debit'::uuid,  'Freelance',       'INCOME',   800000::numeric, 'Proyecto externo',    INTERVAL '14 day 16 hours', 'WEB'),
        (:'credit'::uuid, 'Entretenimiento', 'EXPENSE',   60000::numeric, 'Cine',                INTERVAL '19 day 20 hours', 'WEB'),
        (:'debit'::uuid,  'Salud',           'EXPENSE',   90000::numeric, 'Consulta médica',     INTERVAL '21 day 9 hours',  'WEB'),
        (:'credit'::uuid, 'Suscripciones',   'EXPENSE',   25000::numeric, 'Streaming',           INTERVAL '24 day 6 hours',  'IMPORT'),
        (:'cash'::uuid,   'Gimnasio',        'EXPENSE',  120000::numeric, 'Mensualidad',         INTERVAL '25 day 19 hours', 'WEB'),
        (:'cash'::uuid,   'Restaurantes',    'EXPENSE',   50000::numeric, 'Cena',                INTERVAL '27 day 21 hours 30 minutes', 'TELEGRAM')
       ) AS m(account_id, category_name, type, amount, description, desfase, origin)
  JOIN finance.categories c
    ON c.user_id = :'uid'::uuid AND c.name = m.category_name;


-- -----------------------------------------------------------------------------
-- Transferencias del mes en curso
-- -----------------------------------------------------------------------------
INSERT INTO finance.transactions
    (id, user_id, account_id, destination_account_id, type, amount, destination_amount,
     currency_code, exchange_rate, amount_base, description, occurred_at, origin)
SELECT gen_random_uuid(), :'uid'::uuid, :'debit'::uuid, :'cash'::uuid, 'TRANSFER',
       300000, NULL, 'COP', 1, 300000, 'Retiro de cajero',
       pg_temp.en_el_mes(INTERVAL '2 day 12 hours'), 'WEB';

-- Transferencia entre monedas distintas: salen 100 USD y entran 410.000 COP.
INSERT INTO finance.transactions
    (id, user_id, account_id, destination_account_id, type, amount, destination_amount,
     currency_code, exchange_rate, amount_base, description, occurred_at, origin)
SELECT gen_random_uuid(), :'uid'::uuid, :'usd'::uuid, :'debit'::uuid, 'TRANSFER',
       100, 410000, 'USD', 4100, 410000, 'Cambio de dólares',
       pg_temp.en_el_mes(INTERVAL '9 day 15 hours'), 'WEB';


-- -----------------------------------------------------------------------------
-- Mes anterior, para tener con qué comparar
-- -----------------------------------------------------------------------------
INSERT INTO finance.transactions
    (id, user_id, account_id, category_id, type, amount, currency_code,
     exchange_rate, amount_base, description, occurred_at, origin)
SELECT gen_random_uuid(), :'uid'::uuid, m.account_id, c.id, m.type, m.amount, 'COP',
       1, m.amount, m.description, (r.m0 + m.desfase) AT TIME ZONE 'America/Bogota', 'WEB'
  FROM (VALUES
        (:'debit'::uuid,  'Vivienda',     'EXPENSE', 1200000::numeric, 'Arriendo',           INTERVAL '0 day 8 hours'),
        (:'debit'::uuid,  'Salario',      'INCOME',  4500000::numeric, 'Salario',            INTERVAL '0 day 9 hours'),
        (:'credit'::uuid, 'Mercado',      'EXPENSE',  320000::numeric, 'Mercado del mes',    INTERVAL '5 day 11 hours'),
        (:'credit'::uuid, 'Restaurantes', 'EXPENSE',   95000::numeric, 'Cena',               INTERVAL '12 day 20 hours'),
        (:'cash'::uuid,   'Transporte',   'EXPENSE',   40000::numeric, 'Buses',              INTERVAL '18 day 7 hours'),
        (:'debit'::uuid,  'Servicios',    'EXPENSE',  165000::numeric, 'Luz y agua',         INTERVAL '22 day 11 hours')
       ) AS m(account_id, category_name, type, amount, description, desfase)
 CROSS JOIN (SELECT date_trunc('month', now() AT TIME ZONE 'America/Bogota')
                    - INTERVAL '1 month' AS m0) r
  JOIN finance.categories c
    ON c.user_id = :'uid'::uuid AND c.name = m.category_name;


-- -----------------------------------------------------------------------------
-- Hace dos meses: gastos e ingresos, y a propósito SIN meta global
--
-- Es el único mes del escenario que no tiene budget con category_id IS NULL, así
-- que v_monthly_spending lo devuelve con budget_amount, remaining y percent_used
-- en NULL. Sirve para distinguir "no configuró meta" de "meta en cero", que no
-- son lo mismo. El ingreso comprueba de paso que la vista solo suma los EXPENSE.
--
-- Los buses caen el último día del mes a las 21:30 de Bogotá, que en UTC ya es
-- el día siguiente: prueban la frontera del día. Van en este mes y no en el en
-- curso porque una fila a fin del mes en curso estaría programada (FA-106).
-- -----------------------------------------------------------------------------
INSERT INTO finance.transactions
    (id, user_id, account_id, category_id, type, amount, currency_code,
     exchange_rate, amount_base, description, occurred_at, origin)
SELECT gen_random_uuid(), :'uid'::uuid, m.account_id, c.id, m.type, m.amount, 'COP',
       1, m.amount, m.description, (r.m0 + m.desfase) AT TIME ZONE 'America/Bogota', 'WEB'
  FROM (VALUES
        (:'debit'::uuid,  'Vivienda',  'EXPENSE', 1200000::numeric, 'Arriendo',          INTERVAL '0 day 8 hours'),
        (:'debit'::uuid,  'Salario',   'INCOME',  4500000::numeric, 'Salario',           INTERVAL '0 day 9 hours'),
        (:'cash'::uuid,   'Mercado',   'EXPENSE',  210000::numeric, 'Mercado del mes',   INTERVAL '6 day 10 hours'),
        (:'credit'::uuid, 'Transporte','EXPENSE',   35000::numeric, 'Buses de fin de mes', INTERVAL '1 month' - INTERVAL '2 hours 30 minutes')
       ) AS m(account_id, category_name, type, amount, description, desfase)
 CROSS JOIN (SELECT date_trunc('month', now() AT TIME ZONE 'America/Bogota')
                    - INTERVAL '2 month' AS m0) r
  JOIN finance.categories c
    ON c.user_id = :'uid'::uuid AND c.name = m.category_name;


-- -----------------------------------------------------------------------------
-- Metas
--   * Global de este mes: 2.000.000
--   * Restaurantes se pasa del tope (88.000 sobre 80.000)
--   * Mes siguiente: solo meta, sin gastos todavía, y en USD: 500
--   * Hace dos meses: deliberadamente ausente, para el caso NULL
--   * Viajes tiene su tope en USD: 100
--
-- Las dos metas en USD son las únicas en otra moneda que la persona (FIN-29):
-- las vistas las convierten con la tasa del día 1 de su mes. Ese día la tasa
-- vigente es la de hoy (mes siguiente) o la de hace 35 días (mes en curso), las
-- dos en 4100, así que se ven como 2.050.000 y 410.000 sea cual sea el día.
-- -----------------------------------------------------------------------------
INSERT INTO finance.budgets (id, user_id, period_month, category_id, amount, currency_code)
SELECT gen_random_uuid(), :'uid'::uuid, (r.m0 + b.mes)::date, NULL, b.amount, b.currency
  FROM (VALUES
        (INTERVAL '0 month',  2000000::numeric, 'COP'),
        (INTERVAL '-1 month', 1800000::numeric, 'COP'),
        (INTERVAL '1 month',      500::numeric, 'USD')
       ) AS b(mes, amount, currency)
 CROSS JOIN (SELECT date_trunc('month', now() AT TIME ZONE 'America/Bogota') AS m0) r;

INSERT INTO finance.budgets (id, user_id, period_month, category_id, amount, currency_code)
SELECT gen_random_uuid(), :'uid'::uuid, r.m0::date, c.id, b.amount, b.currency
  FROM (VALUES
        ('Mercado',      150000::numeric, 'COP'),
        ('Restaurantes',  80000::numeric, 'COP'),
        ('Transporte',    60000::numeric, 'COP'),
        ('Viajes',           100::numeric, 'USD')
       ) AS b(category_name, amount, currency)
 CROSS JOIN (SELECT date_trunc('month', now() AT TIME ZONE 'America/Bogota') AS m0) r
  JOIN finance.categories c
    ON c.user_id = :'uid'::uuid AND c.name = b.category_name;


-- -----------------------------------------------------------------------------
-- Movimientos pendientes de aprobación (FA-76)
--
-- Usuario aparte, con la misma clave, para bruno/pending/: aprobar mueve saldos
-- y totales, y en prueba@ los verifican otras carpetas. Esa carpeta aprueba y
-- rechaza estas filas, así que entre dos corridas hay que recargar este script.
--
-- Saldos con solo el gasto confirmado: Cuenta pendientes 970.000, Bolsillo 0.
-- Los pendientes no los mueven hasta aprobarse.
-- -----------------------------------------------------------------------------
INSERT INTO finance.users
    (id, email, password_hash, first_name, base_currency_code, timezone)
VALUES
    (:'pendientes'::uuid, 'pendientes@financeapp.local',
     '$2a$10$a1kFiM14Uwu.ShxTcDB0seZDpwZFth4V8tIwytSj8jR46/UK1cAmy',
     'Pendientes', 'COP', 'America/Bogota');

INSERT INTO finance.categories
    (id, user_id, name, applies_to, icon, color, sort_order, is_system, is_fallback)
SELECT gen_random_uuid(), :'pendientes'::uuid, d.name, d.applies_to, d.icon, d.color, d.sort_order, TRUE, d.is_fallback
  FROM finance.default_categories d
 WHERE d.is_active AND d.language = 'es';

INSERT INTO finance.accounts (id, user_id, name, type, currency_code, initial_balance)
VALUES
    (:'cuenta_pendientes'::uuid,   :'pendientes'::uuid, 'Cuenta pendientes',   'DEBIT', 'COP', 1000000),
    (:'bolsillo_pendientes'::uuid, :'pendientes'::uuid, 'Bolsillo pendientes', 'CASH',  'COP',       0);

-- Del más antiguo al más reciente: el confirmado, el pendiente de correo, el que
-- se rechaza, la transferencia y el gasto. GET /api/transactions/pending los
-- devuelve al revés. Los pendientes llevan origen TELEGRAM, como los que crea el
-- asistente (FA-77), salvo el de correo, que lleva EMAIL (FIN-101): ningún
-- endpoint lo produce todavía. La transferencia y el gasto entraron juntos, en
-- un grupo (FIN-58); el que se rechaza y el de correo, cada uno en el suyo.
INSERT INTO finance.transactions
    (id, user_id, account_id, destination_account_id, category_id, type, amount,
     currency_code, exchange_rate, amount_base, description, occurred_at, status, origin, group_id)
SELECT m.id, :'pendientes'::uuid, :'cuenta_pendientes'::uuid, m.destino,
       (SELECT c.id FROM finance.categories c
         WHERE c.user_id = :'pendientes'::uuid AND c.name = m.category_name),
       m.type, m.amount, 'COP', 1, m.amount, m.description,
       pg_temp.en_el_mes(m.desfase), m.status,
       CASE WHEN m.id = :'pendiente_correo'::uuid THEN 'EMAIL'
            WHEN m.status = 'PENDING' THEN 'TELEGRAM' ELSE 'WEB' END, m.grupo
  FROM (VALUES
        (gen_random_uuid(),           NULL::uuid,                     'Mercado', 'EXPENSE',   30000::numeric, 'Mercado confirmado',  INTERVAL '0 day 10 hours', 'CONFIRMED', NULL::uuid),
        (:'pendiente_correo'::uuid,   NULL::uuid,                     'Mercado', 'EXPENSE',   35000::numeric, 'Compra con tarjeta *4521', INTERVAL '0 day 10 hours 30 minutes', 'PENDING', :'grupo_correo'::uuid),
        (:'pendiente_rechazo'::uuid,  NULL::uuid,                     'Mercado', 'EXPENSE',   20000::numeric, 'Gasto mal leído',     INTERVAL '0 day 11 hours', 'PENDING',   :'grupo_rechazo'::uuid),
        (:'pendiente_traslado'::uuid, :'bolsillo_pendientes'::uuid,   NULL,      'TRANSFER', 100000::numeric, 'Al bolsillo',         INTERVAL '0 day 12 hours', 'PENDING',   :'grupo_pendientes'::uuid),
        (:'pendiente_gasto'::uuid,    NULL::uuid,                     'Mercado', 'EXPENSE',   45000::numeric, 'Mercado del asistente', INTERVAL '0 day 13 hours', 'PENDING', :'grupo_pendientes'::uuid)
       ) AS m(id, destino, category_name, type, amount, description, desfase, status, grupo);


-- -----------------------------------------------------------------------------
-- Series recurrentes (FA-107)
--
-- Usuario aparte para bruno/recurrences/, con la misma clave: crea, edita y
-- cancela series, y eso mueve saldos que otras carpetas verifican en prueba@.
-- Entre dos corridas hay que recargar este script.
--
-- La serie atrasada es semanal y sin fin, del mismo día de la semana que hoy, y
-- empezó hace cuatro semanas. Su contador dice que ya creó dos ocurrencias, pero
-- solo existe la primera: la segunda la "borró a mano" el usuario. La primera
-- lectura de saldos tiene que crear las de hace dos semanas, hace una y hoy, más
-- la de dentro de una semana, y no volver a crear la borrada.
--
-- Otras tres series sin fin, iguales a la atrasada pero con generated_count 1,
-- no pueden crear ocurrencias (FA-116): una va sobre una cuenta desactivada,
-- otra sobre una cuenta borrada y otra con una categoría borrada. Ninguna
-- lectura tiene que crearles ocurrencias, ni el listado mostrarlas.
--
-- Saldos al cargar: Serie atrasada 990.000 (solo la primera ocurrencia),
-- Series 2.000.000, Series otra 1.000.000, Serie desactivada 990.000, Serie cuenta
-- borrada 0 y Serie sin categoria 990.000.
-- -----------------------------------------------------------------------------
INSERT INTO finance.users
    (id, email, password_hash, first_name, base_currency_code, timezone)
VALUES
    (:'series'::uuid, 'series@financeapp.local',
     '$2a$10$a1kFiM14Uwu.ShxTcDB0seZDpwZFth4V8tIwytSj8jR46/UK1cAmy',
     'Series', 'COP', 'America/Bogota');

INSERT INTO finance.categories
    (id, user_id, name, applies_to, icon, color, sort_order, is_system, is_fallback)
SELECT gen_random_uuid(), :'series'::uuid, d.name, d.applies_to, d.icon, d.color, d.sort_order, TRUE, d.is_fallback
  FROM finance.default_categories d
 WHERE d.is_active AND d.language = 'es';

INSERT INTO finance.accounts (id, user_id, name, type, currency_code, initial_balance)
VALUES
    (:'cuenta_atrasada'::uuid,    :'series'::uuid, 'Serie atrasada', 'CASH', 'COP', 1000000),
    (:'cuenta_series'::uuid,      :'series'::uuid, 'Series',         'CASH', 'COP', 2000000),
    (:'cuenta_series_otra'::uuid, :'series'::uuid, 'Series otra',    'CASH', 'COP', 1000000);

INSERT INTO finance.accounts (id, user_id, name, type, currency_code, initial_balance, is_active, deleted_at)
VALUES
    (:'cuenta_desactivada'::uuid,   :'series'::uuid, 'Serie desactivada',    'CASH', 'COP', 1000000, FALSE, NULL),
    (:'cuenta_borrada_s'::uuid,     :'series'::uuid, 'Serie cuenta borrada', 'CASH', 'COP',   10000, TRUE,  now()),
    (:'cuenta_sin_categoria'::uuid, :'series'::uuid, 'Serie sin categoria',  'CASH', 'COP', 1000000, TRUE,  NULL);

INSERT INTO finance.categories
    (id, user_id, name, applies_to, icon, color, sort_order, is_system, deleted_at)
VALUES
    (:'club_viejo'::uuid, :'series'::uuid, 'Club viejo', 'EXPENSE', 'dumbbell', '#6D4C41', 900, FALSE, now());

INSERT INTO finance.recurrences
    (id, user_id, account_id, category_id, type, amount, currency_code, description,
     frequency, interval_count, day_of_week, start_date, generated_count)
SELECT :'serie_atrasada'::uuid, :'series'::uuid, :'cuenta_atrasada'::uuid, c.id, 'EXPENSE', 10000, 'COP',
       'Gimnasio semanal', 'WEEKLY', 1, EXTRACT(ISODOW FROM r.inicio), r.inicio, 2
  FROM (SELECT (now() AT TIME ZONE 'America/Bogota')::date - 28 AS inicio) r
  JOIN finance.categories c
    ON c.user_id = :'series'::uuid AND c.name = 'Suscripciones';

INSERT INTO finance.recurrences
    (id, user_id, account_id, category_id, type, amount, currency_code, description,
     frequency, interval_count, day_of_week, start_date, generated_count)
SELECT s.id, :'series'::uuid, s.cuenta,
       COALESCE(s.categoria, (SELECT c.id FROM finance.categories c
                               WHERE c.user_id = :'series'::uuid AND c.name = 'Suscripciones')),
       'EXPENSE', 10000, 'COP', s.descripcion, 'WEEKLY', 1, EXTRACT(ISODOW FROM r.inicio), r.inicio, 1
  FROM (SELECT (now() AT TIME ZONE 'America/Bogota')::date - 28 AS inicio) r
 CROSS JOIN (VALUES
        (:'serie_desactivada'::uuid,    :'cuenta_desactivada'::uuid,   NULL::uuid,          'Serie en cuenta desactivada'),
        (:'serie_cuenta_borrada'::uuid, :'cuenta_borrada_s'::uuid,     NULL::uuid,          'Serie en cuenta borrada'),
        (:'serie_sin_categoria'::uuid,  :'cuenta_sin_categoria'::uuid, :'club_viejo'::uuid, 'Serie con categoria borrada')
       ) AS s(id, cuenta, categoria, descripcion);

INSERT INTO finance.transactions
    (id, user_id, account_id, category_id, type, amount, currency_code,
     exchange_rate, amount_base, description, occurred_at, origin, recurrence_id)
SELECT gen_random_uuid(), :'series'::uuid, s.account_id, s.category_id, s.type, s.amount, 'COP',
       1, s.amount, s.description, s.start_date::timestamp AT TIME ZONE 'America/Bogota', 'WEB', s.id
  FROM finance.recurrences s
 WHERE s.id IN (:'serie_atrasada'::uuid, :'serie_desactivada'::uuid, :'serie_cuenta_borrada'::uuid,
                :'serie_sin_categoria'::uuid);


-- -----------------------------------------------------------------------------
-- Compras en cuotas (FA-108)
--
-- Usuario aparte para bruno/installments/, con la misma clave: registra,
-- edita y cancela compras, y eso mueve saldos y cupos. Entre dos corridas hay
-- que recargar este script. Las cuatro cuentas empiezan en 0:
--   Visa            cupo 5.000.000, corte 20, pago 5, tasa 2
--   Visa 31         cupo 2.000.000, corte 31, pago 31, sin tasa
--   Visa sin corte  cupo 1.000.000, sin corte, pago 5
--   Ahorros         SAVINGS
--
-- La compra ajena es de prueba@, sobre su tarjeta y sin cuotas: solo existe
-- para que la edición y la cancelación de cuotas@ den 404. Sin cuotas no mueve
-- el saldo ni el cupo que verifican las demás carpetas.
--
-- Visa guardada (FIN-41) está desactivada, con cupo 1.000.000, y tiene la
-- compra Bicicleta a 3 cuotas de 100.000 sin interés: la primera venció ayer y
-- las otras dos vencen dentro de uno y de dos meses. Prueba que una cuota vence
-- igual con la tarjeta desactivada, cosa que una corrida no puede provocar.
-- Sus fechas no siguen la regla de corte y pago: no es lo que se prueba.
-- -----------------------------------------------------------------------------
INSERT INTO finance.users
    (id, email, password_hash, first_name, base_currency_code, timezone)
VALUES
    (:'cuotas'::uuid, 'cuotas@financeapp.local',
     '$2a$10$a1kFiM14Uwu.ShxTcDB0seZDpwZFth4V8tIwytSj8jR46/UK1cAmy',
     'Cuotas', 'COP', 'America/Bogota');

INSERT INTO finance.categories
    (id, user_id, name, applies_to, icon, color, sort_order, is_system, is_fallback)
SELECT gen_random_uuid(), :'cuotas'::uuid, d.name, d.applies_to, d.icon, d.color, d.sort_order, TRUE, d.is_fallback
  FROM finance.default_categories d
 WHERE d.is_active AND d.language = 'es';

INSERT INTO finance.accounts
    (id, user_id, name, type, currency_code, initial_balance,
     credit_limit, statement_day, payment_due_day, monthly_interest_rate)
VALUES
    (:'visa'::uuid,           :'cuotas'::uuid, 'Visa',           'CREDIT',  'COP', 0, 5000000,   20,    5,    2),
    (:'visa_31'::uuid,        :'cuotas'::uuid, 'Visa 31',        'CREDIT',  'COP', 0, 2000000,   31,   31, NULL),
    (:'visa_sin_corte'::uuid, :'cuotas'::uuid, 'Visa sin corte', 'CREDIT',  'COP', 0, 1000000, NULL,    5, NULL),
    (:'ahorros_cuotas'::uuid, :'cuotas'::uuid, 'Ahorros',        'SAVINGS', 'COP', 0,    NULL, NULL, NULL, NULL);

INSERT INTO finance.accounts
    (id, user_id, name, type, currency_code, initial_balance,
     credit_limit, statement_day, payment_due_day, monthly_interest_rate, is_active)
VALUES
    (:'visa_guardada'::uuid, :'cuotas'::uuid, 'Visa guardada', 'CREDIT', 'COP', 0, 1000000, 20, 5, NULL, FALSE);

INSERT INTO finance.installment_purchases
    (id, user_id, account_id, category_id, amount, currency_code, description,
     purchase_date, installment_count, monthly_interest_rate)
SELECT :'compra_guardada'::uuid, :'cuotas'::uuid, :'visa_guardada'::uuid, c.id, 300000, 'COP', 'Bicicleta',
       (now() AT TIME ZONE 'America/Bogota')::date - 30, 3, 0
  FROM finance.categories c
 WHERE c.user_id = :'cuotas'::uuid AND c.applies_to = 'EXPENSE' AND c.deleted_at IS NULL
 ORDER BY c.name
 LIMIT 1;

INSERT INTO finance.transactions
    (id, user_id, account_id, category_id, type, amount, currency_code, exchange_rate, amount_base,
     description, occurred_at, origin, installment_purchase_id, installment_number, installment_principal)
SELECT gen_random_uuid(), p.user_id, p.account_id, p.category_id, 'EXPENSE', 100000, 'COP', 1, 100000,
       p.description, c.vence, 'WEB', p.id, c.numero, 100000
  FROM finance.installment_purchases p
 CROSS JOIN (VALUES (1, now() - INTERVAL '1 day'),
                    (2, now() + INTERVAL '1 month'),
                    (3, now() + INTERVAL '2 months')) AS c(numero, vence)
 WHERE p.id = :'compra_guardada'::uuid;

INSERT INTO finance.installment_purchases
    (id, user_id, account_id, category_id, amount, currency_code, description,
     purchase_date, installment_count, monthly_interest_rate)
SELECT :'compra_ajena'::uuid, :'uid'::uuid, :'credit'::uuid, c.id, 600000, 'COP', 'Compra ajena',
       (now() AT TIME ZONE 'America/Bogota')::date, 3, 0
  FROM finance.categories c
 WHERE c.user_id = :'uid'::uuid AND c.applies_to = 'EXPENSE' AND c.deleted_at IS NULL
 ORDER BY c.name
 LIMIT 1;


-- -----------------------------------------------------------------------------
-- Cuotas en un pendiente (FIN-266)
--
-- Usuario aparte para bruno/pending-installments/, con la misma clave: aprobar un pendiente con
-- cuotas crea la compra y mueve el cupo de la tarjeta, y los pendientes se aprueban una sola vez.
-- Entre dos corridas hay que recargar este script. Cuentas:
--   Visa            CREDIT COP, cupo 5.000.000, corte 20, pago 5, tasa 2
--   Visa sin corte  CREDIT COP, cupo 1.000.000, sin corte, pago 5
--   Ahorros         SAVINGS COP con 1.000.000
--
-- Todos los pendientes son del usuario y tienen grupo; la fecha es de ayer salvo p_sin_corte (anteayer,
-- para que sea el primero de su grupo) y p_futuro (mañana). Con cuotas: p_lote_cuotas, p_grupo_cuotas,
-- p_sin_corte, p_rechazo y p_cambiar (3). Sin cuotas: p_tres, p_lote_normal, p_grupo_normal,
-- p_sin_corte_otro, p_ahorros, p_futuro, p_ingreso, p_dos_pesos y p_sin_corte_libre. p_ingreso es un
-- INCOME en Ahorros; p_ahorros, un gasto en Ahorros; p_dos_pesos, un gasto de 2 COP en Visa. Hay
-- ademas un gasto confirmado de 20.000 en Visa, para que el cupo ya no sea el total.
-- -----------------------------------------------------------------------------
INSERT INTO finance.users
    (id, email, password_hash, first_name, base_currency_code, timezone)
VALUES
    (:'pendientes_cuotas'::uuid, 'pendientes-cuotas@financeapp.local',
     '$2a$10$a1kFiM14Uwu.ShxTcDB0seZDpwZFth4V8tIwytSj8jR46/UK1cAmy',
     'Pendientes cuotas', 'COP', 'America/Bogota');

INSERT INTO finance.categories
    (id, user_id, name, applies_to, icon, color, sort_order, is_system, is_fallback)
SELECT gen_random_uuid(), :'pendientes_cuotas'::uuid, d.name, d.applies_to, d.icon, d.color, d.sort_order, TRUE, d.is_fallback
  FROM finance.default_categories d
 WHERE d.is_active AND d.language = 'es';

INSERT INTO finance.accounts
    (id, user_id, name, type, currency_code, initial_balance,
     credit_limit, statement_day, payment_due_day, monthly_interest_rate)
VALUES
    (:'pc_visa'::uuid,           :'pendientes_cuotas'::uuid, 'Visa',           'CREDIT',  'COP', 0,       5000000,   20,    5,    2),
    (:'pc_visa_sin_corte'::uuid, :'pendientes_cuotas'::uuid, 'Visa sin corte', 'CREDIT',  'COP', 0,       1000000, NULL,    5, NULL),
    (:'pc_ahorros'::uuid,        :'pendientes_cuotas'::uuid, 'Ahorros',        'SAVINGS', 'COP', 1000000,    NULL, NULL, NULL, NULL);

INSERT INTO finance.transactions
    (id, user_id, account_id, category_id, type, amount, currency_code, exchange_rate, amount_base,
     description, occurred_at, status, origin, group_id, planned_installment_count)
SELECT p.id, :'pendientes_cuotas'::uuid, p.cuenta, c.id, p.tipo, p.amount, 'COP', 1, p.amount,
       p.description, p.ocurrio, 'PENDING', 'WEB', p.grupo, p.cuotas
  FROM (VALUES
        (:'p_tres'::uuid,             :'pc_visa'::uuid,           'EXPENSE', 300000::numeric, 'Pendiente sin cuotas',      now() - INTERVAL '1 day',  :'g_tres'::uuid,        NULL::smallint),
        (:'p_lote_cuotas'::uuid,      :'pc_visa'::uuid,           'EXPENSE', 300000::numeric, 'Pendiente del lote a cuotas', now() - INTERVAL '1 day', :'g_lote_cuotas'::uuid, 3::smallint),
        (:'p_lote_normal'::uuid,      :'pc_visa'::uuid,           'EXPENSE',  50000::numeric, 'Pendiente del lote normal', now() - INTERVAL '1 day',  :'g_lote_normal'::uuid, NULL::smallint),
        (:'p_grupo_cuotas'::uuid,     :'pc_visa'::uuid,           'EXPENSE', 300000::numeric, 'Pendiente del grupo a cuotas', now() - INTERVAL '1 day', :'g_cuotas'::uuid,     3::smallint),
        (:'p_grupo_normal'::uuid,     :'pc_visa'::uuid,           'EXPENSE',  40000::numeric, 'Pendiente del grupo normal', now() - INTERVAL '1 day', :'g_cuotas'::uuid,     NULL::smallint),
        (:'p_sin_corte'::uuid,        :'pc_visa_sin_corte'::uuid, 'EXPENSE', 300000::numeric, 'Pendiente en tarjeta sin corte', now() - INTERVAL '2 days', :'g_sin_corte'::uuid, 3::smallint),
        (:'p_sin_corte_otro'::uuid,   :'pc_visa'::uuid,           'EXPENSE',  30000::numeric, 'Pendiente del grupo sin corte', now() - INTERVAL '1 day', :'g_sin_corte'::uuid, NULL::smallint),
        (:'p_rechazo'::uuid,          :'pc_visa'::uuid,           'EXPENSE', 300000::numeric, 'Pendiente para rechazar',   now() - INTERVAL '1 day',  :'g_rechazo'::uuid,     3::smallint),
        (:'p_ahorros'::uuid,          :'pc_ahorros'::uuid,        'EXPENSE',  60000::numeric, 'Pendiente en ahorros',      now() - INTERVAL '1 day',  :'g_ahorros'::uuid,     NULL::smallint),
        (:'p_futuro'::uuid,           :'pc_visa'::uuid,           'EXPENSE', 300000::numeric, 'Pendiente de mañana',       now() + INTERVAL '1 day',  :'g_futuro'::uuid,      NULL::smallint),
        (:'p_ingreso'::uuid,          :'pc_ahorros'::uuid,        'INCOME',  500000::numeric, 'Pendiente de ingreso',      now() - INTERVAL '1 day',  :'g_ingreso'::uuid,     NULL::smallint),
        (:'p_dos_pesos'::uuid,        :'pc_visa'::uuid,           'EXPENSE',       2::numeric, 'Pendiente de dos pesos',   now() - INTERVAL '1 day',  :'g_dos_pesos'::uuid,   NULL::smallint),
        (:'p_sin_corte_libre'::uuid,  :'pc_visa_sin_corte'::uuid, 'EXPENSE', 300000::numeric, 'Pendiente libre sin corte', now() - INTERVAL '1 day',  :'g_sin_corte_libre'::uuid, NULL::smallint),
        (:'p_cambiar'::uuid,          :'pc_visa'::uuid,           'EXPENSE', 300000::numeric, 'Pendiente para cambiar',    now() - INTERVAL '1 day',  :'g_cambiar'::uuid,     3::smallint)
       ) AS p(id, cuenta, tipo, amount, description, ocurrio, grupo, cuotas)
  JOIN finance.categories c ON c.user_id = :'pendientes_cuotas'::uuid
                           AND c.applies_to = p.tipo AND c.deleted_at IS NULL
                           AND c.name = CASE p.tipo WHEN 'EXPENSE' THEN 'Mercado'
                                        ELSE (SELECT MIN(i.name) FROM finance.categories i
                                               WHERE i.user_id = :'pendientes_cuotas'::uuid
                                                 AND i.applies_to = 'INCOME' AND i.deleted_at IS NULL) END;

INSERT INTO finance.transactions
    (id, user_id, account_id, category_id, type, amount, currency_code, exchange_rate, amount_base,
     description, occurred_at, status, origin)
SELECT gen_random_uuid(), :'pendientes_cuotas'::uuid, :'pc_visa'::uuid, c.id, 'EXPENSE', 20000, 'COP', 1, 20000,
       'Gasto confirmado en la Visa', now() - INTERVAL '3 days', 'CONFIRMED', 'WEB'
  FROM finance.categories c
 WHERE c.user_id = :'pendientes_cuotas'::uuid AND c.name = 'Mercado';


-- -----------------------------------------------------------------------------
-- Vinculación del chat de Telegram (FIN-60) y conversación con el asistente (FIN-61)
--
-- bruno/telegram/ vincula el chat de telegram@ compartiendo su contacto, registra,
-- confirma y descarta desde el chat en su cuenta Billetera (500.000 de saldo inicial:
-- una cuenta CASH no confirma un gasto que la deje en negativo), y después le cambia el
-- celular para desvincularlo; después lo revincula y lo desvincula desde el perfil, con y
-- sin borrar el celular (FIN-148): entre dos corridas hay que recargar este script, que
-- también olvida los update_id ya atendidos para que la corrida siguiente los reuse.
-- +573009990003 está admitido y no es de nadie: es el celular nuevo del parche.
-- prueba@ conserva su chat 123456789 con un phone sin admitir: cuenta como sin vincular.
-- telegram-gratis@ (Bea, FIN-171) es gratis, sin cortesia, y llega con su chat 777020 ya guardado
-- y su phone +573009990007 admitido: bruno/telegram/ comprueba que el bot no le responde, que su
-- vinculo se conserva, que puede desvincularlo y que despues el contacto propio no la vincula.
-- telegram-uno@ y telegram-dos@ (FIN-206) tienen acceso total, un phone admitido (+573009990008 y
-- +573009990009) y ningun chat: bruno/telegram/ los usa para abrir dos enlaces desde un mismo chat y
-- para que uno vincule con el celular del otro.
-- -----------------------------------------------------------------------------
INSERT INTO finance.registration_allowlist (entry)
VALUES ('+573009990001'), ('+573009990003'), ('+573009990007'), ('+573009990008'), ('+573009990009'), ('+573009990013')
ON CONFLICT DO NOTHING;

-- Era el telefono compartido de los telegram-par*, retirados en FIN-147.
DELETE FROM finance.registration_allowlist WHERE entry = '+573009990002';

INSERT INTO finance.users
    (id, email, password_hash, first_name, phone, base_currency_code, timezone)
VALUES
    (:'telegram'::uuid, 'telegram@financeapp.local',
     '$2a$10$a1kFiM14Uwu.ShxTcDB0seZDpwZFth4V8tIwytSj8jR46/UK1cAmy',
     'Ana', '+573009990001', 'COP', 'America/Bogota');

DELETE FROM finance.telegram_updates;

INSERT INTO finance.categories
    (id, user_id, name, applies_to, icon, color, sort_order, is_system, is_fallback)
SELECT gen_random_uuid(), :'telegram'::uuid, d.name, d.applies_to, d.icon, d.color, d.sort_order, TRUE, d.is_fallback
  FROM finance.default_categories d
 WHERE d.is_active AND d.language = 'es';

INSERT INTO finance.accounts (id, user_id, name, type, currency_code, initial_balance)
VALUES (:'billetera_telegram'::uuid, :'telegram'::uuid, 'Billetera', 'CASH', 'COP', 500000);

INSERT INTO finance.users
    (id, email, password_hash, first_name, phone, telegram_chat_id, base_currency_code, timezone)
VALUES
    (:'telegram_gratis'::uuid, 'telegram-gratis@financeapp.local',
     '$2a$10$a1kFiM14Uwu.ShxTcDB0seZDpwZFth4V8tIwytSj8jR46/UK1cAmy',
     'Bea', '+573009990007', 777020, 'COP', 'America/Bogota');

INSERT INTO finance.categories
    (id, user_id, name, applies_to, icon, color, sort_order, is_system, is_fallback)
SELECT gen_random_uuid(), :'telegram_gratis'::uuid, d.name, d.applies_to, d.icon, d.color, d.sort_order, TRUE, d.is_fallback
  FROM finance.default_categories d
 WHERE d.is_active AND d.language = 'es';

INSERT INTO finance.accounts (id, user_id, name, type, currency_code, initial_balance)
VALUES (:'billetera_gratis'::uuid, :'telegram_gratis'::uuid, 'Billetera', 'CASH', 'COP', 500000);

-- FIN-293: bruno/assistant-cupo/ usa un chat propio para probar el cupo compartido.
INSERT INTO finance.users
    (id, email, password_hash, first_name, phone, telegram_chat_id, base_currency_code, timezone)
VALUES
    (:'telegram_cupo'::uuid, 'asistente-cupo-telegram@financeapp.local',
     '$2a$10$a1kFiM14Uwu.ShxTcDB0seZDpwZFth4V8tIwytSj8jR46/UK1cAmy',
     'Cupo', '+573009990013', 777099, 'COP', 'America/Bogota');

INSERT INTO finance.users
    (id, email, password_hash, first_name, phone, base_currency_code, timezone)
VALUES
    (:'telegram_uno'::uuid, 'telegram-uno@financeapp.local',
     '$2a$10$a1kFiM14Uwu.ShxTcDB0seZDpwZFth4V8tIwytSj8jR46/UK1cAmy',
     'Uno', '+573009990008', 'COP', 'America/Bogota'),
    (:'telegram_dos'::uuid, 'telegram-dos@financeapp.local',
     '$2a$10$a1kFiM14Uwu.ShxTcDB0seZDpwZFth4V8tIwytSj8jR46/UK1cAmy',
     'Dos', '+573009990009', 'COP', 'America/Bogota');


-- -----------------------------------------------------------------------------
-- Saldo débito en la moneda base (FIN-104)
--
-- Usuario aparte para bruno/reports/saldo-debito-*: cambia su moneda base a USD y
-- la vuelve a COP, y sus cuentas cambiarían la lista que verifican otras carpetas
-- en prueba@. Débito dólares se creó hace 50 días, antes de la tasa más antigua
-- (3900, de hace 45): su saldo inicial vale 390.000, no 410.000 como con la de hoy.
-- La API no deja fijar created_at, por eso el escenario vive aquí.
--
-- "De hoy" es una hora antes de now(): hoy y hace 35 días valen los dos 4100, así
-- que una carga justo después de medianoche da lo mismo.
--
-- Saldos vigentes: Débito pesos 790.000, Débito dólares 190 USD, Débito apagada
-- 80.000 y Efectivo saldo 400.000. En COP, debitBalance = 790.000 + 761.000
-- (390.000 - 39.000 + 410.000) = 1.551.000; en USD, 192,6829 + 190 = 382,6829.
-- -----------------------------------------------------------------------------
INSERT INTO finance.users
    (id, email, password_hash, first_name, base_currency_code, timezone)
VALUES
    (:'saldo'::uuid, 'saldo@financeapp.local',
     '$2a$10$a1kFiM14Uwu.ShxTcDB0seZDpwZFth4V8tIwytSj8jR46/UK1cAmy',
     'Saldo', 'COP', 'America/Bogota');

INSERT INTO finance.categories
    (id, user_id, name, applies_to, icon, color, sort_order, is_system, is_fallback)
SELECT gen_random_uuid(), :'saldo'::uuid, d.name, d.applies_to, d.icon, d.color, d.sort_order, TRUE, d.is_fallback
  FROM finance.default_categories d
 WHERE d.is_active AND d.language = 'es';

INSERT INTO finance.accounts (id, user_id, name, type, currency_code, initial_balance, is_active, created_at)
VALUES
    (:'debito_pesos'::uuid,   :'saldo'::uuid, 'Débito pesos',   'DEBIT', 'COP', 1000000, TRUE,  now()),
    (:'debito_dolares'::uuid, :'saldo'::uuid, 'Débito dólares', 'DEBIT', 'USD',     100, TRUE,  now() - INTERVAL '50 days'),
    (:'debito_apagada'::uuid, :'saldo'::uuid, 'Débito apagada', 'DEBIT', 'COP',   80000, FALSE, now()),
    (:'efectivo_saldo'::uuid, :'saldo'::uuid, 'Efectivo saldo', 'CASH',  'COP',  300000, TRUE,  now());

-- exchange_rate y amount_base los fija trg_transactions_usd_equivalent: lo que va aquí se ignora.
INSERT INTO finance.transactions
    (id, user_id, account_id, destination_account_id, category_id, type, amount, destination_amount,
     currency_code, exchange_rate, amount_base, description, occurred_at, status, origin, group_id)
SELECT gen_random_uuid(), :'saldo'::uuid, m.cuenta, m.destino,
       (SELECT c.id FROM finance.categories c
         WHERE c.user_id = :'saldo'::uuid AND c.name = m.category_name),
       m.type, m.amount, m.destination_amount, m.moneda, 1, m.amount, m.description,
       now() - m.antes, m.status, 'WEB',
       CASE WHEN m.status = 'PENDING' THEN :'grupo_saldo'::uuid END
  FROM (VALUES
        (:'debito_pesos'::uuid,   NULL::uuid,                'Salario', 'INCOME',   500000::numeric, NULL::numeric, 'COP', 'Pago',               INTERVAL '1 hour',    'CONFIRMED'),
        (:'debito_pesos'::uuid,   NULL::uuid,                'Mercado', 'EXPENSE',  200000::numeric, NULL::numeric, 'COP', 'Mercado',            INTERVAL '1 hour',    'CONFIRMED'),
        (:'debito_dolares'::uuid, NULL::uuid,                'Mercado', 'EXPENSE',      10::numeric, NULL::numeric, 'USD', 'Compra en dólares',  INTERVAL '40 days',   'CONFIRMED'),
        (:'debito_pesos'::uuid,   :'debito_dolares'::uuid,   NULL,      'TRANSFER', 410000::numeric, 100::numeric,  'COP', 'Compra de dólares',  INTERVAL '1 hour',    'CONFIRMED'),
        (:'debito_pesos'::uuid,   :'efectivo_saldo'::uuid,   NULL,      'TRANSFER', 100000::numeric, NULL::numeric, 'COP', 'Retiro',             INTERVAL '1 hour',    'CONFIRMED'),
        (:'debito_pesos'::uuid,   NULL::uuid,                'Mercado', 'EXPENSE',   50000::numeric, NULL::numeric, 'COP', 'Gasto por aprobar',  INTERVAL '1 hour',    'PENDING'),
        (:'debito_pesos'::uuid,   NULL::uuid,                'Mercado', 'EXPENSE',   70000::numeric, NULL::numeric, 'COP', 'Gasto programado',   INTERVAL '-1 month',  'CONFIRMED')
       ) AS m(cuenta, destino, category_name, type, amount, destination_amount, moneda, description, antes, status);


-- -----------------------------------------------------------------------------
-- Usuarios de las carpetas que afilian o comparten (FIN-170)
--
-- Compartir exige acceso total y un usuario registrado entra en gratis, asi que affiliations/,
-- shares/, affiliate-balances/, pending-batch/ y pending-approve-batch/ ya no registran a sus
-- usuarios: entran con estos, con cortesia sin fin (mas abajo) y las categorias por defecto que
-- les daria el registro. Esas carpetas solo pasan con este script recien cargado.
-- -----------------------------------------------------------------------------
INSERT INTO finance.users
    (id, email, password_hash, first_name, last_name, base_currency_code, timezone)
SELECT gen_random_uuid(), u.email,
       '$2a$10$a1kFiM14Uwu.ShxTcDB0seZDpwZFth4V8tIwytSj8jR46/UK1cAmy',
       u.first_name, u.last_name, 'COP', 'America/Bogota'
  FROM (VALUES
        ('afiliados-a@financeapp.local',   'Ana',  'Afiliada'),
        ('afiliados-b@financeapp.local',   'Beto', 'Afiliado'),
        ('afiliados-c@financeapp.local',   'Carla', 'Ajena'),
        ('compartidos-a@financeapp.local', 'Ana',  'Paga'),
        ('compartidos-b@financeapp.local', 'Beto', 'Debe'),
        ('compartidos-c@financeapp.local', 'Carla', 'Debe'),
        ('saldos-a@financeapp.local',      'Ana',  'Saldo'),
        ('saldos-b@financeapp.local',      'Beto', 'Saldo'),
        ('saldos-c@financeapp.local',      'Caro', 'Saldo'),
        ('lote-a@financeapp.local',        'Ana',  'Lote'),
        ('lote-b@financeapp.local',        'Beto', 'Lote'),
        ('lote-c@financeapp.local',        'Carla', 'Lote'),
        ('aprobar-a@financeapp.local',     'Ana',  'Aprobar'),
        ('aprobar-b@financeapp.local',     'Beto', 'Aprobar')
       ) AS u(email, first_name, last_name);

INSERT INTO finance.categories
    (id, user_id, name, applies_to, icon, color, sort_order, is_system, is_fallback)
SELECT gen_random_uuid(), u.id, d.name, d.applies_to, d.icon, d.color, d.sort_order, TRUE, d.is_fallback
  FROM finance.users u
 CROSS JOIN finance.default_categories d
 WHERE d.is_active AND d.language = 'es'
   AND u.email IN ('afiliados-a@financeapp.local', 'afiliados-b@financeapp.local', 'afiliados-c@financeapp.local',
                   'compartidos-a@financeapp.local', 'compartidos-b@financeapp.local', 'compartidos-c@financeapp.local',
                   'saldos-a@financeapp.local', 'saldos-b@financeapp.local', 'saldos-c@financeapp.local',
                   'lote-a@financeapp.local', 'lote-b@financeapp.local', 'lote-c@financeapp.local',
                   'aprobar-a@financeapp.local', 'aprobar-b@financeapp.local');


-- -----------------------------------------------------------------------------
-- Escenario de bruno/shared-plan/ (FIN-170)
--
-- pausa@ no tiene cortesia (gratis) y pausa-par@ si. Estan afiliados (ACCEPTED), y pausa-par@
-- pago una cena de 60.000 compartida con pausa@, cuya parte de 30.000 sigue PENDING: pausa@ la
-- tiene como pendiente compartido, sin cuenta ni categoria. Ademas tiene dos pendientes propios
-- con cuenta, cada uno en su grupo. Bajar a gratis no cambia nada de esto: el plan solo decide que
-- se ve y que se puede hacer.
-- -----------------------------------------------------------------------------
INSERT INTO finance.users
    (id, email, password_hash, first_name, last_name, base_currency_code, timezone)
VALUES
    (:'pausa'::uuid,     'pausa@financeapp.local',
     '$2a$10$a1kFiM14Uwu.ShxTcDB0seZDpwZFth4V8tIwytSj8jR46/UK1cAmy', 'Pausa', 'Gratis', 'COP', 'America/Bogota'),
    (:'pausa_par'::uuid, 'pausa-par@financeapp.local',
     '$2a$10$a1kFiM14Uwu.ShxTcDB0seZDpwZFth4V8tIwytSj8jR46/UK1cAmy', 'Pausa', 'Par', 'COP', 'America/Bogota');

INSERT INTO finance.categories
    (id, user_id, name, applies_to, icon, color, sort_order, is_system, is_fallback)
SELECT gen_random_uuid(), u.id, d.name, d.applies_to, d.icon, d.color, d.sort_order, TRUE, d.is_fallback
  FROM finance.users u
 CROSS JOIN finance.default_categories d
 WHERE d.is_active AND d.language = 'es'
   AND u.id IN (:'pausa'::uuid, :'pausa_par'::uuid);

INSERT INTO finance.accounts (id, user_id, name, type, currency_code, initial_balance)
VALUES
    (:'cuenta_pausa'::uuid,     :'pausa'::uuid,     'Cuenta pausa',     'DEBIT', 'COP', 1000000),
    (:'cuenta_pausa_par'::uuid, :'pausa_par'::uuid, 'Cuenta pausa par', 'DEBIT', 'COP', 1000000);

INSERT INTO finance.affiliations (id, requester_id, addressee_email, addressee_id, status)
VALUES (:'afiliacion_pausa'::uuid, :'pausa_par'::uuid, 'pausa@financeapp.local', :'pausa'::uuid, 'ACCEPTED');

INSERT INTO finance.transactions
    (id, user_id, account_id, category_id, type, amount, currency_code, exchange_rate, amount_base,
     description, occurred_at, status, origin)
SELECT :'gasto_pausa_par'::uuid, :'pausa_par'::uuid, :'cuenta_pausa_par'::uuid, c.id, 'EXPENSE', 60000, 'COP', 1, 60000,
       'Cena de la pausa', now() - INTERVAL '2 days', 'CONFIRMED', 'WEB'
  FROM finance.categories c
 WHERE c.user_id = :'pausa_par'::uuid AND c.name = 'Restaurantes';

INSERT INTO finance.expense_shares
    (id, source_transaction_id, payer_id, debtor_id, amount, currency_code, description, occurred_at, status)
VALUES
    (:'parte_pausa'::uuid, :'gasto_pausa_par'::uuid, :'pausa_par'::uuid, :'pausa'::uuid, 30000, 'COP',
     'Cena de la pausa', now() - INTERVAL '2 days', 'PENDING');

INSERT INTO finance.transactions
    (id, user_id, account_id, category_id, type, amount, currency_code, exchange_rate, amount_base,
     description, occurred_at, status, origin, group_id, shared_by_user_id, share_id)
VALUES
    (:'pendiente_compartido'::uuid, :'pausa'::uuid, NULL, NULL, 'EXPENSE', 30000, 'COP', 1, 30000,
     'Cena de la pausa', now() - INTERVAL '2 days', 'PENDING', 'WEB', :'grupo_compartido'::uuid,
     :'pausa_par'::uuid, :'parte_pausa'::uuid);

INSERT INTO finance.transactions
    (id, user_id, account_id, category_id, type, amount, currency_code, exchange_rate, amount_base,
     description, occurred_at, status, origin, group_id)
SELECT m.id, :'pausa'::uuid, :'cuenta_pausa'::uuid, c.id, 'EXPENSE', m.amount, 'COP', 1, m.amount,
       m.description, now() - INTERVAL '1 day', 'PENDING', 'WEB', m.grupo
  FROM (VALUES
        (:'pendiente_propio_1'::uuid, 12000::numeric, 'Pendiente propio 1', :'grupo_propio_1'::uuid),
        (:'pendiente_propio_2'::uuid, 15000::numeric, 'Pendiente propio 2', :'grupo_propio_2'::uuid)
       ) AS m(id, amount, description, grupo)
  JOIN finance.categories c ON c.user_id = :'pausa'::uuid AND c.name = 'Mercado';

-- -----------------------------------------------------------------------------
-- Planes (FIN-31, FIN-176)
-- -----------------------------------------------------------------------------
-- Acceso total sin fin (plan COURTESY) para todos los usuarios del escenario salvo los dos de plan y
-- los que ya estan borrados (deleted_at): borrado-perfil@ lo recibe porque sigue activo hasta que
-- bruno/ lo borra. Asi las carpetas que se restrinjan por plan siguen pasando con ellos. Solo los de
-- este script: los de la demo y los del front tienen los suyos. Los usuarios que registran los
-- requests de bruno/ no lo tienen: entran en FREE, como los de produccion. Las carpetas que
-- comparten (FIN-170) no registran a los suyos: los siembra el bloque anterior.
UPDATE finance.users
   SET plan = 'COURTESY'
 WHERE deleted_at IS NULL
   AND email IN ('prueba@financeapp.local', 'inactivo@financeapp.local', 'pendientes@financeapp.local',
                 'series@financeapp.local', 'cuotas@financeapp.local', 'telegram@financeapp.local',
                 'telegram-par1@financeapp.local', 'telegram-par2@financeapp.local',
                 'telegram-uno@financeapp.local', 'telegram-dos@financeapp.local',
                 'asistente-cupo-telegram@financeapp.local',
                 'saldo@financeapp.local', 'borrado@financeapp.local', 'borrado-perfil@financeapp.local',
                 'afiliados-a@financeapp.local', 'afiliados-b@financeapp.local', 'afiliados-c@financeapp.local',
                 'compartidos-a@financeapp.local', 'compartidos-b@financeapp.local', 'compartidos-c@financeapp.local',
                 'saldos-a@financeapp.local', 'saldos-b@financeapp.local', 'saldos-c@financeapp.local',
                 'lote-a@financeapp.local', 'lote-b@financeapp.local', 'lote-c@financeapp.local',
                 'aprobar-a@financeapp.local', 'aprobar-b@financeapp.local', 'pausa-par@financeapp.local',
                 'pendientes-cuotas@financeapp.local');

UPDATE finance.users
   SET plan = 'COURTESY', plan_ends_at = now() - INTERVAL '1 day'
 WHERE id = :'cortesia_vencida'::uuid;

COMMIT;

\echo ''
\echo 'Escenario de pruebas recreado para prueba@financeapp.local'
SELECT (SELECT count(*) FROM finance.accounts     WHERE user_id = :'uid'::uuid) AS cuentas,
       (SELECT count(*) FROM finance.categories   WHERE user_id = :'uid'::uuid) AS categorias,
       (SELECT count(*) FROM finance.transactions WHERE user_id = :'uid'::uuid) AS movimientos,
       (SELECT count(*) FROM finance.budgets      WHERE user_id = :'uid'::uuid) AS metas,
       (SELECT count(*) FROM finance.transactions WHERE user_id = :'pendientes'::uuid
                                                    AND status = 'PENDING') AS pendientes;
