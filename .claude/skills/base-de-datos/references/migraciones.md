# Migraciones y scripts de cambio

## Herramienta o convención manual: lo decide el proyecto

Hay dos modelos. Si el proyecto ya eligió uno, se sigue; si no eligió, se pregunta, no se
introduce una herramienta por iniciativa propia.

| | Herramienta (Flyway, Liquibase) | Convención manual |
|---|---|---|
| Fuente de verdad | La secuencia de migraciones | Un DDL completo (`schema.sql`) más incrementales en `update/` |
| Aplicar | Desatendido, en orden, con checksums y tabla de control | A mano, quien administra la base, con un registro de lo aplicado |
| Lo que cuesta | Configurarla; el DDL completo pasa a ser derivado | **El doble apunte**: cada cambio se escribe en el DDL completo **y** como incremental, y nada garantiza que sigan describiendo el mismo esquema |

El beneficio de la herramienta —aplicar sin que nadie mire, en orden, sobre ambientes que no se
tocan a mano— necesita un consumidor: despliegues reales que lo cobren. Sin despliegue, la
convención manual es menos churn. **Cuándo revisar la decisión**: cuando exista el primer
despliegue real; el precio de cambiar después será reconciliar los incrementales acumulados con lo
que tenga esa base.

Con herramienta, una migración ya aplicada en algún ambiente no se edita: el checksum deja de
coincidir y la herramienta se niega a seguir. El arreglo va en una migración nueva.

## Nombre de un incremental

`AAAAMMDD_NN_descripcion.sql`: el año delante para que el orden alfabético sea el cronológico, y
`NN` como consecutivo del día (`20260315_01_email_unico.sql`, `20260315_02_...`). La descripción en
minúsculas con guion bajo, y dice el efecto, no el ticket.

## Cabecera

Todo script de cambio abre con un bloque que se lee sin abrir el resto:

```sql
-- =============================================================================
-- <AAAA-MM-DD> · <NN> · <Título: el efecto en una frase>
--
-- Qué hace y por qué, en dos o tres líneas. Si sanea datos antes de una
-- restricción nueva, con qué criterio y a cuántas filas puede afectar.
--
-- Datos: si modifica tablas y si eso reinicia los datos de las bases locales
-- (y qué recargar después).
-- Despliegue: ANTES o DESPUÉS de desplegar la versión de la app que lo usa.
-- Rollback: el script que lo revierte, o "no devuelve los datos de X".
--
--   <comando para ejecutarlo, con <usuario> y <base> como parámetros>
-- =============================================================================
```

El orden respecto al despliegue importa: si la app nueva espera un índice o una columna, el
script va antes; si la app vieja todavía escribe una columna que el script borra, va después.

En los motores con DDL transaccional el cuerpo va dentro de una transacción, así un fallo a medias
no deja la base en un estado intermedio. Oracle no lo tiene: cada DDL confirma solo (ver
`oracle/convenciones.md`).

## Deriva entre el DDL completo y los incrementales

Con convención manual, la base construida desde cero y la base migrada pueden dejar de ser la
misma sin que nadie se entere. La única forma de detectarlo es comparar:

1. Crear dos bases desechables.
2. En la primera, aplicar el DDL completo actual (y la semilla).
3. En la segunda, aplicar el DDL completo de la línea base (desde git) y luego cada incremental en
   orden.
4. Volcar solo la estructura de las dos, sin dueños ni privilegios, y comparar.
5. Borrar las dos bases.

Se corre **después de emitir cada incremental**, que es cuando aparece la deriva. Antes de confiar
en la comprobación, probar que detecta algo: agregar a mano una columna en la base migrada y ver
que la reporta. El comando concreto de cada motor está en `<motor>/validacion.md`.

## Evidencia antes/después

Un cambio que modifica datos o una consulta reescrita se demuestra con evidencia, no con "debería":

| Caso | Qué se captura | Cómo se compara |
|---|---|---|
| Ejecución que modifica datos (script, proceso, procedimiento) | Las filas de cada tabla afectada, antes y después | Por tabla: qué filas salen y cuáles entran; todo lo demás debe quedar igual |
| Consulta existente reescrita | La salida de la versión vieja y la nueva, con los mismos parámetros y orden | Línea a línea; cualquier diferencia es un fallo |

Las capturas se guardan en pares con el mismo nombre salvo `antes`/`despues`
(`<cambio>__antes-<caso>-<tabla>.csv`), para compararlas con un script y no a ojo. Si además se
mide el tiempo, cada medición se identifica por hora, filas y SQL, y la de antes y la de después se
toman en las mismas condiciones.

## Producción

- Los incrementales se aplican en el orden de su nombre y con el orden respecto al despliegue que
  dice su cabecera.
- Con convención manual se lleva un registro de qué incrementales tiene cada ambiente: es lo que
  la tabla de control de una herramienta haría sola.
- Antes de un cambio destructivo, respaldo. Cómo se toma depende del hosting y del motor; si el
  proyecto no lo documenta, preguntarlo antes de entregar el script.
- Los datos de prueba y de demo de las bases locales no van a producción salvo decisión explícita
  y documentada del proyecto.
