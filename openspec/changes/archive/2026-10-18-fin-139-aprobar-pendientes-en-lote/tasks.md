# Tasks

Paquetes, bajo `src/main/java/com/oscargabriel/financeapp/core/` y su espejo en `src/test/java`:
`usecase` = `application/usecase/`, `web` = `infrastructure/adapter/in/web/`, `dto` = `web/dto/`,
`persistence` = `infrastructure/adapter/out/persistence/`.

## 1. Bruno, fallando

Skills: `bruno-cli`.

- [x] 1.1 Carpeta nueva `bruno/pending-approve-batch/` con `folder.yml` (`seq: 23`, bearer
  `{{tokenAprobarA}}`, `docs` con el recorrido). Copia el arranque de `bruno/pending-batch/`
  (`registro-a/b`, `login-a/b`, `afiliar-a-b`, `aceptar-a-b`, `cuenta-a/b`, `categorias-a/b`,
  `gasto-usd-a`) con usuarios `aprobar-a-` y `-b-<timestamp>@bruno.local` para repetirse sin recargar.
  Necesita `TASAS_PROVEEDOR=stub`: los pendientes propios salen de gastos e ingresos en USD sobre
  cuentas en COP. Escenario: una cuenta de ahorros de A con saldo conocido y, sobre ella, en este orden
  dentro de un lote, un ingreso pendiente, un gasto que solo cabe gracias a ese ingreso, y un gasto que
  ya no cabe; un pendiente sobre una segunda cuenta que se desactiva; un gasto con una categoría que
  se borra; la parte de un gasto que B comparte con A; un pendiente de B; un confirmado de A; un UUID
  inexistente. Requests del lote: `aprobar-lote.yml` (200; asserts de `approved` y `failed` en orden,
  con el `id` y `code`/`field` de cada fallido: `INSUFFICIENT_FUNDS`/`amount`,
  `INVALID_STATE`/`accountId` dos veces —desactivada y compartido—, `INVALID_STATE`/`categoryId`,
  `NOT_FOUND`/`id` para el de B y el inexistente, `INVALID_STATE`/`status` para el confirmado),
  `pendientes-tras-lote.yml` (siguen los fallidos, no los aprobados), `saldo-tras-lote.yml` (el saldo
  de la cuenta de ahorros), `pendiente-b-sigue.yml`, `aprobar-repetir.yml` (200, `approved` vacío y
  `INVALID_STATE`/`status` en los ya aprobados), y los del cuerpo y la autenticación como en
  `pending-batch/`: `lote-sin-ids`, `lote-vacio`, `lote-101`, `lote-repetido`, `lote-mal-formado`,
  `lote-nulo`, `lote-no-json` (400 con su `field`), `lote-sin-credencial` y `lote-con-basic` (401).
  Verifica: `bru run pending-approve-batch -r --env local` contra la app de la rama falla en `aprobar-lote`
  y en los de cuerpo: hoy la ruta cae en `/{id}/approve` y responde 400 en `id`.

## 2. Validación en orden

Skills: ninguna de dominio (no cambia la forma de ningún bean ni de los errores).

- [x] 2.1 `usecase/SaldoNoNegativo.java`: método nuevo que no lanza, `List<ErrorDetail>
  faltantes(Map<UUID, BigDecimal> acumulado, Map<UUID, BigDecimal> efecto, String campo)`: un error
  `INSUFFICIENT_FUNDS` por cada cuenta en la que `efecto` resta, que no es `CREDIT`, y en la que
  `currentBalance + acumulado + efecto` queda negativo, con ese saldo en el mensaje. `exigir(cambio,
  campo)` pasa a lanzar con `faltantes(Map.of(), cambio, campo)`. Verifica:
  `SaldoNoNegativoTest`, nested nuevo `Faltantes` (con acumulado que la hace caer, acumulado que la
  salva, cuenta de crédito, cuenta ya en negativo que recibe, cuenta borrada), y `Exigir` sigue verde.
- [x] 2.2 `usecase/AprobacionDePendientes.java`: método nuevo `Map<UUID, List<ErrorDetail>>
  enOrden(List<Transaction> pendientes)` (`LinkedHashMap`, solo los que fallan): recorre en orden,
  primero `deEstado(t, "")`; sin errores de estado, `faltantes` sobre `efecto(confirmado(t), ahora)`
  con un acumulado propio; lo que pasa suma su efecto al acumulado. Javadoc con FIN-139 y el orden de la
  petición. Verifica: `AprobacionDePendientesTest`, casos nuevos con los cuatro escenarios de *El
  saldo del lote se acumula en el orden de la petición*, un compartido (`accountId`), cuenta
  desactivada, categoría borrada, y que un error de estado no consume saldo.

## 3. Persistencia y caso de uso

Skills: `java-architect`.

- [x] 3.1 `domain/model/PendingBatchApproval.java` y `domain/model/FailedApproval.java`, records
  (`List<Transaction> approved, List<FailedApproval> failed`; `UUID id, List<ErrorDetail> errors`).
