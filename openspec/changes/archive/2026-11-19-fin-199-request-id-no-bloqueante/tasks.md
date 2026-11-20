# Tasks

## 1. Generación sin bloqueo y trazabilidad

Skills de dominio: `java-logging`.

Las rutas Java de este grupo son relativas a `com/oscargabriel/financeapp/` dentro de `src/main/java` o `src/test/java`, según corresponda.

- [x] 1.1 En `compartido/infrastructure/config/logging/LoggingFilterTest.java`, agregar `generaElRequestIdEnUnHiloNoBloqueante` con la invocación diferida del filtro en un hilo no bloqueante de Reactor. En `compartido/support/BloqueosPermitidos.java`, retirar de `applyTo` la excepción de `LoggingFilter.filter` y su comentario. Con el filtro actual, correr el test filtrado en Linux con BlockHound y comprobar el `BlockingOperationError` en la ruta de `UUID.randomUUID()`.
- [x] 1.2 En `LoggingFilterTest.java`, reforzar `dejaUnRequestIdUuidEnLosAtributosDelExchange` para verificar versión 4 y variante IETF. Agregar `incluyeElRequestIdEnUnLogDeBoundedElastic` con el `ReactorMdcHook` real y una señal posterior a `publishOn`, capturando en el hilo emisor el MDC del evento. Verificar que el log se emitió en `boundedElastic` y su ID coincide con el del intercambio. Correr también `generaUnRequestIdDistintoPorPeticion` y `propagaElMismoRequestIdAlContextoReactivoDeLaCadena` para establecer la línea base.
- [x] 1.3 En `compartido/infrastructure/config/logging/LoggingFilter.java`, sustituir la generación dentro de `filter` por un método privado `generarRequestId` que construya el UUID v4 con `ThreadLocalRandom`. Correr `LoggingFilterTest` en Linux con BlockHound y comprobar que el test de generación ahora pasa y que siguen pasando las pruebas de formato, unicidad, contexto y logs.

## 2. Verificación del proyecto

- [x] 2.1 Ejecutar `docker build -f deployment/Dockerfile -t financeapp-bk .` desde la raíz y comprobar que la etapa Linux pasa `./gradlew build --no-daemon` con BlockHound activo y sin la excepción del filtro.
- [x] 2.2 Ejecutar `gradlew build` y la colección `bru run . -r --env local` mediante el flujo `verificar`, contra la app local y con los datos de prueba recargados. Registrar los conteos reales de tests, requests y aserciones.
