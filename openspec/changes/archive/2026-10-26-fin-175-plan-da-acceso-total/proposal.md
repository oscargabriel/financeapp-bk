# Proposal

Origen: FIN-175, del epic FIN-75 (Planes de usuario).

## Why

La pregunta «¿este plan da acceso total?» está escrita a mano en siete comparaciones y en dos
direcciones: cinco niegan solo `FREE` y dos aceptan solo `PAID`. Con los dos valores de hoy dan lo
mismo, pero FIN-176 añade `COURTESY` y las que aceptan solo `PAID` le negarían el acceso. La
decisión del epic del 26-10-2026 («`COURTESY` y `PAID` dan acceso total») necesita un solo lugar
donde decidirse, y la del 25-10-2026 («el back calcula el plan efectivo en un solo punto») pide que
quienes consultan el plan no repitan la regla.

## What Changes

- `Plan` (`core/domain/model`) responde `daAccesoTotal()`: `false` para `FREE`, `true` para `PAID`.
  Cada valor declara la respuesta en su constante, así que un valor nuevo sin decidirla no compila.
- Las siete comparaciones pasan a usarlo:
  - `AccesoTotal.exigir` (`plan == Plan.FREE`)
  - `CreateTransactionsUseCase`, la que separa las personas sin acceso (`plan == Plan.FREE`)
  - `TransactionUseCase`, tres: los pendientes que ve un gratis, el rechazo por id del lote de
    aprobación y el 403 del aprobar suelto (`plan == Plan.FREE`)
  - `AffiliationUseCase.conAcceso` (`plan == Plan.PAID`)
  - `puente/PlanDelBotAdapter.accesoTotal` (`plan == Plan.PAID`)
- No cambia ninguna respuesta del API, ni el 403 `FULL_ACCESS_REQUIRED`, ni lo que hace el bot.

## Capabilities

### New Capabilities

Ninguna.

### Modified Capabilities

Ninguna: es un refactor sin cambio de comportamiento, por eso el change lleva `skip_specs: true`.

## Impact

- Código: `Plan.java` y las cinco clases de arriba. `ResolvePlanUseCase` no cambia: sigue
  resolviendo qué plan tiene el usuario; `Plan` solo dice qué da ese plan.
- Tests: `PlanTest` nuevo. `AccesoTotalTest`, `PlanDelBotAdapterTest`, `AffiliationUseCaseTest`,
  `CreateTransactionsUseCaseTest` y `TransactionUseCaseTest` ya cubren las dos direcciones y no
  cambian.
- Sin cambios en `docs/api/`, `bruno/`, la base ni la configuración.

## Fuera de alcance

- El valor `COURTESY`, la columna del plan en `finance.users` y su vencimiento: FIN-176.
- La fecha de fin del plan o la fuente del acceso en el API (fuera de alcance del epic, 26-10-2026).
