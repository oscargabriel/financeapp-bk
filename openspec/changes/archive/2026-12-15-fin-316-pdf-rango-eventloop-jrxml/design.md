# Design

## Context

Ver `proposal.md` para la motivación y las decisiones del epic FIN-208. Actualmente:

- `ReportePdfUseCase` solo comprueba `desde.isAfter(hasta)` y delega a `DatosDelResumenPort.datos(usuario, desde, hasta)`, cuyo puente (`DatosDelResumenAdapter`) dispara en paralelo `TransactionReportPort.transactions(...)` y `UserPort.get(usuario)`.
- Dentro de `.flatMap(d -> ...)`, `ReportePdfUseCase` ejecuta `ResumenGeneral.de(...)` y `TextosDelResumen.vista(...)` en el hilo I/O antes de llamar a `GeneradorDePdfPort.resumen(...)`, que cambia a `Schedulers.boundedElastic()`.
- `ResumenJasperAdapter` compila `resumen-general.jrxml` y `resumen-categorias.jrxml` en la primera petición bajo un bloque `synchronized` usando `jasperreports-jdt` en runtime.

## Goals / Non-Goals

**Goals:**
- Rechazar `from < 2000-01-01` y `to > hoy + 1 año` (en la zona del usuario) antes de consultar movimientos o actualizar series, manteniendo la decisión en el módulo `reportes`.
- Ejecutar el armado del resumen, el formateo de textos y el renderizado Jasper juntos en un solo salto a `Schedulers.boundedElastic()`.
- Precompilar las plantillas `.jrxml` a `.jasper` durante el build de Gradle y cargarlas al arranque sin `synchronized` ni `jasperreports-jdt` en producción.

**Non-Goals:**
- Cambiar las reglas de `TransactionReportPort` ni de otros endpoints de reportes.
- Modificar el diseño visual o la estructura de las plantillas `.jrxml`.

## Decisions

### 1. Separar preferencias y movimientos en `DatosDelResumenPort`

`DatosDelResumenPort` pasa a declarar dos operaciones:
- `Mono<PreferenciasDelResumen> preferencias(UUID usuario)` → `PreferenciasDelResumen(ZoneId zona, DateFormat fechas, NumberFormat numeros)`
- `Mono<MovimientosDelResumen> movimientos(UUID usuario, LocalDate desde, LocalDate hasta)` → `MovimientosDelResumen(String monedaBase, List<MovimientoDelResumen> movimientos)`

`ReportePdfUseCase` recibe `Clock` (bean existente de `ClockConfig`). El orden de validación es:
1. Sin I/O: si `desde.isAfter(hasta)` → 400 `VALIDATION_ERROR` en `from` (`error.reporte.fecha-inicial-posterior`). Si `desde.isBefore(LocalDate.of(2000, 1, 1))` → 400 `VALIDATION_ERROR` en `from` (`error.reporte.fecha-inicial-minima`, args `desde`, `2000-01-01`).
2. Lee `datos.preferencias(usuario)` (una sola llamada a `UserPort.get(usuario)`). Calcula `LocalDate maximo = clock.instant().atZone(pref.zona()).toLocalDate().plusYears(1)`. Si `hasta.isAfter(maximo)` → 400 `VALIDATION_ERROR` en `to` (`error.reporte.fecha-final-maxima`, args `hasta`, `maximo`).
3. Solo si todo es válido llama a `datos.movimientos(usuario, desde, hasta)` y ensambla `DatosDelResumen` para `ResumenGeneral.de(...)`.

Alternativas descartadas:
- **Validar en `DatosDelResumenAdapter` (puente)**: viola `AGENTS.md`, donde los puentes solo traducen y las decisiones pertenecen al módulo.
- **Validar después de `datos(usuario, desde, hasta)`**: ejecutaría `TransactionReportPort.transactions` (y `SeriesAlDia.ponerAlDia`) para rangos extremos antes de rechazar `to`, anulando la protección contra DoS.
- **Agregar `zona(UUID)` conservando `datos(...)` con `UserPort.get`**: duplicaría la lectura del perfil del usuario en cada petición válida.

