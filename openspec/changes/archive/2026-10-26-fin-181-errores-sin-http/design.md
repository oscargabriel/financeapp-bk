# Design

## Context

Ver proposal.md (*Why*). Hoy `WebExceptionHandler` resuelve `BadRequestException` con
`respond(bre.getErrorResponse(), bre.getHttpStatus())`: el status y el cuerpo ya vienen armados desde quien lanza.
Cuatro lugares además deciden por el status de un error que reciben: `ConversorDeMontos.sinTasa` y
`UserUseCase.sinTasa` (404 → 502), `AssistantUseCase` (`esRechazoDelAlta`, 400) y `GruposDelBotAdapter` (404 y 409).
Varios de ellos inspeccionan un error que lanza otro módulo o adapter.

## Goals / Non-Goals

**Goals:**
- Que el status de cada error de dominio se decida en un solo lugar, `WebExceptionHandler`.
- Que agregar una categoría sin su status no compile.

**Non-Goals:**
- Revisar si cada error usa la categoría correcta: se conserva exactamente el status de hoy.

## Decisions

### Una categoría del dominio, no el código ni una subclase por status

`ErrorCategory` es un enum en `compartido/domain/exceptions/` con una constante por status que hoy se lanza:

| `HttpStatus` hoy | `ErrorCategory` |
|---|---|
| `BAD_REQUEST` (400) | `INVALID_INPUT` |
| `UNAUTHORIZED` (401) | `UNAUTHENTICATED` |
| `FORBIDDEN` (403) | `FORBIDDEN` |
| `NOT_FOUND` (404) | `NOT_FOUND` |
| `CONFLICT` (409) | `CONFLICT` |
| `BAD_GATEWAY` (502) | `UPSTREAM_FAILURE` |

La migración reemplaza por esta tabla, uno a uno, sin mirar el código del error.

Descartado: **derivar el status de `ErrorCodes`**, porque un mismo código sale con status distintos
(`INVALID_CREDENTIALS` es 401 en `AuthUseCase` y 400 en `UserUseCase`). **Una subclase por status** (`NotFoundException`, `ConflictException`…): seis clases con el
mismo cuerpo, un `case` por cada una en el handler, y las cuatro inspecciones de arriba pasarían de comparar un valor
a preguntar por tipos.

### `DomainException` con una lista de `DomainError`

`DomainException extends RuntimeException`, con `@Getter` de Lombok, guarda `ErrorCategory category` y
`List<DomainError> errors`. Conserva los tres constructores de hoy con la categoría en lugar del status:
`(category, ErrorCodes, description, field)`, el mismo con `Throwable cause`, y `(category, List<DomainError>)`. El
mensaje sigue siendo la descripción del primer error, o uno genérico si la lista está vacía.

`DomainError` es un record `(String code, String description, String field)` con `of(code, description, field)`, la
misma firma que `ErrorDetail.of`, para que la migración sea un reemplazo de nombre. Es el dato que guardan
`FailedApproval` y `RecurrenceRule.errores` y que arman `TransactionBatchValidator` y `AprobacionDePendientes`.

El nombre sigue la decisión de nombres del epic (26-10-2026): rol técnico en inglés con sufijo.

Descartado: **dejar `ErrorDetail` en el dominio sin Jackson**. El criterio lo saca de `domain/`, y el cuerpo web y el
dato del dominio tienen dueños distintos: `ErrorDetail` puede cambiar su forma JSON sin tocar los casos de uso.

### `ErrorResponse` y `ErrorDetail` se mueven sin cambiar su forma

Se mueven con `git mv` a `compartido/infrastructure/adapter/in/web/dto/` y siguen siendo las mismas clases Lombok con
`@JsonProperty`: así la serialización (orden `code`, `description`, `field` y el `field` nulo como `null`) no cambia.
`ErrorDetail` gana `from(DomainError)`. Pasarlos a records queda descartado aquí: no aporta al criterio y arriesga el
cuerpo.

### Un `switch` exhaustivo traduce la categoría

`WebExceptionHandler` agrega `case DomainException de -> respond(cuerpoDe(de), statusDe(de.getCategory()))` y un
`private static HttpStatus statusDe(ErrorCategory)` con un `switch` de expresión **sin `default`**: una categoría
nueva sin status no compila.

### Migración en un solo paso de compilación

Los tipos nuevos y el `case` del handler entran primero, conviviendo con `BadRequestException`. El resto se migra
de una vez, `main` y tests juntos, y `BadRequestException` se borra en el mismo grupo.

Descartado: **migrar por módulo con las dos excepciones conviviendo**. Las inspecciones cruzan módulos
(`GruposDelBotAdapter` mira un rechazo de `core`; `UserUseCase` y `ConversorDeMontos`, el de un adapter de tasas):
mientras convivan, un `instanceof` de la clase vieja deja de ver lo que lanza la nueva y el error sale con otro
status, sin que nada falle al compilar.

## Risks / Trade-offs

- **Un status migrado mal en el código y en su test a la vez** pasaría los unitarios. → La tabla es fija y uno a
  uno, y los tests que miran el status real (los `*ControllerTest` y `*IT` con `WebTestClient`, que comparan
  `HttpStatus` y no la categoría) y la colección Bruno no cambian sus asserts.
- **Diff grande** (unos 70 archivos) en un solo grupo. → Es un reemplazo mecánico por tabla, y la compilación marca
  cualquier uso que quede.
