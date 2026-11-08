# Tasks

Mapa (paquete `com.oscargabriel.financeapp.ia`, salvo que se diga otra ruta):

- `application/usecase/AssistantUseCase`: `atender` (`:111-141`), el record `Atendida` con
  `reinterpretable()` (`:147-158`), `atendida` (`:161-170`), `recordar` (`:237-261`). La rama
  `CrearMovimientos` con `NEEDS_CLARIFICATION` guarda la conversación y borra el grupo (`:250-253`).
  `actuar` (`:403`) y `resolver(CorregirMovimiento, GrupoVigente, DelUsuario)` (`:483`), que quita los
  campos iguales al pendiente y lanza `Aclaracion(SIN_CAMBIOS)`. El record `GrupoVigente` (`:267`) tiene
  `pendientes()` numerados.
- Su test es `AssistantUseCaseTest`, con los nested `Correccion` (`:1518`) y `RegistroRepetido`
  (`:2088`), que tiene sus helpers propios con `thenAnswer` según `contexto.grupo().isEmpty()`.
- `domain/model/AssistantDecision`: `ActuarSobreElGrupo(correcciones, confirmaciones, descartes)` y
  `CorregirMovimiento(numero, cuenta, cuentaDicha, categoria, monto, descripcion, fecha, cuotas)`, todos
  `String`.
- `infrastructure/adapter/out/assistant/GeminiAssistantAdapter`: `decision(String)` (`:220`) arma cada
  `FuncionesDelAsistente.Llamada(name, args)`, y `log` es el logger de la clase. Su test es
  `GeminiAssistantAdapterTest`.
- `src/main/resources/messages.properties` y `messages_en.properties`, junto a
  `asistente.correccion.sin-cambios` (`:304`).
- No cambian `StubAssistantAdapter`, `aclaracion-pendiente.txt`, `grupo-recordado.txt` ni
  `funciones.json`.

## 1. Medir la señal contra Gemini (punto de control)

Skills: ninguna de la tabla.

- [x] 1.1 Test primero, fallando, en `GeminiAssistantAdapterTest`: con el logger de
  `GeminiAssistantAdapter` en `DEBUG` (un `ListAppender` de Logback), una respuesta con
  `corregir_movimiento {"numero":"2","monto":"300000","descripcion":"zapatos"}` deja una línea que
  nombra `corregir_movimiento`, `numero=2` y las claves `monto` y `descripcion`. La línea no contiene
  `300000` ni `zapatos`. En `INFO` no deja ninguna.
- [x] 1.2 `GeminiAssistantAdapter.decision`: `log.debug` por llamada, con el nombre, el valor de `numero`
  si viene y las claves de `args` en orden. Ningún otro valor (design.md de FIN-277, decisión 2).
- [x] 1.3 Verificar: `.\gradlew.bat test --tests "*GeminiAssistantAdapterTest"` en verde.
- [x] 1.4 **Punto de control, con el `probador`** (lo lanza la sesión que coordina, no el `aplicador`):
  Gemini `gemini-3.5-flash-lite`, `dev@financeapp.local`, la app en el 8081 con
  `LOGGING_LEVEL_COM_OSCARGABRIEL_FINANCEAPP_IA_INFRASTRUCTURE_ADAPTER_OUT_ASSISTANT=DEBUG` y 4 s entre
  envíos. Cinco corridas de cada caso, sobre «almuerzo 20 mil y zapatos 300 mil, los dos con la
  Mastercard»:
  (a) «el 2 por 5.000» y después el mismo registro otra vez;
  (b) «el 2 por 5.000» y después «el 2 por 300.000»;
  (c) «el almuerzo por 25 mil y los zapatos por 280 mil».
  Reporta las líneas del log de cada corrida y deja los datos de `dev@` como estaban. **Sigue al grupo 2
  solo si** (a) cumple la señal de la decisión 2 en 5 de 5 y (b) no la cumple en ninguna. Si no, se
  anota el resultado en `design.md` y se corrige el change con `/opsx:update` antes de seguir.
  Resultado (08-11-2026): (a) 0 de 5, (b) 0 de 5, (c) 0 de 5; `descripcion` no apareció nunca. El change
  se corrigió: la señal es ahora la de la decisión 2 de `design.md`.

## 2. Preguntar ante el registro repetido

Skills: ninguna de la tabla: es lógica privada del caso de uso. No cambia puertos, adapters ni errores.

