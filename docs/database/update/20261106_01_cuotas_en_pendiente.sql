-- =============================================================================
-- 2026-11-06 · 01 · El número de cuotas de un pendiente (FIN-266)
--
-- finance.transactions gana planned_installment_count (SMALLINT, nullable): las
-- cuotas con que se convertirá el pendiente de un gasto en tarjeta al aprobarlo,
-- con ck_transactions_planned_installments (solo un gasto PENDING, de 2 a 48).
-- Las filas existentes quedan en NULL y la restricción las cumple.
--
-- Modifica tablas: REINICIA LOS DATOS DE LA BASE LOCAL. Después de aplicarlo
-- en local, correr cargar-datos-local.sql. En Neon se aplica ANTES de desplegar
-- la app de FIN-266, que lee y escribe la columna; es aditivo (ver
-- docs/despliegue.md). Bloqueos: ADD COLUMN nullable y sin default solo toca el
-- catálogo, sin reescribir filas. La restricción se agrega NOT VALID (también
-- solo catálogo) y VALIDATE CONSTRAINT escanea la tabla con SHARE UPDATE
-- EXCLUSIVE, que no bloquea lecturas ni escrituras.
--
-- Rollback:
--   BEGIN;
--   ALTER TABLE finance.transactions
--       DROP CONSTRAINT ck_transactions_planned_installments,
--       DROP COLUMN planned_installment_count;
--   COMMIT;
--
--   psql -U <usuario> -d financeapp -f 20261106_01_cuotas_en_pendiente.sql
-- =============================================================================

BEGIN;

ALTER TABLE finance.transactions
    ADD COLUMN planned_installment_count SMALLINT;

ALTER TABLE finance.transactions
    ADD CONSTRAINT ck_transactions_planned_installments CHECK (
        planned_installment_count IS NULL
        OR (status = 'PENDING' AND type = 'EXPENSE' AND planned_installment_count BETWEEN 2 AND 48)
    ) NOT VALID;

ALTER TABLE finance.transactions
    VALIDATE CONSTRAINT ck_transactions_planned_installments;

COMMENT ON COLUMN finance.transactions.planned_installment_count IS 'Cuotas con que se convertirá el pendiente al aprobarlo (FIN-266): el gasto de una tarjeta que se pagará en cuotas, de 2 a 48. Solo un gasto PENDING lo lleva; la compra no existe hasta aprobar, así que el cupo no se mueve antes. Al aprobar, el pendiente pasa a ser la cuota 1 de la compra, con el mismo id, y la columna queda en NULL. NULL: una sola vez.';

COMMIT;
