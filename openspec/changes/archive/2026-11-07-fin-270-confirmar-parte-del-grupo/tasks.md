# Tasks

Mapa de esta implementación (paquete base `com.oscargabriel.financeapp`, tests en el mismo paquete bajo
`src/test/java`). Los números de línea son los de `dev` en a825da8.

- `ia/application/usecase/AssistantUseCase` (832 líneas): campos `:86-98` (`correcciones` es el
  `PendingCorrectionPort`); `atender` `:101-125`; `grupoVigente` `:139-147`; `numerados` `:150-167`;
  `recordar` `:192-216` (rama de `CorregirMovimientos` `:194-203`); `GrupoVigente` `:222`; `ejecutar`
  `:226-239`; `corregir` `:356-373`; `Corregido` `:376`; `resolver(CorregirMovimiento…)` `:385-417`;
  `objetivos` `:423-444`; `numero` `:446`; `cual` `:454`; `noPendiente` `:458`; `numerosPendientes`
  `:463`; `rechazo` `:488-495`; `mensajeCorregido` `:498-504`; `descripciones` `:682-687`; `Aclaracion`
  `:730`. Se prueba con `AssistantUseCaseTest` (Mockito).
- `ia/domain/model/AssistantDecision`: `CorregirMovimientos(correcciones)` y `CorregirMovimiento` con
  `sinCambios()`/`soloCuotas()`. `ia/domain/model/PendingCorrection` (un `PATCH`, con `sinCampos()`).
- `ia/domain/port/out/PendingCorrectionPort.correct(userId, List<PendingCorrection>)`;
  `ia/domain/exceptions/CorreccionRechazadaException(posicion, causa)`.
- `puente/CorreccionDelAsistenteAdapter` (`TransactionalOperator` propio, constructor de paquete para el
  test) y `CorreccionDelAsistenteAdapterTest`. Del core: `PendingApprovalPort.rejectBatch(userId, ids)`
  (`Mono<Void>`, todo o nada) y `approveBatch(userId, ids)` (`Mono<PendingBatchApproval(approved,
  failed)>`, `FailedApproval(id, List<DomainError> errors)`); `DomainError` es de `compartido`.
- `ia/infrastructure/adapter/out/assistant/FuncionesDelAsistente`: `CORREGIR` `:18`, `existe` `:27`,
  `decision(List<Llamada>)` `:38-56`, `correccion` `:75`, `texto` `:107`. `GeminiAssistantAdapter`:
  `CORREGIR_MOVIMIENTO` `:57`, `funcionesSinGrupo` `:89-91`, elección de funciones `:139`.
  `StubAssistantAdapter` parsea toda función que `existe` conoce: no cambia.
- `src/main/resources/asistente/`: `funciones.json` (`corregir_movimiento` `:66`), `grupo-recordado.txt`
  (las viñetas tras `{movimientos}`), `instrucciones.txt` (regla 1, `:5-7`).
- `messages.properties` y `messages_en.properties`: las `asistente.correccion.*` en `:298-305`; los textos
  nuevos van debajo, con la tabla de `design.md`, decisión 5.
- El bot no cambia: `AtenderUpdateUseCase.respuesta` `:150-153` ya saca sin teclado una `Correccion` sin
  movimientos (`AtenderUpdateUseCaseTest.unaCorreccionSinMovimientosSaleSinTeclado`) y
  `TextosDelBot.correccion` deja solo el mensaje (`TextosDelBotTest.unaCorreccionSinMovimientosEsSoloElMensaje`).
- `bruno/assistant/`: último `seq` 166; el usuario de `{{tokenAsistente}}` tiene `Efectivo` (`CASH`), `Visa`
  (`CREDIT` con corte y pago) y la categoría `Mercado`. `corregir-registro.yml` (seq 139) es el molde de un
  registro por el stub (`crear_movimiento {json}` por línea) y `corregir-tras-aprobar.yml` el de una
  respuesta `UPDATE_TRANSACTIONS`. `categoria-temporal.yml` / `borrar-categoria-temporal.yml` /
  `confirmar-categoria-borrada.yml` (seq 48-52) son el molde de la categoría borrada; `cuotas-confirmar.yml`
  el de comprobar la compra en cuotas. `bruno/telegram/`: último `seq` 93; Ana (chat 777001) está
  vinculada; `webhook-corrige-registra.yml`, `webhook-corrige-monto.yml`, `webhook-corrige-confirmar.yml` y
  `pendientes-tras-confirmar-corregido.yml` (seq 88-93) son los moldes.

