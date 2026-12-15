# Tasks

## 1. Bloqueo determinístico de cuentas en puerto y adaptador R2DBC

Skills: `java-architect`

- [x] 1.1 Agregar `Flux<Account> findActiveByIdsAndUserForUpdate(Collection<UUID> accountIds, UUID userId)` en `src/main/java/com/oscargabriel/financeapp/core/domain/port/out/AccountRepositoryPort.java` e implementarlo en `src/main/java/com/oscargabriel/financeapp/core/infrastructure/adapter/out/persistence/AccountR2dbcAdapter.java` con `SELECT <COLUMNAS> FROM finance.accounts WHERE id = ANY(:ids) AND user_id = :userId AND deleted_at IS NULL ORDER BY id FOR UPDATE` (devolviendo `Flux.empty()` si `accountIds` está vacío). Riesgo: concurrencia e integridad de saldos en `finance.accounts` (orden determinístico `ORDER BY id FOR UPDATE` para evitar deadlocks). Verificación: compilación con `gradlew compileJava` y ejecución contra PostgreSQL real en el grupo 5 (`verificar-bruno.ps1 -RecargarDatos`).

## 2. Transacción y bloqueo en ajuste de cuenta y creación de movimientos

Skills: `java-architect`

- [x] 2.1 Envolver `AccountUseCase.update` (`src/main/java/com/oscargabriel/financeapp/core/application/usecase/AccountUseCase.java`) en `TransactionalOperator` (inyectado por `@AllArgsConstructor`), leyendo la cuenta con `cuentas.findActiveByIdsAndUserForUpdate(List.of(accountId), userId).next()` antes de validar `SaldoNoNegativo` y ejecutar `cuentas.update`. Riesgo: concurrencia e integridad de saldos en `finance.accounts`. Verificación: actualizar y agregar casos en `src/test/java/com/oscargabriel/financeapp/core/application/usecase/AccountUseCaseTest.java` comprobando que `update` corre dentro del `TransactionalOperator` y bloquea la cuenta con `findActiveByIdsAndUserForUpdate`.
- [x] 2.2 Inyectar `AccountRepositoryPort` y `TransactionalOperator` en `CreateTransactionsUseCase` (`src/main/java/com/oscargabriel/financeapp/core/application/usecase/CreateTransactionsUseCase.java`) para mantener las llamadas de tasas de cambio fuera de la transacción y ejecutar dentro de `transaccion.transactional(...)` el bloqueo de cuentas afectadas con `findActiveByIdsAndUserForUpdate`, la validación `SaldoNoNegativo.exigirLote` sobre los saldos bloqueados y `repositorio.saveAll`. Riesgo: concurrencia e integridad de saldos en `finance.accounts`. Verificación: actualizar y agregar casos en `src/test/java/com/oscargabriel/financeapp/core/application/usecase/CreateTransactionsUseCaseTest.java` comprobando la ejecución transaccional, que `SaldoNoNegativo` usa las cuentas bloqueadas y que los casos existentes siguen pasando.

## 3. Transacción y bloqueo en edición, borrado y aprobación de pendientes

Skills: `java-architect`

- [x] 3.1 Inyectar `AccountRepositoryPort` y `TransactionalOperator` en `TransactionUseCase` (`src/main/java/com/oscargabriel/financeapp/core/application/usecase/TransactionUseCase.java`) para envolver `update` y `delete` en `transaccion.transactional(...)`, bloqueando las cuentas de `diferencia.keySet()` con `findActiveByIdsAndUserForUpdate` cuando `diferencia` no esté vacía y validando `SaldoNoNegativo` sobre esas filas antes de `repositorio.update` y `repositorio.deleteByIdAndUser`. Riesgo: concurrencia e integridad de saldos en `finance.accounts`. Verificación: actualizar y agregar casos en `src/test/java/com/oscargabriel/financeapp/core/application/usecase/TransactionUseCaseTest.java` cubriendo `update` y `delete` con y sin efecto sobre el saldo (ramas de `diferencia.isEmpty()`).
- [x] 3.2 Cambiar `AprobacionDePendientes.de` (`src/main/java/com/oscargabriel/financeapp/core/application/usecase/AprobacionDePendientes.java`) para cargar las cuentas afectadas en una sola llamada a `cuentas.findActiveByIdsAndUserForUpdate(idsDeCuentas, userId)` e inyectar `TransactionalOperator` en `PendingApprovalUseCase` (`src/main/java/com/oscargabriel/financeapp/core/application/usecase/PendingApprovalUseCase.java`) para envolver: `approve` (`comoEsta` entero; `conLaEleccion` desde el bloqueo de cuenta + `SaldoNoNegativo` + `escribir` tras `convertido` y `tasaDeHoy`), `approveGroup` entero, y `approveBatch` (bloqueo + `enOrden` + `comprasDe` + `confirmPendingIn` dentro de la transacción, dejando `confirmarCompras` fuera para no contaminar la transacción con rollbacks absorbidos de compras `CREDIT`). Riesgo: concurrencia e integridad de saldos en `finance.accounts`. Verificación: actualizar y agregar casos en `src/test/java/com/oscargabriel/financeapp/core/application/usecase/AprobacionDePendientesTest.java` y `src/test/java/com/oscargabriel/financeapp/core/application/usecase/PendingApprovalUseCaseTest.java`.

## 4. Test de concurrencia de saldo no negativo

- [x] 4.1 Crear `src/test/java/com/oscargabriel/financeapp/core/application/usecase/SaldoNoNegativoConcurrenciaTest.java` que ejercite `CreateTransactionsUseCase.create` con dos gastos simultáneos en hilos paralelos que juntos superan el saldo de una cuenta no-`CREDIT` (usando un doble transaccional que serializa el bloqueo por `accountId` simulando `SELECT ... FOR UPDATE` + commit/rollback) y compruebe que exactamente uno se confirma, el otro responde 409 `INSUFFICIENT_FUNDS`, y el saldo final no queda negativo; incluir también un caso con transferencias simultáneas en sentido opuesto comprobando que ambas adquieren los bloqueos sin deadlock. Riesgo: concurrencia e integridad de saldos en `finance.accounts`. Verificación: `.\gradlew.bat test --tests "*SaldoNoNegativoConcurrenciaTest"`.

## 5. Verificación completa

- [x] 5.1 Ejecutar `gradlew build` (suite completa y umbrales JaCoCo de 85 % línea y 90 % rama) y `pwsh -NoProfile -File .claude/scripts/verificar-bruno.ps1 -RecargarDatos` (colección `bruno/` completa contra la app y PostgreSQL reales más `check-saldos.sql`), registrando los conteos reales en verde.
