# PostgreSQL — validación

## Ejecutar los scripts

```bash
psql -v ON_ERROR_STOP=1 -U <usuario> -d <base> -f <script>.sql
```

Sin `ON_ERROR_STOP` un error no detiene el script. La clave no va en el comando: `PGPASSWORD` en
la sesión o un archivo de claves (`.pgpass`, `%APPDATA%\postgresql\pgpass.conf` en Windows) que
solo lea su usuario.

## Consultas de validación

```sql
-- Existencia y tipo de los objetos del cambio
SELECT c.relname, c.relkind          -- r tabla, i índice, v vista, m vista materializada, S secuencia
  FROM pg_class c
  JOIN pg_namespace n ON n.oid = c.relnamespace
 WHERE n.nspname = '<esquema>'
   AND c.relname IN ('pedidos', 'ux_pedidos_usuario_referencia');

-- Estructura (en psql basta con \d+ <esquema>.pedidos)
SELECT column_name, data_type, character_maximum_length, numeric_precision, numeric_scale,
       is_nullable, column_default
  FROM information_schema.columns
 WHERE table_schema = '<esquema>' AND table_name = 'pedidos'
 ORDER BY ordinal_position;

-- Constraints con su definición
SELECT conname, contype, pg_get_constraintdef(oid) AS definicion, condeferrable, condeferred
  FROM pg_constraint
 WHERE conrelid = '<esquema>.pedidos'::regclass
 ORDER BY conname;

-- Índices con su definición (incluye el WHERE de los parciales)
SELECT indexname, indexdef
  FROM pg_indexes
 WHERE schemaname = '<esquema>' AND tablename = 'pedidos'
 ORDER BY indexname;

-- Índices inválidos (un CREATE INDEX CONCURRENTLY que falló)
SELECT indexrelid::regclass FROM pg_index WHERE NOT indisvalid;

-- Triggers propios (sin los internos de las FK)
SELECT tgname, tgenabled
  FROM pg_trigger
 WHERE tgrelid = '<esquema>.pedidos'::regclass AND NOT tgisinternal;

-- Comentarios
SELECT obj_description('<esquema>.pedidos'::regclass, 'pg_class') AS tabla;
SELECT a.attname, col_description(a.attrelid, a.attnum) AS comentario
  FROM pg_attribute a
 WHERE a.attrelid = '<esquema>.pedidos'::regclass AND a.attnum > 0 AND NOT a.attisdropped
 ORDER BY a.attnum;

-- Privilegios
SELECT grantee, privilege_type
  FROM information_schema.role_table_grants
 WHERE table_schema = '<esquema>' AND table_name = 'pedidos';
```

## Prueba de comportamiento, sin dejar rastro

Dentro de una transacción que se revierte: lo que se inserta no queda en la base.

```sql
BEGIN;
INSERT INTO <esquema>.pedidos (id, usuario_id, cuenta_id, estado, total)
VALUES ('<uuid>', '<usuario_id de prueba>', '<cuenta_id de prueba>', 'ABIERTO', 10.5000);

UPDATE <esquema>.pedidos SET estado = 'PAGADO' WHERE id = '<uuid>';
SELECT estado, created_at, updated_at FROM <esquema>.pedidos WHERE id = '<uuid>';

-- Que el CHECK rechace (debe fallar con ck_pedidos_estado)
SAVEPOINT s;
UPDATE <esquema>.pedidos SET estado = 'OTRO' WHERE id = '<uuid>';
ROLLBACK TO SAVEPOINT s;
ROLLBACK;
```

`now()` devuelve la hora de inicio de la transacción, así que dentro de un mismo bloque
`created_at` y `updated_at` salen iguales aunque el trigger funcione. Para ver que `updated_at`
avanza, el `INSERT` y el `UPDATE` van en transacciones distintas y la fila se borra al final. Los
datos de prueba son ficticios.

## Deriva entre `schema.sql` y los incrementales

El método está en `migraciones.md`. En PowerShell, con `<commit_base>` el commit de la línea base y
los archivos en `<dir_bd>`:

```powershell
$base = '<commit_base>'
$tmp = New-Item -ItemType Directory -Path (Join-Path $env:TEMP "equiv-$(Get-Random)")

psql -d postgres -q -c 'CREATE DATABASE equiv_cero' -c 'CREATE DATABASE equiv_mig'

# Camino 1: desde el schema.sql de hoy
psql -q -v ON_ERROR_STOP=1 -d equiv_cero -f <dir_bd>/schema.sql
psql -q -v ON_ERROR_STOP=1 -d equiv_cero -f <dir_bd>/seed.sql

# Camino 2: el schema.sql de la línea base y cada incremental en orden
git show "${base}:<dir_bd>/schema.sql" | Set-Content "$tmp\b.sql"
git show "${base}:<dir_bd>/seed.sql"   | Set-Content "$tmp\s.sql"
psql -q -v ON_ERROR_STOP=1 -d equiv_mig -f "$tmp\b.sql"
psql -q -v ON_ERROR_STOP=1 -d equiv_mig -f "$tmp\s.sql"
Get-ChildItem <dir_bd>/update/*.sql | Where-Object Name -notlike '*baseline*' |
    Sort-Object Name | ForEach-Object { psql -q -v ON_ERROR_STOP=1 -d equiv_mig -f $_.FullName }

function Volcar($db) {
    pg_dump --schema-only --no-owner --no-privileges -n <esquema> $db |
        Where-Object { $_ -notmatch 'restrict ' -and $_.Trim() -ne '' }
}

$dif = Compare-Object (Volcar equiv_cero) (Volcar equiv_mig)
if ($dif) { 'HAY DERIVA'; $dif } else { 'sin diferencias' }

psql -d postgres -q -c 'DROP DATABASE equiv_cero' -c 'DROP DATABASE equiv_mig'
```

Dos filtros sobre el volcado, y los dos son necesarios:

- **`\restrict` / `\unrestrict`**: `pg_dump` 18 (y las versiones menores de las ramas anteriores
  que traen el mismo parche de seguridad) emite esas líneas con un token distinto en cada volcado.
  Sin filtrarlas, la comparación nunca sale limpia.
- **Líneas en blanco**: no significan nada, y si se dejan, `Compare-Object` inventa diferencias
  por su ventana de sincronía.

En bash, lo mismo con `diff <(volcar equiv_cero) <(volcar equiv_mig)` y un `grep -v` equivalente.
Antes de confiar en el resultado, probar que detecta la deriva: una columna agregada a mano en
`equiv_mig` debe aparecer como diferencia.
