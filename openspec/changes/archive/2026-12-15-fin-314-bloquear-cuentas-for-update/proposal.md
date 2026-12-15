# Proposal

Origen: **FIN-314** (Error, High, Backend), parte del epic **FIN-1** (*Movimientos: alta, consulta, series y cuotas*).

Decisiones de **FIN-1** que aplica:
- Las cuentas que no son de crédito no pueden quedar con saldo negativo; la regla la impone el back (FA-133, 11-10-2026).

## Why

En `CreateTransactionsUseCase`, `TransactionUseCase`, `PendingApprovalUseCase` y `AccountUseCase`, la lectura del `current_balance` y la validación `SaldoNoNegativo` se ejecutan fuera de transacción y sin bloqueo de fila sobre `finance.accounts`. Bajo peticiones concurrentes sobre la misma cuenta no-`CREDIT`, dos operaciones pueden leer el mismo saldo suficiente, pasar la validación y escribir ambas, dejando la cuenta con saldo negativo.

## What Changes

- Agregar bloqueo pesimista determinístico (`ORDER BY id FOR UPDATE`) de las filas afectadas de `finance.accounts` en `AccountRepositoryPort` y `AccountR2dbcAdapter`.
- Envolver dentro del mismo `TransactionalOperator` la lectura bloqueada de las cuentas afectadas, la validación `SaldoNoNegativo` y la escritura en:
  - Creación de movimientos (`CreateTransactionsUseCase.create`).
  - Edición y borrado de movimientos (`TransactionUseCase.update` y `TransactionUseCase.delete`).
  - Aprobación de pendientes individual, de grupo y en lote (`PendingApprovalUseCase.approve`, `approveGroup` y `approveBatch`).
  - Ajuste de cuenta (`AccountUseCase.update`).
- Añadir un test de concurrencia que compruebe que dos gastos simultáneos que superan el saldo de una cuenta no-`CREDIT` no la dejan con saldo negativo (uno se confirma y el otro responde 409 `INSUFFICIENT_FUNDS`).

## Capabilities

### New Capabilities

### Modified Capabilities
- `cuentas`: el requisito `Saldo no negativo en las cuentas que no son de crédito` explicita la garantía bajo peticiones concurrentes sobre las mismas cuentas, con bloqueo en orden determinístico para evitar deadlocks.

## Fuera de alcance

- Validar `SaldoNoNegativo` en recurrencias vencidas y cerrar TOCTOU o lost updates en otras mutaciones de movimientos y series. FIN-330.
- Paginar, buscar, ordenar o contar el reporte de movimientos en el back. fuera de alcance del epic FIN-1.

## Impact

- Código: `AccountRepositoryPort`, `AccountR2dbcAdapter`, `CreateTransactionsUseCase`, `TransactionUseCase`, `PendingApprovalUseCase`, `AprobacionDePendientes`, `AccountUseCase` y sus tests unitarios.
- API y esquema de base de datos: sin cambios en rutas, contratos ni DDL; los triggers y vistas existentes no cambian.
- Riesgo: concurrencia e integridad de saldos en `finance.accounts`.
