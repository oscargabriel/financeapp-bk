# Tasks

Criterios del issue (reacotados en `proposal.md`) y dónde se cubren:

- Investigación escrita en `design.md`: ya está en el change.
- Corrección y su explicación en `docs/despliegue.md`: 2.2.
- El log de Cloud Build trae stack completo y duración, sin secretos: 1.1 a 1.3, 2.1 y 3.1.
- La suite en verde varias veces seguidas en las condiciones de la reproducción: 3.2.
- `gradlew build` y `bru run` en verde: 3.3.

## 1. Diagnóstico de fallos en la suite

Sin skills de dominio: es soporte de pruebas, no toca nada de la tabla.

- [x] 1.1 `VigiaDePausas` en `src/test/java/com/oscargabriel/financeapp/compartido/support/VigiaDePausas.java`: un hilo daemon `vigia-de-pausas` que duerme 100 ms en bucle y anota con `anotar(long retrasoNanos)` cuánto se atrasó al despertar; `reiniciar()` vuelve el máximo a cero y `maximoMs()` lo devuelve. Una sola instancia compartida, `VigiaDePausas.compartido()`, que arranca el hilo la primera vez que se pide. Verifica `VigiaDePausasTest` (`anotarGuardaElMayorRetraso`, `reiniciarVuelveElMaximoACero`).
- [x] 1.2 `DiagnosticoDeFallos` en `src/test/java/com/oscargabriel/financeapp/compartido/support/DiagnosticoDeFallos.java`, que implementa `BeforeTestExecutionCallback` y `TestExecutionExceptionHandler`. Constructor público sin argumentos con `VigiaDePausas.compartido()` (lo exige la autodetección) y otro que recibe el vigía para el test. `beforeTestExecution` guarda `System.nanoTime()`, la suma de `getCollectionCount()` y `getCollectionTime()` de los `GarbageCollectorMXBean` y reinicia el vigía. `handleTestExecutionException` relanza intacta una `TestAbortedException`; con cualquier otra lanza `new AssertionError(diagnostico, original)`, donde `diagnostico` es una línea con la duración del método en ms, la edad de la JVM (`RuntimeMXBean.getUptime()`), las pausas de GC y los ms de GC desde el inicio del test y el retraso máximo del vigía. Si en la cadena de causas hay una `java.util.concurrent.TimeoutException`, agrega un volcado de `ThreadMXBean.dumpAllThreads(false, false)` impreso con `ThreadInfo.toString()`. Verifica `DiagnosticoDeFallosTest`: `unFalloComunSaleEnvueltoConLosTiemposYSinVolcado` (la causa es la original, el mensaje trae la duración y el retraso del vigía, y no trae volcado), `unTimeoutEnLaCadenaAgregaElVolcadoDeHilos` (`IllegalStateException` con causa `TimeoutException`, como la de `WebTestClient`; el mensaje nombra el hilo actual) y `unTestAbortadoSeRelanzaIntacto` (la misma instancia).
- [x] 1.3 Registro por autodetección: `src/test/resources/META-INF/services/org.junit.jupiter.api.extension.Extension` con `com.oscargabriel.financeapp.compartido.support.DiagnosticoDeFallos`, y `src/test/resources/junit-platform.properties` con `junit.jupiter.extensions.autodetection.enabled=true`. Verifica 3.1, donde un test sin `@ExtendWith` sale con el diagnóstico.

## 2. Gradle y documentación

Sin skills de dominio.

- [x] 2.1 `build.gradle`, bloque `tasks.named('test')`: `testLogging { exceptionFormat = 'full'; events 'failed' }`, con un comentario que diga por qué (FIN-143: con el formato corto, el log de Cloud Build solo traía la línea del fallo). Verifica 3.1.
- [x] 2.2 `docs/despliegue.md`, subsección nueva `### Un test rojo en Cloud Build` al final de `## Pipeline`, antes de `### La imagen`: dónde aparece el fallo en el log del build, qué dice la línea del diagnóstico y cómo se lee (vigía atrasado con poco GC: el proceso o la VM se detuvieron fuera de la JVM; GC alto: el GC; vigía puntual: un request colgado, que el volcado ubica). Qué hacer en cada caso: reintentar el build; si las pausas del entorno se repiten, decidir con el usuario una máquina fija en `options.machineType` de `deployment/cloudbuild.yaml`, que tiene su propio costo; si es un request colgado, un issue con el volcado. Nombra FIN-143 y remite al `design.md` archivado para la investigación. Se verifica leyéndolo contra el diagnóstico real de 3.1.
- [x] 2.3 `AGENTS.md`, sección *Tests*: una línea que diga que `DiagnosticoDeFallos` se aplica sola a toda la suite y envuelve en un `AssertionError` con tiempos (y volcado de hilos si hubo timeout) la excepción de cada test que falla, con la original como causa, para que nadie la confunda con un error del test. Se verifica leyéndola.

## 3. Verificación

- [x] 3.1 Un test temporal, sin `@ExtendWith`, que hace `Mono.never().block(Duration.ofMillis(100))` (la misma `IllegalStateException` con causa `TimeoutException` de `WebTestClient`), corrido con `.\gradlew.bat test --tests "*<ClaseTemporal>*"`. La consola de Gradle tiene que mostrar el `AssertionError` con la línea de tiempos, el volcado de hilos y la cadena `Caused by` hasta la `TimeoutException`, y ningún valor de configuración ni secreto (buscar en la salida `secret`, `password`, `token`). Se borra el test después y se anota en el reporte lo que mostró la consola.
- [x] 3.2 La suite completa tres veces seguidas en verde con 2 CPU, como Cloud Build: una imagen con la etapa de compilación de `deployment/Dockerfile` hasta `COPY src src` y `CMD ./gradlew build --no-daemon`, escrita fuera del repo (el `.dockerignore` de la raíz deja entrar solo lo que esa etapa copia), y `docker run --rm --cpus=2 --memory=4g` tres veces. Se anotan los tres conteos.
- [x] 3.3 `verificar`: `gradlew build` y `bru run . -r --env local` en verde, con los conteos reales.
