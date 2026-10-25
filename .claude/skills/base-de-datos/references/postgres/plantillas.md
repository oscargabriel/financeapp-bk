# PostgreSQL — plantillas

Parámetros entre ángulos. El ejemplo es una tabla `pedidos` de un usuario; adaptar nombres y
columnas, no la estructura.

## Función compartida de `updated_at` (una vez por esquema)

```sql
CREATE OR REPLACE FUNCTION <esquema>.set_updated_at()
RETURNS TRIGGER
LANGUAGE plpgsql
AS $$
BEGIN
    NEW.updated_at := now();
    RETURN NEW;
END;
$$;
```

## Tabla

```sql
CREATE TABLE <esquema>.pedidos (
    -- Clave
    id            UUID           PRIMARY KEY,

    -- Relaciones
    usuario_id    UUID           NOT NULL REFERENCES <esquema>.usuarios (id) ON DELETE CASCADE,
    cuenta_id     UUID           NOT NULL REFERENCES <esquema>.cuentas (id)
                                 ON DELETE NO ACTION DEFERRABLE INITIALLY DEFERRED,

    -- Negocio
    estado        VARCHAR(12)    NOT NULL,
    total         NUMERIC(18,4)  NOT NULL,
    referencia    VARCHAR(40),

    -- Borrado lógico y auditoría
    deleted_at    TIMESTAMPTZ,
    created_at    TIMESTAMPTZ    NOT NULL DEFAULT now(),
    updated_at    TIMESTAMPTZ    NOT NULL DEFAULT now(),

    CONSTRAINT ck_pedidos_estado CHECK (estado IN ('ABIERTO', 'PAGADO', 'ANULADO')),
    CONSTRAINT ck_pedidos_total  CHECK (total >= 0)
);

COMMENT ON TABLE  <esquema>.pedidos IS '<Qué es, su PK, sus relaciones, para qué existe.>';
COMMENT ON COLUMN <esquema>.pedidos.total IS '<Unidades, moneda, de dónde sale.>';

-- Único parcial: una fila borrada lógicamente libera la referencia.
CREATE UNIQUE INDEX ux_pedidos_usuario_referencia
    ON <esquema>.pedidos (usuario_id, referencia)
    WHERE referencia IS NOT NULL AND deleted_at IS NULL;

-- FK sin índice automático.
CREATE INDEX ix_pedidos_cuenta ON <esquema>.pedidos (cuenta_id);

CREATE TRIGGER trg_pedidos_updated_at
    BEFORE UPDATE ON <esquema>.pedidos
    FOR EACH ROW EXECUTE FUNCTION <esquema>.set_updated_at();

GRANT SELECT, INSERT, UPDATE, DELETE ON <esquema>.pedidos TO <rol_app>;
GRANT SELECT ON <esquema>.pedidos TO <rol_lectura>;
```

El `DEFERRABLE` va solo donde hace falta (ver `convenciones.md`); el resto de las FK, con su
`ON DELETE` deliberado. `EXECUTE FUNCTION` es la sintaxis desde PostgreSQL 11; antes era
`EXECUTE PROCEDURE`.

## Script de cambio (incremental)

```sql
-- =============================================================================
-- <AAAA-MM-DD> · <NN> · La referencia de un pedido es única por usuario
--
-- Crea ux_pedidos_usuario_referencia. Antes deja en NULL la referencia de los
-- pedidos no borrados que la repiten con otro más antiguo del mismo usuario
-- (por created_at y, a igual created_at, por id), porque el índice no se crea
-- con duplicados. No borra pedidos.
--
-- Datos: modifica pedidos.
-- Despliegue: ANTES de la versión de la app que traduce la violación a 409.
-- Rollback: <archivo de rollback>; no devuelve las referencias puestas en NULL.
--
--   psql -v ON_ERROR_STOP=1 -U <usuario> -d <base> -f <este_archivo>.sql
-- =============================================================================

BEGIN;

UPDATE <esquema>.pedidos p
   SET referencia = NULL
 WHERE p.referencia IS NOT NULL
   AND p.deleted_at IS NULL
   AND EXISTS (
       SELECT 1
         FROM <esquema>.pedidos o
        WHERE o.usuario_id = p.usuario_id
          AND o.referencia = p.referencia
          AND o.deleted_at IS NULL
          AND (o.created_at, o.id) < (p.created_at, p.id));

-- La aplicación reconoce el 409 por este nombre: renombrarlo es tocar su adaptador.
CREATE UNIQUE INDEX ux_pedidos_usuario_referencia
    ON <esquema>.pedidos (usuario_id, referencia)
    WHERE referencia IS NOT NULL AND deleted_at IS NULL;

COMMIT;
```

`ON_ERROR_STOP=1` hace que `psql` pare en el primer error; sin él sigue con la sentencia
siguiente y el `COMMIT` confirma lo que haya pasado. El mismo cambio se aplica también en el DDL
completo si el proyecto usa convención manual (`migraciones.md`).

Índice sobre una tabla grande con tráfico: en un script aparte y sin `BEGIN`/`COMMIT`.

```sql
CREATE INDEX CONCURRENTLY ix_pedidos_estado ON <esquema>.pedidos (estado);
-- Si falla: DROP INDEX CONCURRENTLY IF EXISTS <esquema>.ix_pedidos_estado; y reintentar.
```

## Rollback

```sql
-- =============================================================================
-- Rollback de <AAAA-MM-DD> · <NN> · <título>
-- Revierte la estructura. <Qué datos no devuelve, si aplica.>
-- =============================================================================

BEGIN;
DROP TRIGGER IF EXISTS trg_pedidos_updated_at ON <esquema>.pedidos;
DROP TABLE IF EXISTS <esquema>.pedidos;     -- arrastra sus índices y constraints
COMMIT;
```

Orden inverso de dependencias: vistas y triggers antes que las tablas que usan, tablas hijas
antes que las padre, funciones al final si nada más las usa. Evitar `CASCADE` en el rollback: borra
en silencio objetos que dependían de la tabla y no estaban en el cambio.

## SQL dinámico en PL/pgSQL

```sql
CREATE OR REPLACE FUNCTION <esquema>.fn_contar_por_estado(p_tabla TEXT, p_estado TEXT)
RETURNS BIGINT
LANGUAGE plpgsql
AS $$
DECLARE
    v_total BIGINT;
BEGIN
    IF p_tabla NOT IN ('pedidos', 'cuentas') THEN
        RAISE EXCEPTION 'tabla no permitida';
    END IF;
    EXECUTE format('SELECT count(*) FROM %I.%I WHERE estado = $1', '<esquema>', p_tabla)
       INTO v_total
      USING p_estado;
    RETURN v_total;
END;
$$;
```

Allowlist para el identificador, `%I` para citarlo y `USING` para el valor.