### 2. Un único `Mono.fromCallable(...).subscribeOn(Schedulers.boundedElastic())` en `ReportePdfUseCase`

`GeneradorDePdfPort.resumen(VistaDelResumen vista)` pasa de `Mono<byte[]>` a `byte[]` síncrono. En `ReportePdfUseCase`, una vez recibidos `preferencias` y `movimientos`, se ejecuta un único:

```java
Mono.fromCallable(() -> {
    DatosDelResumen datosCompletos = new DatosDelResumen(
            movs.monedaBase(), pref.zona(), pref.fechas(), pref.numeros(), movs.movimientos());
    TextosDelResumen traducidos = new TextosDelResumen(textos, idioma, pref.fechas(), pref.numeros());
    VistaDelResumen vista = traducidos.vista(ResumenGeneral.de(desde, hasta, datosCompletos));
    return new PdfGenerado(traducidos.archivo(desde, hasta), generador.resumen(vista));
}).subscribeOn(Schedulers.boundedElastic())
```

`ResumenJasperAdapter.resumen(VistaDelResumen)` llena y exporta el PDF de forma síncrona y envuelve cualquier `JRException` en `IllegalStateException`, que `Mono.fromCallable` propaga como señal de error.

Alternativa descartada:
- **Mantener `Mono<byte[]>` con `subscribeOn` en `ResumenJasperAdapter` y agregar otro `subscribeOn` en `ReportePdfUseCase`**: genera un doble salto de scheduler sin beneficio y complica el pipeline.

### 3. Precompilación de `.jrxml` a `.jasper` en Gradle y carga al arranque

Se agrega en `build.gradle`:
- Una configuración `jasperCompiler` con `jasperreports` y `jasperreports-jdt` (versión fija `7.1.0`), sacando `jasperreports-jdt` de `implementation`.
- Una tarea `compilarPlantillasJasper` con entradas `src/main/resources/reportes/*.jrxml` y salida `build/generated/resources/jasper/reportes/*.jasper` que invoca `JasperCompileManager.compileReportToFile` en un `URLClassLoader` con `contextClassLoader` configurado para ECJ.
- `processResources` depende de `compilarPlantillasJasper` e incluye `build/generated/resources/jasper` en los recursos de `main` (conservando los `.jrxml` en el classpath para `EstilosDelResumenTest`).

`ResumenJasperAdapter` carga `/reportes/resumen-general.jasper`, `/reportes/resumen-categorias.jasper` (vía `JRLoader.loadObject(InputStream)`) y `PaletaDeLaGrafica.cargar()` en su constructor, guardándolos en un campo `private final Plantillas plantillas`. Desaparecen `volatile`, `synchronized` y `JasperCompileManager` del runtime.

Alternativa descartada:
- **Compilar `.jrxml` al arranque en el constructor de `ResumenJasperAdapter`**: evita `synchronized` en la primera petición, pero traslada el costo de compilación ECJ a cada cold start de Cloud Run y mantiene `jasperreports-jdt` en la imagen de producción.

## Risks / Trade-offs

- **Cambio de firma en `DatosDelResumenPort` y `GeneradorDePdfPort`** → Solo los implementan `DatosDelResumenAdapter` y `ResumenJasperAdapter` y los prueban sus tests unitarios; `DatosDelResumen` no cambia, por lo que el dominio (`ResumenGeneral`) y `ResumenMother` no se ven arrastrados.
- **Compatibilidad de `URLClassLoader` con Gradle 9.7.1 / Java 25 y ECJ** → Se verifica ejecutando `gradlew build` (incluyendo `ResumenJasperAdapterTest`, que llena y exporta los `.jasper` precompilados) y `bru run` contra el jar/arranque real.
- **Bloqueos en hilos de Reactor (BlockHound)** → `ReportePdfUseCaseTest` comprueba con `Schedulers.parallel()` que ni el cálculo de `ResumenGeneral`/`TextosDelResumen` ni el renderizado corren en hilos no bloqueantes.
