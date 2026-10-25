# PostgreSQL — convenciones

Defaults para cuando el proyecto no decidió otra cosa. Cada uno con su porqué, para poder
discutirlo.

## Esquema y nombres

| Tema | Decisión | Por qué |
|---|---|---|
| Esquema | Uno propio (`<esquema>`), no `public` | Aísla el modelo de extensiones y de cualquier otra cosa instalada en la base |
| Calificar | Todo objeto en el DDL como `<esquema>.<objeto>` | El script no depende del `search_path` de quien lo ejecuta |
| Estilo | `snake_case` en minúsculas, sin comillas | PostgreSQL pliega a minúsculas lo que no va entre comillas |
| Tablas | En plural (`usuarios`, `pedidos`) o singular, uno solo en todo el esquema | Consistencia |
| Prefijos | `pk_`, `fk_`, `ux_`, `ix_`, `ck_`, `trg_` (`naming.md`) | Leer el tipo de objeto en un mensaje de error |
| Longitud | Máximo 63 bytes | `NAMEDATALEN` es 64; lo más largo se trunca con un `NOTICE`, sin error, y dos nombres pueden quedar iguales |

## Tipos

| Dato | Tipo | Por qué |
|---|---|---|
| PK | `UUID` generado por la aplicación, o `BIGINT GENERATED ALWAYS AS IDENTITY` | UUID: se puede exponer en una API sin revelar volumen y la aplicación lo conoce antes de insertar. Preferir UUID v7, ordenable por tiempo, que se indexa mejor que el v4, cuyos valores caen en cualquier parte del índice |
| PK generada en SQL | `uuidv7()` | Nativa desde PostgreSQL 18; en versiones previas, generarla en la aplicación o con una extensión |
| Montos | `NUMERIC(p,s)`, p. ej. `NUMERIC(18,4)` | Exacto; cuatro decimales si hay conversión de moneda, para no perder precisión |
| Enums | `VARCHAR` + `CHECK (col IN (...))` | Agregar un valor es cambiar un `CHECK`; un `ENUM` nativo no permite quitar valores, y algunos drivers (R2DBC) necesitan un códec extra para mapearlo |
| Tiempo | `TIMESTAMPTZ` | Guarda un instante; `TIMESTAMP` sin zona depende de la zona de quien escribe |
| Fecha calendario | `DATE` | Cumpleaños, fecha de corte: no es un instante |
| Texto | `VARCHAR(n)` si hay un límite de negocio; `TEXT` si no | En PostgreSQL no hay diferencia de rendimiento; el `n` documenta la regla |

## Auditoría y borrado

- `created_at TIMESTAMPTZ NOT NULL DEFAULT now()` y `updated_at TIMESTAMPTZ NOT NULL DEFAULT now()`
  en toda tabla. `updated_at` lo mantiene un trigger `BEFORE UPDATE` con una función compartida
  `<esquema>.set_updated_at()` (plantilla en `plantillas.md`), no la aplicación.
- **Borrado lógico** (`deleted_at TIMESTAMPTZ`) donde el negocio necesita conservar la fila. Los
  únicos de esas tablas son **índices parciales** `WHERE deleted_at IS NULL`, para que borrar
  libere el valor. Decidir por tabla: en tablas de movimientos el borrado puede ser físico.
- Unicidad sin distinguir mayúsculas: índice único sobre la expresión (`lower(email)`), no sobre
  la columna.

## Restricciones

- **`CHECK` sin funciones que cambian con el tiempo** (`now()`, `current_date`): PostgreSQL asume
  que la condición es inmutable y solo la evalúa al insertar o actualizar la fila, así que una fila
  válida hoy puede hacer fallar una restauración mañana. Esa regla va en la aplicación; en el
  `CHECK` solo un límite fijo (`birth_date > DATE '1900-01-01'`). Los índices sobre expresiones y
  las columnas generadas sí exigen funciones `IMMUTABLE` y lo rechazan al crearlos.
- Un `CHECK` puede validar formato con expresiones regulares (`code ~ '^[A-Z]{3}$'`).
- **FK `DEFERRABLE INITIALLY DEFERRED`** cuando una FK `NO ACTION` choca con un borrado en cascada
  que llega por otro camino: se verifica al cierre de la transacción, así impide igual borrar el
  padre con hijos vivos pero no depende del orden en que PostgreSQL procesa las cascadas, donde
  `RESTRICT` fallaría.
- Las columnas FK no tienen índice automático: crearlo o señalarlo.

## DDL transaccional y bloqueos

- Casi todo el DDL es transaccional: el script de cambio va entre `BEGIN;` y `COMMIT;`, y un fallo
  no deja nada a medias.
- Excepción: `CREATE INDEX CONCURRENTLY` no bloquea las escrituras pero **no puede ir dentro de
  una transacción**. Si falla, deja un índice `INVALID` que hay que borrar antes de reintentar. En
  tablas grandes con tráfico, ese índice va en un script propio, fuera del bloque transaccional.
- Agregar una columna con default no volátil no reescribe la tabla (desde PostgreSQL 11); cambiar
  el tipo de una columna, en general, sí.
- Un `CHECK` o una FK sobre una tabla grande se agrega con `NOT VALID` y se valida después con
  `ALTER TABLE ... VALIDATE CONSTRAINT`, que toma un bloqueo más liviano.

## Seguridad

- SQL dinámico en PL/pgSQL: `EXECUTE format('... %I ...', identificador) USING valor;`. `%I`
  cita el identificador, `USING` pasa el valor como bind; nunca `||` con un valor.
- Una función `SECURITY DEFINER` fija su `search_path` (`SET search_path = <esquema>, pg_temp`):
  si no, quien la invoca puede adelantar en su `search_path` un objeto propio con el mismo nombre
  y hacerla ejecutar con los privilegios del dueño.
- `GRANT USAGE ON SCHEMA` más los privilegios de tabla que el rol usa; el rol de la aplicación no
  es dueño del esquema.
