# Proposal

Origen: FIN-184, del epic FIN-74 (Calidad y mantenimiento). Sigue a FIN-131, que dejó
`TransactionController` con un solo port y un solo use case.

## Why

`TransactionUseCase` tiene diez dependencias y unas 670 líneas; seis de sus nueve operaciones
(`approve`, `reject`, `rejectBatch`, `approveBatch`, `approveGroup` y `rejectGroup`) son aprobar o
rechazar pendientes, una capacidad distinta de registrar, editar, borrar y listar movimientos, con
sus propias dependencias (conversión de moneda, cuentas y categorías vivas, pago de partes) y su
propio auxiliar, `AprobacionDePendientes`. Mientras estén juntas, cada cambio en la edición abre el
código de la aprobación y al revés.

Decisiones del epic que aplica:

- La aprobación y el rechazo de pendientes se separan de `TransactionUseCase` con su propio port, use
  case y controller, con las mismas rutas (26-10-2026).
- Los ports de entrada se agrupan por controller: si la combinación es directa, el controller
  depende de un solo `<Recurso>Port`, implementado por un solo `<Recurso>UseCase` (16-10-2026).
- `DescribeSharingPort` es el port transversal que un controller puede tener junto al de su recurso
  (26-10-2026).
- Nombres del back: vocabulario de negocio en español sin sufijo, rol técnico en inglés con sufijo
  (26-10-2026).
- Los ports de salida quedan como están (fuera de alcance, 16-10-2026).

## What Changes

- `PendingApprovalPort` (nuevo, `core/domain/port/in/`) con `approve`, `reject`, `rejectBatch`,
  `approveBatch`, `approveGroup` y `rejectGroup`: los mismos parámetros, retornos y javadoc que hoy
  tienen en `TransactionPort`, que los pierde y se queda con `create`, `update`, `delete` y
  `pending`.
- `PendingApprovalUseCase` (nuevo, `core/application/usecase/`) implementa `PendingApprovalPort` con
  el código que hoy tienen esas seis operaciones en `TransactionUseCase` y sus auxiliares privados.
  `TransactionUseCase` queda con seis dependencias: pierde `cuentas`, `categorias`, `monedas` y
  `tasas`, que solo usaba la aprobación.
- `PendingApprovalController` (nuevo, `core/infrastructure/adapter/in/web/`) con
  `@RequestMapping("/transactions")` y los seis endpoints que salen de `TransactionController`:
  `POST /{id}/approve`, `POST /{id}/reject`, `POST /pending/approve`, `POST /pending/reject`,
  `POST /groups/{groupId}/approve` y `POST /groups/{groupId}/reject`, con las mismas rutas, cuerpos,
  status y errores. Depende de `PendingApprovalPort`, `DescribeSharingPort`, `TextoDeErrorPort` y el
  `Clock`. `TransactionController` queda con `TransactionPort`, `DescribeSharingPort` y el `Clock`.
- Cómo se arma un `TransactionResponse` con lo compartido pasa a una clase de paquete que usan los
  dos controllers (ver `design.md`).
- `GruposDelBotAdapter` (`puente/`) confirma y descarta grupos con `PendingApprovalPort`.
- Los tests de las seis operaciones pasan de `TransactionUseCaseTest` y `TransactionControllerTest`
  a `PendingApprovalUseCaseTest` y `PendingApprovalControllerTest`, sin perder casos.

## Capabilities

### New Capabilities

Ninguna.

### Modified Capabilities

Ninguna: los endpoints de `/api/transactions` responden igual (cuerpos, códigos y errores). El
change lleva `skip_specs: true`.

## Impact

- Código: `core/domain/port/in/`, `core/application/usecase/`, `core/infrastructure/adapter/in/web/`
  (movimientos) y `puente/GruposDelBotAdapter`.
- Tests: `TransactionUseCaseTest`, `TransactionControllerTest` y `GruposDelBotAdapterTest` cambian;
  `TransactionsIT`, `AprobacionDePendientesTest`, `SaldoNoNegativoTest` y
  `PendienteDelAsistenteAdapterTest` no cambian y siguen en verde. `TransactionsIT` levanta la app
  entera y prueba el 401 de las seis rutas: es la prueba de que siguen respondiendo en el mismo
  lugar.
- Siguen igual: `AprobacionDePendientes`, `SaldoNoNegativo`, `ReferenciasDelUsuario`,
  `ConversorDeMontos`, `AccesoTotal`, `CreateTransactionsPort` y `DescribeSharingPort`.
- `docs/database/demo-data.sql`: el comentario de *Lo compartido (FIN-30)* nombra
  `TransactionUseCase` como quien escribe el pago de una parte; pasa a nombrar
  `PendingApprovalUseCase`. Es un comentario de SQL: no cambia los datos.
- `docs/api/`, `bruno/`, `bruno-personal/` y `AGENTS.md` no cambian.
- Sin cambios de base, configuración ni despliegue.

## Fuera de alcance

- `GET /transactions/pending` (listar pendientes) sigue en `TransactionController`: es una lectura de
  movimientos, no una aprobación, y el criterio deja a `TransactionPort` con lo que no es aprobar.
- Partir `core` en subdominios (fuera de alcance del epic, 26-10-2026).
- ArchUnit y BlockHound: los trae FIN-185.
- Los ports de salida y `TransactionRepositoryPort`, aunque la aprobación y la edición lo compartan.
