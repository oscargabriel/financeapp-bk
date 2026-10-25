# Nombres de objetos

Lo de aquí aplica cuando el proyecto no tiene convención propia. El estilo de mayúsculas y el
límite de longitud dependen del motor: están en `<motor>/convenciones.md`.

## Reglas generales

| Regla | Por qué |
|---|---|
| Solo ASCII: sin acentos, `ñ` ni caracteres especiales | Un identificador con esos caracteres exige comillas y depende de la codificación del cliente |
| Sin comillas dobles en los identificadores | Con comillas el nombre distingue mayúsculas y hay que escribirlo idéntico en cada consulta |
| Un solo estilo de mayúsculas por motor | El motor pliega los nombres sin comillas: a minúsculas en PostgreSQL, a mayúsculas en Oracle |
| Contar la longitud antes de usarlo | Oracle rechaza el nombre largo; PostgreSQL lo trunca con un `NOTICE` y dos nombres pueden colisionar |
| Abreviar igual en todo el esquema | Una abreviatura que cambia de un objeto a otro hace imposible buscar por nombre |
| No colisionar con objetos de terceros | En un esquema compartido con un producto instalado, lo propio tiene que distinguirse a simple vista |

## Patrones por tipo de objeto

`<TABLA>` es el nombre de la tabla, abreviado si hace falta para el límite. Los ejemplos van en
minúsculas; en Oracle se escriben en mayúsculas.

| Objeto | Patrón | Ejemplo |
|---|---|---|
| Primary key | `pk_<tabla>` | `pk_pedidos` |
| Foreign key | `fk_<tabla>_<tabla_ref>` | `fk_pedidos_usuarios` |
| Unique (constraint) | `uq_<tabla>_<cols>` | `uq_cuentas_numero` |
| Índice único | `ux_<tabla>_<cols>` | `ux_usuarios_email` |
| Índice | `ix_<tabla>_<cols>` | `ix_pedidos_usuario_estado` |
| Check | `ck_<tabla>_<col>` | `ck_pedidos_estado` |
| Trigger | `trg_<tabla>_<evento>` | `trg_pedidos_upd` |
| Secuencia | `seq_<tabla>` | `seq_pedidos` |
| Vista | `vw_<modulo>_<desc>` | `vw_ventas_pedidos_pend` |
| Vista materializada | `mvw_<modulo>_<desc>` | `mvw_ventas_resumen_dia` |
| Procedimiento | `prc_<modulo>_<desc>` | `prc_ventas_cerrar_pedidos` |
| Función | `fn_<modulo>_<desc>` | `fn_ventas_total_pedido` |
| Paquete (Oracle) | `<modulo>_pkg` | `ventas_pkg` |
| Job programado | `job_<modulo>_<desc>` | `job_ventas_limpiar_log` |
| Columna FK | `<entidad>_id` | `usuario_id` |

En índices compuestos se concatenan las columnas abreviadas en el orden del índice
(`ix_pedidos_usuario_estado` es `(usuario_id, estado)`).

**Eventos de trigger**: `ins` (insert), `upd` (update), `del` (delete), `iu` (insert o update),
`au` (after update) cuando hay que distinguirlo de un `before`. El proyecto puede usar en su lugar
el propósito (`trg_pedidos_updated_at`); lo que importa es que sea uno solo.

**Un nombre que el código reconoce** (la aplicación traduce la violación de `ux_usuarios_email` a
un 409, por ejemplo) se comenta junto al DDL: renombrarlo rompe el código sin que falle ningún
script.

## Tablas en un esquema compartido por módulos

Cuando varios módulos funcionales comparten esquema, el patrón `<MODULO>_<TIPO>_<NOMBRE>` dice de
quién es la tabla y para qué sirve (`VENTAS_STG_PEDIDOS`). En un esquema de una sola aplicación
basta el nombre de la entidad.

| Tipo | Significado | Cuándo |
|---|---|---|
| `MDM` | Maestra | Datos consolidados y de calidad de una entidad |
| `STG` | Staging | Carga temporal, integración, sincronización |
| `HIST` | Historial | Versionado o historia de cambios de otra tabla |
| `AUD` | Auditoría | Quién hizo qué y cuándo |
| `LOG` | Log | Errores y ejecuciones de procesos |
| `MAP` | Mapeo | Equivalencia de identificadores entre sistemas |
| `INT` | Integración | Interfaz adaptada para un consumidor externo |
| `REF` | Referencia | Catálogos y listas de valores |
| `EXT` | Extensión | Columnas propias sobre una entidad de un producto de terceros, sin tocar su tabla |

## Abreviaturas

Mantener un glosario en el proyecto y usarlo siempre. Ejemplos: `DET` detalle, `MOV` movimiento,
`EJEC` ejecución, `ERR` error, `OPER` operativo, `HIST` histórico, `SINCRO` sincronización. Los
códigos de tipo (`MDM`, `STG`...) no se abrevian más.

## Columnas estándar

**Auditoría, en toda tabla de datos**: fecha de creación (no nula, con default del motor) y fecha
de última modificación (mantenida por trigger, no por la aplicación, para que ningún camino de
escritura la olvide). Opcionales: autor del último cambio y sistema de origen del dato, cuando
varios sistemas escriben la misma tabla; los valores válidos del origen los fija el proyecto con
un `CHECK`. Los nombres concretos (`created_at` / `CREATED_ON`) están en la convención del motor.

**Control de sincronización, en tablas de staging que otro proceso consume:**

| Columna | Tipo | Significado |
|---|---|---|
| `sent` | flag | Registro ya enviado |
| `locked` | flag | Registro tomado por un proceso |
| `retry_count` | entero pequeño | Reintentos hechos |
| `sent_date` | fecha | Cuándo se envió |
| `locked_date` | fecha | Cuándo se tomó |

**Montos**: decimal de precisión fija (`NUMERIC` / `NUMBER(p,s)`), nunca coma flotante, que no
representa exactamente los decimales.
