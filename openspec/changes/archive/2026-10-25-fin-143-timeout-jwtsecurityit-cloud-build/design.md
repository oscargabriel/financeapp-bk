# Design

## Context

Ver `proposal.md` (*Why*) para el fallo y el reacotado del alcance. Aquí va la investigación, que es
lo que el primer criterio del issue pedía dejar escrito, y las decisiones del diagnóstico.

### Lo que se sabe del fallo

- La suite corre como un solo worker de Gradle, sin paralelismo, con el heap por defecto de Gradle
  (512 MB). Los contextos de Spring quedan en caché: 22 contextos, 5 con Netty en `RANDOM_PORT`.
  Los servidores y los `WebTestClient` comparten los event loops de reactor-netty, que con 2 CPU son
  4 hilos.
- `JwtSecurityIT` es la tercera clase de la suite, tras `FinanceappBkApplicationTests` (el primer
  contexto, unos 10 s en frío) y una clase trivial. `devuelve401ConUnTokenFirmadoPorOtro` es su 24.º
  test. El orden de JUnit sale del hash del nombre del método y es estable, y `JwtSecurityIT` no
  cambió desde el 15-10-2026, tres días antes del fallo: en Cloud Build el orden fue el mismo.
- Las marcas de tiempo de Cloud Logging de ese build muestran una máquina que no iba lenta: la fase
  de tests completa duró unos 71 s, menos que en Docker local con 2 CPU (unos 100 s), y el fallo se
  reportó 27 s después de terminar `testClasses`. El log solo trae la línea del fallo: Gradle usa
  `exceptionFormat = 'short'` y no muestra el stack.
- Cloud Build corre con la máquina por defecto (`cloudbuild.yaml` no fija `machineType`).

### Lo que se probó

Cada corrida es la suite completa (2070 tests), con log de GC y safepoint del worker. La imagen de
Docker repite la etapa de compilación de `deployment/Dockerfile` hasta `./gradlew build`.

| Condición | Corridas | Fallos | Peor pausa (GC o safepoint) | `FirmadoPorOtro` |
|---|---|---|---|---|
| Local, 12 CPU | 1 | 0 | 20 ms | 21 ms |
| Docker, `--cpus=2` | 5 | 0 | 218 ms | 20-27 ms |
| Docker, `--cpus=1` (la JVM elige SerialGC: 8 Full GC) | 2 | 0 | 883 ms | 48-69 ms |
| Docker, 1 CPU compartida con dos procesos que la saturan | 1 | 0 | 2,0 s | 171 ms |
| Docker, `--cpus=2`, BlockHound | 1 | (los propios de BlockHound) | — | — |
| Docker, `--cpus=2`, `responseTimeout` de `JwtSecurityIT` en 1 s | 3 | 1 por corrida | 143 ms | 59 ms |
| Local, `responseTimeout` en 1 s | 3 | 0 | 144 ms | — |

Lo que descarta:

- **El heap y el GC (la hipótesis del issue).** El heap vivo no pasa de unos 130 MB de 512 MB, no hay
  Full GC con 2 CPU, y aun con un tercio de CPU la peor pausa fue de 2 s.
- **Una llamada bloqueante en un event loop.** BlockHound solo encontró `UUID.randomUUID()` en
  `LoggingFilter`, que lee `/dev/urandom`: no bloquea en un kernel ya arrancado. En los tests, el
  boundary de un multipart con `HttpHandlerConnector`, que es lo mismo. Ninguna de las dos explica 10 s.
- **El arranque en frío.** Con el timeout en 1 s, falla en cada corrida con 2 CPU el primer request de
  la clase (`devuelve401ConUnTokenDeOtroEmisor`, de 1,76 s a 1,92 s), con la misma excepción y la
  misma línea que en Cloud Build. Pero ese request pasó en Cloud Build, y el que falló, el 24.º, no
  es frío: su camino es el mismo que el del test anterior.

Conclusión: el 24.º request tarda decenas de milisegundos incluso con la CPU saturada. Para pasar de
10 s, el proceso entero (o la VM) tuvo que detenerse unos 10 s en medio de una máquina que en total
iba rápida. Eso apunta al entorno de Cloud Build, pero no hay evidencia para afirmarlo: la causa
queda abierta, y lo que falta es justamente lo que el log no trae.