## 1. Las funciones y la decisión

Skills: `java-architect`, `integracion-llm`.
Arrastra: `AssistantDecision.CorregirMovimientos`, usado en 6 archivos (`AssistantUseCase`,
`FuncionesDelAsistente` y los tests `AssistantUseCaseTest`, `GeminiAssistantAdapterTest`,
`StubAssistantAdapterTest`).

- [x] 1.1 Tests primero, fallando. `StubAssistantAdapterTest`: «confirmar_movimientos {"numeros":[1,3]}» da
  `ActuarSobreElGrupo` con una confirmación de `numeros` `["1","3"]` y `excepto` vacío;
  «descartar_movimientos {"excepto":[2]}» da un descarte sin `numeros` y con `excepto` `["2"]`; un número
  suelto (`"numeros":2`) cuenta como lista de uno; «corregir_movimiento {…}» y «confirmar_movimientos {}» en
  dos líneas dan una sola decisión con la corrección y la confirmación; con un `crear_movimiento` en la
  respuesta gana el alta. `GeminiAssistantAdapterTest`: sin grupo la petición no declara
  `corregir_movimiento`, `confirmar_movimientos` ni `descartar_movimientos`; con grupo declara las tres; la
  sección del grupo trae las viñetas nuevas.
- [x] 1.2 `AssistantDecision`: `CorregirMovimientos` pasa a `ActuarSobreElGrupo(List<CorregirMovimiento>
  correcciones, List<Seleccion> confirmaciones, List<Seleccion> descartes)` con
  `Seleccion(List<String> numeros, List<String> excepto)` (listas vacías, no `null`); se actualizan sus
  usos. `FuncionesDelAsistente`: constantes `CONFIRMAR`/`DESCARTAR`, `existe` las conoce, `decision` junta
  las tres familias en orden, `seleccion(args)` y `numeros(args, campo)` (arreglo o número suelto, como
  textos con `texto`).
- [x] 1.3 `funciones.json`: `confirmar_movimientos` y `descartar_movimientos` tras `corregir_movimiento`,
  con `numeros` y `excepto` (`array` de `integer`, opcionales; descripciones de `design.md`, decisión 1).
  `GeminiAssistantAdapter`: `funcionesSinGrupo` filtra un conjunto con las tres. `grupo-recordado.txt`: las
  dos viñetas de la decisión 6; `instrucciones.txt`, regla 1.
- [x] 1.4 Verificar: `.\gradlew.bat test --tests "*StubAssistantAdapterTest" --tests
  "*GeminiAssistantAdapterTest" --tests "*AssistantUseCaseTest"`.

## 2. El puerto y el puente

Skills: `java-architect`, `java-exceptions`.
Arrastra: `PendingCorrectionPort`, usado en 4 archivos; `CorreccionDelAsistenteAdapter`, en 2.

- [x] 2.1 `git mv` de `PendingCorrectionPort` a `GroupChangesPort` y de `CorreccionDelAsistenteAdapter` (y su
  test) a `CambiosDelGrupoAdapter`. Modelos nuevos en `ia/domain/model`: `GroupChanges(List<PendingCorrection>
  correcciones, List<UUID> descartar, List<UUID> confirmar)`, `GroupOutcome(List<FailedConfirmation>
  failed)` y `FailedConfirmation(UUID transactionId, List<DomainError> errors)`. Excepción nueva
  `ia/domain/exceptions/DescarteRechazadoException(DomainException causa)`, como
  `CorreccionRechazadaException`.
