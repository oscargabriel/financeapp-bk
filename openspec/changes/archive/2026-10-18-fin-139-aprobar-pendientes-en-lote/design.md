# Design

## Context

Aprobar uno (`TransactionUseCase.approve` → `comoEsta`) valida con `AprobacionDePendientes.exigir`
—estado de cuentas y categoría, después el saldo con `SaldoNoNegativo.exigir`— y confirma con
`repositorio.confirm`, un `UPDATE ... AND status = 'PENDING'`; si no afecta la fila, 404 en `id`. La
confirmación de grupo usa `exigirGrupo` y `SaldoNoNegativo.exigirLote`, que validan el efecto neto del
grupo y lanzan un 409 con todo, y `confirmAll`, que deshace si confirma menos filas de las pedidas. El
rechazo en lote lee los ids con `findByIdsAndUser` y valida el cuerpo con `RejectPendingBatchRequest`.

Todo eso lanza `BadRequestException` al primer conjunto de errores. Aquí cada pendiente necesita su
propio resultado, así que la validación tiene que devolver errores en vez de lanzarlos.

## Goals / Non-Goals

**Goals:**
- Reusar las mismas reglas y mensajes de aprobar uno: el `field` de cada error del lote es el del
  individual, y una regla nueva de aprobación se cambia en un solo lugar.

**Non-Goals:**
- Tocar `approve`, `approveGroup` o `rejectBatch`, salvo el refactor que deja a `exigir` devolviendo
  errores por debajo.

## Decisions

### 1. Errores por id dentro de un 200, no un 4xx

La respuesta es 200 con `approved` y `failed` aunque falle todo. Los errores de cada id van con el
formato `{code, description, field}` de siempre, pero dentro del cuerpo del 200, no en `errors`. El
`field` es el del movimiento (`accountId`, `amount`, `id`), sin `ids[i].` delante: el id ya está al
lado, y el front marca la fila por id, no por posición.

Descartado: un 207 o un 409 cuando algo falla. El epic dice que el lote no es todo o nada; un 4xx con
aprobados adentro le diría al cliente que nada pasó.

Un id ajeno, inexistente o confirmado va también a `failed` (decisión del usuario, 18-10-2026) en vez
de invalidar la petición como en el rechazo en lote: la lista del front puede estar vieja, y eso no
debería impedir aprobar el resto.

### 2. El saldo en el orden de la petición

`AprobacionDePendientes` gana un método que recorre los pendientes en el orden de `ids` y devuelve, por
cada uno, sus errores o nada. Primero los de estado (`deEstado`, el mismo de hoy). Si no hay, el saldo:
`SaldoNoNegativo` gana un método que no lanza y recibe lo ya acumulado por los aprobados anteriores.
Para cada cuenta en la que el pendiente resta, falla si la cuenta no es de crédito y
`saldo vigente + acumulado + efecto` queda por debajo de cero; el mensaje dice ese saldo resultante. Lo
que pasa se suma al acumulado; lo que falla, no. Así el individual es el caso de un lote de uno: `exigir`
pasa a lanzar con lo que devuelve el método nuevo, sin cambiar su comportamiento.

Descartado: el efecto neto de `exigirLote`. Decide todo o nada, y aquí cada pendiente sale aparte.
Descartado: ordenar por `occurredAt` (decisión del usuario, 18-10-2026): el orden de la petición es el
que el front ve y controla.

### 3. Confirmar los que sigan pendientes y saber cuáles

Puerto de salida nuevo, `Flux<UUID> confirmPendingIn(List<UUID> ids, UUID userId)`: un solo
`UPDATE finance.transactions SET status = 'CONFIRMED' WHERE id = ANY(:ids) AND user_id = :userId AND
status = 'PENDING' RETURNING id`. Lo que no vuelve lo cambió otra petición en medio y sale en `failed`
con `NOT_FOUND` en `id`, el mismo error que da hoy esa carrera al aprobar uno (`exigirEscritura`). La
condición `status = 'PENDING'` y el bloqueo de fila del `UPDATE` impiden aprobar dos veces; el trigger
mueve el saldo una vez por fila que pasa a `CONFIRMED`. No hace falta transacción explícita: es una
sentencia.

Descartado: `confirmAll`, que deshace todo si alguno cambió y respondería con un 404 de lote. El usuario
eligió que se aprueben los que quedan (18-10-2026).

Sin escritura si no hay ningún aprobable.

### 4. El DTO del cuerpo se comparte

`RejectPendingBatchRequest` pasa con `git mv` a `PendingBatchRequest` y lo usan los dos endpoints: las
reglas son las mismas (1 a 100, sin repetidos, UUID). Su test se mueve igual.

### 5. Forma en el dominio

El caso de uso devuelve `Mono<PendingBatchApproval>`, record nuevo de `core/domain/model` con
`List<Transaction> approved` y `List<FailedApproval> failed`, y `FailedApproval(UUID id,
List<ErrorDetail> errors)`. `ErrorDetail` es de `compartido`, que el dominio de `core` puede importar.
El controlador arma `ApprovePendingBatchResponse` con `responder(jwt, Flux)` para los aprobados, que ya
trae lo compartido de cada uno.

## Risks / Trade-offs

- [El saldo se valida antes de escribir y la escritura puede confirmar menos de lo validado] → Si otra
  petición rechaza en medio un ingreso del lote que cubría un gasto posterior, el gasto se confirma igual
  y la cuenta puede quedar en negativo. Es la misma ventana que ya tiene aprobar de a uno entre su
  lectura y su escritura, ahora con un caso más. Riesgo aceptado por el usuario el 18-10-2026 al elegir
  que se aprueben los que quedan; `check-saldos.sql` no lo detecta porque el saldo sigue cuadrando con
  los movimientos.
- [Dos peticiones de lote a la vez sobre la misma cuenta validan contra el mismo saldo] → Igual que dos
  aprobaciones individuales concurrentes hoy. Fuera de este change.