Arrastra: `RegistroRepetido.unaCorreccionQueCambiaAlgoNoSeReinterpreta` (`:2196`) contradice la regla
nueva (con su helper, sin grupo el modelo registra): se reescribe como
`unaCorreccionQueCambiaAlgoSinGrupoRegistradaPregunta`, o se mueve al nested nuevo. Los demás tests de
corrección mockean `modelo` con la misma respuesta en las dos llamadas y no verifican `times(1)`.

- [x] 2.1 Tests primero, fallando, en `AssistantUseCaseTest`, en un nested nuevo
  `RegistroRepetidoCorregido` con helpers como los de `RegistroRepetido`. Grupo de dos gastos con el 2
  en 5.000:
  - `corregirElDosQueSinGrupoSeRegistraPregunta` (forma a1): con grupo, solo el 2 con `cuenta` y `monto`
    300000; sin grupo, dos `CrearMovimiento`. Da `NEEDS_CLARIFICATION` con el texto de
    `asistente.repetido.pregunta` y 2, `group` nulo, sin `cambios.apply` ni `pendientes.register`, y
    `verify(modelo, times(2))`.
  - `corregirTodoQueSinGrupoSeRegistraPregunta` (forma a2): el 1 con `cuenta` y el 2 con `cuenta` y
    `monto` → la misma pregunta.
  - `conConfirmacionesPreguntaSinConfirmar` (forma a3): lo de a2 más una confirmación de todo el grupo;
    sin grupo, dos `CrearMovimiento` → la pregunta, sin ninguna confirmación ni `cambios.apply`.
  - `laPreguntaGuardaLaConversacionYRenuevaElGrupo`: `conversaciones.save` con los dos `CrearMovimiento`
    de la segunda interpretación y el `message` de la pregunta; `grupos.save` con el mismo `groupId` y
    `actualizado` igual a `clock.instant()`; nunca `grupos.delete`.
  - `sinGrupoNoRegistraYSeCorrige`: solo el 2 con `monto`; la segunda es `SinFuncion` →
    `UPDATE_TRANSACTIONS` con el 2 en 300000 y `verify(modelo, times(2))`.
  - `conConfirmacionesSinRegistroSeAtiendeComoSiempre`: corrige el 1 y confirma el 2; la segunda es
    `SinFuncion` → el 1 corregido y el 2 confirmado, como siempre.
  - `soloConfirmacionesNoSeReinterpretan`: solo una confirmación, y aparte solo un descarte → una sola
    llamada.
  - `sinCambiosSigueSiendoUnAlta`: correcciones iguales a los pendientes; sin grupo, dos
    `CrearMovimiento` → `CREATE_TRANSACTION` (camino de FIN-274), sin pregunta.
  - `unaCorreccionRechazadaNoPregunta`: el 1 con una categoría inexistente y el 2 con `monto` →
    `NEEDS_CLARIFICATION` con el motivo y una sola llamada.
  - `laRespuestaSiRegistraUnGrupoNuevo`: con la conversación de la pregunta y el grupo, el modelo llama
    dos `crear_movimiento` → `CREATE_TRANSACTION`, `grupos.save` con el grupo nuevo y
    `conversaciones.delete`.
  - `laRespuestaConUnaCorreccionCorrigeYOlvidaLaConversacion`: con la conversación y el grupo, el modelo
    corrige solo el 2 y sin grupo no registra → `UPDATE_TRANSACTIONS` y `conversaciones.delete`. El
    `AssistantContext` de la primera llamada trae `pendiente()` y `grupo()` no vacíos.
- [x] 2.2 `AssistantUseCase`: un método privado `cambiaAlgo(ActuarSobreElGrupo, GrupoVigente, DelUsuario)`
  que corre `resolver` por cada corrección sin escribir: `true` si alguna no lanza la aclaración
  `SIN_CAMBIOS`; cualquier otra aclaración o rechazo se propaga como hoy. En `atender`, antes de
  `atendida`: con grupo, si la decisión es una `ActuarSobreElGrupo` con correcciones (con o sin
  confirmaciones y descartes) y `cambiaAlgo`, se llama `sinElGrupo`. Con `CrearMovimientos`, la respuesta
  es la pregunta, no se escribe nada y `Atendida` lleva la marca nueva `repetido`. Con otra cosa,
  `atendida` de la decisión original. El camino de FIN-274 (`reinterpretable`) no cambia. Una línea de
  comentario con el porqué (design.md de FIN-277, decisión 2).
- [x] 2.3 `recordar`: con la marca `repetido`, `conversaciones.save(alta.movimientos(), message)` y
  `grupos.save` del mismo grupo con el plazo renovado, en vez de `grupos.delete`. Actualizar su javadoc.