- [x] 2.2 Tests primero, fallando, en `CambiosDelGrupoAdapterTest`: corrige, descarta y confirma en ese
  orden dentro del `TransactionalOperator` (`InOrder`); sin descartes no llama `rejectBatch` y sin
  confirmaciones no llama `approveBatch` (devuelve `failed` vacío); el `failed` de `approveBatch` llega como
  `FailedConfirmation` con los mismos `DomainError` (un caso con `INSUFFICIENT_FUNDS`, uno con
  `INVALID_STATE` en `accountId` y otro en `categoryId`); un `DomainException` de `rejectBatch` sale como
  `DescarteRechazadoException` y no llama `approveBatch`; uno de una corrección sigue saliendo como
  `CorreccionRechazadaException` con su posición y no llama a los otros dos. Los tests existentes de la
  corrección siguen.
- [x] 2.3 `GroupChangesPort.apply(UUID userId, GroupChanges cambios)` → `Mono<GroupOutcome>`;
  `CambiosDelGrupoAdapter` recibe además `PendingApprovalPort` (en los dos constructores) y arma la cadena
  de `design.md`, decisión 3.
- [x] 2.4 Verificar: `.\gradlew.bat test --tests "*CambiosDelGrupoAdapterTest" --tests "*ArquitecturaTest"`.

## 3. Confirmar y descartar en el caso de uso

Skills: `bruno-cli`.

- [x] 3.1 Bruno primero, fallando contra la app sin el cambio, en `bruno/assistant/` desde `seq` 167:
  `confirmar-registro.yml` (cuatro gastos por el stub: 1 «Pan confirmar» 10000 en Efectivo, 2 «Leche
  confirmar» 20000 en Efectivo, 3 «Zapatos confirmar» 300000 en la Visa con `cuotas` 3, 4 «Imposible
  confirmar» 999999999 en Efectivo); `confirmar-uno-y-tres.yml` (`numeros [1,3]` → `UPDATE_TRANSACTIONS`
  con los números 2 y 4); `confirmar-cuotas-compra.yml` (el 3 nació como compra en cuotas de 3, como
  `cuotas-confirmar.yml`); `confirmar-no-pendiente.yml` (`numeros [1,2]` → `NEEDS_CLARIFICATION` y el 2
  sigue pendiente); `confirmar-y-descartar-mismo.yml` (confirmar y descartar `[2]` → aclaración);
  `confirmar-saldo-insuficiente.yml` (`numeros [4]` → `UPDATE_TRANSACTIONS` con el 4 todavía en la lista);
  `descartar-uno.yml` (`descartar [4]` → solo el 2); `corregir-y-confirmar-todos.yml` (`corregir {numero
  2, categoria Mercado}` y `confirmar {}` → `[]`, y el 2 confirmado en Mercado);
  `confirmar-sin-grupo.yml` (`confirmar {}` → aclaración, el grupo ya se olvidó);
  `confirmar-todos-menos-registro.yml` + `confirmar-todos-menos.yml` (dos gastos y `excepto [2]` → solo el
  2) + `descartar-todos.yml` (`descartar {}` → `[]` y el 2 fuera de `GET /api/transactions/pending`);
  `confirmar-categoria-borrada-*.yml` (un gasto con una categoría temporal, la categoría se borra,
  `confirmar {}` → `UPDATE_TRANSACTIONS` con el gasto todavía pendiente); `confirmar-sin-credenciales.yml`
  ya existe para el 401: se comprueba que cubre el endpoint, si no, uno nuevo sin token. Cada uno con su
  escenario en `docs`.
- [x] 3.2 Tests primero, fallando, en `AssistantUseCaseTest`, uno por escenario de las deltas de
  `asistente` que no sea «con el modelo real»: confirmar dos de tres (el puerto recibe los ids en el orden
  del registro y el mensaje es «Guardé los movimientos 1, 3. Siguen pendientes: 2.»), todos menos uno,
  descartar uno, confirmar todo (`[]` y `nada-pendiente`, y el grupo se borra), un `failed` con sus
  motivos (`no-confirmado` con el número y los textos de los `DomainError`, sin punto doble), corregir y
  confirmar (el mensaje empieza por la corrección), corregir con una categoría que no existe y confirmar
  (aclaración y el puerto no se llama), confirmar uno y descartar otro, número ya no pendiente, número que
  no existe, número ilegible (`grupo.cual`), el mismo número en las dos, selección vacía
  (`grupo.ninguno`), sin grupo (`grupo.sin-grupo`; con una corrección en la decisión, `correccion.sin-grupo`),
  `DescarteRechazadoException` (`grupo.cambio-en-medio`), y que confirmar renueva el plazo del grupo
  (`recordar` guarda el grupo con `updated_at` ahora). Los tests de corrección de FIN-269 siguen, con
  `correct` → `apply`.
