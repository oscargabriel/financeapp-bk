# Tasks

Rutas de Java relativas a `src/main/java/com/oscargabriel/financeapp/` y
`src/test/java/com/oscargabriel/financeapp/`. Sin cambios en `bruno/` ni en `bruno-personal/`: el stub
del asistente no pasa por `GeminiAssistantAdapter` y ningún endpoint cambia.

## 1. El adapter reintenta una vez dentro del tope total

Skills: `java-exceptions` (la cadena reactiva de errores de `interpretar` gana `retryWhen`).

- [x] 1.1 `ia/infrastructure/adapter/out/assistant/GeminiAssistantAdapterTest.java`, el Gemini falso
  (`levantarGeminiFalso`): `servidor.setExecutor(Executors.newCachedThreadPool())`, y una cola
  `ConcurrentLinkedQueue<Guion>` con `record Guion(int status, long demoraMs, String cuerpo)`. Cada
  petición toma el siguiente guion y, con la cola vacía, usa `status`, `respuesta` y `demoraMs` como
  hoy. Se agrega `cuerpos`, una `List<String>` sincronizada con cada cuerpo recibido, junto a
  `cuerpoRecibido`. `adapterCon(Duration)` pasa a `adapterCon(Duration total, Duration intento)`;
  `adapter()` usa 5 s y 5 s. `unaRespuestaQueNoLlegaATiempoEsUn502` pasa a 200 ms y 200 ms y
  `StubAssistantAdapterTest`, línea 204, suma `"asistente.gemini.timeout-intento=1s"`. Verifica: la
  clase compila y sus tests de hoy siguen en verde con `.\gradlew.bat test --tests "*GeminiAssistantAdapterTest"`
  (después de 1.3 para el constructor).
- [x] 1.2 Tests nuevos en `GeminiAssistantAdapterTest`, escritos antes de 1.3 y fallando porque hoy
  hay una sola petición. Uno por escenario de *Falla del modelo* de la delta:
  `un503SeReintentaYDevuelveLaSegundaRespuesta` (guion 503 y después una llamada a
  `consultar_saldo`; decisión de saldo, `peticiones` en 2 y los dos `cuerpos` iguales);
  `unIntentoLentoSeCortaYElReintentoResponde` (intento 300 ms, total 2 s, guion de 1000 ms y después
  una respuesta inmediata; sale la segunda);
  `unErrorDeGeminiEsUn502`, que pasa a afirmar `peticiones` en 2;
  `un400NoSeReintenta` (502, `peticiones` en 1); `unCuerpoIlegibleEsUn502`, que pasa a afirmar
  `peticiones` en 1; `elReintentoNoPasaDelTopeTotal` (total 700 ms, intento 600 ms, guion 503
  inmediato y después uno de 2000 ms; 502 `EXTERNAL_SERVICE_ERROR`, verificado con
  `StepVerifier...verify(Duration.ofSeconds(2))`); y `elLogDelReintentoNoLlevaDatosDelUsuario`
  (guion 503 con `detalle interno de google` y después una respuesta válida; un evento contiene
  `status=503` y `se reintenta`, y ninguno contiene `CLAVE`, `TEXTO`, el detalle, `Nequi` ni el
  prompt, como en `elLogDeUnaFallaNoLlevaLaClaveElPromptElTextoNiElCuerpo`). Verifica: los nuevos
  fallan por la razón correcta (una sola petición o un 502 en vez de la decisión).
- [x] 1.3 `ia/infrastructure/adapter/out/assistant/GeminiAssistantAdapter.java`: el constructor
  recibe `@Value("${asistente.gemini.timeout-intento}") Duration intento` después de `timeout`.
  `interpretar` arma `cuerpo(mensaje, contexto)` una sola vez dentro del `Mono.defer` externo y
  encadena: `llamada(cuerpo).timeout(intento)` (el `post().uri().contentType().bodyValue().retrieve().bodyToMono(String.class)`
  de hoy, en un `Mono.defer` para que el reintento vuelva a suscribirse),
  `.retryWhen(Retry.fixedDelay(1, ESPERA_REINTENTO).filter(GeminiAssistantAdapter::reintentable).doBeforeRetry(s -> log.warn("{}, se reintenta", motivo(s.failure()))).onRetryExhaustedThrow((spec, senal) -> senal.failure()))`,
  `.timeout(timeout)`, `.map(this::decision)` y el `onErrorMap` de hoy. Constante
  `ESPERA_REINTENTO = Duration.ofMillis(500)`. `reintentable(Throwable)` según *Qué se reintenta* de
  `design.md`: `TimeoutException`, `WebClientRequestException` y `WebClientResponseException` con
  `getStatusCode().is5xxServerError()`. `motivo(Throwable)` devuelve `Gemini respondio status=N` o
  `Gemini fallo: <SimpleName>`, y `noDisponible` lo usa en su `log.warn`. El javadoc de la clase suma
  una línea con el reintento (design.md de FIN-164). Verifica: `.\gradlew.bat test --tests "*GeminiAssistantAdapterTest"`
  en verde, con los tests de 1.2.
