# Design

## Context

Ver `proposal.md` para la motivación. Las cinco clases afectadas viven en el módulo `compartido/`: `ReactorMdcHook`, `LoggingFilter` y `WebConfig` en `infrastructure/config/logging/`, y `UnauthenticatedEntryPoint` y `WebExceptionHandler` en `infrastructure/adapter/in/web/`. El proyecto no declara `io.micrometer:context-propagation` en `build.gradle` y JaCoCo exige al menos 85 % de línea y 90 % de rama globales.

## Goals / Non-Goals

**Goals:**
- Eliminar la reserva de un `HashMap` por señal y el volcado indiscriminado de claves del Reactor Context en `ReactorMdcHook`.
- Dejar en un solo lugar (`ReactorMdcHook`) la gestión de `MDC` para `requestId`, retirando `MDC.put/remove` de `LoggingFilter`.
- Evitar la exposición de query params en `WebConfig.requestLogger()` y la inyección de líneas en los logs de `WebExceptionHandler`.
- Evitar fallos no controlados en `UnauthenticatedEntryPoint` si `ObjectMapper` lanza al serializar.

**Non-Goals:**
- Introducir nuevas dependencias en `build.gradle`.
- Cambiar el contrato HTTP, los códigos de `ErrorCodes` ni las colecciones Bruno.

## Decisions

### 1. Allowlist explícita en `ReactorMdcHook` en lugar de `Hooks.enableAutomaticContextPropagation()`

- **Decisión:** Mantener `Hooks.onEachOperator(HOOK_KEY, ...)` en `ReactorMdcHook` leyendo únicamente la clave `LoggingFilter.REQUEST_ID` (`"requestId"`) mediante `actual.currentContext().getOrDefault(REQUEST_ID, null)`, guardando el valor previo de `MDC.get(REQUEST_ID)` y restaurándolo en `finally` (o removiéndolo si era `null`) dentro de un método auxiliar `ejecutarConMdc(Runnable)`.
- **Alternativa descartada:** `Hooks.enableAutomaticContextPropagation()` con un `ThreadLocalAccessor` de Micrometer. Se descarta porque `io.micrometer:context-propagation` no está declarada en `build.gradle`, añadiría una dependencia nueva solo para una clave y activa un hook global en toda la JVM que complica el aislamiento entre tests.
- **Motivo del auxiliar único:** Centralizar el `if (requestId == null)` y la restauración en `ejecutarConMdc(Runnable)` evita duplicar ramas en los cuatro métodos (`onSubscribe`, `onNext`, `onError`, `onComplete`) y mantiene la cobertura de rama de JaCoCo alta y simple.

### 2. Emitir el log de entrada de `WebConfig.requestLogger()` dentro de una señal `onNext` al retirar `MDC.put` de `LoggingFilter`

- **Decisión:** En `WebConfig.requestLogger()`, extraer `String path = exchange.getRequest().getPath().value()` y encadenar `Mono.just(path).doOnNext(p -> log.debug(">> Request {} {}", exchange.getRequest().getMethod(), p)).flatMap(p -> chain.filter(exchange)).doFinally(...)`.
- **Alternativas descartadas:** Dejar `log.debug(">> Request ...")` en tiempo de ensamblado (antes de `return chain.filter(exchange)`) o dentro de `Mono.defer(() -> ...)`. En ambos casos el log corre antes de que se despache una señal (`onSubscribe`/`onNext`/`onError`/`onComplete`) a `ReactorMdcHook.MdcSubscriber` (`MonoDefer.subscribe` ejecuta el supplier antes de propagar señales), por lo que al quitar `MDC.put` de `LoggingFilter` el `requestId` queda vacío en el MDC. Con `Mono.just(path).doOnNext(...).flatMap(...)`, el log de entrada corre dentro de `onNext` con `requestId` propagado por `ReactorMdcHook`, y `chain.filter(exchange)` solo se invoca después del log de entrada.

### 3. Cuerpo JSON estático 401 de respaldo en `UnauthenticatedEntryPoint`

- **Decisión:** Encadenar `.onErrorResume(e -> ...)` en `UnauthenticatedEntryPoint.commence(...)` para registrar `log.error("Error serializando la respuesta 401", e)` y responder con status 401, `Content-Type: application/json`, la cabecera `WWW-Authenticate` configurada y un arreglo de bytes UTF-8 preconstruido con `{"errors":[{"code":"UNAUTHENTICATED","description":"Authentication required","field":"authorization"}]}`.
- **Alternativa descartada:** Responder 500 o cuerpo vacío. La respuesta ya corresponde a un rechazo de autenticación y tiene la cabecera `WWW-Authenticate` fijada; un JSON estático sin pasar por `ObjectMapper` preserva la forma común de errores del API y no vuelve a depender del serializador que acaba de fallar.

### 4. Reemplazo de `\r` y `\n` por espacio en `WebExceptionHandler`

- **Decisión:** Añadir un método privado `sanearLog(String texto)` en `WebExceptionHandler` que devuelve `null` si `texto == null` y `texto.replace('\r', ' ').replace('\n', ' ')` en caso contrario, y aplicarlo a todos los argumentos derivados de entrada externa en `log.warn` y `log.error` (`swie.getReason()`, `nfe.getMessage()`, `rse.getReason()`, `mensaje` en `argumentoInvalido` y `ex.getMessage()` en `default`).
- **Alternativa descartada:** Escapar con secuencias `\r`/`\n` literales o usar un `PatternLayout` global en Logback. Reemplazar por espacio mantiene legibles los logs sin introducir caracteres de control ni depender de configuración de Logback que los tests con `ListAppender` no ejecutan.

## Risks / Trade-offs

- [Un log en `LoggingFilter` o en otro `WebFilter` que corra en tiempo de ensamblado o en un `Mono.defer` antes de emitir una señal no tendrá `requestId` en MDC] → `LoggingFilter` no loguea, y `WebConfig.requestLogger()` emite el log de entrada dentro de `Mono.just(path).doOnNext(...).flatMap(...)` para ejecutarse dentro de una señal envuelta por `ReactorMdcHook`.
- [Cobertura de rama global de JaCoCo (90 %)] → Cada rama nueva (`requestId == null`, `anterior != null`, `sanearLog(null)`, `onErrorResume` en `UnauthenticatedEntryPoint`) tiene un test unitario dedicado en el mismo change.