## Goals / Non-Goals

**Goals:**

- Que el próximo fallo en Cloud Build diga, en el log del build, si se detuvo el proceso, si fue el
  GC o si se colgó solo el request.

**Non-Goals:**

- Corregir la causa o cambiar los timeouts: no hay causa demostrada (ver *Fuera de alcance* en
  `proposal.md`).
- Diagnosticar fallos de `@BeforeEach`, `@BeforeAll` o de carga de contexto: el fallo que se busca es
  un request dentro del método de test.

## Decisions

### El diagnóstico va en el mensaje de una excepción que envuelve la original

La extensión implementa `TestExecutionExceptionHandler` y relanza un `AssertionError` cuyo mensaje es
el diagnóstico y cuya causa es la excepción original. Con `exceptionFormat = 'full'`, Gradle imprime
el mensaje y la cadena de causas completa.

- *Agregarlo como excepción suppressed*, que conservaría el tipo original: descartado. Se probó en un
  proyecto de Gradle aparte, y con `exceptionFormat = 'full'` Gradle no imprime las suppressed.
- *Escribirlo a stderr*: Gradle no muestra la salida de los tests sin `showStandardStreams`, y
  activarlo vuelca al log del build los logs de Spring de los 2000 tests.

Las `TestAbortedException` (un `assumeTrue` que no se cumple) se relanzan intactas: no son fallos.

### La extensión se registra sola para toda la suite

Por autodetección de JUnit: `META-INF/services/org.junit.jupiter.api.extension.Extension` y
`junit.jupiter.extensions.autodetection.enabled=true` en `junit-platform.properties`, los dos en
`src/test/resources`.

- *`@ExtendWith` en cada `*IT`*: descartado. El próximo fallo puede ser en cualquier test, y un `*IT`
  nuevo lo olvidaría.

### Un hilo vigía en vez del log de GC del worker

Un hilo daemon duerme 100 ms en bucle y anota cuánto se atrasó al despertar. La extensión reinicia
el máximo antes de cada test y lo informa si el test falla, junto con lo que sumaron las pausas de GC
durante el test (`GarbageCollectorMXBean`) y la edad de la JVM.

Cómo se lee: un vigía atrasado unos 10 s con poco GC es el proceso o la VM detenidos fuera de la JVM;
con GC alto, el GC; y un vigía puntual es un request colgado dentro de la app, que el volcado de
hilos ubica.

- *`-Xlog:gc*,safepoint` del worker a un archivo*: descartado. Cloud Build no conserva los archivos
  del build, y a la consola mezclaría miles de líneas en cada build verde.
- *JFR*: el mismo problema, deja un archivo.

### El volcado de hilos solo con una `TimeoutException` en la cadena

`ThreadMXBean.dumpAllThreads`, impreso con `ThreadInfo.toString()`, que corta cada hilo a 8 frames.
Son unos cientos de líneas: está bien para un timeout, pero sería ruido en un fallo de aserción
común, que solo lleva la línea de tiempos.

### Sin secretos en el diagnóstico

Lleva tiempos, nombres de hilos y frames de stack. No lee variables de entorno, propiedades ni
argumentos de la JVM.

## Risks / Trade-offs

- [El fallo no vuelve a ocurrir pronto y el diagnóstico no se ejercita en Cloud Build] → El test
  unitario de la extensión cubre el formato, y la verificación del grupo 3 lo ve en la consola de un
  build real con un test que falla a propósito.
- [El tipo de la excepción cambia a `AssertionError` en el reporte de un test fallido] → La original
  queda como causa, completa. El IDE pierde la vista de diferencias de `AssertionFailedError` en ese
  caso: precio aceptado, porque solo pasa en un test ya rojo.
- [El primer request frío de la suite tiene poco margen] → 1,8 s con 2 CPU y 8,8 s con un tercio de
  CPU, frente a los 10 s del timeout. No es la causa de FIN-142, pero puede ser el próximo fallo; el
  diagnóstico lo mostraría como un vigía puntual con el test en el primer request de la clase. Queda
  fuera de este change (ver `proposal.md`).
