# Proposal

Origen: issue **FIN-317** (epic **FIN-1**: *Movimientos: alta, consulta, series y cuotas*).

## Why

Los reportes JSON (`GET /api/reports/transactions`, `GET /api/reports/balance` y `GET /api/monthly-spending`) aceptan fechas y meses sin límite inferior ni superior, los filtros de query de `/api/reports/transactions` no acotan el número de elementos, `CreateTransactionRequest.shares` no limita la cantidad de partes por movimiento y `ReglasDePartes` detecta `affiliationId` duplicados sin normalizar mayúsculas/minúsculas. Eso permite consultas abusivas y duplicación de `ExpenseShare` al enviar el mismo UUID con distinta capitalización.

Este change aplica el contrato definido en `FIN-317` sin cambios y la decisión del **15-12-2026** del epic `FIN-1`: acotar fechas/meses al rango absoluto `>= 2000-01-01` (`2000-01`) y `<= hoy + 1 año` (mes de `hoy + 1 año`) en la zona horaria del usuario con `400` `VALIDATION_ERROR` fuera de rango y sin tope de ancho, limitar los filtros de query a 50 valores por parámetro y `CreateTransactionRequest.shares` a 50 elementos, manteniendo la decisión del **23-10-2026** de no paginar el reporte de movimientos en el back.

## What Changes

- Acotar `GET /api/reports/transactions` y `GET /api/reports/balance` a `from >= 2000-01-01` y `to <= hoy + 1 año` en la zona horaria del usuario (`400` `VALIDATION_ERROR` en `from` o `to`, sin actualizar series ni consultar movimientos/saldos).
- Limitar en `GET /api/reports/transactions` los parámetros de filtro `categoryId`, `accountId` y `type` a un máximo de 50 valores cada uno (`400` `VALIDATION_ERROR` en el campo correspondiente).
- Acotar `GET /api/monthly-spending` a `from >= 2000-01` y `to <= mes de hoy + 1 año` en la zona horaria del usuario (`400` `VALIDATION_ERROR` en `from` o `to`, sin actualizar series ni consultar gasto mensual).
- Limitar `CreateTransactionRequest.shares` en `POST /api/transactions` a `@Size(max = 50)` (`400` `VALIDATION_ERROR` en `[i].shares`).
- Normalizar `affiliationId` a minúsculas (`Locale.ROOT`) y validar unicidad sobre el `UUID` resuelto en `ReglasDePartes` para rechazar duplicados con distinta capitalización (`400` `VALIDATION_ERROR` en `[i].shares`).
- Agregar las claves de mensaje de error en `messages.properties` y `messages_en.properties` (inglés natural).
- Actualizar `docs/api/reportes.md`, `docs/api/transacciones.md`, `docs/api/contrato-api.md`, la colección `bruno/` y su réplica en `bruno-personal/`.

## Capabilities

### New Capabilities

Ninguna.

### Modified Capabilities

- `reportes`: agregar el rango absoluto de fechas/meses en `GET /api/reports/transactions`, `GET /api/reports/balance` y `GET /api/monthly-spending`, y el tope de 50 elementos en los filtros de query de `GET /api/reports/transactions`.
- `compartidos`: agregar el límite de 50 partes por movimiento y la unicidad de `affiliationId` insensible a mayúsculas/minúsculas sobre el `UUID` resuelto en `POST /api/transactions`.

## Fuera de alcance

- Paginar el reporte de movimientos en el back. fuera de alcance del epic FIN-1.
- Limitar los selectores de fecha de Mis Movimientos y PDF en el front y sincronizar la copia del contrato del front. FIN-331.

## Impact

- Código de dominio, aplicación y web en `core/`: `TransactionReportFilter`, `TransactionReportUseCase`, `TransactionReportController`, `MonthRange`, `GetMonthlySpendingUseCase`, `CreateTransactionRequest`, `ReglasDePartes`.
- Internacionalización: `src/main/resources/messages.properties` y `src/main/resources/messages_en.properties`.
- Tests unitarios y de slice: `TransactionReportUseCaseTest`, `TransactionReportControllerTest`, `MonthRangeTest`, `GetMonthlySpendingUseCaseTest`, `CreateTransactionRequestTest`.
- Contrato y colecciones: `docs/api/reportes.md`, `docs/api/transacciones.md`, `docs/api/contrato-api.md`, `bruno/` y `bruno-personal/`.
- Riesgo del issue: contrato de reportes y alta de movimientos.
