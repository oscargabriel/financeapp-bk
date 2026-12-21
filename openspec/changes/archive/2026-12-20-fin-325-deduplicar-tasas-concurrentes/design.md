# Design

## Context

Ver `proposal.md` para el problema y alcance. Actualmente `ConsultasAlProveedor` guarda en memoria un `AtomicReference<Intentos>` con el último día exitoso y el instante del último fallo, y `ResolveExchangeRateUseCase.guardarDelProveedor(LocalDate hoy)` verifica `consultas.sePuedeConsultar()` antes de llamar a `proveedor.latestFromUsd()`, guardar las monedas activas con `tasas.saveFromUsd(...)` y anotar éxito o fallo. No existe coordinación para peticiones simultáneas mientras una consulta está en curso.

## Goals / Non-Goals

**Goals:**
- Garantizar atómicamente que peticiones concurrentes compartan un único `Mono<Void>` en vuelo hacia el proveedor, sin bloqueos en hilos de Reactor (compatible con BlockHound).
- Garantizar que al completarse o fallar el refresco, `enVuelo` quede liberado antes de que los suscriptores reciban la señal terminal, preservando las reglas de `anotarExito()`, `anotarFallo()` y error al guardar.
- Mantener cobertura completa de líneas y ramas en las clases tocadas.

**Non-Goals:**
- Bloqueo distribuido entre múltiples instancias.
- Caché en memoria de los valores de tasas (las tasas siguen persistidas y leídas desde PostgreSQL).

## Decisions

### 1. Coordinar el vuelo dentro de `ConsultasAlProveedor` mediante `ejecutarSiPuede(Supplier<Mono<Void>>)`

`ConsultasAlProveedor` ya concentra el estado en memoria de las consultas al proveedor (`AtomicReference<Intentos>`, `Clock`, `TasasProperties`). Agregar `private final AtomicReference<Mono<Void>> enVuelo = new AtomicReference<>()` y exponer `Mono<Void> ejecutarSiPuede(Supplier<Mono<Void>> consulta)` mantiene toda la sincronización en un único componente y no cambia la firma del constructor generado por `@AllArgsConstructor` (Lombok ignora campos `final` ya inicializados). `ResolveExchangeRateUseCase.guardarDelProveedor(LocalDate hoy)` delega el pipeline actual a `consultas.ejecutarSiPuede(...)`.

- **Alternativa descartada:** mantener `enVuelo` dentro de `ResolveExchangeRateUseCase` y dejar `sePuedeConsultar()` separado en `ConsultasAlProveedor`. Se descartó porque parte la lógica de concurrencia en dos clases y abre una ventana entre consultar `sePuedeConsultar()` y publicar el `Mono` en vuelo.

### 2. Publicación atómica con `enVuelo.updateAndGet(...)` + `Mono.defer` + `cache()`

Dentro de `ejecutarSiPuede`, un `Mono.defer` llama a `enVuelo.updateAndGet(...)`:
- si `actual != null`, devuelve `actual` (se suma a la consulta en curso);
- si `!sePuedeConsultar()`, devuelve `null` (el método retorna `Mono.empty()`);
- en otro caso, construye un `Mono<Void>` frío `Mono.defer(consulta).doOnTerminate(...).cache()` y lo publica atómicamente.

Porque el `Mono` es frío (`Mono.defer(consulta)`), reintentos internos de CAS en `updateAndGet` no ejecutan `consulta.get()` ni llaman al proveedor; solo el `Mono` ganador recibe suscripción. `cache()` comparte esa única suscripción entre todos los suscriptores concurrentes.

- **Alternativa descartada:** comprobar `enVuelo.get() == null` y luego hacer `compareAndSet(null, nuevo)` con lectura de respaldo del ganador. Se descartó porque deja una carrera si el hilo ganador termina antes de que el perdedor lea `enVuelo.get()` y agrega ramas de contención difíciles de ejercitar en JaCoCo.

### 3. Liberar `enVuelo` en `doOnTerminate` antes de `cache()`, no en `doFinally`

El `Mono` creado guarda su propia referencia en un `AtomicReference<Mono<Void>> propio` y ejecuta `enVuelo.compareAndSet(propio.get(), null)` en `doOnTerminate` antes de `.cache()`. En Project Reactor, `doOnTerminate` corre después de los callbacks internos de `consulta` (`anotarExito()` / `anotarFallo()`) y *antes* de entregar `onComplete`/`onError` a `cache()` y a los suscriptores. Así, cuando cualquier hilo observa la terminación o el error, `enVuelo` ya está en `null` y `intentos` ya está actualizado, sin ventana de carrera para el siguiente intento. Como `Mono.cache()` no cancela su upstream al cancelarse un suscriptor downstream, no se agrega `doOnCancel` (sería código muerto).

- **Alternativa descartada:** `doFinally`. Se descartó porque en Reactor corre *después* de propagar `onComplete`/`onError` al downstream, permitiendo que una petición inmediata tras un fallo reciba todavía el `Mono` fallido en `enVuelo`.

## Risks / Trade-offs

- **Despliegue multi-instancia** → cada instancia deduplica únicamente en su memoria local; aceptado en el alcance de FIN-325.
- **Cancelación de un suscriptor mientras el refresco está en vuelo** → `cache()` mantiene viva la consulta única hasta su terminación, donde `doOnTerminate` libera `enVuelo` y evita dejar el estado bloqueado.
