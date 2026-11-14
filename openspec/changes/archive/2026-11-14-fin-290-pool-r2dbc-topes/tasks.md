# Tasks

## 1. Los dos topes en la configuración

Sin skills de dominio.

- [x] 1.1 `R2dbcSearchPathConfigTest`: reemplazar `mandaElSearchPathComoOpcionDeArranqueQueNeonRespeta`
  por `mandaElSearchPathYElStatementTimeoutEnLaMismaOpcion`: con `Duration.ofSeconds(30)`, la opción
  `options` vale `Map.of("options", "-c search_path=finance -c statement_timeout=30000")`. Un segundo
  caso con `Duration.ofMillis(1500)` da `statement_timeout=1500` (se escribe en ms enteros). RED por
  compilación: el método todavía no recibe la duración.
- [x] 1.2 `R2dbcSearchPathConfig` (`compartido/infrastructure/config/`): el método `@Bean`
  `searchPathFinance()` pasa a `opcionesDeArranque(@Value("${db.statement-timeout}") Duration
  statementTimeout)` y arma `-c search_path=finance -c statement_timeout=<toMillis()>` en la misma
  entrada `options`. Actualizar el javadoc: la clase fija las opciones de arranque (esquema y tope de
  sentencia), y por qué no sirve la opción `statementTimeout` del driver (`design.md`). La clase
  conserva su nombre. Verifica: 1.1 en verde.
- [x] 1.3 `src/main/resources/application.yaml`: bajo `spring.r2dbc.pool`, `max-acquire-time:
  ${DB_POOL_MAX_ACQUIRE_TIME:5s}` con un comentario (sin tope, una petición espera conexión sin límite;
  cabe la creación de 3 s contra un Neon suspendido); bloque nuevo de primer nivel `db:` con
  `statement-timeout: ${DB_STATEMENT_TIMEOUT:30s}` y su comentario (lo lee `R2dbcSearchPathConfig`; `0`
  apaga el corte). `src/test/resources/application.yaml`: `max-acquire-time: 5s` bajo su
  `spring.r2dbc.pool` y `db.statement-timeout: 30s`. RED antes de la línea de test: cualquier `*IT`
  revienta con `PlaceholderResolutionException` sobre `db.statement-timeout`.
- [x] 1.4 `CloudRunConfigTest`: `losTopesDeLaBaseSon5Y30SegundosSinVariable` (sin las variables,
  `spring.r2dbc.pool.max-acquire-time` es `5s` y `db.statement-timeout` es `30s`) y
  `lasVariablesCambianLosTopesDeLaBase` (con `DB_POOL_MAX_ACQUIRE_TIME=2s` y
  `DB_STATEMENT_TIMEOUT=10s`, `2s` y `10s`), siguiendo el patrón de
  `losTiemposDeGeminiSon30Y15SegundosYLosCambianLasVariables` (`:111`). Cubre la spec `arranque`.
  Verifica: `.\gradlew.bat test --tests "*R2dbcSearchPathConfigTest" --tests "*CloudRunConfigTest"
  --tests "*StatusIT"` en verde (`StatusIT` levanta el contexto con el yaml de test).
- [x] 1.5 Sin reintento de adquisición (`design.md`, *`max-acquire-time` como propiedad de Spring*).
  RED: en `CloudRunConfigTest`, `losTopesDeLaBaseSon5Y30SegundosSinVariable` comprueba además que
  `spring.r2dbc.pool.acquire-retry` vale `0`, y falla porque la clave no existe. GREEN:
  `acquire-retry: 0` bajo `spring.r2dbc.pool` de `src/main/resources/application.yaml`, junto a
  `max-acquire-time`, con un comentario (r2dbc-pool reintenta una vez por defecto y la espera sería el
  doble del tope), y lo mismo en `src/test/resources/application.yaml`. Verifica: el comando de 1.4 en
  verde.

## 2. El log del 500 nombra el motivo

Skills: `java-exceptions`.

