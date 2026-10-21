-- =============================================================================
-- financeapp-bk : la limpieza de refresh tokens al abrir sesión (FIN-51)
--
-- AperturaDeSesion borra, en cada login, las filas de todos los usuarios
-- vencidas hace más de 7 días. Desde el API no se ve: un refresh vencido da 401
-- exista o no su fila, y la suite de Gradle no tiene base. Esta comprobación es
-- su cobertura. Falla si:
--   - queda alguna fila vencida hace más de 7 días (el intervalo repite
--     RETENCION_TRAS_VENCER de AperturaDeSesion);
--   - falta alguna de las filas que la limpieza no debe tocar, sembradas por
--     test-data.sql: la vencida hace 1 hora de FIN-47 y la usada y la revocada
--     de una sesión vigente.
--
-- Solo tiene sentido después de la colección entera, que hace logins: con
-- test-data.sql recién cargado y sin ningún login, falla por la fila de 8 días.
-- Solo lee, dentro de una transacción READ ONLY.
--
-- Ejecutar:  psql -U postgres -d financeapp -v ON_ERROR_STOP=1 -f docs/database/check-refresh-tokens.sql
-- =============================================================================

BEGIN READ ONLY;

DO $$
DECLARE
    v_vencidas INTEGER;
    v_valor    TEXT;
    v_faltan   INTEGER := 0;
BEGIN
    SELECT count(*) INTO v_vencidas
      FROM finance.refresh_tokens
     WHERE expires_at < now() - INTERVAL '7 days';

    IF v_vencidas > 0 THEN
        RAISE WARNING '% filas vencidas hace más de 7 días siguen en refresh_tokens', v_vencidas;
    END IF;

    FOREACH v_valor IN ARRAY ARRAY[
        'refresh-vencido-de-pruebas-fin47',
        'refresh-usado-vigente-fin51',
        'refresh-revocado-vigente-fin51']
    LOOP
        IF NOT EXISTS (SELECT 1
                         FROM finance.refresh_tokens
                        WHERE token_hash = encode(sha256(convert_to(v_valor, 'UTF8')), 'hex')) THEN
            v_faltan := v_faltan + 1;
            RAISE WARNING 'La limpieza borró una fila que debía quedar: %', v_valor;
        END IF;
    END LOOP;

    IF v_vencidas > 0 OR v_faltan > 0 THEN
        RAISE EXCEPTION 'Limpieza de refresh tokens: % vencidas de más, % borradas de más', v_vencidas, v_faltan;
    END IF;
    RAISE NOTICE 'Refresh tokens: sin filas vencidas hace más de 7 días, y siguen las que debían quedar';
END;
$$;

COMMIT;
