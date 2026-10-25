---
name: base-de-datos
description: >
  Use when designing or changing a relational database schema, or writing the SQL that ships
  with that change: creating or altering tables, columns, indexes, constraints, sequences,
  triggers, views, functions, procedures or packages; writing a migration or update script with
  its rollback and validation; reviewing a DDL change; naming database objects; or querying a
  database through a read-only MCP server. Loads engine-specific references (PostgreSQL, Oracle)
  when they are installed. Skip for NoSQL stores (MongoDB, Redis, etc.) and for application code
  that only consumes an existing schema without changing it.
---

# Base de datos — diseño y cambios de esquema

Objetivo: que todo cambio de esquema salga con nombres consistentes, su rollback y su validación,
al alcance pedido y sin adivinar reglas de negocio. Los ejemplos usan dominios neutros (usuario,
cuenta, pedido) y los parámetros van entre ángulos (`<ESQUEMA>`, `<ROL_LECTURA>`).

## Primero, lo que el proyecto ya decidió

Si el proyecto documenta sus convenciones de base de datos (`AGENTS.md`, un modelo de datos en
`docs/`, una carpeta de migraciones con su propio formato), **esas mandan**: esta skill cubre solo
lo que no digan. Antes del primer cambio de la sesión, leer ese documento y dos o tres scripts de
cambio ya escritos, y conformarse a ellos: la consistencia con lo que existe vale más que la
convención "ideal" de aquí.

Si hay diccionario de datos o documentación del modelo, se consulta antes que la base: es más
barato, no carga el servidor y suele explicar el porqué. A la base se va por lo que la
documentación no tiene: código fuente de objetos, volumen real, inventario exacto.

## Detectar el motor

Señales, en este orden: el driver o la URL de conexión (`jdbc:oracle:thin`, `r2dbc:postgresql`),
las dependencias del build, la sintaxis de los scripts existentes (`VARCHAR2` y `/` tras un bloque
PL/SQL; `TIMESTAMPTZ` y `$$`) y el `docker-compose`, si existe.

Con el motor identificado, leer `references/<motor>/` (`postgres/`, `oracle/`). **Si esa carpeta
no existe** (motor sin variante instalada, p. ej. MySQL o SQL Server), decirlo al usuario y
trabajar solo con lo común. No trasladar reglas de otro motor por analogía: los límites de
nombres, el DDL transaccional y los tipos cambian de un motor a otro.

## Archivos de referencia

Léelos cuando el paso lo pida, no de entrada:

- `references/naming.md` — patrones de nombre por objeto, tipos de tabla, columnas estándar,
  longitud. Paso 2.
- `references/revision-ddl.md` — lista de revisión de un DDL, propio o ajeno. Paso 3.
- `references/migraciones.md` — herramienta o convención manual, cabecera de un script de cambio,
  deriva entre el DDL completo y los incrementales, evidencia antes/después.
- `references/mcp-solo-lectura.md` — cómo se arma y cómo se usa un MCP que consulta la base sin
  poder escribirla.
- Por motor, en `references/<motor>/`: `convenciones.md`, `plantillas.md`, `validacion.md` y uno
  propio del motor (`postgres/r2dbc.md`, `oracle/mcp.md`).

## El flujo

### 1. Requisitos

Antes de escribir SQL, reunir: quién consume el objeto (la aplicación, una integración, un
reporte), el esquema destino, las tablas relacionadas, el tipo de objeto, las columnas con su tipo
y, si hay trigger, función o procedimiento, qué hace exactamente.

**Si falta un dato crítico (esquema, tipo de objeto, columnas clave, la regla de negocio),
preguntar; no adivinar lógica de negocio.** Un DDL con la regla equivocada pasa la validación
técnica y falla después, con datos.

**Alcance: entregar lo pedido; si falta un objeto previsible, señalarlo, no crearlo.** Se generan
los objetos solicitados, no un módulo alrededor. Un índice para la FK, un job de limpieza o una
tabla de historial que "vendrían bien" van al resumen como sugerencia: todo objeto no pedido es
algo que otro tiene que revisar, desplegar y revertir.

### 2. Nombres

Con `references/naming.md` y `convenciones.md` del motor. Contar la longitud de cada nombre antes
de usarlo: el límite lo pone el motor y la compatibilidad que el proyecto necesite.

### 3. DDL

Con `plantillas.md` del motor. Todo script abre con una cabecera que dice qué hace, por qué, qué
datos modifica, si va antes o después del despliegue de la aplicación y cómo se ejecuta (formato
en `references/migraciones.md`). Revisarlo con `references/revision-ddl.md` antes de mostrarlo.

### 4. Rollback

Siempre junto al DDL, nunca "después". Elimina en orden inverso de dependencias: lo que depende
de un objeto cae antes que el objeto. Si el cambio transforma o borra datos, el rollback de
estructura no los devuelve: decirlo en su cabecera y proponer el respaldo previo.

### 5. Validación

Con `validacion.md` del motor: existencia y estado de cada objeto, estructura, constraints,
índices, comentarios y, para tablas, una inserción de prueba con datos ficticios que se limpia al
final. Si el cambio modifica datos, evidencia antes/después (`references/migraciones.md`).

### 6. Resumen de entrega

Del tamaño que la entrega necesita, sin repetir los scripts ya mostrados:

- tabla de archivos con la ruta según la convención del proyecto;
- orden de ejecución;
- objetos previsibles que no se crearon (del paso 1);
- riesgos: datos que cambian, bloqueos sobre tablas grandes, orden respecto al despliegue.

## Seguridad

- **SQL dinámico solo con bind variables.** Nunca concatenar un valor en el texto de la sentencia:
  es inyección (OWASP A03) aunque hoy el valor venga de un lugar confiable.
- **Identificadores dinámicos saneados.** Un nombre de tabla o columna no puede ir como bind; si
  tiene que ser dinámico, validarlo contra una lista permitida o con la función del motor
  (`DBMS_ASSERT` en Oracle, `format('%I')` o `quote_ident` en PostgreSQL) antes de concatenarlo.
- **Mínimo privilegio.** Grants solo a los roles que consumen el objeto y solo los privilegios que
  usan; nunca `GRANT ALL`. El código que corre con los privilegios de su dueño (`AUTHID DEFINER`,
  `SECURITY DEFINER`) y recibe entrada externa se revisa con más cuidado: un abuso hereda todo lo
  que el dueño puede hacer.
- **Sin secretos en scripts.** Usuario, clave y host van como `<usuario>` o se toman del entorno;
  un script versionado no lleva credenciales.
- **La cuenta con la que un agente consulta es de solo lectura** (`references/mcp-solo-lectura.md`).

## Señales de alarma

| Señal | Por qué importa |
|---|---|
| Crear objetos que nadie pidió "para completar" | Amplía lo que hay que revisar, desplegar y revertir |
| Suponer la regla de un trigger o procedimiento | Pasa la validación técnica y falla con datos |
| DDL sin rollback | Un despliegue fallido queda sin camino de vuelta |
| Nombre sin contar caracteres | El motor lo rechaza o, en PostgreSQL, lo trunca sin error |
| Valor concatenado en SQL dinámico | Inyección |
| Constraint nuevo sobre datos existentes sin sanearlos antes | El script falla a medias en el ambiente con datos reales |
| Consulta nueva sobre una tabla grande sin nombrar el índice | Puede recorrer la tabla entera; se descubre en producción |
| Reintentar una conexión que falló por credenciales | Cada intento suma al límite de logins fallidos y bloquea la cuenta |
