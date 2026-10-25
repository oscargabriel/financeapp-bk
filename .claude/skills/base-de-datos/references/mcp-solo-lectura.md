# MCP de solo lectura sobre una base de datos

Patrón para un servidor MCP que deja a un agente consultar una base sin poder modificarla, y
reglas para usarlo. Lo propio de cada motor (cuentas, códigos de error, vistas del catálogo) está
en `<motor>/mcp.md` cuando existe.

"Solo lectura" se refiere a la **base**. El servidor puede escribir resultados en disco, y eso
tiene sus propias reglas (abajo).

## Capas de protección

En orden de importancia. **La primera es la protección real**; las demás son defensa en
profundidad y ninguna la reemplaza.

1. **Cuenta de base de datos de solo lectura.** Solo `SELECT` sobre los objetos que hacen falta;
   sin `EXECUTE` sobre código del esquema, sin DDL, sin ser dueña de nada. Si la cuenta no puede
   escribir, ningún error del servidor la hace escribir.
2. **Conexión en modo solo lectura** (`Connection.setReadOnly(true)` en cada conexión del pool, o
   el equivalente del driver). No cubre el código que abre su propia transacción (en Oracle,
   `PRAGMA AUTONOMOUS_TRANSACTION`): por eso la capa 1 no es opcional.
3. **Validación del texto SQL** en la herramienta que acepta SQL libre:
   - una sola sentencia, que empieza por `SELECT` o `WITH`, sin `;` intermedios;
   - sin paquetes del sistema que tengan efectos ni enlaces a otras bases;
   - **allowlist de funciones**: todo identificador seguido de `(` que no sea una función
     incorporada del motor se rechaza. Una función del esquema puede escribir tablas directa o
     indirectamente, y una lista de prohibidas nunca está completa.
4. **SQL interno con binds.** Las herramientas que no aceptan SQL libre (listar esquemas,
   describir una tabla, bajar el código de un objeto) arman su consulta con bind variables sobre
   el catálogo; el nombre que pide el agente nunca se concatena.
5. **Límite de filas y timeout** por consulta, configurables, con un tope absoluto que la
   petición no puede superar.

## Escritura en disco

Si el servidor guarda resultados (CSV de una consulta, código de objetos):

- escribe solo bajo una raíz configurada y dentro de una carpeta por análisis o tarea, cuyo nombre
  es obligatorio en toda herramienta que escriba: así no se mezclan dos trabajos;
- valida el nombre de la carpeta, el del archivo y que la ruta final no escape de la raíz;
- **nunca borra**; limpiar es decisión de la persona.

## Auditoría

Una línea por llamada: herramienta, duración en ms, filas, resultado (`OK`, `ERROR`, `RECHAZO`) y
el SQL. Sirve para revisar qué consultó el agente y es la fuente de las mediciones de tiempo: para
saber cuánto tardó una consulta, se lee ese log, no se estima.

## Conexión

- La conexión (URL, usuario, clave) vive en **un solo lugar** fuera del control de versiones (un
  archivo ignorado por git o un gestor de secretos), y lo leen igual el servidor y las demás
  herramientas que se conecten. Así no pueden quedar apuntando a bases distintas.
- Los parámetros que no deciden a qué base se conecta (tamaño del pool, timeouts, filas por
  defecto) sí pueden sobrescribirse por variable de entorno o propiedad del sistema.
- Cambiar de ambiente es editar ese lugar y reiniciar el cliente MCP.

## Guard de conexión: un solo intento fallido

Las bases suelen bloquear la cuenta tras N logins fallidos. Un servidor que reintenta con datos
malos la bloquea solo. El guard:

- Al arrancar, intenta conectar **una vez**. Si falla, no crea el pool y arranca degradado: cada
  herramienta responde `Conexión no disponible: <código> — revise <dato> en <dónde>`.
- Durante la sesión, solo un error de **autenticación** corta; uno de red no.
- Un error de autenticación deja una marca con el código, la fecha y una huella (hash) de URL,
  usuario y clave; **la clave no se guarda**. Mientras esos datos no cambien, ni un reinicio
  vuelve a intentar (`Conexión no intentada`). Al corregir cualquiera de los tres se intenta de
  nuevo y, si conecta, la marca se borra. Si un DBA desbloqueó la cuenta sin cambiar la clave, la
  marca se borra a mano.

## Reglas para el agente que lo usa

- **Documentación antes que base**: diccionario de datos o modelo documentado primero; a la base
  por lo que no está ahí.
- Si una herramienta responde `Conexión no disponible` o `Conexión no intentada`, **mostrarle el
  mensaje al usuario y parar**: no reintentar ni borrar la marca sin que lo pida.
- Barridos mecánicos sobre fuentes grandes con una herramienta de búsqueda o un script, no
  trayendo el código completo al contexto.
- Consultas sobre tablas grandes: nombrar el índice y medir (`revision-ddl.md`, *Consultas y
  rendimiento*).
- Si el proyecto mantiene copias del código de la base fuera de ella (p. ej. el de producción
  cuando se consulta otro ambiente), saber cuál manda y reportar las divergencias, no elegir una
  en silencio.
