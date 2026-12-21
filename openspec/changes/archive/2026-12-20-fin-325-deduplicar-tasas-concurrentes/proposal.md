# Proposal

Origen: **FIN-325** (epic **FIN-7**, *Multimoneda y tasas de cambio*).

Ninguna de las decisiones de `## Decisiones` de FIN-7 aplica directamente a la concurrencia en memoria contra el proveedor, y el epic no tiene sección `## Fuera de alcance`.

## Why

En `ResolveExchangeRateUseCase` y `ConsultasAlProveedor`, `sePuedeConsultar()` solo revisa si ya hubo un éxito hoy o si sigue activo el intervalo tras un fallo, pero no controla si ya hay una consulta al proveedor en vuelo. Al iniciar el día, varias peticiones concurrentes que requieran tasas de hoy pasan ese chequeo a la vez y disparan múltiples llamadas redundantes a `ExchangeRate-API`.

## What Changes

- Coordinar el refresco de tasas en `ConsultasAlProveedor` con un único `Mono<Void>` en vuelo compartido entre peticiones concurrentes (`AtomicReference` + `cache()`), que se libera al completar o fallar.
- Delegar en `ResolveExchangeRateUseCase.guardarDelProveedor` la ejecución del refresco a través de ese coordinador, conservando las reglas existentes de éxito diario, intervalo de reintento tras fallo del proveedor y reintento inmediato tras error al guardar en base.
- Agregar tests unitarios y concurrentes en `ConsultasAlProveedorTest` y `ResolveExchangeRateUseCaseTest` que verifiquen la deduplicación bajo llamadas simultáneas y el reintento posterior tras fallo.

## Capabilities

### New Capabilities

(ninguna)

### Modified Capabilities

- `tasas-de-cambio`: agrega el requisito `Deduplicación de consultas concurrentes al proveedor` para que las peticiones concurrentes que disparen refresco compartan una única llamada en vuelo y la liberen al completar o fallar.

## Fuera de alcance

- Coordinación distribuida entre múltiples réplicas en Cloud Run (por ejemplo, lock en PostgreSQL o caché externa). Descartado al proponer: FIN-325 acota la solución a deduplicación en memoria con `AtomicReference` + `cache()`.
- Cambios en endpoints, contrato del API, esquema de base de datos o configuración de `tasas.reintento-tras-fallo`. Descartado al proponer: el comportamiento externo del API y la política de reintento no cambian.

## Impact

- `src/main/java/com/oscargabriel/financeapp/core/application/usecase/ConsultasAlProveedor.java`
- `src/main/java/com/oscargabriel/financeapp/core/application/usecase/ResolveExchangeRateUseCase.java`
- `src/test/java/com/oscargabriel/financeapp/core/application/usecase/ConsultasAlProveedorTest.java`
- `src/test/java/com/oscargabriel/financeapp/core/application/usecase/ResolveExchangeRateUseCaseTest.java`
- Sin cambios de API, base de datos, seguridad ni colección Bruno.
