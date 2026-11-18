# Cómo lanzar errores — imperativo y reactivo

Léelo al escribir el código que produce un error de negocio, o al revisar la propagación de
errores en un pipeline reactivo.

## Constructores de `DomainException`

El dominio dice **qué** salió mal con una `ErrorCategory`; no elige el HTTP status ni importa
Spring. El `WebExceptionHandler` traduce la categoría a status y arma el cuerpo.

**Un error — el caso más común:**

```java
throw new DomainException(
    ErrorCategory.INVALID_INPUT,
    ErrorCodes.DATA_EMPTY,
    "No se encontraron registros para el periodo solicitado",
    "periodo"
);
```

**Un error envolviendo una causa técnica** — al capturar una excepción de bajo nivel, pasa la
causa: sin ella la raíz desaparece del stack trace y el error se vuelve muy caro de diagnosticar.

```java
throw new DomainException(
    ErrorCategory.UPSTREAM_FAILURE,
    ErrorCodes.EXTERNAL_SERVICE_ERROR,
    "El servicio de tasas no está disponible",
    "currency",
    originalException   // Throwable cause
);
```

**Varios errores (validación por lote):**

```java
List<DomainError> errors = new ArrayList<>();
if (request.getNombre() == null) {
    errors.add(DomainError.of(ErrorCodes.VALIDATION_ERROR.getCode(),
        "El nombre es requerido", "nombre"));
}
if (request.getFecha() == null) {
    errors.add(DomainError.of(ErrorCodes.VALIDATION_ERROR.getCode(),
        "La fecha es requerida", "fecha"));
}
if (!errors.isEmpty()) {
    throw new DomainException(ErrorCategory.INVALID_INPUT, errors);
}
```

`DomainError` es el record del dominio; `ErrorDetail` es el DTO de la respuesta y vive en
`infrastructure/`. El dominio no construye `ErrorDetail`.

## Categoría y status

El status sale de `statusOf()` en el handler, un `switch` exhaustivo sobre la categoría:

| Situación | Categoría | Status |
|---|---|---|
| Input inválido, campo requerido | `INVALID_INPUT` | 400 |
| No autenticado | `UNAUTHENTICATED` | 401 |
| Sin permisos | `FORBIDDEN` | 403 |
| Recurso no encontrado | `NOT_FOUND` | 404 |
| Conflicto (duplicado, recurso en uso) | `CONFLICT` | 409 |
| Servicio externo caído o con respuesta inválida | `UPSTREAM_FAILURE` | 502 |

Un error técnico interno (cifrado, serialización, un bug) no es de dominio: no se envuelve en
`DomainException`. Se deja propagar y el `default` del handler lo loguea con la traza y responde
500 con un mensaje genérico.

## Desde pipelines reactivos

En WebFlux las excepciones no se lanzan con `throw` dentro de la cadena: se propagan como señales.
Cuatro patrones cubren casi todo.

**A — Envolver una falla externa con `onErrorMap`.** Para llamadas de I/O a otro sistema que
pueden fallar. La causa original se preserva y queda visible en los logs.

```java
return rateClient.fetch(currency)
    .onErrorMap(e -> new DomainException(
        ErrorCategory.UPSTREAM_FAILURE,
        ErrorCodes.EXTERNAL_SERVICE_ERROR,
        "El servicio de tasas no está disponible", "currency", e));   // 'e' como causa
```

**B — Resultado vacío como error de negocio con `switchIfEmpty`.** Cuando la ausencia de datos es
un error (registro no encontrado).

```java
return repository.findById(id)
    .switchIfEmpty(Mono.defer(() -> Mono.error(
        new DomainException(
            ErrorCategory.NOT_FOUND,
            ErrorCodes.DATA_NOT_FOUND,
            "No se encontró el registro con id: " + id,
            "id"))));
```

`Mono.defer` evita construir la excepción en cada ensamblado del pipeline, aunque nunca se use.

**C — Error condicional con `flatMap`.** Cuando hay que validar el resultado antes de seguir.

```java
return repository.findByPeriod(period)
    .flatMap(result -> result.isEmpty()
        ? Mono.error(new DomainException(
            ErrorCategory.INVALID_INPUT,
            ErrorCodes.DATA_EMPTY,
            "No hay datos para el periodo: " + period,
            "periodo"))
        : Mono.just(result));
```

**D — `onErrorMap` con predicado, para no re-envolver.** Remapea solo lo que aún no es una
excepción de dominio; sin el predicado, una `DomainException` correcta se envolvería en otra y
perdería su categoría.

```java
return checkBroker()
    .onErrorMap(e -> !(e instanceof DomainException), e -> {
        log.warn("Broker no disponible: {}", e.getMessage());
        return new DomainException(
            ErrorCategory.UPSTREAM_FAILURE,
            ErrorCodes.SERVICE_UNAVAILABLE,
            "El broker no está disponible", "broker");
    });
```

Ejemplos completos y ejecutables de los cuatro patrones en `examples/ServiceUsageExample.java`.

## Agregar una categoría

Un status nuevo no pide una excepción nueva: pide un valor en `ErrorCategory` y su case en
`statusOf()`. Como el `switch` es exhaustivo, la categoría sin case no compila.

```java
// ErrorCategory
TOO_MANY_REQUESTS

// WebExceptionHandler.statusOf()
case TOO_MANY_REQUESTS -> HttpStatus.TOO_MANY_REQUESTS;
```

Antes de agregarla, revisar si una existente la cubre: la categoría describe la naturaleza del
error para el cliente; el `ErrorCodes` es el que distingue el caso concreto.

## Extender el `WebExceptionHandler`

Para excepciones que no son de dominio (de Spring, de una librería). Usa un `switch` pattern
expression (Java 21+). Los casos nuevos se agregan **antes** del `default`, que debe quedar último,
y antes de su supertipo: el `switch` de patrones no admite un subtipo dominado.

```java
// Inline, para mapeos simples:
case DuplicateKeyException dke ->
    respond(new ErrorResponse(List.of(
        ErrorDetail.of(ErrorCodes.DUPLICATE_ENTRY.getCode(), "El registro ya existe", "id"))),
        HttpStatus.CONFLICT);

// Método aparte, si el mapeo es complejo:
case DuplicateKeyException dke ->
    respond(fromDuplicateKey(dke), HttpStatus.CONFLICT);
```

Si el adapter puede capturar la excepción de la librería, es mejor traducirla ahí a una
`DomainException` (`CONFLICT`, `DUPLICATE_ENTRY`) y no tocar el handler.

Ya cubiertos por la plantilla, no necesitan caso nuevo: `DomainException`, `WebExchangeBindException`
(de `@Valid`), `NumberFormatException`, `IllegalArgumentException` y `ServerWebInputException`
(body JSON mal formado).
