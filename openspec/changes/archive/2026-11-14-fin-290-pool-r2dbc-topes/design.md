# Design

## Context

Ver `proposal.md` (*Why*). Lo que condiciona el cómo, comprobado en las fuentes de las versiones del
proyecto (Spring Boot 4.1.1, r2dbc-pool 1.0.2, r2dbc-postgresql 1.1.2):

- `spring.r2dbc.pool.max-acquire-time` existe en Boot 4.1. Cuando vence, r2dbc-pool emite
  `R2dbcTimeoutException("Connection acquisition timed out after <n>ms")` con causa
  `java.util.concurrent.TimeoutException` (`ConnectionPool`, línea 163). El tope se aplica a cada
  intento, y después el pool reintenta `acquireRetry` veces, 1 por defecto: la espera real es
  `(1 + acquire-retry) × max-acquire-time`. Lo mostró la verificación manual, con un corte a ~2 s
  cuando el tope era 1 s.
- El driver tiene su propia opción `statementTimeout`, pero la manda como **parámetro de arranque**
  `statement_timeout` (`PostgresqlConnectionConfiguration`, línea 162), igual que `?schema=` mandaba
  `search_path`: justo lo que Neon descarta (FA-47, `docs/database/modelo-datos.md`).
- Postgres corta la sentencia con SQLSTATE `57014` (`query_canceled`). El driver no tiene un tipo para
  la clase `57` y la entrega como `PostgresqlNonTransientResourceException` con ese `sqlState`.
- Spring envuelve las dos según el camino: `DataAccessResourceFailureException("Failed to obtain R2DBC
  Connection")` sin transacción, `CannotCreateTransactionException` con `TransactionalOperator`, o la
  traducción de `DatabaseClient`. La excepción R2DBC original queda siempre en la cadena de causas.
- La primera consulta de una petición Bearer es la de la sesión, dentro del decoder de `JwtConfig`. Un
  error de la base ahí no es `BadJwtException`, así que no se vuelve 401: llega a `WebExceptionHandler`
  y sale por el `default` como 500. El tope responde el mismo 500 en el decoder y en el caso de uso.

## Goals / Non-Goals

**Goals:** los dos topes con default y variable, el `search_path` intacto, el 500 de hoy y un log que
nombra el motivo.

**Non-Goals:** cambiar la respuesta, el status o el código de error; tocar `PostgresHealthCheckAdapter`,
`DatabaseStartupCheck` o `startup.db-check.*`.

## Decisions

### `statement_timeout` dentro de `options`, junto al `search_path`

`R2dbcSearchPathConfig` manda `options` = `-c search_path=finance -c statement_timeout=<ms>`. El
valor llega como `Duration` desde `db.statement-timeout` (`${DB_STATEMENT_TIMEOUT:30s}`) con `@Value`
en el parámetro del método `@Bean`, y se escribe en milisegundos enteros, que Postgres lee como ms.
El método pasa de `searchPathFinance` a `opcionesDeArranque`: ya no fija solo el esquema. La clase
conserva el nombre, que citan `AGENTS.md` y los docs.

Descartado:
- La opción `statementTimeout` del driver: Neon la descarta como descarta `search_path` (ver
  *Context*). Además el customizer reemplaza el mapa, así que habría que conocer el orden en que el
  driver mezcla las dos.
- `ALTER ROLE ... SET statement_timeout`: se repite a mano en cada entorno y no queda versionado, el
  mismo motivo por el que FA-47 descartó hacerlo con el `search_path`.
- `SET statement_timeout` tras abrir cada conexión (`postAllocate` del pool): una ida y vuelta más por
  conexión y un lugar más que mantener, con el mismo efecto.

### `max-acquire-time` como propiedad de Spring

