-- =============================================================================
-- 2026-11-13 · 01 · El enlace para vincular Telegram (FIN-206)
--
-- Crea finance.telegram_link_requests, donde el core guarda el pedido de enlace
-- de cada usuario (hash del token, chat que lo abrió y vencimiento) y que el bot
-- abre y consume, y vuelve parcial ux_users_phone: el celular solo es único entre
-- los usuarios con el chat de Telegram guardado, así que el alta y el perfil
-- aceptan un celular repetido y solo la vinculación puede chocar con el índice.
--
-- NO modifica filas y NO reinicia los datos de la base local: la tabla nace vacía
-- y el índice parcial admite todo lo que admitía el anterior. En Neon se aplica
-- ANTES de desplegar la app de FIN-206: la app nueva escribe y lee la tabla, y ya
-- no traduce el 409 del celular (ver docs/despliegue.md).
--
-- Rollback (tras revertir la app de FIN-206):
--   BEGIN;
--   DROP TABLE finance.telegram_link_requests;
--   DROP INDEX finance.ux_users_phone;
--   CREATE UNIQUE INDEX ux_users_phone
--       ON finance.users (phone) WHERE phone IS NOT NULL AND deleted_at IS NULL;
--   COMMIT;
-- El CREATE del índice viejo falla si el alta o el perfil ya guardaron celulares
-- repetidos; en ese caso se corrigen a mano antes de revertir.
--
--   psql -U <usuario> -d financeapp -v ON_ERROR_STOP=1 -f 20261113_01_enlace_de_telegram.sql
-- =============================================================================

BEGIN;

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

DROP INDEX finance.ux_users_phone;

-- El celular solo es único entre los usuarios con el chat guardado (FIN-206): el alta y el perfil
-- lo aceptan repetido, y solo la vinculación de Telegram puede chocar con este índice.
CREATE UNIQUE INDEX ux_users_phone
    ON finance.users (phone) WHERE phone IS NOT NULL AND telegram_chat_id IS NOT NULL AND deleted_at IS NULL;

COMMIT;
