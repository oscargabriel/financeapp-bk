-- =============================================================================
-- 2026-11-07 · 01 · El grupo de pendientes que recuerda el asistente (FIN-269)
--
-- Crea finance.assistant_pending_groups, donde el asistente guarda, por usuario
-- y canal, los ids (en orden) del último grupo de pendientes que registró, para
-- que el usuario los corrija por número.
--
-- Solo crea una tabla: NO modifica tablas existentes y NO reinicia los datos de
-- la base local. En Neon se aplica ANTES de desplegar la app de FIN-269: la app
-- nueva la lee en cada mensaje al asistente. Es aditivo y la tabla nace vacía
-- (ver docs/despliegue.md).
--
-- Rollback (tras revertir la app de FIN-269, que falla en cada mensaje al
-- asistente sin la tabla):
--   DROP TABLE finance.assistant_pending_groups;
--
--   psql -U <usuario> -d financeapp -v ON_ERROR_STOP=1 -f 20261107_01_grupo_del_asistente.sql
-- =============================================================================

BEGIN;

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

COMMIT;