- [x] 2.1 `WebExceptionHandlerTest`: clase anidada `TopesDeLaBase` con un `ListAppender<ILoggingEvent>`
  sobre el logger de `WebExceptionHandler` (patrón de `ExchangeRateApiAdapterTest`, `:39` y `:59`).
  Cada caso comprueba 500 `INTERNAL_SERVER_ERROR` sobre `server` con el texto genérico y el mensaje del
  evento `ERROR`:
  - `sinConexionDelPoolSinTransaccion`: `DataAccessResourceFailureException("Failed to obtain R2DBC
    Connection", new R2dbcTimeoutException("Connection acquisition timed out after 5000ms", new
    TimeoutException()))` → el log contiene `sin conexion libre del pool en max-acquire-time`.
  - `sinConexionDelPoolAlAbrirLaTransaccion`: lo mismo envuelto en `CannotCreateTransactionException`
    → mismo motivo.
  - `sentenciaCortada`: `DataAccessResourceFailureException` con causa
    `new R2dbcNonTransientResourceException("canceling statement due to statement timeout", "57014")`
    → el log contiene `sentencia cortada por statement_timeout`.
  - `otroErrorDeLaBaseNoTieneMotivo`: causa `R2dbcNonTransientResourceException` con `sqlState`
    `08006`, y aparte una `R2dbcTimeoutException` sin `TimeoutException` como causa → el log es
    `Excepcion no manejada: …` y no menciona ninguno de los dos motivos.
  - El caso que ya exista para el `default` (una `RuntimeException` cualquiera) sigue verde sin tocarlo.
  RED: los tres primeros fallan porque el log todavía dice `Excepcion no manejada`.
- [x] 2.2 `WebExceptionHandler` (`compartido/infrastructure/adapter/in/web/`), rama `default` de
  `renderErrorResponse` (`:158-162`): un método privado estático `motivoDeLaBase(Throwable)` que
  recorre `getCause()` desde `ex` y devuelve el texto del motivo o `null`, con las dos reglas de
  `design.md` (`R2dbcException` con `getSqlState()` `57014`; `R2dbcTimeoutException` cuya causa es
  `java.util.concurrent.TimeoutException`). Con motivo, `log.error("La base no respondio a tiempo
  ({}): {}", motivo, ex.getMessage(), ex)`; sin motivo, la línea de hoy. La respuesta no cambia. No es
  un `case` nuevo del switch. Verifica: `.\gradlew.bat test --tests "*WebExceptionHandlerTest"
  --tests "*WebExceptionHandlerIT"` en verde.

## 3. Documentación

Sin skills de dominio.

- [x] 3.1 `docs/arquitectura.md`: el párrafo de `R2dbcSearchPathConfig` (`:238-241`) dice que la misma
  opción `options` lleva también `statement_timeout`; el bloque de *Configuración local* (`:268-300`)
  suma, bajo `spring.r2dbc`, `pool.max-acquire-time: 5s` y un bloque `db: statement-timeout: 30s`,
  los dos con «tiene default: solo se pone para cambiarlo». Verifica: lectura del diff.
- [x] 3.2 `docs/database/modelo-datos.md`, *Configuración de la aplicación* (`:1147-1159`): la opción de
  arranque es `options=-c search_path=finance -c statement_timeout=<ms>`, y por qué el tope tampoco va
  como parámetro de arranque del driver (Neon lo descarta, como con `search_path`). Verifica: lectura
  del diff.
- [x] 3.3 `docs/despliegue.md`: sumar `DB_POOL_MAX_ACQUIRE_TIME` y `DB_STATEMENT_TIMEOUT` a la lista de
  *El resto de propiedades* (`:628`), y en *Escalado* (`:755`) un párrafo: el pool espera una conexión
  como mucho 5 s y corta cada sentencia a los 30 s, las dos fallan con el 500 y el log nombra el
  motivo, `0` en `DB_STATEMENT_TIMEOUT` apaga el corte y un negativo impide arrancar, y un negativo en
  `DB_POOL_MAX_ACQUIRE_TIME` deja la espera sin tope. Verifica: lectura del diff.
- [x] 3.4 `acquire-retry: 0` en los docs que 3.1 y 3.3 tocaron: en *Configuración local* de
  `docs/arquitectura.md`, junto a `pool.max-acquire-time`, y en el párrafo de *Escalado* de
  `docs/despliegue.md`, una frase: el pool no reintenta la adquisición, así que el tope es la espera
  entera. Verifica: lectura del diff.
