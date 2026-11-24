-- Línea base de la base de datos, desde FIN-312 (22-11-2026).
--
-- Sale del schema.sql y el seed.sql de la rama dev en 60b9045, que es el mismo docs/database/ que
-- main en cce04d3 (PR #72). Los dos archivos van copiados tal cual debajo, uno tras otro; sus
-- encabezados son los originales y sus instrucciones de ejecución no aplican a este archivo.
--
-- Con este archivo Neon se recreó el 24-11-2026.
--
-- No se edita. Se aplica solo sobre una base vacía (drop.sql antes), nunca sobre una con datos.
--
-- Cada update posterior lleva su propio archivo AAAAMMDD_NN_... en esta carpeta, y su cambio
-- también en schema.sql. Lo anterior a esta línea base está en el historial de git.

-- =============================================================================
-- financeapp-bk : construcción completa del esquema desde cero
-- PostgreSQL 14+
--
-- Este archivo es la fuente de verdad del modelo. Cada cambio posterior se
-- aplica AQUÍ y además se emite como script incremental en update/.
--
-- Ejecutar:  psql -U <usuario> -d financeapp -f schema.sql
--            psql -U <usuario> -d financeapp -f seed.sql
-- =============================================================================

CREATE SCHEMA IF NOT EXISTS finance;
SET search_path TO finance, public;


-- =============================================================================
-- FUNCIONES DE SOPORTE
-- =============================================================================

CREATE OR REPLACE FUNCTION finance.set_updated_at()
RETURNS TRIGGER
LANGUAGE plpgsql
AS $$
BEGIN
    NEW.updated_at := now();
    RETURN NEW;
END;
$$;

-- Delta que un movimiento aplica sobre la cuenta ORIGEN. El monto siempre se
-- guarda positivo: el signo lo determina el tipo, nunca el dato.
CREATE OR REPLACE FUNCTION finance.balance_delta(p_type VARCHAR, p_amount NUMERIC)
RETURNS NUMERIC
LANGUAGE sql
IMMUTABLE
AS $$
    SELECT CASE WHEN p_type = 'INCOME' THEN p_amount ELSE -p_amount END;
$$;


-- =============================================================================
-- CURRENCIES
-- =============================================================================

CREATE TABLE finance.currencies (
    code            CHAR(3)      PRIMARY KEY,
    name            VARCHAR(60)  NOT NULL,
    symbol          VARCHAR(6)   NOT NULL,
    decimal_places  SMALLINT     NOT NULL DEFAULT 2,
    is_active       BOOLEAN      NOT NULL DEFAULT TRUE,
    created_at      TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at      TIMESTAMPTZ  NOT NULL DEFAULT now(),
    CONSTRAINT ck_currencies_code    CHECK (code ~ '^[A-Z]{3}$'),
    CONSTRAINT ck_currencies_decimal CHECK (decimal_places BETWEEN 0 AND 6)
);

COMMENT ON TABLE  finance.currencies IS 'Catálogo ISO 4217 de monedas soportadas.';
COMMENT ON COLUMN finance.currencies.decimal_places IS 'Decimales de presentación (COP y CLP usan 0, USD y EUR usan 2). No afecta la precisión de almacenamiento.';

CREATE TRIGGER trg_currencies_updated_at
    BEFORE UPDATE ON finance.currencies
    FOR EACH ROW EXECUTE FUNCTION finance.set_updated_at();


-- =============================================================================
-- EXCHANGE_RATES
-- =============================================================================

CREATE TABLE finance.exchange_rates (
    id                  UUID           PRIMARY KEY DEFAULT gen_random_uuid(),
    from_currency_code  CHAR(3)        NOT NULL REFERENCES finance.currencies (code) ON DELETE RESTRICT,
    to_currency_code    CHAR(3)        NOT NULL REFERENCES finance.currencies (code) ON DELETE RESTRICT,
    rate                NUMERIC(20,10) NOT NULL,
    rate_date           DATE           NOT NULL,
    source              VARCHAR(40)    NOT NULL DEFAULT 'MANUAL',
    created_at          TIMESTAMPTZ    NOT NULL DEFAULT now(),
    CONSTRAINT ck_exchange_rates_rate      CHECK (rate > 0),
    CONSTRAINT ck_exchange_rates_distinct  CHECK (from_currency_code <> to_currency_code),
    CONSTRAINT ck_exchange_rates_source    CHECK (source IN ('MANUAL', 'API', 'IMPORT')),
    CONSTRAINT ux_exchange_rates_pair_date UNIQUE (from_currency_code, to_currency_code, rate_date)
);

COMMENT ON TABLE  finance.exchange_rates IS 'Tasa de cambio por par de monedas y fecha. La app solo lee filas USD→X: toda conversión pasa por el dólar (finance.usd_rate).';
COMMENT ON COLUMN finance.exchange_rates.rate IS 'Unidades de to_currency que equivalen a 1 unidad de from_currency.';

CREATE INDEX ix_exchange_rates_lookup
    ON finance.exchange_rates (from_currency_code, to_currency_code, rate_date DESC);

-- La tasa USD→p_currency de una fecha: la fila más reciente <= p_on o, si no
-- hay ninguna, la más antigua guardada (FA-122: el proveedor no tiene histórico,
-- y el pasado anterior a la primera tasa usa esa). El dólar vale 1. Sin ninguna
-- fila del par no devuelve nada. La usan el trigger que congela la tasa de cada
-- movimiento, la conversión de los reportes y GET /api/exchange-rates, para que
-- los tres apliquen la misma regla.
CREATE OR REPLACE FUNCTION finance.usd_rate(p_currency TEXT, p_on DATE)
RETURNS TABLE (rate NUMERIC, rate_date DATE)
LANGUAGE sql
STABLE
AS $$
    SELECT c.rate, c.rate_date
      FROM (SELECT 1::NUMERIC AS rate, p_on AS rate_date, 0 AS prioridad
             WHERE p_currency = 'USD'
            UNION ALL
            (SELECT r.rate, r.rate_date, 1
               FROM finance.exchange_rates r
              WHERE r.from_currency_code = 'USD'
                AND r.to_currency_code = p_currency
                AND r.rate_date <= p_on
              ORDER BY r.rate_date DESC
              LIMIT 1)
            UNION ALL
            (SELECT r.rate, r.rate_date, 2
               FROM finance.exchange_rates r
              WHERE r.from_currency_code = 'USD'
                AND r.to_currency_code = p_currency
              ORDER BY r.rate_date
              LIMIT 1)) c
     ORDER BY c.prioridad
     LIMIT 1;
$$;

-- Un movimiento expresado en la moneda p_target, la de la persona que lo ve
-- (FA-122): su monto tal cual si ya está en esa moneda, su equivalente en USD si
-- la persona ve dólares, y si no, ese equivalente por la tasa USD→p_target de su
-- fecha. Lo que ya está en la moneda de la persona no pasa por el dólar, así no
-- arrastra el redondeo de ida y vuelta. NULL si p_target no tiene ninguna tasa.
CREATE OR REPLACE FUNCTION finance.in_currency(p_target TEXT, p_currency TEXT, p_amount NUMERIC,
                                               p_amount_base NUMERIC, p_on DATE)
RETURNS NUMERIC
LANGUAGE sql
STABLE
AS $$
    SELECT CASE
               WHEN p_currency = p_target THEN p_amount
               WHEN p_target = 'USD' THEN p_amount_base
               ELSE round(p_amount_base * (SELECT u.rate FROM finance.usd_rate(p_target, p_on) u), 4)
           END;
$$;

-- p_amount en p_currency, llevado a p_target con las tasas USD→X de p_on (FIN-29).
-- NULL si alguna de las dos monedas no tiene ninguna tasa.
CREATE OR REPLACE FUNCTION finance.amount_in_currency(p_target TEXT, p_currency TEXT, p_amount NUMERIC,
                                                      p_on DATE)
RETURNS NUMERIC
LANGUAGE sql
STABLE
AS $$
    SELECT CASE
               WHEN p_currency = p_target THEN p_amount
               ELSE round(p_amount / (SELECT d.rate FROM finance.usd_rate(p_currency, p_on) d)
                                   * (SELECT h.rate FROM finance.usd_rate(p_target, p_on) h), 4)
           END;
$$;


-- =============================================================================
-- USERS
-- =============================================================================

CREATE TABLE finance.users (
    id                  UUID         PRIMARY KEY,
    email               VARCHAR(255) NOT NULL,
    password_hash       VARCHAR(255),
    first_name          VARCHAR(100) NOT NULL,
    last_name           VARCHAR(100),
    phone               VARCHAR(20),
    birth_date          DATE,
    telegram_chat_id    BIGINT,
    base_currency_code  CHAR(3)      NOT NULL DEFAULT 'COP' REFERENCES finance.currencies (code) ON DELETE RESTRICT,
    timezone            VARCHAR(64)  NOT NULL DEFAULT 'America/Bogota',
    is_active           BOOLEAN      NOT NULL DEFAULT TRUE,
    deleted_at          TIMESTAMPTZ,
    created_at          TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at          TIMESTAMPTZ  NOT NULL DEFAULT now(),
    token_version       INTEGER      NOT NULL DEFAULT 0,
    google_sub          VARCHAR(255),
    plan                VARCHAR(16)  NOT NULL DEFAULT 'FREE',
    plan_ends_at        TIMESTAMPTZ,
    language            CHAR(2)      NOT NULL DEFAULT 'es',
    date_format         VARCHAR(10)  NOT NULL DEFAULT 'dmy',
    number_format       VARCHAR(10)  NOT NULL DEFAULT 'dot-comma',
    CONSTRAINT ck_users_email  CHECK (email ~ '^[^@[:space:]]+@[^@[:space:]]+\.[A-Za-z]{2,}$'),
    -- Postgres exige funciones IMMUTABLE en un CHECK, así que aquí solo cabe un
    -- límite fijo; que la fecha no sea futura lo valida la aplicación.
    CONSTRAINT ck_users_birthdate CHECK (birth_date IS NULL OR birth_date > DATE '1900-01-01'),
    -- Al menos una forma de entrar: contraseña, cuenta Google o las dos (FIN-52).
    CONSTRAINT ck_users_metodo   CHECK (password_hash IS NOT NULL OR google_sub IS NOT NULL),
    CONSTRAINT ck_users_plan     CHECK (plan IN ('FREE', 'COURTESY', 'PAID')),
    -- Bajar a FREE deja plan_ends_at nulo en la misma sentencia (FIN-176).
    CONSTRAINT ck_users_plan_fin CHECK (plan_ends_at IS NULL OR plan <> 'FREE'),
    CONSTRAINT ck_users_language CHECK (language IN ('es', 'en')),
    CONSTRAINT ck_users_date_format CHECK (date_format IN ('dmy', 'mdy', 'iso', 'dmy-text')),
    CONSTRAINT ck_users_number_format CHECK (number_format IN ('dot-comma', 'comma-dot'))
);

COMMENT ON TABLE  finance.users IS 'Persona que registra finanzas. Entra con email + hash, con su cuenta Google o con los dos (FIN-52); Telegram es un canal adicional que se vincula después.';
COMMENT ON COLUMN finance.users.password_hash IS 'Hash BCrypt/Argon2 calculado en la aplicación. Jamás la contraseña en claro. Nulo si el usuario se registró con Google y no ha definido una.';
COMMENT ON COLUMN finance.users.base_currency_code IS 'Moneda en la que la persona ve sus totales y reportes. Solo es de presentación: lo guardado está en la moneda de cada cuenta y en USD (amount_base), y cambiarla no reescribe nada (FA-122).';
COMMENT ON COLUMN finance.users.timezone IS 'Zona IANA. Determina dónde corta el mes en las vistas de gasto: un gasto del 30 a las 21:00 en Bogotá no puede caer en el mes siguiente.';
COMMENT ON COLUMN finance.users.token_version IS 'Versión de sesión (FIN-47). Sube con cada cambio de contraseña; un access o un refresh con otra versión ya no sirve.';
COMMENT ON COLUMN finance.users.google_sub IS 'Claim sub del ID token de Google (FIN-52): identificador estable de la cuenta Google vinculada. El login con Google busca por él, no por el correo.';
COMMENT ON COLUMN finance.users.plan IS 'Plan guardado (FIN-176): FREE, COURTESY o PAID. COURTESY es el acceso total asignado a mano con SQL; PAID lo escribirá el pago de la etapa 2, sobre este mismo campo. El alta lo deja en FREE. El plan efectivo lo calcula la app con plan_ends_at, no la base.';
COMMENT ON COLUMN finance.users.plan_ends_at IS 'Instante exclusivo en que deja de valer el plan guardado: vigente mientras sea nulo o posterior al momento de la consulta. Nulo = sin fin. Un plan vencido no se toca: la app lo resuelve como FREE.';
COMMENT ON COLUMN finance.users.language IS 'Idioma de la persona (FIN-188): es o en. El alta lo toma de Accept-Language y elige la semilla de categorías de ese idioma; cambiarlo renombra solo las dos categorías de respaldo. Los usuarios anteriores quedan en es.';
COMMENT ON COLUMN finance.users.date_format IS 'Formato de fecha de la persona (FIN-233): dmy (dd/MM/yyyy), mdy (MM/dd/yyyy), iso (yyyy-MM-dd) o dmy-text (dd/MMM/yyyy). Solo es de presentación: el API sigue enviando las fechas igual. El alta lo deja en dmy; los usuarios anteriores quedan en dmy.';
COMMENT ON COLUMN finance.users.number_format IS 'Formato de números de la persona (FIN-233): dot-comma (1.234.567,89) o comma-dot (1,234,567.89). Solo es de presentación: el API sigue enviando los montos igual. El alta lo toma del idioma (comma-dot si es en, dot-comma si no); los usuarios anteriores quedan en dot-comma.';

-- Únicos parciales: una fila borrada lógicamente libera el email, la cuenta Google, el chat de Telegram y el celular.
CREATE UNIQUE INDEX ux_users_email
    ON finance.users (lower(email)) WHERE deleted_at IS NULL;

CREATE UNIQUE INDEX ux_users_google_sub
    ON finance.users (google_sub) WHERE google_sub IS NOT NULL AND deleted_at IS NULL;

CREATE UNIQUE INDEX ux_users_telegram_chat_id
    ON finance.users (telegram_chat_id) WHERE telegram_chat_id IS NOT NULL AND deleted_at IS NULL;

-- El celular solo es único entre los usuarios con el chat guardado (FIN-206): el alta y el perfil lo
-- aceptan repetido, y solo la vinculación de Telegram puede chocar con este índice.
CREATE UNIQUE INDEX ux_users_phone
    ON finance.users (phone) WHERE phone IS NOT NULL AND telegram_chat_id IS NOT NULL AND deleted_at IS NULL;

CREATE TRIGGER trg_users_updated_at
    BEFORE UPDATE ON finance.users
    FOR EACH ROW EXECUTE FUNCTION finance.set_updated_at();

-- =============================================================================
-- REGISTRATION_ALLOWLIST
-- =============================================================================

CREATE TABLE finance.registration_allowlist (
    entry       VARCHAR(255) PRIMARY KEY,
    created_at  TIMESTAMPTZ  NOT NULL DEFAULT now(),
    CONSTRAINT ck_registration_allowlist_entry CHECK (
        entry = lower(entry)
        AND (entry ~ '^[^@[:space:]]*@[^@[:space:]]+\.[a-z]{2,}$'
             OR entry ~ '^\+[1-9][0-9]{6,14}$'))
);

COMMENT ON TABLE  finance.registration_allowlist IS 'Correos que pueden registrarse cuando la restricción del alta está encendida, y teléfonos que pueden vincular un chat de Telegram (FIN-60). Se mantiene a mano con SQL. El login no la consulta: quitar un correo no afecta al usuario ya registrado. Quitar un teléfono sí corta el acceso del bot desde el siguiente mensaje.';
COMMENT ON COLUMN finance.registration_allowlist.entry IS 'Un correo exacto (ana@correo.com) o un dominio completo (@correo.com), en minúsculas, o un teléfono E.164 con el + (+573001234567). Un teléfono solo sirve para el bot: el alta no lo tiene en cuenta. Una fila de dominio admite a CUALQUIER cuenta de ese dominio: no usarla con dominios públicos como @gmail.com.';

-- =============================================================================
-- TELEGRAM_UPDATES
-- =============================================================================

CREATE TABLE finance.telegram_updates (
    update_id    BIGINT       PRIMARY KEY,
    received_at  TIMESTAMPTZ  NOT NULL DEFAULT now()
);

COMMENT ON TABLE  finance.telegram_updates IS 'Updates del webhook de Telegram ya atendidos (FIN-61), para que un reenvío no registre ni conteste dos veces. La app inserta cada update al recibirlo y borra los de más de dos días: Telegram guarda los no entregados hasta 24 horas, y tras una semana sin updates elige el siguiente update_id al azar.';
COMMENT ON COLUMN finance.telegram_updates.update_id IS 'El update_id que manda Telegram. Único por bot.';
COMMENT ON COLUMN finance.telegram_updates.received_at IS 'Cuándo llegó el update por primera vez. Las filas de más de dos días se borran al atender el siguiente.';

-- =============================================================================
-- TELEGRAM_LINK_REQUESTS
-- =============================================================================

CREATE TABLE finance.telegram_link_requests (
    user_id     UUID         PRIMARY KEY REFERENCES finance.users (id) ON DELETE CASCADE,
    token_hash  VARCHAR(64)  NOT NULL UNIQUE,
    chat_id     BIGINT,
    expires_at  TIMESTAMPTZ  NOT NULL
);

COMMENT ON TABLE  finance.telegram_link_requests IS 'El pedido de enlace para vincular un chat de Telegram (FIN-206), uno por usuario. El core lo escribe al pedir el enlace (POST /users/me/telegram/link) y el bot lo abre al recibir el /start con el token, lo lee al recibir el contacto y lo consume al vincular. Un pedido nuevo reemplaza al anterior; las filas vencidas quedan hasta el siguiente pedido del usuario.';
COMMENT ON COLUMN finance.telegram_link_requests.token_hash IS 'SHA-256 en hex minúsculas del token del enlace. El token nunca se guarda: va solo en la respuesta del endpoint.';
COMMENT ON COLUMN finance.telegram_link_requests.chat_id IS 'El chat que abrió el enlace con /start; nulo mientras nadie lo abre. El pedido solo se consume desde ese chat.';
COMMENT ON COLUMN finance.telegram_link_requests.expires_at IS 'Hasta cuándo sirve el pedido, según el reloj de la app (telegram.enlace.vigencia). Lo decide la app con su Clock, no el SQL.';

-- =============================================================================
-- ASSISTANT_CONVERSATIONS
-- =============================================================================

CREATE TABLE finance.assistant_conversations (
    user_id        UUID         NOT NULL REFERENCES finance.users (id) ON DELETE CASCADE,
    channel        VARCHAR(20)  NOT NULL,
    movements      JSONB        NOT NULL,
    clarification  TEXT         NOT NULL,
    updated_at     TIMESTAMPTZ  NOT NULL,
    PRIMARY KEY (user_id, channel),
    CONSTRAINT ck_assistant_conversations_channel CHECK (channel IN ('WEB_CHAT', 'TELEGRAM'))
);

COMMENT ON TABLE  finance.assistant_conversations IS 'La aclaración de alta que el asistente espera que el usuario responda (FIN-136), una por usuario y canal. Guarda lo que entendió el modelo, nunca el texto, la foto ni el audio del usuario. Cada mensaje atendido la reescribe o la borra; la app ignora la que pasó el plazo de asistente.conversacion.vence.';
COMMENT ON COLUMN finance.assistant_conversations.channel IS 'Canal por el que se pidió la aclaración: WEB_CHAT o TELEGRAM. La de un canal no llega al modelo con un mensaje del otro.';
COMMENT ON COLUMN finance.assistant_conversations.movements IS 'Los argumentos de crear_movimiento tal como los escribió el modelo, sin resolver contra cuentas ni categorías: lo que falta es justamente lo que no se resolvió.';
COMMENT ON COLUMN finance.assistant_conversations.clarification IS 'El message de la aclaración que recibió el usuario.';
COMMENT ON COLUMN finance.assistant_conversations.updated_at IS 'Cuándo se pidió la aclaración, según el reloj de la app. El vencimiento lo decide la app con su Clock, no el SQL.';

-- =============================================================================
-- ASSISTANT_PENDING_GROUPS
-- =============================================================================

CREATE TABLE finance.assistant_pending_groups (
    user_id          UUID         NOT NULL REFERENCES finance.users (id) ON DELETE CASCADE,
    channel          VARCHAR(20)  NOT NULL,
    group_id         UUID         NOT NULL,
    transaction_ids  UUID[]       NOT NULL,
    updated_at       TIMESTAMPTZ  NOT NULL,
    PRIMARY KEY (user_id, channel),
    CONSTRAINT ck_assistant_pending_groups_channel CHECK (channel IN ('WEB_CHAT', 'TELEGRAM'))
);

COMMENT ON TABLE  finance.assistant_pending_groups IS 'El último grupo de pendientes que el asistente registró para el usuario (FIN-269), uno por usuario y canal, para que pueda corregirlos por número. Guarda ids, nunca el texto, la foto ni el audio del usuario. Cada mensaje atendido que registra o corrige lo reescribe; la app ignora el que pasó el plazo de asistente.conversacion.vence.';
COMMENT ON COLUMN finance.assistant_pending_groups.channel IS 'Canal por el que se registró el grupo: WEB_CHAT o TELEGRAM. El de un canal no llega al modelo con un mensaje del otro.';
COMMENT ON COLUMN finance.assistant_pending_groups.group_id IS 'El pending_group_id que comparten los pendientes registrados en el mismo mensaje.';
COMMENT ON COLUMN finance.assistant_pending_groups.transaction_ids IS 'Los ids de los pendientes en el orden del registro: la posición más uno es el número que ve el usuario. Sin FK a transactions: al leer, la app salta los que ya no están pendientes.';
COMMENT ON COLUMN finance.assistant_pending_groups.updated_at IS 'Cuándo se registró o corrigió el grupo, según el reloj de la app. El vencimiento lo decide la app con su Clock, no el SQL.';

-- =============================================================================
-- REFRESH_TOKENS
-- =============================================================================

CREATE TABLE finance.refresh_tokens (
    id             UUID         PRIMARY KEY,
    user_id        UUID         NOT NULL REFERENCES finance.users (id) ON DELETE CASCADE,
    family_id      UUID         NOT NULL,
    token_hash     CHAR(64)     NOT NULL,
    token_version  INTEGER      NOT NULL,
    expires_at     TIMESTAMPTZ  NOT NULL,
    created_at     TIMESTAMPTZ  NOT NULL DEFAULT now(),
    used_at        TIMESTAMPTZ,
    revoked_at     TIMESTAMPTZ,
    CONSTRAINT ux_refresh_tokens_hash UNIQUE (token_hash)
);

COMMENT ON TABLE  finance.refresh_tokens IS 'Refresh tokens emitidos (FIN-47). El login abre una sesión (family_id) y cada refresco usa una fila y crea la siguiente, con el mismo expires_at. Reusar una fila ya usada revoca toda la sesión.';
COMMENT ON COLUMN finance.refresh_tokens.token_hash IS 'SHA-256 en hexadecimal del refresh que recibió el cliente. Jamás el valor en claro.';
COMMENT ON COLUMN finance.refresh_tokens.token_version IS 'users.token_version al abrir la sesión. Si ya no coincide, la contraseña cambió y el refresh no sirve.';
COMMENT ON COLUMN finance.refresh_tokens.expires_at IS 'Fin de la sesión: el login más la duración del refresh. Los refrescos lo copian, no lo extienden.';

CREATE INDEX ix_refresh_tokens_family ON finance.refresh_tokens (family_id);
CREATE INDEX ix_refresh_tokens_expires ON finance.refresh_tokens (expires_at);
CREATE INDEX ix_refresh_tokens_user ON finance.refresh_tokens (user_id);


-- =============================================================================
-- ACCOUNTS
-- =============================================================================

CREATE TABLE finance.accounts (
    id               UUID           PRIMARY KEY,
    user_id          UUID           NOT NULL REFERENCES finance.users (id) ON DELETE CASCADE,
    name             VARCHAR(80)    NOT NULL,
    type             VARCHAR(20)    NOT NULL,
    currency_code    CHAR(3)        NOT NULL REFERENCES finance.currencies (code) ON DELETE RESTRICT,
    initial_balance  NUMERIC(18,4)  NOT NULL DEFAULT 0,
    current_balance  NUMERIC(18,4)  NOT NULL DEFAULT 0,
    credit_limit     NUMERIC(18,4),
    statement_day    SMALLINT,
    payment_due_day  SMALLINT,
    is_active        BOOLEAN        NOT NULL DEFAULT TRUE,
    deleted_at       TIMESTAMPTZ,
    created_at       TIMESTAMPTZ    NOT NULL DEFAULT now(),
    updated_at       TIMESTAMPTZ    NOT NULL DEFAULT now(),
    monthly_interest_rate NUMERIC(6,4),
    charges_single_installment_interest BOOLEAN NOT NULL DEFAULT FALSE,
    CONSTRAINT ck_accounts_type CHECK (type IN ('CASH', 'DEBIT', 'CREDIT', 'SAVINGS', 'INVESTMENT', 'OTHER')),
    CONSTRAINT ck_accounts_credit_limit    CHECK (credit_limit IS NULL OR credit_limit > 0),
    CONSTRAINT ck_accounts_statement_day   CHECK (statement_day IS NULL OR statement_day BETWEEN 1 AND 31),
    CONSTRAINT ck_accounts_payment_due_day CHECK (payment_due_day IS NULL OR payment_due_day BETWEEN 1 AND 31),
    CONSTRAINT ck_accounts_monthly_interest_rate CHECK (monthly_interest_rate IS NULL OR monthly_interest_rate BETWEEN 0 AND 10),
    -- Los atributos de crédito solo tienen sentido en una tarjeta de crédito.
    CONSTRAINT ck_accounts_credit_fields CHECK (
        type = 'CREDIT'
        OR (credit_limit IS NULL AND statement_day IS NULL AND payment_due_day IS NULL
            AND monthly_interest_rate IS NULL AND charges_single_installment_interest = FALSE)
    )
);

COMMENT ON TABLE  finance.accounts IS 'Origen o destino del dinero: efectivo, cuenta bancaria, tarjeta de crédito, etc.';
COMMENT ON COLUMN finance.accounts.current_balance IS 'initial_balance más el efecto de todos los movimientos confirmados, también los programados (fecha futura). El saldo vigente que ve el usuario es current_balance - finance.scheduled_balance_delta(id). Lo mantienen los triggers trg_transactions_sync_balance y trg_accounts_shift_balance; la aplicación NUNCA lo escribe directamente. En una tarjeta de crédito un valor negativo es la deuda, y el cupo disponible es credit_limit más el saldo vigente.';
COMMENT ON COLUMN finance.accounts.monthly_interest_rate IS 'Tasa de interés mensual de una tarjeta de crédito, en porcentaje: 2.15 es el 2,15 % mensual. NULL si no se ha cargado.';
COMMENT ON COLUMN finance.accounts.charges_single_installment_interest IS 'Si la tarjeta de crédito cobra interés en las compras a 1 cuota (FA-134). FALSE fuera de una tarjeta. Las compras ya registradas no se recalculan al cambiarlo.';
COMMENT ON COLUMN finance.accounts.initial_balance IS'Saldo con el que la cuenta entra al sistema. Se copia a current_balance al crearla, y si después cambia, current_balance se corre en la misma diferencia.';

CREATE UNIQUE INDEX ux_accounts_user_name
    ON finance.accounts (user_id, lower(name)) WHERE deleted_at IS NULL;

CREATE INDEX ix_accounts_user
    ON finance.accounts (user_id) WHERE deleted_at IS NULL;

CREATE TRIGGER trg_accounts_updated_at
    BEFORE UPDATE ON finance.accounts
    FOR EACH ROW EXECUTE FUNCTION finance.set_updated_at();

-- El saldo inicial es el punto de partida del saldo vigente.
CREATE OR REPLACE FUNCTION finance.seed_account_balance()
RETURNS TRIGGER
LANGUAGE plpgsql
AS $$
BEGIN
    NEW.current_balance := NEW.initial_balance;
    RETURN NEW;
END;
$$;

CREATE TRIGGER trg_accounts_seed_balance
    BEFORE INSERT ON finance.accounts
    FOR EACH ROW EXECUTE FUNCTION finance.seed_account_balance();

-- Corregir el saldo inicial corre el vigente en la misma diferencia, haya o no
-- movimientos: así current_balance sigue siendo el inicial más los movimientos.
-- Suma sobre NEW, no sobre OLD, para no pisar otro cambio de la misma sentencia.
CREATE OR REPLACE FUNCTION finance.shift_account_balance()
RETURNS TRIGGER
LANGUAGE plpgsql
AS $$
BEGIN
    NEW.current_balance := NEW.current_balance + (NEW.initial_balance - OLD.initial_balance);
    RETURN NEW;
END;
$$;

CREATE TRIGGER trg_accounts_shift_balance
    BEFORE UPDATE OF initial_balance ON finance.accounts
    FOR EACH ROW
    WHEN (NEW.initial_balance IS DISTINCT FROM OLD.initial_balance)
    EXECUTE FUNCTION finance.shift_account_balance();


-- =============================================================================
-- DEFAULT_CATEGORIES  (semilla del catálogo)
-- =============================================================================

CREATE TABLE finance.default_categories (
    id          UUID         PRIMARY KEY DEFAULT gen_random_uuid(),
    name        VARCHAR(60)  NOT NULL,
    applies_to  VARCHAR(10)  NOT NULL,
    icon        VARCHAR(40)  NOT NULL,
    color       CHAR(7)      NOT NULL,
    sort_order  SMALLINT     NOT NULL DEFAULT 0,
    is_active   BOOLEAN      NOT NULL DEFAULT TRUE,
    created_at  TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at  TIMESTAMPTZ  NOT NULL DEFAULT now(),
    is_fallback BOOLEAN      NOT NULL DEFAULT FALSE,
    language    CHAR(2)      NOT NULL DEFAULT 'es',
    CONSTRAINT ux_default_categories_language_name UNIQUE (language, name),
    CONSTRAINT ck_default_categories_scope CHECK (applies_to IN ('EXPENSE', 'INCOME', 'BOTH')),
    CONSTRAINT ck_default_categories_color CHECK (color IS NULL OR color ~ '^#[0-9A-Fa-f]{6}$'),
    CONSTRAINT ck_default_categories_language CHECK (language IN ('es', 'en'))
);

COMMENT ON TABLE finance.default_categories IS 'Categorías semilla que se copian a cada usuario al registrarse: una fila por categoría y por idioma (es, en), y el alta copia las del idioma del usuario. Editar esta tabla NO afecta a los usuarios ya creados.';
COMMENT ON COLUMN finance.default_categories.language IS 'Idioma de la semilla (FIN-188): es o en. Cada categoría tiene una fila por idioma, con el mismo icono, color, orden, tipo y marca de respaldo.';
COMMENT ON COLUMN finance.default_categories.is_fallback IS 'TRUE en las categorías de respaldo (Otros gastos, Otros ingresos): el registro las copia marcadas (FIN-144).';

CREATE TRIGGER trg_default_categories_updated_at
    BEFORE UPDATE ON finance.default_categories
    FOR EACH ROW EXECUTE FUNCTION finance.set_updated_at();


-- =============================================================================
-- CATEGORIES  (las del usuario)
-- =============================================================================

CREATE TABLE finance.categories (
    id          UUID         PRIMARY KEY,
    user_id     UUID         NOT NULL REFERENCES finance.users (id) ON DELETE CASCADE,
    name        VARCHAR(60)  NOT NULL,
    applies_to  VARCHAR(10)  NOT NULL DEFAULT 'EXPENSE',
    icon        VARCHAR(40)  NOT NULL,
    color       CHAR(7)      NOT NULL,
    sort_order  SMALLINT     NOT NULL DEFAULT 0,
    is_system   BOOLEAN      NOT NULL DEFAULT FALSE,
    deleted_at  TIMESTAMPTZ,
    created_at  TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at  TIMESTAMPTZ  NOT NULL DEFAULT now(),
    is_fallback BOOLEAN      NOT NULL DEFAULT FALSE,
    CONSTRAINT ck_categories_scope CHECK (applies_to IN ('EXPENSE', 'INCOME', 'BOTH')),
    CONSTRAINT ck_categories_color CHECK (color IS NULL OR color ~ '^#[0-9A-Fa-f]{6}$'),
    CONSTRAINT ck_categories_fallback_viva CHECK (NOT is_fallback OR deleted_at IS NULL)
);

COMMENT ON TABLE  finance.categories IS 'Categorías propias de cada usuario. Al registrarse se copian desde default_categories y desde ahí las edita libremente, salvo el nombre y el tipo de las de respaldo, que tampoco se borran.';
COMMENT ON COLUMN finance.categories.is_system IS 'TRUE si la fila nació de la semilla. Solo informativo: lo que protege a una categoría es is_fallback.';
COMMENT ON COLUMN finance.categories.is_fallback IS 'TRUE en las categorías de respaldo (Otros gastos, Otros ingresos): una viva por usuario y tipo, sin cambiar nombre ni tipo y sin borrarse (FIN-144).';
COMMENT ON COLUMN finance.categories.deleted_at IS 'Borrado lógico: una categoría con movimientos históricos no puede desaparecer sin romper los reportes.';

CREATE UNIQUE INDEX ux_categories_user_name
    ON finance.categories (user_id, lower(name)) WHERE deleted_at IS NULL;

CREATE INDEX ix_categories_user_scope
    ON finance.categories (user_id, applies_to) WHERE deleted_at IS NULL;

CREATE UNIQUE INDEX ux_categories_user_fallback
    ON finance.categories (user_id, applies_to) WHERE is_fallback AND deleted_at IS NULL;

CREATE TRIGGER trg_categories_updated_at
    BEFORE UPDATE ON finance.categories
    FOR EACH ROW EXECUTE FUNCTION finance.set_updated_at();


-- =============================================================================
-- RECURRENCES  (series de gastos o ingresos que se repiten, FA-107)
-- =============================================================================

CREATE TABLE finance.recurrences (
    id                UUID           PRIMARY KEY,
    user_id           UUID           NOT NULL REFERENCES finance.users (id) ON DELETE CASCADE,
    account_id        UUID           NOT NULL REFERENCES finance.accounts (id)   ON DELETE NO ACTION DEFERRABLE INITIALLY DEFERRED,
    category_id       UUID           NOT NULL REFERENCES finance.categories (id) ON DELETE NO ACTION DEFERRABLE INITIALLY DEFERRED,
    type              VARCHAR(10)    NOT NULL,
    amount            NUMERIC(18,4)  NOT NULL,
    currency_code     CHAR(3)        NOT NULL REFERENCES finance.currencies (code) ON DELETE RESTRICT,
    description       VARCHAR(255)   NOT NULL,
    frequency         VARCHAR(10)    NOT NULL,
    interval_count    SMALLINT       NOT NULL DEFAULT 1,
    day_of_week       SMALLINT,
    day_of_month      SMALLINT,
    start_date        DATE           NOT NULL,
    end_date          DATE,
    occurrence_limit  SMALLINT,
    generated_count   INTEGER        NOT NULL DEFAULT 0,
    prior_count       INTEGER        NOT NULL DEFAULT 0,
    status            VARCHAR(10)    NOT NULL DEFAULT 'ACTIVE',
    created_at        TIMESTAMPTZ    NOT NULL DEFAULT now(),
    updated_at        TIMESTAMPTZ    NOT NULL DEFAULT now(),
    CONSTRAINT ck_recurrences_type      CHECK (type IN ('EXPENSE', 'INCOME')),
    CONSTRAINT ck_recurrences_amount    CHECK (amount > 0),
    CONSTRAINT ck_recurrences_frequency CHECK (frequency IN ('WEEKLY', 'MONTHLY')),
    CONSTRAINT ck_recurrences_status    CHECK (status IN ('ACTIVE', 'CANCELLED')),
    -- Anual es mensual cada 12 meses: no hay frecuencia propia.
    CONSTRAINT ck_recurrences_interval CHECK (
        (frequency = 'WEEKLY'  AND interval_count BETWEEN 1 AND 52)
        OR
        (frequency = 'MONTHLY' AND interval_count BETWEEN 1 AND 12)
    ),
    -- Día ISO de la semana (1 = lunes) en las semanales; día del mes en las mensuales.
    CONSTRAINT ck_recurrences_day CHECK (
        (frequency = 'WEEKLY'  AND day_of_week BETWEEN 1 AND 7 AND day_of_month IS NULL)
        OR
        (frequency = 'MONTHLY' AND day_of_month BETWEEN 1 AND 31 AND day_of_week IS NULL)
    ),
    CONSTRAINT ck_recurrences_end CHECK (end_date IS NULL OR occurrence_limit IS NULL),
    CONSTRAINT ck_recurrences_limit CHECK (occurrence_limit IS NULL OR occurrence_limit BETWEEN 1 AND 500),
    CONSTRAINT ck_recurrences_counts CHECK (generated_count >= 0 AND prior_count >= 0)
);

COMMENT ON TABLE  finance.recurrences IS 'Plantilla y regla de una serie. Sus ocurrencias son movimientos normales con recurrence_id; la fila se conserva al cancelar para que las pasadas sigan diciendo de qué serie son.';
COMMENT ON COLUMN finance.recurrences.start_date IS 'Inicio de la regla actual. Cambiar la periodicidad la reinicia en el día siguiente, en la zona del usuario.';
COMMENT ON COLUMN finance.recurrences.generated_count IS 'Ocurrencias de la regla actual ya creadas. La siguiente se crea desde aquí, no desde las que existen: una borrada a mano no vuelve.';
COMMENT ON COLUMN finance.recurrences.prior_count IS 'Ocurrencias de reglas anteriores que cuentan contra occurrence_limit.';
COMMENT ON COLUMN finance.recurrences.end_date IS 'Último día posible de una ocurrencia, incluido. NULL junto con occurrence_limit NULL es una serie sin fin: toda lectura de saldos o movimientos la pone al día.';

-- La puesta al día lee las activas del usuario en cada lectura de saldos.
CREATE INDEX ix_recurrences_user_active
    ON finance.recurrences (user_id) WHERE status = 'ACTIVE';

CREATE TRIGGER trg_recurrences_updated_at
    BEFORE UPDATE ON finance.recurrences
    FOR EACH ROW EXECUTE FUNCTION finance.set_updated_at();


-- =============================================================================
-- INSTALLMENT_PURCHASES  (compras con tarjeta diferidas a cuotas, FA-108)
-- =============================================================================

CREATE TABLE finance.installment_purchases (
    id                     UUID           PRIMARY KEY,
    user_id                UUID           NOT NULL REFERENCES finance.users (id) ON DELETE CASCADE,
    account_id             UUID           NOT NULL REFERENCES finance.accounts (id)   ON DELETE NO ACTION DEFERRABLE INITIALLY DEFERRED,
    category_id            UUID           NOT NULL REFERENCES finance.categories (id) ON DELETE NO ACTION DEFERRABLE INITIALLY DEFERRED,
    amount                 NUMERIC(18,4)  NOT NULL,
    currency_code          CHAR(3)        NOT NULL REFERENCES finance.currencies (code) ON DELETE RESTRICT,
    description            VARCHAR(255)   NOT NULL,
    purchase_date          DATE           NOT NULL,
    installment_count      SMALLINT       NOT NULL,
    monthly_interest_rate  NUMERIC(6,4)   NOT NULL,
    status                 VARCHAR(10)    NOT NULL DEFAULT 'ACTIVE',
    created_at             TIMESTAMPTZ    NOT NULL DEFAULT now(),
    updated_at             TIMESTAMPTZ    NOT NULL DEFAULT now(),
    CONSTRAINT ck_installment_purchases_amount CHECK (amount > 0),
    CONSTRAINT ck_installment_purchases_count  CHECK (installment_count BETWEEN 1 AND 48),
    CONSTRAINT ck_installment_purchases_rate   CHECK (monthly_interest_rate BETWEEN 0 AND 10),
    CONSTRAINT ck_installment_purchases_status CHECK (status IN ('ACTIVE', 'CANCELLED'))
);

COMMENT ON TABLE  finance.installment_purchases IS 'Compra con tarjeta de crédito diferida a cuotas. Sus cuotas son gastos normales con installment_purchase_id; la fila se conserva al cancelar para que las pasadas sigan diciendo de qué compra son.';
COMMENT ON COLUMN finance.installment_purchases.amount IS 'Total de la compra, sin interés. Es la suma exacta del capital de sus cuotas.';
COMMENT ON COLUMN finance.installment_purchases.monthly_interest_rate IS 'Tasa mensual de la tarjeta al registrar la compra, en porcentaje (0 si no tenía). Cambiar la de la tarjeta después no mueve las cuotas.';

CREATE INDEX ix_installment_purchases_user_active
    ON finance.installment_purchases (user_id) WHERE status = 'ACTIVE';

CREATE TRIGGER trg_installment_purchases_updated_at
    BEFORE UPDATE ON finance.installment_purchases
    FOR EACH ROW EXECUTE FUNCTION finance.set_updated_at();


-- =============================================================================
-- TRANSACTIONS
-- =============================================================================

CREATE TABLE finance.transactions (
    id                      UUID           PRIMARY KEY,
    user_id                 UUID           NOT NULL REFERENCES finance.users (id) ON DELETE CASCADE,
    -- NO ACTION diferido, no RESTRICT: impide igual borrar una cuenta o categoría
    -- con movimientos, pero se verifica al final de la transacción, de modo que
    -- el borrado en cascada de un usuario no choque con el orden de las cascadas.
    account_id              UUID                    REFERENCES finance.accounts (id)   ON DELETE NO ACTION DEFERRABLE INITIALLY DEFERRED,
    destination_account_id  UUID                    REFERENCES finance.accounts (id)   ON DELETE NO ACTION DEFERRABLE INITIALLY DEFERRED,
    category_id             UUID                    REFERENCES finance.categories (id) ON DELETE NO ACTION DEFERRABLE INITIALLY DEFERRED,
    type                    VARCHAR(10)    NOT NULL,
    amount                  NUMERIC(18,4)  NOT NULL,
    destination_amount      NUMERIC(18,4),
    currency_code           CHAR(3)        NOT NULL REFERENCES finance.currencies (code) ON DELETE RESTRICT,
    exchange_rate           NUMERIC(20,10) NOT NULL DEFAULT 1,
    amount_base             NUMERIC(18,4)  NOT NULL,
    description             VARCHAR(255)   NOT NULL,
    notes                   TEXT,
    occurred_at             TIMESTAMPTZ    NOT NULL,
    origin                  VARCHAR(10)    NOT NULL DEFAULT 'WEB',
    created_at              TIMESTAMPTZ    NOT NULL DEFAULT now(),
    updated_at              TIMESTAMPTZ    NOT NULL DEFAULT now(),
    status                  VARCHAR(10)    NOT NULL DEFAULT 'CONFIRMED',
    recurrence_id           UUID                    REFERENCES finance.recurrences (id) ON DELETE NO ACTION DEFERRABLE INITIALLY DEFERRED,
    installment_purchase_id UUID                    REFERENCES finance.installment_purchases (id) ON DELETE NO ACTION DEFERRABLE INITIALLY DEFERRED,
    installment_number      SMALLINT,
    installment_principal   NUMERIC(18,4),
    original_amount         NUMERIC(18,4),
    original_currency_code  CHAR(3)                 REFERENCES finance.currencies (code) ON DELETE RESTRICT,
    -- SET NULL y no CASCADE: borrar a un usuario no se lleva los movimientos de otro.
    shared_by_user_id       UUID                    REFERENCES finance.users (id) ON DELETE SET NULL,
    -- La FK se agrega después de crear expense_shares, que a su vez apunta aquí.
    share_id                UUID,
    group_id                UUID,
    planned_installment_count SMALLINT,
    CONSTRAINT ck_transactions_type      CHECK (type IN ('EXPENSE', 'INCOME', 'TRANSFER')),
    CONSTRAINT ck_transactions_origin      CHECK (origin IN ('WEB', 'TELEGRAM', 'IMPORT', 'EMAIL', 'WEB_CHAT')),
    CONSTRAINT ck_transactions_status      CHECK (status IN ('PENDING', 'CONFIRMED')),
    CONSTRAINT ck_transactions_amount      CHECK (amount > 0),
    CONSTRAINT ck_transactions_amount_base CHECK (amount_base > 0),
    CONSTRAINT ck_transactions_rate        CHECK (exchange_rate > 0),
    -- Una transferencia mueve dinero entre dos cuentas propias y no se categoriza;
    -- un gasto o ingreso lleva categoría, salvo mientras está pendiente (FIN-16),
    -- y no tiene cuenta destino. Con account_id nullable, destination_account_id
    -- <> account_id daría NULL y el CHECK pasaría: la transferencia exige la
    -- cuenta explícitamente.
    CONSTRAINT ck_transactions_shape CHECK (
        (type = 'TRANSFER'
            AND account_id IS NOT NULL
            AND destination_account_id IS NOT NULL
            AND destination_account_id <> account_id
            AND category_id IS NULL)
        OR
        (type <> 'TRANSFER'
            AND destination_account_id IS NULL
            AND (category_id IS NOT NULL OR status = 'PENDING'))
    ),
    -- Solo un pendiente puede no tener cuenta todavía: la elige quien lo aprueba.
    CONSTRAINT ck_transactions_account CHECK (account_id IS NOT NULL OR status = 'PENDING'),
    -- Todo pendiente se confirma o se descarta con su grupo, sea cual sea su origen (FIN-58).
    CONSTRAINT ck_transactions_group CHECK (status = 'CONFIRMED' OR group_id IS NOT NULL),
    CONSTRAINT ck_transactions_destination_amount CHECK (
        destination_amount IS NULL
        OR (type = 'TRANSFER' AND destination_amount > 0)
    ),
    -- Una cuota lleva su compra, su número y su capital, o no lleva nada.
    CONSTRAINT ck_transactions_installment CHECK (
        (installment_purchase_id IS NULL AND installment_number IS NULL AND installment_principal IS NULL)
        OR
        (installment_purchase_id IS NOT NULL AND installment_number >= 1 AND installment_principal > 0)
    ),
    -- Lo recibido antes de convertir va completo o no va.
    CONSTRAINT ck_transactions_original CHECK (
        (original_amount IS NULL AND original_currency_code IS NULL)
        OR
        (original_amount > 0 AND original_currency_code IS NOT NULL)
    ),
    -- Las cuotas de un pendiente de gasto que se convertirá en compra al aprobarlo (FIN-266).
    CONSTRAINT ck_transactions_planned_installments CHECK (
        planned_installment_count IS NULL
        OR (status = 'PENDING' AND type = 'EXPENSE' AND planned_installment_count BETWEEN 2 AND 48)
    )
);

COMMENT ON TABLE  finance.transactions IS 'Todo movimiento de dinero. Se borran físicamente: no llevan borrado lógico.';
COMMENT ON COLUMN finance.transactions.amount IS 'Monto siempre positivo, en la moneda de la cuenta origen (currency_code). El signo lo determina el tipo. Si llegó en otra moneda, es el convertido con la tasa interna (FA-51).';
COMMENT ON COLUMN finance.transactions.destination_amount IS 'Solo en TRANSFER entre cuentas de distinta moneda: lo que efectivamente entra al destino, en la moneda del destino. NULL significa el mismo monto.';
COMMENT ON COLUMN finance.transactions.original_amount IS 'Monto recibido cuando llegó en una moneda distinta a la de la cuenta y se convirtió a amount (FA-51). No cambia aunque se ajuste amount antes de aprobar.';
COMMENT ON COLUMN finance.transactions.original_currency_code IS 'Moneda en que llegó original_amount. NULL si el movimiento llegó en la moneda de su cuenta.';
COMMENT ON COLUMN finance.transactions.exchange_rate IS 'Tasa USD→currency_code de la fecha del movimiento con la que se calculó amount_base (1 si es USD). La fija trg_transactions_usd_equivalent: la aplicación nunca la escribe.';
COMMENT ON COLUMN finance.transactions.amount_base IS 'amount en USD, la moneda del servicio: amount / exchange_rate. Es la base común entre monedas; los reportes la convierten a la moneda de la persona con finance.in_currency. La fija trg_transactions_usd_equivalent.';
COMMENT ON COLUMN finance.transactions.occurred_at IS 'Cuándo ocurrió el movimiento, no cuándo se registró (created_at). El bot de Telegram registra gastos de días anteriores.';
COMMENT ON COLUMN finance.transactions.status IS 'PENDING: sin efecto hasta aprobarse; no mueve current_balance ni cuenta en reportes, y si no es transferencia puede no tener cuenta ni categoría todavía (FIN-16). CONFIRMED: todo lo demás. Rechazar un pendiente lo borra.';
COMMENT ON COLUMN finance.transactions.recurrence_id IS 'Serie de la que el movimiento es ocurrencia (FA-107). Editarlo o borrarlo a mano no lo saca de ella.';
COMMENT ON COLUMN finance.transactions.installment_purchase_id IS 'Compra en cuotas de la que el movimiento es cuota (FA-108). Editarlo o borrarlo a mano no lo saca de ella.';
COMMENT ON COLUMN finance.transactions.installment_principal IS 'Capital de la cuota, sin interés. Mientras la cuota no llega, finance.committed_credit lo descuenta del cupo de la tarjeta.';
COMMENT ON COLUMN finance.transactions.shared_by_user_id IS 'Quién compartió el movimiento con el usuario (FIN-16): quien pagó, en la parte de quien debe; quien debe, en el ingreso de quien pagó; quien transfirió, en una transferencia compartida.';
COMMENT ON COLUMN finance.transactions.share_id IS 'Parte compartida de la que sale el movimiento: el gasto de quien debe y el ingreso de quien pagó al aprobarse.';
COMMENT ON COLUMN finance.transactions.group_id IS 'Grupo de pendientes con que entró (FIN-58): los movimientos que una misma petición dejó sin confirmar, que se confirman o se descartan juntos. Se conserva al confirmar. NULL si entró confirmado.';
COMMENT ON COLUMN finance.transactions.planned_installment_count IS 'Cuotas con que se convertirá el pendiente al aprobarlo (FIN-266): el gasto de una tarjeta que se pagará en cuotas, de 2 a 48. Solo un gasto PENDING lo lleva; la compra no existe hasta aprobar, así que el cupo no se mueve antes. Al aprobar, el pendiente pasa a ser la cuota 1 de la compra, con el mismo id, y la columna queda en NULL. NULL: una sola vez.';

CREATE INDEX ix_transactions_user_date
    ON finance.transactions (user_id, occurred_at DESC);

CREATE INDEX ix_transactions_account_date
    ON finance.transactions (account_id, occurred_at DESC);

CREATE INDEX ix_transactions_destination_account
    ON finance.transactions (destination_account_id) WHERE destination_account_id IS NOT NULL;

CREATE INDEX ix_transactions_category_date
    ON finance.transactions (category_id, occurred_at DESC) WHERE category_id IS NOT NULL;

-- Soporta las vistas de gasto mensual, que solo miran los egresos.
CREATE INDEX ix_transactions_expense_report
    ON finance.transactions (user_id, occurred_at) WHERE type = 'EXPENSE';

-- La lista de pendientes del usuario. Son pocos frente al total de movimientos.
CREATE INDEX ix_transactions_pending
    ON finance.transactions (user_id, occurred_at DESC) WHERE status = 'PENDING';

-- Las ocurrencias de una serie: edición en grupo, cancelación y la próxima del listado.
CREATE INDEX ix_transactions_recurrence
    ON finance.transactions (recurrence_id, occurred_at) WHERE recurrence_id IS NOT NULL;

-- Las cuotas de una compra: resumen del listado, edición en grupo, cancelación y cupo comprometido.
CREATE INDEX ix_transactions_installment
    ON finance.transactions (installment_purchase_id, occurred_at) WHERE installment_purchase_id IS NOT NULL;

-- Del pendiente compartido a su parte, al aprobarlo o rechazarlo.
CREATE INDEX ix_transactions_share
    ON finance.transactions (share_id) WHERE share_id IS NOT NULL;

-- Confirmar o descartar un grupo lee todos sus movimientos del usuario.
CREATE INDEX ix_transactions_user_group
    ON finance.transactions (user_id, group_id) WHERE group_id IS NOT NULL;

CREATE TRIGGER trg_transactions_updated_at
    BEFORE UPDATE ON finance.transactions
    FOR EACH ROW EXECUTE FUNCTION finance.set_updated_at();


-- Congela el equivalente en USD de cada movimiento (FA-122): exchange_rate es la
-- tasa USD→currency_code de su fecha local y amount_base, amount en dólares. Lo
-- que mande la aplicación en esas dos columnas se ignora. En UPDATE solo se
-- recalcula si cambian el monto, la moneda o la fecha: aprobar un pendiente o
-- cambiarle la descripción no le cambia la tasa. Sin ninguna tasa de la moneda
-- falla con FX001, que la aplicación traduce a un 502.
CREATE OR REPLACE FUNCTION finance.set_usd_equivalent()
RETURNS TRIGGER
LANGUAGE plpgsql
AS $$
DECLARE
    v_rate NUMERIC;
BEGIN
    IF TG_OP = 'UPDATE'
       AND NEW.amount = OLD.amount
       AND NEW.currency_code = OLD.currency_code
       AND NEW.occurred_at = OLD.occurred_at THEN
        NEW.exchange_rate := OLD.exchange_rate;
        NEW.amount_base := OLD.amount_base;
        RETURN NEW;
    END IF;

    SELECT r.rate
      INTO v_rate
      FROM finance.users u
     CROSS JOIN LATERAL finance.usd_rate(NEW.currency_code, (NEW.occurred_at AT TIME ZONE u.timezone)::date) r
     WHERE u.id = NEW.user_id;

    IF v_rate IS NULL THEN
        RAISE EXCEPTION 'No hay tasa de cambio USD→% para el movimiento', NEW.currency_code
              USING ERRCODE = 'FX001';
    END IF;

    -- Un monto de menos de medio peso redondearía a cero, y ck_transactions_amount_base exige > 0.
    NEW.exchange_rate := v_rate;
    NEW.amount_base := GREATEST(round(NEW.amount / v_rate, 4), 0.0001);
    RETURN NEW;
END;
$$;

CREATE TRIGGER trg_transactions_usd_equivalent
    BEFORE INSERT OR UPDATE ON finance.transactions
    FOR EACH ROW EXECUTE FUNCTION finance.set_usd_equivalent();


-- Mantiene accounts.current_balance. En UPDATE revierte el efecto de la fila
-- vieja antes de aplicar la nueva, para tolerar cambios de cuenta, tipo o monto.
-- Un pendiente no tiene efecto: aprobarlo (PENDING -> CONFIRMED) solo aplica la
-- fila nueva, y rechazarlo (DELETE de un PENDING) no revierte nada.
CREATE OR REPLACE FUNCTION finance.sync_account_balances()
RETURNS TRIGGER
LANGUAGE plpgsql
AS $$
BEGIN
    IF TG_OP IN ('UPDATE', 'DELETE') AND OLD.status = 'CONFIRMED' THEN
        UPDATE finance.accounts
           SET current_balance = current_balance - finance.balance_delta(OLD.type, OLD.amount)
         WHERE id = OLD.account_id;

        IF OLD.type = 'TRANSFER' THEN
            UPDATE finance.accounts
               SET current_balance = current_balance - COALESCE(OLD.destination_amount, OLD.amount)
             WHERE id = OLD.destination_account_id;
        END IF;
    END IF;

    IF TG_OP IN ('INSERT', 'UPDATE') AND NEW.status = 'CONFIRMED' THEN
        UPDATE finance.accounts
           SET current_balance = current_balance + finance.balance_delta(NEW.type, NEW.amount)
         WHERE id = NEW.account_id;

        IF NEW.type = 'TRANSFER' THEN
            UPDATE finance.accounts
               SET current_balance = current_balance + COALESCE(NEW.destination_amount, NEW.amount)
             WHERE id = NEW.destination_account_id;
        END IF;
    END IF;

    RETURN NULL;
END;
$$;

CREATE TRIGGER trg_transactions_sync_balance
    AFTER INSERT OR UPDATE OR DELETE ON finance.transactions
    FOR EACH ROW EXECUTE FUNCTION finance.sync_account_balances();


-- Efecto sobre la cuenta de sus movimientos programados: confirmados con fecha
-- posterior a now() (FA-106). El trigger de arriba ya los aplicó a
-- current_balance; el saldo vigente es current_balance menos esto. Al llegar la
-- fecha la fila sale de aquí sola, sin que ningún proceso la toque.
CREATE OR REPLACE FUNCTION finance.scheduled_balance_delta(p_account_id UUID)
RETURNS NUMERIC
LANGUAGE sql
STABLE
AS $$
    SELECT COALESCE(SUM(efecto), 0)
      FROM (SELECT finance.balance_delta(t.type, t.amount) AS efecto
              FROM finance.transactions t
             WHERE t.account_id = p_account_id
               AND t.status = 'CONFIRMED'
               AND t.occurred_at > now()
            UNION ALL
            SELECT COALESCE(t.destination_amount, t.amount)
              FROM finance.transactions t
             WHERE t.destination_account_id = p_account_id
               AND t.status = 'CONFIRMED'
               AND t.occurred_at > now()) AS programados;
$$;


-- Cupo de una tarjeta comprometido por sus compras en cuotas (FA-108): el capital
-- de las cuotas que todavía no llegan. El cupo disponible es credit_limit más el
-- saldo vigente menos esto; al llegar una cuota, su capital sale de aquí y la
-- cuota entera entra al saldo.
CREATE OR REPLACE FUNCTION finance.committed_credit(p_account_id UUID)
RETURNS NUMERIC
LANGUAGE sql
STABLE
AS $$
    SELECT COALESCE(SUM(t.installment_principal), 0)
      FROM finance.transactions t
     WHERE t.account_id = p_account_id
       AND t.installment_purchase_id IS NOT NULL
       AND t.status = 'CONFIRMED'
       AND t.occurred_at > now();
$$;


-- =============================================================================
-- AFFILIATIONS  (personas afiliadas, FIN-16)
-- =============================================================================

CREATE TABLE finance.affiliations (
    id               UUID         PRIMARY KEY,
    requester_id     UUID         NOT NULL REFERENCES finance.users (id) ON DELETE CASCADE,
    addressee_email  VARCHAR(255) NOT NULL,
    addressee_id     UUID                  REFERENCES finance.users (id) ON DELETE CASCADE,
    status           VARCHAR(10)  NOT NULL DEFAULT 'REQUESTED',
    created_at       TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at       TIMESTAMPTZ  NOT NULL DEFAULT now(),
    CONSTRAINT ck_affiliations_status   CHECK (status IN ('REQUESTED', 'ACCEPTED', 'REJECTED', 'CANCELLED', 'UNLINKED')),
    CONSTRAINT ck_affiliations_email    CHECK (addressee_email = lower(addressee_email)),
    CONSTRAINT ck_affiliations_not_self CHECK (addressee_id <> requester_id),
    -- Sin destinatario nadie la recibe: solo puede seguir abierta o cancelarse.
    CONSTRAINT ck_affiliations_unknown  CHECK (addressee_id IS NOT NULL OR status IN ('REQUESTED', 'CANCELLED'))
);

COMMENT ON TABLE  finance.affiliations IS 'Solicitud de afiliación entre dos personas (FIN-16). Cada solicitud es una fila: tras un rechazo, una cancelación o una desvinculación, la siguiente es otra fila.';
COMMENT ON COLUMN finance.affiliations.addressee_email IS 'Correo al que se envió, normalizado como en el registro. Se guarda aunque no tenga cuenta.';
COMMENT ON COLUMN finance.affiliations.addressee_id IS 'Usuario de addressee_email al enviar la solicitud. NULL si no tenía cuenta: nadie la recibe, y no se resuelve aunque la persona se registre después.';
COMMENT ON COLUMN finance.affiliations.status IS 'REQUESTED y ACCEPTED son las abiertas. REJECTED la decide el destinatario, CANCELLED el remitente y UNLINKED cualquiera de los dos sobre una aceptada.';

-- Una sola relación abierta entre dos usuarios, en cualquier sentido. LEAST y
-- GREATEST ignoran los NULL: sin el filtro de addressee_id, dos solicitudes de
-- A a correos no registrados distintos chocarían como (A, A).
CREATE UNIQUE INDEX ux_affiliations_open_pair
    ON finance.affiliations (LEAST(requester_id, addressee_id), GREATEST(requester_id, addressee_id))
 WHERE status IN ('REQUESTED', 'ACCEPTED') AND addressee_id IS NOT NULL;

-- Y una sola solicitud abierta del mismo remitente al mismo correo, tenga cuenta o no.
CREATE UNIQUE INDEX ux_affiliations_open_email
    ON finance.affiliations (requester_id, addressee_email)
 WHERE status = 'REQUESTED';

CREATE INDEX ix_affiliations_requester ON finance.affiliations (requester_id);

CREATE INDEX ix_affiliations_addressee
    ON finance.affiliations (addressee_id) WHERE addressee_id IS NOT NULL;

CREATE TRIGGER trg_affiliations_updated_at
    BEFORE UPDATE ON finance.affiliations
    FOR EACH ROW EXECUTE FUNCTION finance.set_updated_at();


-- =============================================================================
-- EXPENSE_SHARES  (partes de un gasto compartido, FIN-16)
-- =============================================================================

CREATE TABLE finance.expense_shares (
    id                     UUID           PRIMARY KEY,
    source_transaction_id  UUID                    REFERENCES finance.transactions (id) ON DELETE SET NULL,
    payer_id               UUID           NOT NULL REFERENCES finance.users (id) ON DELETE CASCADE,
    debtor_id              UUID           NOT NULL REFERENCES finance.users (id) ON DELETE CASCADE,
    amount                 NUMERIC(18,4)  NOT NULL,
    currency_code          CHAR(3)        NOT NULL REFERENCES finance.currencies (code) ON DELETE RESTRICT,
    description            VARCHAR(255)   NOT NULL,
    occurred_at            TIMESTAMPTZ    NOT NULL,
    status                 VARCHAR(10)    NOT NULL DEFAULT 'PENDING',
    resolved_at            TIMESTAMPTZ,
    created_at             TIMESTAMPTZ    NOT NULL DEFAULT now(),
    updated_at             TIMESTAMPTZ    NOT NULL DEFAULT now(),
    CONSTRAINT ck_expense_shares_amount   CHECK (amount > 0),
    CONSTRAINT ck_expense_shares_status   CHECK (status IN ('PENDING', 'PAID', 'REJECTED', 'VOIDED')),
    CONSTRAINT ck_expense_shares_not_self CHECK (payer_id <> debtor_id),
    CONSTRAINT ck_expense_shares_resolved CHECK ((status = 'PENDING') = (resolved_at IS NULL)),
    CONSTRAINT ux_expense_shares_debtor   UNIQUE (source_transaction_id, debtor_id)
);

COMMENT ON TABLE  finance.expense_shares IS 'Parte de un gasto compartido que debe otra persona (FIN-16). La deuda abierta entre dos personas es la suma de sus partes PENDING, por moneda.';
COMMENT ON COLUMN finance.expense_shares.source_transaction_id IS 'Gasto de quien pagó. NULL si se borró: la parte pagada se conserva, y anular las pendientes lo hace la aplicación al borrar.';
COMMENT ON COLUMN finance.expense_shares.amount IS 'Lo que se debe, en currency_code, la moneda del gasto de quien pagó.';
COMMENT ON COLUMN finance.expense_shares.description IS 'Copia de la descripción del gasto al compartirlo, para que la parte se pueda mostrar aunque el gasto ya no exista.';
COMMENT ON COLUMN finance.expense_shares.occurred_at IS 'Copia de la fecha del gasto al compartirlo.';
COMMENT ON COLUMN finance.expense_shares.status IS 'PENDING: deuda abierta. PAID: quien debe la aprobó. REJECTED: quien debe la rechazó. VOIDED: se anuló al borrar el gasto.';

CREATE INDEX ix_expense_shares_payer  ON finance.expense_shares (payer_id, status);
CREATE INDEX ix_expense_shares_debtor ON finance.expense_shares (debtor_id, status);

CREATE TRIGGER trg_expense_shares_updated_at
    BEFORE UPDATE ON finance.expense_shares
    FOR EACH ROW EXECUTE FUNCTION finance.set_updated_at();

ALTER TABLE finance.transactions
    ADD FOREIGN KEY (share_id) REFERENCES finance.expense_shares (id) ON DELETE SET NULL;


-- =============================================================================
-- BUDGETS
-- =============================================================================

CREATE TABLE finance.budgets (
    id             UUID           PRIMARY KEY,
    user_id        UUID           NOT NULL REFERENCES finance.users (id) ON DELETE CASCADE,
    period_month   DATE           NOT NULL,
    category_id    UUID           REFERENCES finance.categories (id) ON DELETE CASCADE,
    amount         NUMERIC(18,4)  NOT NULL,
    currency_code  CHAR(3)        NOT NULL REFERENCES finance.currencies (code) ON DELETE RESTRICT,
    notes          VARCHAR(255),
    created_at     TIMESTAMPTZ    NOT NULL DEFAULT now(),
    updated_at     TIMESTAMPTZ    NOT NULL DEFAULT now(),
    CONSTRAINT ck_budgets_amount CHECK (amount > 0),
    CONSTRAINT ck_budgets_period CHECK (period_month = date_trunc('month', period_month)::date)
);

COMMENT ON TABLE  finance.budgets IS 'Meta de gasto de un mes. La fila con category_id NULL es el tope global del mes; las demás son topes por categoría.';
COMMENT ON COLUMN finance.budgets.period_month IS 'Siempre el día 1 del mes (el CHECK lo garantiza), para que la comparación sea exacta.';
COMMENT ON COLUMN finance.budgets.amount IS 'Expresado en currency_code, la moneda de la meta. Las vistas de gasto mensual lo convierten a la moneda de la persona con finance.amount_in_currency y la tasa del día 1 del mes (FIN-29).';

-- Dos únicos parciales porque en Postgres NULL no colisiona con NULL:
-- sin el segundo índice se podrían crear varias metas globales para el mismo mes.
CREATE UNIQUE INDEX ux_budgets_user_period_category
    ON finance.budgets (user_id, period_month, category_id) WHERE category_id IS NOT NULL;

CREATE UNIQUE INDEX ux_budgets_user_period_global
    ON finance.budgets (user_id, period_month) WHERE category_id IS NULL;

CREATE TRIGGER trg_budgets_updated_at
    BEFORE UPDATE ON finance.budgets
    FOR EACH ROW EXECUTE FUNCTION finance.set_updated_at();


-- =============================================================================
-- VISTAS DE GASTO MENSUAL
--
-- Reglas comunes:
--   * Solo cuentan los movimientos de tipo EXPENSE. Una transferencia mueve
--     dinero entre cuentas propias, no lo gasta.
--   * Solo cuentan los CONFIRMED: un pendiente no es gasto hasta aprobarse.
--   * Solo cuentan los que ya ocurrieron: un programado (occurred_at > now())
--     no es gasto hasta su fecha (FA-106).
--   * Suman en la moneda de la persona con finance.in_currency (FA-122): el monto
--     tal cual si ya está en esa moneda, si no su equivalente en USD convertido
--     con la tasa de su fecha.
--   * La meta está en su propio currency_code: se convierte a la moneda de la
--     persona con finance.amount_in_currency y la tasa del día 1 de su mes
--     (FIN-29). Las metas guardadas no se reescriben.
--   * El mes se corta en la zona horaria del usuario.
--   * FULL OUTER JOIN contra budgets: un mes con meta y sin gastos aparece con
--     total 0, y un mes con gastos y sin meta aparece con budget_amount NULL.
--   * v_monthly_spending suma además los INCOME en total_income (FA-132), con
--     el mismo WHERE que los gastos: un mes con solo ingresos aparece con
--     total_spent 0. transaction_count sigue contando solo los EXPENSE.
-- =============================================================================

CREATE OR REPLACE VIEW finance.v_monthly_spending AS
WITH spent AS (
    SELECT t.user_id,
           date_trunc('month', t.occurred_at AT TIME ZONE u.timezone)::date AS period_month,
           SUM(finance.in_currency(u.base_currency_code, t.currency_code, t.amount, t.amount_base,
                                 (t.occurred_at AT TIME ZONE u.timezone)::date))
               FILTER (WHERE t.type = 'EXPENSE')                            AS total_spent,
           SUM(finance.in_currency(u.base_currency_code, t.currency_code, t.amount, t.amount_base,
                                 (t.occurred_at AT TIME ZONE u.timezone)::date))
               FILTER (WHERE t.type = 'INCOME')                             AS total_income,
           COUNT(*) FILTER (WHERE t.type = 'EXPENSE')                       AS transaction_count
      FROM finance.transactions t
      JOIN finance.users u ON u.id = t.user_id
     WHERE t.type IN ('EXPENSE', 'INCOME')
       AND t.status = 'CONFIRMED'
       AND t.occurred_at <= now()
     GROUP BY t.user_id, 2
),
budget AS (
    SELECT b.user_id,
           b.period_month,
           finance.amount_in_currency(u.base_currency_code, b.currency_code, b.amount,
                                      b.period_month)::NUMERIC(18,4) AS budget_amount
      FROM finance.budgets b
      JOIN finance.users u ON u.id = b.user_id
     WHERE b.category_id IS NULL
)
SELECT COALESCE(s.user_id, b.user_id)               AS user_id,
       COALESCE(s.period_month, b.period_month)     AS period_month,
       u.base_currency_code                         AS currency_code,
       COALESCE(s.total_spent, 0)                   AS total_spent,
       b.budget_amount,
       b.budget_amount - COALESCE(s.total_spent, 0) AS remaining,
       CASE WHEN b.budget_amount IS NOT NULL
            THEN ROUND(COALESCE(s.total_spent, 0) * 100 / b.budget_amount, 2)
       END                                          AS percent_used,
       COALESCE(s.transaction_count, 0)             AS transaction_count,
       COALESCE(s.total_income, 0)                  AS total_income
  FROM spent s
  FULL OUTER JOIN budget b
    ON b.user_id = s.user_id
   AND b.period_month = s.period_month
  JOIN finance.users u
    ON u.id = COALESCE(s.user_id, b.user_id);

COMMENT ON VIEW finance.v_monthly_spending IS 'Una fila por usuario y mes con gastos, ingresos o meta: cuánto gastó, cuánto ingresó, cuál era la meta, cuánto le queda y qué porcentaje consumió.';


CREATE OR REPLACE VIEW finance.v_monthly_spending_by_category AS
WITH spent AS (
    SELECT t.user_id,
           date_trunc('month', t.occurred_at AT TIME ZONE u.timezone)::date AS period_month,
           t.category_id,
           SUM(finance.in_currency(u.base_currency_code, t.currency_code, t.amount, t.amount_base,
                                 (t.occurred_at AT TIME ZONE u.timezone)::date))     AS total_spent,
           COUNT(*)                                                         AS transaction_count
      FROM finance.transactions t
      JOIN finance.users u ON u.id = t.user_id
     WHERE t.type = 'EXPENSE'
       AND t.status = 'CONFIRMED'
       AND t.occurred_at <= now()
     GROUP BY t.user_id, 2, t.category_id
),
budget AS (
    SELECT b.user_id,
           b.period_month,
           b.category_id,
           finance.amount_in_currency(u.base_currency_code, b.currency_code, b.amount,
                                      b.period_month)::NUMERIC(18,4) AS category_budget
      FROM finance.budgets b
      JOIN finance.users u ON u.id = b.user_id
     WHERE b.category_id IS NOT NULL
),
merged AS (
    SELECT COALESCE(s.user_id, b.user_id)           AS user_id,
           COALESCE(s.period_month, b.period_month) AS period_month,
           COALESCE(s.category_id, b.category_id)   AS category_id,
           COALESCE(s.total_spent, 0)               AS total_spent,
           COALESCE(s.transaction_count, 0)         AS transaction_count,
           b.category_budget
      FROM spent s
      FULL OUTER JOIN budget b
        ON b.user_id = s.user_id
       AND b.period_month = s.period_month
       AND b.category_id = s.category_id
)
SELECT m.user_id,
       m.period_month,
       m.category_id,
       c.name                            AS category_name,
       c.icon                            AS category_icon,
       c.color                           AS category_color,
       u.base_currency_code              AS currency_code,
       m.total_spent,
       m.category_budget,
       m.category_budget - m.total_spent AS remaining,
       CASE WHEN m.category_budget IS NOT NULL
            THEN ROUND(m.total_spent * 100 / m.category_budget, 2)
       END                               AS percent_used,
       ROUND(
           m.total_spent * 100
           / NULLIF(SUM(m.total_spent) OVER (PARTITION BY m.user_id, m.period_month), 0),
           2
       )                                 AS share_of_month,
       m.transaction_count
  FROM merged m
  JOIN finance.users u      ON u.id = m.user_id
  JOIN finance.categories c ON c.id = m.category_id;

COMMENT ON VIEW finance.v_monthly_spending_by_category IS 'Desglose del gasto del mes por categoría, con su tope si existe y el peso porcentual sobre el total gastado en el mes.';


-- =============================================================================
-- SALDO DE CADA CUENTA EN LA MONEDA DE LA PERSONA (FIN-104)
--
-- Reglas:
--   * Rehace el saldo vigente desde sus partes, no convierte current_balance:
--     cada aporte vale lo de su propia fecha, nunca lo de hoy.
--   * El saldo inicial se convierte con finance.amount_in_currency y la fecha
--     local en que se creó la cuenta.
--   * Cada movimiento que sale de la cuenta, o entra si es INCOME, se convierte
--     con finance.in_currency y su fecha local; el signo lo da
--     finance.balance_delta, como en trg_transactions_sync_balance.
--   * Lo que entra por una transferencia: sin destination_amount está en la
--     moneda del movimiento y va por finance.in_currency; con él está en la
--     moneda de la cuenta y va por finance.amount_in_currency con la fecha del
--     movimiento.
--   * Solo cuentan los CONFIRMED que ya ocurrieron, como en el saldo vigente:
--     pendientes y programados (occurred_at > now()) no.
--   * Lo que ya está en la moneda de la persona suma su monto tal cual: una
--     cuenta en esa moneda da exactamente current_balance menos lo programado.
--   * Excluye las cuentas borradas; el tipo y el estado los filtra quien la lee.
-- =============================================================================

CREATE OR REPLACE VIEW finance.v_account_balance_in_base AS
SELECT a.id                 AS account_id,
       a.user_id,
       a.type               AS account_type,
       a.is_active,
       u.base_currency_code AS currency_code,
       finance.amount_in_currency(u.base_currency_code, a.currency_code, a.initial_balance,
                                  (a.created_at AT TIME ZONE u.timezone)::date)
           + COALESCE(m.efecto, 0) AS balance
  FROM finance.accounts a
  JOIN finance.users u ON u.id = a.user_id
  LEFT JOIN LATERAL (
      SELECT SUM(e.efecto) AS efecto
        FROM (SELECT finance.balance_delta(t.type,
                         finance.in_currency(u.base_currency_code, t.currency_code, t.amount,
                                             t.amount_base, (t.occurred_at AT TIME ZONE u.timezone)::date))
                         AS efecto
                FROM finance.transactions t
               WHERE t.account_id = a.id
                 AND t.status = 'CONFIRMED'
                 AND t.occurred_at <= now()
              UNION ALL
              SELECT CASE WHEN t.destination_amount IS NULL
                          THEN finance.in_currency(u.base_currency_code, t.currency_code, t.amount,
                                                   t.amount_base, (t.occurred_at AT TIME ZONE u.timezone)::date)
                          ELSE finance.amount_in_currency(u.base_currency_code, a.currency_code,
                                                          t.destination_amount,
                                                          (t.occurred_at AT TIME ZONE u.timezone)::date)
                     END
                FROM finance.transactions t
               WHERE t.destination_account_id = a.id
                 AND t.status = 'CONFIRMED'
                 AND t.occurred_at <= now()) AS e
  ) m ON TRUE
 WHERE a.deleted_at IS NULL;

COMMENT ON VIEW finance.v_account_balance_in_base IS 'Saldo vigente de cada cuenta no borrada en la moneda base de su dueño, con cada aporte convertido con la tasa de su fecha: el saldo inicial con la de la creación de la cuenta y cada movimiento con la suya.';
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
