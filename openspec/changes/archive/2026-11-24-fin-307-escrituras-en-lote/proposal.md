# Proposal

Origen: **FIN-307** (epic **FIN-1**), nacido en la revisión del alcance de FIN-288.

Decisiones de `## Decisiones` de FIN-1 que aplica:
- Las cuentas que no son de crédito no pueden quedar con saldo negativo; la regla la impone el back (FA-133, 11-10-2026). No cambia: la validación de saldo sigue ocurriendo antes de escribir.
- El resto de decisiones de FIN-1 tratan sobre series recurrentes y el reporte/filtros de Mis Movimientos y no tocan estos flujos.

## Why

Tras FIN-288, el alta en lote inserta en un número fijo de sentencias con `unnest`, pero aprobar pendientes con cuotas todavía hace tres sentencias por compra dentro de `TransactionR2dbcAdapter.confirmAll` (`FilaDeCompra.insertar`, `CONVERTIR_EN_CUOTA` y `saveAll(demas)`), y `PendingApprovalUseCase.confirmarAprobables` llama a `confirmAll` una vez por compra en su propia transacción. En producción (Cloud Run contra Neon, 80–100 ms por viaje), aprobar 20 pendientes con cuotas cuesta del orden de 100 viajes (~8–10 s).

Además, `CambiosDelGrupoAdapter.apply` corrige un grupo llamando a `TransactionPort.update` una vez por corrección; conviene decidir explícitamente si se agrupa o se conserva con su costo medido.

## What Changes

- Reemplazar las escrituras compra a compra de `TransactionR2dbcAdapter.confirmAll` (y `FilaDeCompra`) por tres sentencias fijas con `unnest` para todo el lote de compras, dentro de una sola transacción: insertar las compras en `finance.installment_purchases`, convertir los pendientes en cuota 1 en `finance.transactions`, e insertar todas las cuotas restantes en una sola llamada a `insertarVarios`.
- Cambiar `PendingApprovalUseCase.confirmarAprobables` para confirmar todas las compras con cuotas del lote en una sola llamada a `confirmAll`, conservando la tolerancia por compra mediante un fallback compra a compra únicamente cuando el lote de varias compras falla por carrera concurrente o error de dominio (`FX001`).
- Documentar en `design.md` la decisión de conservar `CambiosDelGrupoAdapter.apply` sobre `TransactionPort.update` con su costo por corrección medido en la verificación manual.

## Capabilities

### New Capabilities

Ninguna. El change lleva `skip_specs: true` en `.openspec.yaml`: FIN-307 es una `Tarea` con etiqueta `deuda-tecnica` que no cambia ningún comportamiento observable, respuesta, código de error ni contrato del API.

### Modified Capabilities

Ninguna.

## Impact

- `core/infrastructure/adapter/out/persistence/`: `FilaDeCompra`, nuevo helper `ColumnasDeCompras` (con su test unitario) y `TransactionR2dbcAdapter` (`confirmAll`, `CONVERTIR_EN_CUOTAS`).
- `core/application/usecase/`: `PendingApprovalUseCase` (`confirmarAprobables`) y `PendingApprovalUseCaseTest`.
- Sin cambios en contratos HTTP, esquema de base de datos, puertos ni colecciones `bruno/` / `bruno-personal/`.

## Fuera de alcance

- Paginar el reporte de movimientos en el back y búsqueda, orden y conteo en el back. Fuera de alcance del epic FIN-1.
- Reemplazar el `concatMap` sobre `TransactionPort.update` en `CambiosDelGrupoAdapter.apply` por un `updateBatch` en el core. Descartado al proponer: el volumen habitual de correcciones en un grupo del asistente es de 1 a 5 detrás de una llamada al LLM, agregar un `updateBatch` sin endpoint rompería la correspondencia 1-a-1 de `TransactionPort` con `TransactionController`, y el costo queda medido en `design.md` (se retoma si nace `PATCH /api/transactions/batch`).
