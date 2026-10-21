-- =============================================================================
-- 2026-10-20 · 02 · El celular es de un solo usuario (FIN-147)
--
-- Crea ux_users_phone: el phone es único entre los usuarios no borrados. Antes
-- deja en NULL el phone de los no borrados que lo comparten con otro no
-- borrado más antiguo (por created_at y, a igual created_at, por id), porque
-- el índice no se crea con duplicados. No borra usuarios.
--
-- Modifica tablas: REINICIA LOS DATOS DE LA BASE LOCAL. Después de aplicarlo
-- en local, correr cargar-datos-local.sql. En producción se aplica ANTES de
-- desplegar la app de FIN-147: la app nueva traduce la violación de este
-- índice al 409 de celular. Mientras la app siga en pruebas no se aplica en
-- Neon: la promoción recrea el esquema con schema.sql (ver docs/despliegue.md).
--
--   psql -U <usuario> -d financeapp -f 20261020_02_celular_unico.sql
-- =============================================================================

BEGIN;

UPDATE finance.users u
   SET phone = NULL
 WHERE u.phone IS NOT NULL
   AND u.deleted_at IS NULL
   AND EXISTS (
       SELECT 1
         FROM finance.users o
        WHERE o.phone = u.phone
          AND o.deleted_at IS NULL
          AND (o.created_at, o.id) < (u.created_at, u.id));

-- UserR2dbcAdapter reconoce el 409 de celular por este nombre (FIN-147): renombrarlo es tocar el adapter.
CREATE UNIQUE INDEX ux_users_phone
    ON finance.users (phone) WHERE phone IS NOT NULL AND deleted_at IS NULL;

COMMIT;