- [x] 1.4 Configuración. `src/main/resources/application.yaml`, bloque `asistente.gemini`:
  `timeout: ${GEMINI_TIMEOUT:30s}` y `timeout-intento: ${GEMINI_TIMEOUT_INTENTO:15s}`, con el
  comentario del bloque diciendo que el primero es el tope total con el reintento (FIN-164).
  `src/test/resources/application.yaml`: `timeout-intento: 2s` junto a `timeout: 2s`. En
  `compartido/infrastructure/config/CloudRunConfigTest.java`, después de
  `elAsistenteUsaGeminiContraLaApiDeGoogle`, el test
  `losTiemposDeGeminiSon30Y15SegundosYLosCambianLasVariables`, con el patrón de
  `laConversacionVenceA10MinutosYLoCambiaLaVariable`: `30s` y `15s` sin variables; `45s` y `20s` con
  `GEMINI_TIMEOUT` y `GEMINI_TIMEOUT_INTENTO`. Cubre *Tiempos del modelo configurables*. Verifica:
  `.\gradlew.bat test --tests "*CloudRunConfigTest"` en verde. `deployment/Dockerfile` no cambia:
  las dos propiedades tienen default.

## 2. El modelo local y la documentación

Sin skills de dominio.

- [x] 2.1 `src/main/resources/application-local.yaml` y `application-prod.yaml` (no versionados, en
  la máquina): `model: ${GEMINI_MODEL:gemini-3.5-flash-lite}`, y sin la línea
  `timeout: ${GEMINI_TIMEOUT:…}` de `asistente.gemini`, que pisaba el tope total (20 s en el local,
  50 s en el prod): así heredan los 30 s y 15 s de `application.yaml`. Lo destapó la corrida de 3.1.
  Si el cambio en esos archivos queda bloqueado, pedirle al usuario que lo haga. Verifica:
  `Select-String -Path src/main/resources/application-local.yaml,src/main/resources/application-prod.yaml -Pattern 'model:|GEMINI_TIMEOUT'`
  muestra 3.5 en los dos y ningún `GEMINI_TIMEOUT`.
- [x] 2.2 `AGENTS.md`, bloque yaml de `application-local.yaml`: el comentario de `model:` pasa a
  `local y el servicio usan gemini-3.5-flash-lite (FA-100, FIN-164)`. Verifica: `grep -n "3.1-flash" AGENTS.md`
  no da nada.
- [x] 2.3 `docs/despliegue.md`, *Variables en texto plano*. Fila `GEMINI_MODEL`: «En local se usa
  `gemini-3.1-flash-lite`» pasa a «Desde FIN-164 (24-10-2026) el local usa el mismo: 3.1 daba 503 y
  colas de hasta 39 s». Fila `GEMINI_TIMEOUT`: es el tope total con el reintento, y el default de
  `application.yaml` ya es 30 s (FIN-164). Párrafo nuevo después de `ASISTENTE_CONVERSACION_VENCE`:
  `GEMINI_TIMEOUT_INTENTO` no se define, vale `15s`, y es el tope de cada uno de los dos intentos;
  se ajusta sin desplegar si las corridas con varios archivos se cortan seguido. Verifica: lectura
  de las dos filas y el párrafo.
- [x] 2.4 `docs/api/asistente.md`, línea 324, fila del 502: «El modelo falló o no respondió a tiempo
  aun después de un reintento que hace el back; la respuesta llega como mucho a los 30 s. No se
  registró nada: se puede reintentar». Verifica: lectura de la fila. El front trae el contrato con
  `npm run sincronizar-contrato`.

## 3. Corrida contra Gemini real

Sin skills de dominio. El agente no puede leer `bruno/.env`: el token de `dev@` lo saca el usuario
con `!` (ver *La corrida* de `docs/verificaciones-manuales.md`) y lo deja en un archivo fuera del
repo.

- [x] 3.1 Con el jar de la rama (`.\gradlew.bat bootJar`), perfil `local`, puerto 8082 y
  `ASISTENTE_PROVEEDOR=gemini`, con el modelo de 2.1 y los defaults nuevos: tres ciclos de arrancar
  la app, mandar «Gaste 20mil en la sex Shop con visa gold» tres veces y apagarla. Se apaga matando
  el proceso que escucha en 8082, no el `java` lanzado: el de `javapath` es un lanzador. Criterio 2:
  ningún primer envío responde 502. Después, un ciclo igual con `GEMINI_MODEL=gemini-3.1-flash-lite`,
  para ver en el log `se reintenta` y cuántos 503 se salvaron. Descartar los grupos que se creen
  (`POST /api/transactions/groups/{id}/reject`).
- [x] 3.2 `docs/verificaciones-manuales.md`, sección nueva *El primer mensaje contra Gemini* después
  de *La cuenta que nombra el usuario contra Gemini*: cuándo correrla (al tocar los tiempos o el
  reintento de `GeminiAssistantAdapter`, o al cambiar `GEMINI_MODEL`), el procedimiento de 3.1 y una
  tabla con los tiempos del 24-10-2026 de antes (las mediciones de `design.md`, resumidas) y de
  después (3.1). En *La corrida*, el párrafo de «Los tiempos son lo que más hay que vigilar» pasa a
  30 s totales y 15 s por intento. En *La cuenta que nombra el usuario contra Gemini*, el párrafo
  del final («El primer mensaje se acerca al límite…») remite a la sección nueva. Criterio 3.
  Verifica: lectura de la sección.

## 4. Verificación

- [x] 4.1 `.\gradlew.bat build` en verde, con el umbral de cobertura (85 % de línea y 90 % de rama),
  y los conteos de tests reales.
- [x] 4.2 `pwsh -NoProfile -File .claude/scripts/verificar-bruno.ps1 -RecargarDatos` en verde (la
  colección entera, saldos y refresh tokens), con los conteos reales.