- [x] 3.5 Hallazgos de `code-review`, en el mismo párrafo de *Escalado* de `docs/despliegue.md`: los dos
  valores llevan unidad (`5s`, `30s`), porque un número solo se lee como milisegundos (`30` corta a los
  30 ms); y `SPRING_R2DBC_POOL_ACQUIRE_RETRY=1` en el servicio devuelve el reintento sin redesplegar,
  si un Neon que tarda más de 3 s en despertar empieza a dar 500 en la primera petición. Verifica:
  lectura del diff.

## 4. Verificación

- [x] 4.1 `.\gradlew.bat build` en verde, con el conteo de tests y la cobertura.
- [x] 4.2 `pwsh -NoProfile -File .claude/scripts/verificar-bruno.ps1 -RecargarDatos` en verde: toda la
  colección pasa con las conexiones nuevas, así que el `search_path` sigue en `finance` (escenario *El
  esquema sigue siendo finance*). Anotar los conteos.
- [x] 4.3 Verificación manual con el `probador`, después de 4.1 y 4.2 en verde. App de la rama en el
  8081 con `servidores.ps1 -Levantar` y `-Detener` al terminar cada arranque. Usuario `dev@`, nunca
  `prueba@`. Cubre los escenarios de `errores` que la suite solo prueba con excepciones armadas.
  - a. Arranque con `LOGGING_LEVEL_IO_R2DBC_POSTGRESQL_CLIENT=DEBUG`: cada conexión inicial recibe
    `ParameterStatus{name='search_path', value='finance'}` (el `StartupMessage` no imprime `options`,
    y `statement_timeout` no se reporta: lo prueba c).
  - b. Con la misma app, `POST /api/transactions` con un lote de 500 ingresos de monto 1 en una cuenta
    COP de `dev@`, con descripción `FIN-290 lote <i>`: 201 con los 500, sin corte. Anotar el tiempo de
    respuesta (escenario *El alta del lote más grande cabe en el tope*).
  - c. Arranque con `DB_STATEMENT_TIMEOUT=2s`. En segundo plano, `psql -U postgres -d financeapp -c
    "BEGIN; SELECT 1 FROM finance.accounts WHERE id = '<cuenta de dev@>' FOR UPDATE; SELECT
    pg_sleep(15); ROLLBACK;"`. Dentro de esa ventana, `PATCH /api/accounts/<esa cuenta>` con el mismo
    `name` que ya tiene: 500 `INTERNAL_SERVER_ERROR` sobre `server` a los ~2 s, y el log de la app
    trae `La base no respondio a tiempo (sentencia cortada por statement_timeout)`.
  - d. Arranque con `SPRING_R2DBC_POOL_MAX_SIZE=1`, `SPRING_R2DBC_POOL_INITIAL_SIZE=1` (el perfil local
    abre más de una al arrancar y el pool no admite `initial-size` mayor que `max-size`),
    `DB_POOL_MAX_ACQUIRE_TIME=1s` y `DB_STATEMENT_TIMEOUT=20s`. El mismo bloqueo en segundo plano;
    dentro de la ventana, el mismo `PATCH`
    (queda esperando con la única conexión) y, un segundo después, `GET /api/accounts`: el `GET` recibe
    500 `INTERNAL_SERVER_ERROR` sobre `server` a ~1 s y el log trae `La base no respondio a tiempo (sin
    conexion libre del pool en max-acquire-time)`. Al soltarse el bloqueo, el `PATCH` responde 200.
  - d2. Arranque con `SPRING_R2DBC_POOL_MAX_SIZE=1`, `SPRING_R2DBC_POOL_INITIAL_SIZE=1`,
    `DB_POOL_MAX_ACQUIRE_TIME=10s` y `DB_STATEMENT_TIMEOUT=20s`, y el bloqueo con `pg_sleep(8)`. El
    mismo `PATCH` y, un segundo después, `GET /api/accounts`: el `GET` espera hasta que el `PATCH`
    suelta la conexión y responde 200 en ~5-7 s
    (escenario *La conexión llega antes del tope*).
  - e. Borrar en `psql` los movimientos de `dev@` con `description LIKE 'FIN-290%'` y correr
    `docs/database/check-saldos.sql`: sin filas.
