# Design

## Context

Ver `proposal.md` para la motivación. Actualmente los cuatro casos de uso que validan `SaldoNoNegativo` (`CreateTransactionsUseCase`, `TransactionUseCase`, `PendingApprovalUseCase` y `AccountUseCase`) leen las cuentas sin bloqueo y fuera de transacción, y solo las escrituras de `TransactionR2dbcAdapter` abren un `TransactionalOperator`. Con dos peticiones concurrentes sobre la misma cuenta no-`CREDIT`, ambas pueden leer el mismo `current_balance`, validar `SaldoNoNegativo` con éxito y escribir ambas.

## Goals / Non-Goals

**Goals:**
- Serializar las mutaciones que afectan el saldo de una misma fila de `finance.accounts` usando `SELECT ... ORDER BY id FOR UPDATE` dentro del mismo `TransactionalOperator` que valida `SaldoNoNegativo` y ejecuta la escritura.
- Evitar deadlocks cuando una operación afecta varias cuentas (transferencias, lotes, grupos) ordenando siempre los bloqueos por `id` ascendente.
- Mantener las llamadas HTTP externas (tasas de cambio en `CreateTransactionsUseCase` y `PendingApprovalUseCase.conLaEleccion`) fuera de la transacción de base de datos.
- Preservar la semántica parcial de `approveBatch` sin contaminar la transacción con rollbacks de compras en cuotas (`CREDIT`).

**Non-Goals:**
- Bloquear filas de `finance.transactions` o `finance.recurrences` para cerrar TOCTOU o lost updates sobre movimientos/series (queda en FIN-330).
- Añadir `CHECK (current_balance >= 0)` en base de datos (las cuentas `CREDIT` y las cuentas que ya estaban en negativo por datos previos o programados vencidos son válidas por spec).

## Decisions

### 1. Nuevo método de bloqueo por conjunto de ids en `AccountRepositoryPort`
- **Decisión:** agregar `Flux<Account> findActiveByIdsAndUserForUpdate(Collection<UUID> accountIds, UUID userId)` en `AccountRepositoryPort`, implementado en `AccountR2dbcAdapter` con:
  ```sql
  SELECT <COLUMNAS>
    FROM finance.accounts
   WHERE id = ANY(:ids)
     AND user_id = :userId
     AND deleted_at IS NULL
   ORDER BY id
     FOR UPDATE
  ```
  Si `accountIds` está vacío, devuelve `Flux.empty()` sin consultar la base.
- **Alternativa descartada:** agregar un método `findActiveByIdAndUserForUpdate(UUID, UUID)` y llamarlo en bucle desde los casos de uso. Descartado porque en lotes y transferencias haría N viajes a la base y exigiría que cada llamador ordenara manualmente los UUIDs; una sola sentencia con `ANY(:ids)` y `ORDER BY id FOR UPDATE` bloquea todas las filas en un viaje y garantiza el orden determinístico en PostgreSQL.

### 2. Inyección directa de `TransactionalOperator` en los casos de uso
- **Decisión:** inyectar `private final TransactionalOperator transaccion` en `CreateTransactionsUseCase`, `TransactionUseCase`, `PendingApprovalUseCase` y `AccountUseCase` a través de `@AllArgsConstructor`. Spring Boot 4 autoconfigura el bean `TransactionalOperator` a partir de `R2dbcTransactionManager`, y `ReglasDeArquitectura.capasSinSpringWeb` permite `org.springframework.transaction` en `application/`.
- **Alternativa descartada:** crear un puerto de dominio `TransactionRunnerPort` o repetir el constructor manual `@Autowired` con `ReactiveTransactionManager` de `CambiosDelGrupoAdapter`. Descartado porque `AGENTS.md` prefiere `@AllArgsConstructor` cuando no hace falta transformación, un puerto genérico sería una capa indirecta innecesaria sobre una primitiva de Spring que el criterio de FIN-314 nombra explícitamente, y evitar constructores duales evita ramas/líneas sin cubrir en JaCoCo.

