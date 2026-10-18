-- =============================================================================
-- 2026-10-18 · 01 · Las conversaciones de una aclaración del asistente (FIN-136)
--
-- Crea finance.assistant_conversations, donde el asistente guarda, por usuario
-- y canal, los movimientos que entendió el modelo y la aclaración que pidió,
-- para juntarlos con la respuesta del usuario.
--
-- Solo crea una tabla: NO reinicia los datos de la base local. En producción
-- se aplica ANTES de desplegar la app de FIN-136: la app nueva la consulta en
-- cada mensaje al asistente.
--
--   psql -U <usuario> -d financeapp -f 20261018_01_conversaciones_del_asistente.sql
-- =============================================================================

BEGIN;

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

COMMIT;

-- -----------------------------------------------------------------------------
-- Reversión. La app de FIN-136 falla en cada mensaje al asistente sin la
-- tabla: revertir también el despliegue.
--
-- DROP TABLE finance.assistant_conversations;
-- -----------------------------------------------------------------------------
