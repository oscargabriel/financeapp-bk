# Proposal

Origen: FIN-181, del epic FIN-74 (Calidad y mantenimiento).

## Why

`BadRequestException`, en `compartido/domain/exceptions/`, importa `org.springframework.http.HttpStatus` y anota con
Jackson su `ErrorResponse`: el dominio y los casos de uso eligen un status HTTP en cada uno de los 98 puntos donde
lanzan un error, y `ErrorResponse` y `ErrorDetail`, que son el cuerpo de la respuesta web, viven en `domain/`. El
status no se deduce del código, porque un mismo código sale con status distintos (`INVALID_CREDENTIALS` es 401 en
`AuthUseCase` y 400 en `UserUseCase`), así que hace falta un dato propio del dominio que lo reemplace.

Aplica la decisión del epic del 26-10-2026: *los errores del dominio no conocen HTTP: la excepción lleva código,
descripción, campo y una categoría propia del dominio, elegida donde se lanza; `WebExceptionHandler` traduce la
categoría a status y arma el cuerpo; el cliente no ve ningún cambio.*

## What Changes

- `BadRequestException` se reemplaza por `DomainException`, sin imports de Spring ni de Jackson. Lleva una
  `ErrorCategory` y una lista de `DomainError` (código, descripción, campo), con causa opcional.
- `ErrorCategory` (dominio): `INVALID_INPUT`, `UNAUTHENTICATED`, `FORBIDDEN`, `NOT_FOUND`, `CONFLICT`,
  `UPSTREAM_FAILURE`, una por cada status que hoy se lanza (400, 401, 403, 404, 409, 502).
- `WebExceptionHandler` traduce la categoría a `HttpStatus` en un solo `switch` y arma el `ErrorResponse`.
- `ErrorResponse` y `ErrorDetail` pasan de `compartido/domain/exceptions/responses/` a
  `compartido/infrastructure/adapter/in/web/dto/`. Los modelos de dominio que hoy guardan `ErrorDetail`
  (`FailedApproval`, `RecurrenceRule`) y los casos de uso que arman listas de errores pasan a `DomainError`.
- Los 98 `new BadRequestException(HttpStatus.X, …)` de `main` pasan a `new DomainException(ErrorCategory.Y, …)`, y
  las comparaciones `getHttpStatus() == HttpStatus.X` (`ConversorDeMontos`, `UserUseCase`, `AssistantUseCase`,
  `GruposDelBotAdapter`) pasan a comparar la categoría.
- `docs/arquitectura.md` (*Multipart*) y el javadoc de cuatro ports nombran la clase nueva.

Ningún endpoint cambia de status ni de cuerpo: `docs/api/` no se toca y la colección Bruno pasa sin tocar sus asserts.

## Capabilities

### New Capabilities

Ninguna.

### Modified Capabilities

Ninguna: es un refactor sin cambio de comportamiento observable (`skip_specs: true`).

## Fuera de alcance

- Hacer cumplir con ArchUnit que `domain/` no importe Spring: es FIN-185, que depende de esta tarea. Aquí se comprueba
  con una búsqueda en la verificación.
- Las skills `java-exceptions`, `java-testing` e `integracion-llm` de `.claude/skills/` nombran `BadRequestException`
  en sus ejemplos: son configuración de agentes, que se mantiene desde la raíz `1-finanzas` (decisión del epic del
  14-10-2026). Se avisa al entregar.
- Cambiar el código, la descripción o el campo de cualquier error, o unificar el status de un mismo código entre casos
  de uso.
- Los errores que no son de dominio (`WebExchangeBindException`, `ServerWebInputException`, `ResponseStatusException`,
  etc.) y el 401 de `UnauthenticatedEntryPoint` siguen como están; este último solo cambia el import de
  `ErrorResponse` y `ErrorDetail`.

## Impact

- `compartido/domain/exceptions/` y `compartido/infrastructure/adapter/in/web/` (handler, entry point, `UsuarioDelToken`).
- 32 archivos de `main` que lanzan o inspeccionan la excepción, en `core`, `ia`, `telegram` y `puente`.
- 37 archivos de test que la construyen o la inspeccionan.
- Sin cambios en el API, la base, la configuración ni el despliegue.