- [x] 3.3 `AssistantUseCase`: campo `correcciones` → `GroupChangesPort cambios`; `corregir` → `actuar`
  (`design.md`, decisión 4), con `seleccionados(Seleccion, GrupoVigente)`; `mensajeCorregido` →
  `mensaje(...)` por partes (decisión 5); `ejecutar` y `recordar` con `ActuarSobreElGrupo`;
  `DescarteRechazadoException` mapeada junto a `CorreccionRechazadaException`.
- [x] 3.4 `messages.properties` y `messages_en.properties`: las doce claves `asistente.grupo.*` de la
  tabla de la decisión 5, bajo las `asistente.correccion.*`. Criterio 7: leer las doce en inglés en voz
  alta contra las españolas antes de cerrar la tarea; ninguna lleva apóstrofo.
- [x] 3.5 Verificar: `.\gradlew.bat test --tests "*AssistantUseCaseTest" --tests "*CambiosDelGrupoAdapterTest"`
  y `pwsh -NoProfile -File .claude/scripts/verificar-bruno.ps1 -RecargarDatos -Objetivo assistant` en verde.

## 4. El bot

Skills: `bruno-cli`.

- [x] 4.1 `bruno/telegram/` desde `seq` 94, con los moldes de `webhook-corrige-*`: `webhook-confirma-registra.yml`
  (Ana registra dos gastos), `webhook-confirma-uno.yml` («confirmar_movimientos {"numeros":[1]}» → 200),
  `pendientes-tras-confirmar-uno.yml` (`GET /api/transactions/pending` de Ana ya no trae el 1 y trae el 2
  con origen `TELEGRAM`), `webhook-confirma-resto-boton.yml` (el botón Confirmar del grupo → confirma el 2) y
  `pendientes-tras-confirmar-resto.yml` (ya no trae ninguno de los dos). El caso «Ya no queda nada
  pendiente» del bot lo cubren `AtenderUpdateUseCaseTest.unaCorreccionSinMovimientosSaleSinTeclado` y
  `TextosDelBotTest.unaCorreccionSinMovimientosEsSoloElMensaje`, que ya existen: no se agregan tests Java.
- [x] 4.2 Verificar: `pwsh -NoProfile -File .claude/scripts/verificar-bruno.ps1 -RecargarDatos -Objetivo telegram`.

## 5. Contrato, colección personal y verificación manual

Skills: `bruno-cli`.

- [x] 5.1 `docs/api/asistente.md`: la fila `UPDATE_TRANSACTIONS` (`:142`) pasa a «Corrigió, confirmó o
  descartó pendientes del último grupo registrado (FIN-269, FIN-270)» y su `message` «dice qué corrigió,
  qué descartó, qué guardó, qué no pudo guardar y por qué, y qué sigue pendiente»; un ejemplo de confirmar
  una parte con un `failed` tras el de la corrección (`:148-171`); la viñeta «El grupo registrado se
  recuerda y se corrige por número» de «A tener en cuenta» suma las dos funciones, `numeros`/`excepto`,
  el orden corregir → descartar → confirmar, que confirmar no es todo o nada y que corregir y descartar
  sí, y las aclaraciones nuevas. `docs/api/telegram.md`: la fila «Corrige» (`:107`) pasa a «Corrige,
  confirma o descarta (FIN-269, FIN-270)». `docs/api/contrato-api.md` (`:65`): «…corrige, confirma o
  descarta por número lo que acaba de registrar…». Se verifica leyendo los tres contra las deltas.