`spring.r2dbc.pool.max-acquire-time: ${DB_POOL_MAX_ACQUIRE_TIME:5s}` y `acquire-retry: 0`, fija y
sin variable, para que el tope sea la espera entera (ver *Context*). No hace falta código. Con
`max-create-connection-time: 3s`, una conexión nueva contra un Neon suspendido cabe en el tope: Neon
tarda en despertar, no falla, así que sin el reintento la petición se sigue atendiendo.

Descartado:
- Dejar el reintento y documentar el doble: el tope publicado no sería la espera real.
- Reintento con la mitad del tope (2,5 s): un intento puede quedarse corto si Neon tarda ~3 s en
  despertar.

### El motivo se deduce de la cadena de causas en la rama `default`

`WebExceptionHandler` no gana un `case`: la respuesta es la misma y el tipo que llega varía según el
camino (ver *Context*). En la rama `default`, un método privado recorre la cadena de causas y
devuelve el motivo:

- un `io.r2dbc.spi.R2dbcException` con `sqlState` `57014` → la sentencia se cortó por
  `statement_timeout`;
- un `io.r2dbc.spi.R2dbcTimeoutException` cuya causa es `java.util.concurrent.TimeoutException` → el
  pool no dio conexión dentro de `max-acquire-time`;
- nada de eso → sin motivo, y el log queda como hoy.

Con motivo, la línea es `log.error("La base no respondio a tiempo ({}): {}", motivo, ex.getMessage(),
ex)`; sin motivo, la de hoy, `Excepcion no manejada: …`. Los textos del motivo son fijos y en
español, sin tildes como el resto de los logs del handler: `sin conexion libre del pool en
max-acquire-time` y `sentencia cortada por statement_timeout`.

Descartado:
- Un `case` por tipo de Spring (`DataAccessResourceFailureException`, `QueryTimeoutException`…):
  esos tipos los usa también cualquier otro fallo de la base, y el motivo solo se sabe mirando la
  causa.
- Distinguir por el texto del mensaje: depende de la redacción de r2dbc-pool y de Postgres.
- Un `ErrorCodes` nuevo o un 503: el criterio pide el 500 de hoy (*Fuera de alcance* de `proposal.md`).

### Sin validación propia de los valores

Un `DB_STATEMENT_TIMEOUT=0` apaga el corte, que es lo que Postgres hace con `0`. Un negativo lo
rechaza Postgres al abrir cada conexión, y `DatabaseStartupCheck` vuelve eso un arranque fallido. Un
`DB_POOL_MAX_ACQUIRE_TIME` negativo lo interpreta r2dbc-pool como sin tope. Se documenta en
`docs/despliegue.md` en vez de validarlo.

### Transiciones de estado

No aplica: el change no agrega ni cambia ninguna transición. Lo único que toca el alta en lote es el
tope de 30 s, que su sentencia única (FIN-288) no se acerca a pasar; lo comprueba la verificación
manual.

## Risks / Trade-offs

- [Un reporte legítimo pasa de 30 s] → hoy ninguna consulta se acerca; si pasa, se sube
  `DB_STATEMENT_TIMEOUT` en el servicio sin desplegar.
- [Una ráfaga corta de peticiones a `reports/home` recibe 500 en vez de esperar] → es el objetivo:
  fallar a los 5 s y no retener la petición sin límite.
- [Sin `acquire-retry`, un fallo pasajero al crear la conexión llega como 500 en vez de reintentarse]
  → el cliente reintenta la petición; el reintento del pool duplicaba el tope publicado.
- [El `57014` también lo produce un `pg_cancel_backend` manual] → el log diría `statement_timeout`;
  la cancelación manual es una operación del usuario sobre la base y sabe que la hizo.
- [`DatabaseStartupCheck` y `/status` usan el mismo pool y heredan los topes] → los dos tienen su
  propio timeout, más corto (`startup.db-check.timeout` 3 s, `status.check-timeout` 2 s), así que no
  cambian.

## Migration Plan

Sin migración: el despliegue solo cambia la imagen y los defaults viven en `application.yaml`. Para
revertir un tope sin redesplegar se pone su variable en el servicio.