### 3. Alcance de la transacción en cada flujo (evitar I/O externo bajo lock)
- **`CreateTransactionsUseCase.create`:** la verificación de plan, la lectura inicial de referencias para `ValidacionDelLote`, la conversión de monedas (`convertir`), el agrupado de pendientes, `categoriasDeLasPersonas` y `tasasDeHoy` corren antes de abrir la transacción (porque `convertir` y `tasasDeHoy` pueden llamar a un proveedor HTTP externo). Luego, dentro de `transaccion.transactional(...)`, se bloquean las cuentas distintas de `alta.movimientos()` con `findActiveByIdsAndUserForUpdate`, se valida `SaldoNoNegativo.exigirLote(alta.movimientos(), ahora)` con las filas recién bloqueadas y se llama a `repositorio.saveAll(...)` (cuyo `TransactionalOperator` interno se une a la transacción en curso por propagación `REQUIRED`).
- **`TransactionUseCase.update` y `delete`:** no hacen llamadas HTTP externas; corren dentro de `transaccion.transactional(...)`. Para evitar deadlocks con `trg_transactions_sync_balance` (que actualiza `finance.accounts` para todo movimiento con `OLD.status = 'CONFIRMED'` o `NEW.status = 'CONFIRMED'` sin filtrar `occurred_at`), en ambos flujos se recolectan todas las cuentas (`accountId` y `destinationAccountId` no nulos) de los movimientos en estado `CONFIRMED` involucrados (`guardado` y `modificado` en `update`; `guardado` en `delete`) y, si ese conjunto no está vacío, se bloquean con `findActiveByIdsAndUserForUpdate` en orden por `id` antes de escribir, aunque `diferencia` esté vacía (p. ej. movimientos programados o cambios sin efecto en saldo). Si `diferencia` no está vacía, se valida `SaldoNoNegativo` sobre esas filas bloqueadas antes de `repositorio.update(modificado)` o `repositorio.deleteByIdAndUser(...)`.
- **`PendingApprovalUseCase.approve` (`comoEsta`) y `approveGroup`:** corren dentro de `transaccion.transactional(...)`. `AprobacionDePendientes.de(...)` pasa a leer las cuentas con `cuentas.findActiveByIdsAndUserForUpdate(idsDeCuentas, userId)` en una sola consulta ordenada por `id`, validando estado y `SaldoNoNegativo` sobre los saldos bloqueados antes de `confirm` o `confirmAll`.
- **`PendingApprovalUseCase.approve` (`conLaEleccion`):** como llama a `convertido` y `tasaDeHoy` (posible HTTP externo), esas llamadas van antes de la transacción; dentro de `transaccion.transactional(...)` se bloquea `List.of(confirmado.accountId())` con `findActiveByIdsAndUserForUpdate`, se valida `SaldoNoNegativo` y se ejecuta `escribir(...)` + `exigirEscritura`.
- **`PendingApprovalUseCase.approveBatch`:** es parcial (no todo o nada) y `confirmarCompras` captura `DomainException` y `GrupoCambiado` de `repositorio.confirmAll(...)` para hacer fallback compra a compra. Si `confirmarCompras` corriera dentro del mismo `TransactionalOperator` que `confirmPendingIn`, un error absorbido en una compra marcaría la transacción entera como `rollback-only` y provocaría `UnexpectedRollbackException` (mismo motivo documentado en `CambiosDelGrupoAdapter`). Como las compras en cuotas solo existen en cuentas `CREDIT` (que `SaldoNoNegativo` no restringe), la lectura bloqueada (`AprobacionDePendientes.de`), `enOrden`, `comprasDe` y `confirmPendingIn(normales, userId)` corren dentro del mismo `TransactionalOperator`, y `confirmarCompras(...)` corre inmediatamente después del commit de esa transacción.
- **`AccountUseCase.update`:** corre entero dentro de `transaccion.transactional(...)`, leyendo la cuenta con `cuentas.findActiveByIdsAndUserForUpdate(List.of(accountId), userId).next()`, validando `saldoSuficiente` y las demás reglas, y ejecutando `cuentas.update(userId, resultante)`.