- [x] 2.4 `asistente.repetido.pregunta` en `messages.properties` («Esos {0,number,#} gastos ya están en
  el último registro. ¿Los registro otra vez como nuevos? Si querías corregirlos, dime el número y el
  dato, como «el 1 por 20.000».») y en `messages_en.properties`, con su equivalente.
- [x] 2.5 Verificar: `.\gradlew.bat test --tests "*AssistantUseCaseTest"` en verde.

## 3. Bruno: la pregunta con el stub

Skills: `bruno-cli`.

- [x] 3.1 Requests nuevos en `bruno/assistant/`, con `tokenAsistente` y `seq` desde 195, escritos antes
  que 2.2 y comprobados fallando contra la app sin el cambio:
  - `repetido-registro.yml`: dos `crear_movimiento` en «Efectivo» → `CREATE_TRANSACTION`. Guarda
    `grupoRepetido` y los dos ids.
  - `repetido-corrige.yml`: `corregir_movimiento {"numero":2,"monto":5000}` → `UPDATE_TRANSACTIONS`.
  - `repetido-pregunta.yml`: `corregir_movimiento {"numero":2,"monto":300000}` (el 2 al original) +
    `--- sin grupo ---` + los dos `crear_movimiento` → `NEEDS_CLARIFICATION` con «otra vez como nuevos» y
    sin `group`.
  - `repetido-sigue-corregido.yml`: `GET /api/transactions/pending` → el 2 de `grupoRepetido` sigue en
    5000.
  - `repetido-si.yml`: los dos `crear_movimiento` → `CREATE_TRANSACTION` con `group.id` distinto de
    `grupoRepetido`. Guarda `grupoRepetidoNuevo`.
  - `repetido-pregunta-otra-vez.yml`: la misma pregunta sobre `grupoRepetidoNuevo`, corregido antes con
    `repetido-corrige-nuevo.yml` (el 2 a 5000) → `NEEDS_CLARIFICATION`.
  - `repetido-responde-correccion.yml`: `corregir_movimiento {"numero":2,"monto":300000}` →
    `UPDATE_TRANSACTIONS` con `grupoRepetidoNuevo` y el 2 en 300000.
  - `repetido-descartar.yml` y `repetido-descartar-nuevo.yml`: `reject` de los dos grupos (204).
- [x] 3.2 Sin request en `bruno-personal/`: el endpoint no cambia y los mensajes del stub no existen
  contra Neon. `bru run` lo corre `verificar`.

## 4. Documentación

Skills: ninguna de la tabla.

- [x] 4.1 `docs/api/asistente.md`, junto a la viñeta «Un dato igual al actual no es un cambio»: una
  viñeta nueva, «Un registro que el modelo lee como corrección». Si una corrección cambia algo, el
  asistente vuelve a interpretar el mensaje sin el grupo; si entonces el modelo registra, la respuesta es
  `NEEDS_CLARIFICATION` con la pregunta, sin `group` y sin escribir nada, tampoco las confirmaciones.
  «Sí» registra un grupo nuevo, y el número y el dato corrigen el grupo. Cada corrección que cambia algo
  cuesta dos llamadas al modelo.
- [x] 4.2 `docs/verificaciones-manuales.md`, *Corregir el grupo contra Gemini* (`:692`): filas nuevas en
  la tabla de lo esperado para el registro repetido sobre el grupo corregido, con la pregunta y después
  «sí, regístralos», y para la pregunta respondida con «el 2 por 300.000». Sumar al párrafo «Correr esto
  al tocar…» la pregunta del registro repetido y el log `DEBUG` de las llamadas.
- [x] 4.3 Verificar: lectura del diff de los dos archivos.

## 5. Coincidir con el grupo, y lo que encontró la revisión

La primera verificación manual tumbó «preguntar siempre que la segunda lectura registre»: sin el grupo,
Gemini lee «el 2 por 5.000» como un gasto nuevo (design.md, decisión 2). Este grupo pide además que lo
registrado coincida con el grupo, y corrige los hallazgos de `code-review` (bucle con la aclaración, 502
en la segunda lectura, tercera llamada, singular, `numero` crudo en el log, aserción por descripción).

Skills: `bruno-cli` para 5.5.

- [x] 5.1 Tests primero, fallando, en `AssistantUseCaseTest`, nested `RegistroRepetidoCorregido`. Ajustar
  los existentes para que la segunda lectura registre las descripciones del grupo, y agregar:
  - `unaCorreccionQueSinGrupoEsOtroGastoSeAplica`: corrige el 2 con `monto`; sin grupo, un
    `CrearMovimiento` con una descripción que no está en el grupo (y otro caso con `descripcion` nula) →
    `UPDATE_TRANSACTIONS`, `times(2)`.
  - `laCoincidenciaNormaliza`: sin grupo, «  ALMUERZO » y «zápatos» contra «almuerzo» y «zapatos» → la
    pregunta.
  - `unAltaQueCoincideSoloEnParteSeAplica`: sin grupo «almuerzo» y «taxi» → `UPDATE_TRANSACTIONS`.
  - `laSegundaLecturaVaSinAclaracionNiGrupo`: con conversación pendiente y grupo, el `AssistantContext`
    de la segunda llamada trae `pendiente()` y `grupo()` vacíos.
  - `siLaSegundaLecturaFallaSeCorrige`: la segunda llamada da `Mono.error` con la `DomainException` de
    falla del modelo → `UPDATE_TRANSACTIONS`.
  - `unaCorreccionVaciaJuntoAOtraNoLlamaTresVeces`: [el 1 sin campos, el 2 con `monto`]; sin grupo, un
    alta → camino de FIN-274, `verify(modelo, atMost(2))`, sin pregunta.
  - `laPreguntaDeUnGastoVaEnSingular`: sin grupo un solo gasto que coincide → el texto en singular.
  - `laRespuestaConUnaCorreccionCorrigeYOlvidaLaConversacion`: ajustar para que la segunda lectura
    devuelva lo que daría Gemini (un alta con la descripción «el 2») y siga corrigiendo.
- [x] 5.2 `AssistantUseCase`: `coincideConElGrupo(CrearMovimientos, GrupoVigente)` con la normalización
  de la decisión 2 (`Normalizer` NFD sin marcas, minúsculas, espacios colapsados, `strip`). La segunda
  lectura propia, sin grupo y sin aclaración, con `onErrorResume` hacia la decisión original. `cambiaAlgo`
  es `false` si `actuar` respondería `SIN_CAMBIOS` para la decisión. Un helper `renovar(recordado)` en
  vez de las tres copias de `new RememberedGroup(…, clock.instant())` en `recordar`.
- [x] 5.3 `asistente.repetido.pregunta` en los dos idiomas con `choice` singular/plural, sin afirmar que
  ya están registrados (design.md, decisión 4). Revisar que `TextosTraducidosTest` siga en verde.
- [x] 5.4 `GeminiAssistantAdapter`: `numero` solo si son de 1 a 3 dígitos; si no, `numero=?`. Test
  primero en `GeminiAssistantAdapterTest`, con `numero` «el almuerzo de Juan» y con un salto de línea.
- [x] 5.5 Bruno: `repetido-pregunta.yml` y `repetido-pregunta-otra-vez.yml` registran sin grupo las
  descripciones del grupo. Nuevo `repetido-corrige-otro-gasto.yml`, con el `seq` siguiente al último y
  antes de los descartes: `corregir_movimiento` del 2 + `--- sin grupo ---` + un `crear_movimiento`
  «el 2» → `UPDATE_TRANSACTIONS`. `repetido-sigue-corregido.yml` aserta por `idRepetido1` e
  `idRepetido2`, no por descripción.
- [x] 5.6 Docs: la viñeta de `docs/api/asistente.md` dice que solo pregunta si lo registrado coincide
  con el grupo, y que una falla de la segunda lectura no cambia la respuesta. En
  `docs/verificaciones-manuales.md`, el párrafo «Correr esto al tocar…» vuelve a 100 columnas, y las filas
  nuevas de la tabla quedan como esperado, sin fecha de verificación (la pone 7.4).
- [x] 5.7 Verificar: `.\gradlew.bat test --tests "*AssistantUseCaseTest" --tests "*GeminiAssistantAdapterTest" --tests "*TextosTraducidosTest"`
  en verde.

## 6. Una confirmación tras la pregunta es un «sí»

La verificación manual con `gemini-3.1-flash-lite` (08-11-2026) dio `confirmar_movimientos` en 7 de 7
respuestas «sí, regístralos», y confirmó el grupo anterior (design.md, decisión 4).

Skills: `bruno-cli` para 6.3.

- [x] 6.1 Tests primero, fallando, en `AssistantUseCaseTest`, nested `RegistroRepetidoCorregido`, con
  conversación pendiente (dos `CrearMovimiento`) y grupo vigente:
  - `unaConfirmacionTrasLaPreguntaRegistraLosGastos`: el modelo responde solo
    `ActuarSobreElGrupo([], [confirmación de todo], [])` → `CREATE_TRANSACTION` con un grupo nuevo de los
    dos gastos de la conversación, `pendientes.register`, ninguna confirmación del grupo anterior,
    `conversaciones.delete` y `grupos.save` con el grupo nuevo.
  - `unaConfirmacionDeUnNumeroTrasLaPreguntaTambienRegistra`: la confirmación nombra solo el 1 → lo mismo.
  - `unaConfirmacionSinConversacionConfirmaComoSiempre`: grupo sin conversación pendiente → confirma.
  - `unDescarteTrasLaPreguntaSigueSuCamino`: solo un descarte → se descarta como siempre.
- [x] 6.2 `AssistantUseCase`: en `atender`, con aclaración pendiente y grupo vigente, una
  `ActuarSobreElGrupo` sin correcciones ni descartes y con confirmaciones se reemplaza por el
  `CrearMovimientos` de la aclaración antes de atenderla. Una línea de comentario con el porqué
  (design.md, decisión 4).
- [x] 6.3 Bruno: tras una pregunta (repetirla sobre el grupo que convenga, sin romper la secuencia ni los
  descartes finales), `repetido-si-confirmando.yml` con el stub `confirmar_movimientos` →
  `CREATE_TRANSACTION` con `group.id` nuevo, y un `GET /api/transactions/pending` que muestre el grupo
  anterior todavía `PENDING`. Los grupos que cree se descartan al final.
- [x] 6.4 Docs: en `docs/api/asistente.md`, que tras la pregunta una confirmación se toma como «sí».
- [x] 6.5 Verificar: `.\gradlew.bat test --tests "*AssistantUseCaseTest"` en verde y
  `verificar-bruno.ps1 -RecargarDatos -Objetivo assistant` en verde.

## 7. Verificación

- [x] 7.1 `.\gradlew.bat build` en verde, con los conteos de tests y la cobertura.
- [x] 7.2 `pwsh -NoProfile -File .claude/scripts/verificar-bruno.ps1 -RecargarDatos` en verde, con los
  conteos.
- [x] 7.3 Verificación manual con Gemini (`probador`), con `gemini-3.1-flash-lite` (`GEMINI_MODEL`; la
  cuota diaria de `gemini-3.5-flash-lite` se agotó el 08-11-2026, decisión del usuario) y
  `dev@financeapp.local`, 8 s entre envíos (15 RPM, dos llamadas por corrección). Cubre los criterios 2 y
  3 del issue:
  - Registro, «el 2 por 5.000», el mismo registro y, si pregunta, «sí, regístralos»: **10 de 10** sin
    corregir ni confirmar el grupo anterior. La primera respuesta es la pregunta sin escribir nada, o un
    alta directa (camino de FIN-274), y tras la pregunta, `CREATE_TRANSACTION` con un grupo nuevo. En la
    base, el anterior sigue con el 2 en 5.000 `PENDING`, sin ningún `CONFIRMED`. Se anota cuántas
    corridas preguntaron.
  - La pregunta respondida con «el 2 por 300.000» → `UPDATE_TRANSACTIONS` sobre el grupo recordado, sin
    registrar nada.
  - Sin pregunta, **10 de 10** `UPDATE_TRANSACTIONS`: «el 2 por 300.000» sobre el grupo corregido, y «el
    1 en Salud» sobre un grupo recién registrado. Si alguna pregunta, el change para y se decide con
    `/opsx:update`.
  - «el almuerzo por 25 mil y los zapatos por 280 mil», 5 corridas: se anota cuántas corrigen y cuántas
    preguntan; no falla la verificación.
  - Los escenarios de *Corregir el grupo contra Gemini* (`:716-724`) y el registro repetido de FIN-274
    («a 3 cuotas» y el mismo registro → `CREATE_TRANSACTION` directo).
  Al terminar, descartar los grupos creados y dejar las tablas del asistente de `dev@` como estaban.
  La corrida del 08-11-2026 con 3.1, sobre el código del grupo 5, pasó todo salvo el «sí» (0 de 7, ver
  grupo 6). El grupo 6 solo toca el estado de aclaración más grupo, así que tras él se repiten solo el
  primer punto y el de «el 2 por 300.000» tras la pregunta.
- [x] 7.4 Anotar en una subsección «### Re-corrida tras FIN-277» de *Corregir el grupo contra Gemini* el
  resultado de 1.4, el de la primera verificación manual (la que tumbó la segunda señal), el de la corrida
  con 3.1 y el de 7.3.

## Workflow follow-up

- Archivar el change en la rama, PR a `dev` y FIN-277 a `Por revisar` (`tareas-jira`, pasos 7 y 8). Al
  entregar, `jira.ps1 enlazar FIN-277 FIN-276`: este change también cambia `docs/api/asistente.md`.
