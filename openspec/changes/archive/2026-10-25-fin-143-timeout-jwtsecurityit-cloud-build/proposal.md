# Proposal

Origen: FIN-143, del epic FIN-13 (Despliegue y operación). Lo abrió FIN-142: un build de Cloud Build
de la promoción falló en `./gradlew build` con un solo test rojo, `JwtSecurityIT >
devuelve401ConUnTokenFirmadoPorOtro()`, por `TimeoutException` en `JwtSecurityIT.java:404`
(`responseTimeout` de 10 s). Se reintentó y pasó.

## Why

La investigación que pedía el issue está hecha y su resultado está en `design.md`: en 17 corridas de
la suite fuera de Cloud Build (local, Docker con 2 y 1 CPU, CPU saturada, BlockHound y timeout
bajado a 1 s) el fallo no se reproduce, y el test que falló tarda de 20 ms a 171 ms en las peores
condiciones. La causa no está en el código ni en la memoria del worker de tests: para pasar de 10 s
en ese punto, el proceso entero tuvo que detenerse, y eso solo se puede demostrar con datos de Cloud
Build. Hoy el log de Cloud Build trae una sola línea por fallo, sin stack, sin duración y sin nada
que diga si el proceso se detuvo, así que la próxima vez que pase tampoco habrá con qué decidirlo.

**Alcance reacotado con el usuario (25-10-2026).** Ante la falta de reproducción, el usuario eligió
que este change deje escrita la investigación y agregue el diagnóstico, en vez de seguir buscando
la causa con corridas en Cloud Build. Eso cambia dos criterios del issue:

- *La causa queda identificada con evidencia* pasa a: la investigación y lo que descarta quedan en
  `design.md`, y la causa queda abierta hasta que el fallo vuelva a ocurrir con el diagnóstico de
  este change.
- *La corrección ataca esa causa* pasa a: no hay corrección de la causa y el `responseTimeout` no se
  toca. Lo que se entrega es el diagnóstico, y `docs/despliegue.md` explica cómo leerlo y qué hacer
  según lo que diga.

## What Changes

- El log del build trae, para cada test que falle, el stack completo con sus causas
  (`testLogging` con `exceptionFormat = 'full'` en `build.gradle`).
- Una extensión de JUnit que se registra sola para toda la suite agrega al fallo de cada test una
  línea con la duración del método, la edad de la JVM, las pausas de GC que hubo durante el test y
  el retraso máximo de un hilo vigía que duerme 100 ms en bucle. Si en la cadena de causas hay una
  `TimeoutException`, agrega además un volcado de hilos. Con eso un fallo como el de FIN-142 dice si
  se detuvo el proceso entero (el vigía también se atrasa), si fue el GC, o si se colgó solo el
  request.
- `docs/despliegue.md` explica cómo leer ese diagnóstico en el log de Cloud Build y qué hacer en
  cada caso.
- El diagnóstico no publica secretos: lleva tiempos, nombres de hilos y frames de stack, nunca
  variables de entorno ni propiedades.

## Capabilities

### New Capabilities

Ninguna.

### Modified Capabilities

Ninguna: el change es de herramientas de prueba y documentación, y no altera el comportamiento del
sistema (`skip_specs: true`).

## Fuera de alcance

- Subir el `responseTimeout` de los `*IT` o cambiar la máquina de Cloud Build: sin evidencia de la
  causa, sería tapar el síntoma. `docs/despliegue.md` deja la máquina como opción a decidir si el
  diagnóstico muestra pausas del entorno que se repiten.
- Lanzar corridas de reproducción en Cloud Build: descartado por el usuario en favor de este alcance.
- El margen del primer request frío de la suite (ver *Riesgos* en `design.md`): el primer request a
  un servidor Netty real tarda 1,8 s con 2 CPU y 8,8 s con un tercio de CPU. No es la causa del
  fallo de FIN-142, que fue en el 24.º request, pero es el siguiente candidato a pasar de 10 s. Si
  se quiere atacar, va en un issue propio.

## Impact

- `build.gradle`: el bloque `tasks.named('test')` gana `testLogging`.
- Tests: dos clases nuevas en `src/test/java/.../compartido/support/`, su test, y el registro por
  autodetección en `src/test/resources/`. No cambia código de `src/main`, ni la cobertura que mide
  JaCoCo, ni el API.
- `docs/despliegue.md`: una subsección nueva en *Pipeline*.
- Decisiones del epic FIN-13: ninguna de sus `## Decisiones` toca la suite ni el pipeline de
  compilación; el change no choca con ellas.