### 4. Transiciones de estado (casos borde en aprobación de pendientes)
- **Escritura concurrente sobre la misma fila:** en `approve`, `approveGroup` y `approveBatch`, el `FOR UPDATE` sobre `finance.accounts` serializa las validaciones de saldo; si otro request ya confirmó o rechazó el mismo pendiente, las sentencias condicionadas (`WHERE status = 'PENDING'`) afectan 0 filas y responden 404 (o `failed` en `approveBatch`) haciendo rollback de la transacción.
- **Fecha comparada en la zona del usuario:** no cambia; `comprasDe` sigue usando `ZonaDelUsuario.de(usuarios, userId)` y `SaldoNoNegativo` sigue usando el instante `ahora` (`occurredAt <= ahora`) como en el comportamiento existente.
- **Referencia que se desactiva entre el guardado y la transición:** en `comoEsta`, `approveGroup` y `approveBatch`, `AprobacionDePendientes.de` lee las cuentas con `FOR UPDATE` dentro de la transacción, por lo que ve el `is_active` actualizado al momento de adquirir el lock y rechaza con 409 `INVALID_STATE` si fue desactivada. En `conLaEleccion`, la cuenta se valida antes y se vuelve a leer con `FOR UPDATE`; si desapareció (borrada), no aparece en el mapa y no se confirma.
- **Lote que falla a medias:** en `approveGroup` (todo o nada) cualquier fallo revierte toda la transacción; en `approveBatch` (parcial) los movimientos normales validados por `enOrden` se confirman atómicamente en su transacción con los bloqueos de cuenta y las compras en cuotas (`CREDIT`) mantienen su fallback independiente tras el commit.

### 5. Test de concurrencia sin base de datos real + verificación manual contra PostgreSQL
- **Decisión:** en la suite JUnit (`gradlew build`, que por `AGENTS.md` no usa base ni Docker), añadir un test de concurrencia (`SaldoNoNegativoConcurrenciaTest`) que ejercite `CreateTransactionsUseCase.create` con dos peticiones simultáneas en hilos paralelos sobre una misma cuenta no-`CREDIT` usando un doble transaccional que serializa el bloqueo por `accountId` (simulando `SELECT ... FOR UPDATE` + commit/rollback en memoria) y verifica que exactamente una petición se confirma y la otra falla con 409 `INSUFFICIENT_FUNDS`, manteniendo el saldo no negativo. Adicionalmente, en `AccountR2dbcAdapter` el SQL `ORDER BY id FOR UPDATE` queda verificado contra PostgreSQL real mediante `verificar-bruno.ps1`.
- **Alternativa descartada:** introducir Testcontainers en la suite JUnit. Descartado porque contradice `AGENTS.md` («Persistencia: no se prueba en la suite; los adapters R2DBC los verifica `bruno/`. No vuelvas a `@Testcontainers` sin cambiar esa decisión.»).

## Risks / Trade-offs

- **Contención por lock en cuentas muy activas** → El bloqueo solo se mantiene durante la validación en memoria y la escritura en PostgreSQL; todo cálculo con I/O externo (tasas de cambio) corre fuera de la transacción.
- **Posible cambio de `current_balance` entre la lectura inicial de `CreateTransactionsUseCase` / `TransactionUseCase.update` / `conLaEleccion` y la lectura con `FOR UPDATE`** → Precisamente por eso `SaldoNoNegativo` usa exclusivamente el mapa devuelto por `findActiveByIdsAndUserForUpdate`, nunca el mapa leído antes de la transacción.
- **Cobertura JaCoCo (85 % línea, 90 % rama)** → Todas las ramas nuevas (p. ej. `diferencia.isEmpty()`, lista de cuentas vacía o no vacía en los casos de uso) llevan tests unitarios explícitos.