- [x] 3.2 `domain/port/out/TransactionRepositoryPort.java`: `Flux<UUID> confirmPendingIn(List<UUID>
  ids, UUID userId)`, javadoc: los que pasaron a `CONFIRMED`; los que no vuelven ya no eran pendientes.
  `persistence/TransactionR2dbcAdapter.java`: constante `CONFIRMAR_PENDIENTES` (el `UPDATE` de
  `CONFIRMAR_VARIOS` con `RETURNING id`) y el método, con `bind("ids", ids.toArray(UUID[]::new))` y
  `.map(row -> row.get("id", UUID.class)).all()`. Sin transacción explícita. Lo verifican `aprobar-lote`
  y `saldo-tras-lote` de Bruno: la suite no tiene base.
- [x] 3.3 `domain/port/in/TransactionPort.java`: `Mono<PendingBatchApproval> approveBatch(UUID userId,
  List<UUID> ids)`. `usecase/TransactionUseCase.java`, `approveBatch`: `findByIdsAndUser` →
  `collectMap`; por cada id en orden, ausente → `NOT_FOUND` en `id` («El movimiento no existe»),
  confirmado → `INVALID_STATE` en `status` («El movimiento ya esta confirmado»); los pendientes van a
  `AprobacionDePendientes.de(...)` y `enOrden`; los aprobables, si hay, a `confirmPendingIn`; el que no
  vuelve → `NOT_FOUND` en `id`. Arma `PendingBatchApproval` con los dos en el orden de `ids`, los
  aprobados como `AprobacionDePendientes.confirmado(t)`. Reusar `noEncontrado()`/`movimientoYaConfirmado()`
  sacando su `ErrorDetail` a métodos estáticos si hace falta, sin cambiar los mensajes. Verifica:
  `TransactionUseCaseTest`, nested nuevo `AprobarLote`: todos aprobables; compartido, ajeno,
  inexistente y confirmado juntos con un aprobable; ninguno aprobable (sin llamar a
  `confirmPendingIn`); `confirmPendingIn` devuelve menos ids (el que falta sale con `NOT_FOUND`/`id`);
  orden de las dos listas igual al de `ids`.

## 4. Endpoint

Skills: `java-architect`.

- [x] 4.1 `git mv` de `dto/RejectPendingBatchRequest.java` a `dto/PendingBatchRequest.java` y de su test
  a `dto/PendingBatchRequestTest.java`; renombrar la clase y su uso en `rejectBatch`, javadoc con los
  dos endpoints. Verifica: `PendingBatchRequestTest` y los tests de `rejectBatch` de
  `TransactionControllerTest` siguen verdes.
- [x] 4.2 `dto/ApprovePendingBatchResponse.java` (`List<TransactionResponse> approved,
  List<FailedApprovalResponse> failed`) y `dto/FailedApprovalResponse.java` (`String id,
  List<ErrorDetail> errors`). `web/TransactionController.java`: `@PostMapping("/pending/approve")`
  `approveBatch(@AuthenticationPrincipal Jwt, @Valid @RequestBody PendingBatchRequest)` →
  `Mono.defer(movimientos.approveBatch(...))`, aprobados por `responder(jwt, Flux.fromIterable(...))`,
  200. Javadoc: no es todo o nada, y no choca con `/{id}/approve`. Verifica: `TransactionControllerTest`,
  casos nuevos (200 con la forma de `approved` y `failed`, 400 de cuerpo en `ids` y `ids[i]`,
  `JSON_PARSING_ERROR` en `body`, sin llamar al puerto en los 400); `TransactionsIT`, la ruta
  `POST, /api/transactions/pending/approve` en los dos `@CsvSource` de 401.

## 5. Contrato y colección personal

- [x] 5.1 `docs/api/transacciones.md`, sección *Movimientos pendientes*: «los seis endpoints» pasa a
  siete, y un bloque `POST /api/transactions/pending/approve` después del rechazo en lote con el cuerpo,
  la forma de la respuesta con un ejemplo, el orden del saldo, la carrera, y la tabla de errores del
  cuerpo (400, 401) y la de errores por id dentro de `failed`. `docs/api/contrato-api.md`: fila nueva
  junto a la de `pending/reject`. `docs/api/generalidades.md`: quitar la viñeta «Aprobar en una sola
  petición…» (línea ~210); en la tabla de `INSUFFICIENT_FUNDS` (línea ~188) y en la fila de
  `INVALID_STATE` (línea ~162), mencionar que en la aprobación en lote salen dentro de `failed`, no
  como respuesta de error. Verifica: `grep -n "pending/approve" docs/api/*.md` en los tres.
- [x] 5.2 `bruno-personal/movimientos/aprobar-en-lote.yml`, copia de `rechazar-en-lote.yml` con la
  ruta `/transactions/pending/approve`, mismo cuerpo y autenticación. No se ejecuta (apunta a Neon).
  Verifica: comparar ruta, cuerpo y auth con `bruno/pending-approve-batch/aprobar-lote.yml`.

## 6. Verificación

- [x] 6.1 `.\gradlew.bat build`: tests, 0 fallidos, y cobertura de línea y rama sobre el umbral, con los
  conteos reales.
- [x] 6.2 `pwsh -NoProfile -File .claude/scripts/verificar-bruno.ps1 -RecargarDatos`: requests,
  assertions, 0 fallidos, ninguno omitido y saldos cuadrados, con los conteos reales.
