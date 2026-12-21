# Tasks

## 1. Deduplicar consultas concurrentes en ConsultasAlProveedor y ResolveExchangeRateUseCase

Skills: ninguna.

- [x] 1.1 Agregar `private final AtomicReference<Mono<Void>> enVuelo = new AtomicReference<>()` y el método `public Mono<Void> ejecutarSiPuede(Supplier<Mono<Void>> consulta)` (con `enVuelo.updateAndGet(...)`, `Mono.defer(consulta)`, `doOnTerminate(() -> enVuelo.compareAndSet(propio.get(), null))` y `.cache()`) en `src/main/java/com/oscargabriel/financeapp/core/application/usecase/ConsultasAlProveedor.java`. Verificar en `src/test/java/com/oscargabriel/financeapp/core/application/usecase/ConsultasAlProveedorTest.java` con tests que cubran: llamadas concurrentes que comparten una única ejecución en vuelo, liberación al completar, liberación al fallar permitiendo un nuevo intento y retorno vacío sin invocar el supplier cuando `sePuedeConsultar()` es `false`.
- [x] 1.2 Actualizar `guardarDelProveedor(LocalDate hoy)` en `src/main/java/com/oscargabriel/financeapp/core/application/usecase/ResolveExchangeRateUseCase.java` para delegar el refresco en `consultas.ejecutarSiPuede(...)` conservando `anotarFallo()` ante error del proveedor, `anotarExito()` tras guardar y el reintento inmediato tras fallo de `tasas.saveFromUsd(...)`. Verificar en `src/test/java/com/oscargabriel/financeapp/core/application/usecase/ResolveExchangeRateUseCaseTest.java` con tests concurrentes que comprueben que varias llamadas simultáneas disparan una sola llamada a `proveedor.latestFromUsd()`, que tras un fallo del proveedor una petición posterior vuelve a intentar cumplido `tasas.reintento-tras-fallo`, y que tras un error al guardar una petición posterior vuelve a intentar de inmediato.

## 2. Verificación

Skills: ninguna.

- [x] 2.1 Correr `.\gradlew.bat build` y la colección Bruno (`pwsh -NoProfile -File .claude/scripts/verificar-bruno.ps1 -RecargarDatos`) mediante la skill `verificar` y confirmar todos los checks y umbrales de cobertura en verde con los conteos reales.
