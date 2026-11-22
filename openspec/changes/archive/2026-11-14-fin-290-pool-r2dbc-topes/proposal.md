# Proposal

## Why

FIN-290, del epic FIN-13 (Despliegue y operación). Salió del encargo del usuario del 10-11-2026 tras
la revisión de seguridad y rendimiento del back («ejecuta todos excepto el punto 1 de rendimiento y
3 y 4 de seguridad»): es el punto 5 de rendimiento.

`spring.r2dbc.pool` tiene `max-size: 10` y ningún `max-acquire-time`. `GET /api/reports/home` toma
cinco conexiones a la vez, así que dos peticiones simultáneas llenan el pool y las siguientes esperan
sin tope. Tampoco hay `statement_timeout`: una sentencia colgada retiene su conexión hasta que el
cliente se rinde, y mientras tanto agrava la espera de las demás. Con un tope en cada lado, una
petición que no puede atenderse falla pronto con el 500 de siempre, y el log dice por qué.

El change no aplica ninguna decisión de `## Decisiones` del epic: ninguna trata del pool ni de los
tiempos de la base. Lo que el epic deja en `## Fuera de alcance` (mover Cloud Run a la región de Neon,
el rol de Neon, CORS) queda fuera.

## What Changes

- `spring.r2dbc.pool.max-acquire-time` con 5 s por defecto, cambiable con `DB_POOL_MAX_ACQUIRE_TIME`.
- Cada conexión arranca con `statement_timeout`, 30 s por defecto, cambiable con
  `DB_STATEMENT_TIMEOUT`. Va en la misma opción de arranque `options` que hoy lleva el
  `search_path` (`R2dbcSearchPathConfig`), porque Neon ignora los parámetros de arranque sueltos
  (FA-47) y el customizer reemplaza el mapa de opciones completo.
- Una petición que se queda sin conexión en el tope, o cuya sentencia se corta, responde el mismo 500
  `INTERNAL_SERVER_ERROR` de hoy. El log de ese 500 nombra cuál de los dos motivos fue.
- Las claves nuevas quedan en el `application.yaml` de test, en *Configuración local* de
  `docs/arquitectura.md` y en `docs/despliegue.md`; `CloudRunConfigTest` comprueba los dos defaults.
- El alta de un lote de 500 movimientos no se corta con el default: se comprueba a mano contra la base
  local.

## Capabilities

### New Capabilities

Ninguna.

### Modified Capabilities

- `errores`: el 500 por falta de conexión o por sentencia cortada, con el motivo en el log.
- `arranque`: los defaults de Cloud Run de los dos topes y las variables que los cambian.

## Impact

- `src/main/resources/application.yaml` y `src/test/resources/application.yaml`.
- `R2dbcSearchPathConfig` (y su test): la opción `options` lleva también `statement_timeout`.
- `WebExceptionHandler`, rama `default`: el log distingue los dos motivos. La respuesta no cambia.
- `CloudRunConfigTest`, `docs/arquitectura.md`, `docs/database/modelo-datos.md` y `docs/despliegue.md`.
- Sin cambios de API, de esquema ni de `bruno/`.

## Fuera de alcance

- Subir `max-size` o cambiar cómo `GET /api/reports/home` reparte sus consultas: el tope solo acota la
  espera.
- Validar al arrancar que los topes sean positivos: un `0` en `DB_STATEMENT_TIMEOUT` apaga el corte
  (semántica de Postgres) y un negativo lo rechaza Postgres en cada conexión, cosa que el chequeo de
  arranque ya convierte en un arranque fallido.
- Un código de error o un status propios (503, `Retry-After`) para estos dos casos: el criterio pide
  el 500 de hoy.