- [x] 5.2 `bruno-personal/`: si tiene requests del asistente, uno de confirmar como `confirmar-uno-y-tres`
  (ruta, cuerpo, autenticación), sin ejecutarlo.
- [x] 5.3 `docs/verificaciones-manuales.md`: sección nueva «Confirmar y descartar el grupo contra Gemini» tras
  «Corregir el grupo contra Gemini», con los cuatro escenarios «con el modelo real» de la delta de
  `asistente` (tres gastos y «confirma el 1 y el 3», «guarda todos menos el 2», «descarta el 2»; dos gastos
  y «el 2 en Mercado y confirma todos») y uno en el bot: «confirma el 1» muestra solo el 2 con los botones,
  y «confirma todos» después responde sin botones. Cuándo correrla: al tocar `grupo-recordado.txt`, la
  regla 1 de `instrucciones.txt` o las funciones del grupo en `funciones.json`. La corre el `probador` con
  el paso 6 en verde.

## 6. Correcciones de la revisión

Skills: `java-architect`, `bruno-cli`.
Hallazgos de `code-review` antes de archivar; `design.md`, decisiones 3, 4 y 5, ya los recoge.

- [x] 6.1 Bruno primero, fallando, en `bruno/assistant/` desde `seq` 186: `corregir-y-descartar-mismo.yml`
  (sobre un grupo registrado, `corregir_movimiento {numero 2, categoria Mercado}` y
  `descartar_movimientos {"numeros":[2]}` → `NEEDS_CLARIFICATION` con el texto nuevo de `asistente.grupo.ambos`,
  y el 2 sigue pendiente sin cambiar de categoría). `confirmar-y-descartar-mismo.yml` ajusta su aserción si
  compara el texto de `ambos`.
- [x] 6.2 Tests primero, fallando. `CambiosDelGrupoAdapterTest`: el `TransactionalOperator` envuelve solo los
  `PATCH` y `rejectBatch`, y `approveBatch` se llama después de que esa cadena terminó (fuera del operator);
  una corrección o un descarte rechazados siguen sin llamar `approveBatch`. `AssistantUseCaseTest`: corregir y
  descartar el mismo número → `asistente.grupo.ambos` y el puerto no se llama; el texto nuevo de `ambos` en
  español y en inglés; un número que llega como `2.0` vale como el 2, y `2.5` pide `asistente.grupo.cual`.
  `StubAssistantAdapterTest`: `confirmar_movimientos {"numeros":[1,null]}` da `numeros` `["1"]`.
- [x] 6.3 `CambiosDelGrupoAdapter.apply`: `transaccion.transactional(...)` envuelve los `PATCH` y `descartar`, y
  `confirmar` va después, fuera del operator (decisión 3); el Javadoc de la clase y el de `apply` lo dicen.
- [x] 6.4 `AssistantUseCase.actuar`: el cruce de los descartados contra los confirmados y los corregidos con un
  `Set<Integer>` de números, sin `anyMatch` anidado ni `throw` dentro de `ifPresent`; `numero` acepta un entero
  escrito como decimal (`2.0`); el Javadoc de `recordar` reflujado a 120 columnas.
  `FuncionesDelAsistente.numeros` filtra los `null` del arreglo. `asistente.grupo.ambos` en
  `messages.properties` y `messages_en.properties` con el texto de la tabla de la decisión 5.
- [x] 6.5 `docs/api/asistente.md`: si nombra la aclaración de confirmar y descartar el mismo número, suma la
  corrección.
- [x] 6.6 Verificar: `.\gradlew.bat test --tests "*CambiosDelGrupoAdapterTest" --tests "*AssistantUseCaseTest"
  --tests "*StubAssistantAdapterTest"` y `pwsh -NoProfile -File .claude/scripts/verificar-bruno.ps1
  -RecargarDatos -Objetivo assistant` en verde.

## 7. Verificación

- [x] 7.1 `.\gradlew.bat build` en verde, con los conteos de tests y la cobertura.
- [x] 7.2 `pwsh -NoProfile -File .claude/scripts/verificar-bruno.ps1 -RecargarDatos` en verde, con los
  conteos de requests y aserciones.
