# Tasks

Mapa: `AssistantUseCase` (`src/main/java/com/oscargabriel/financeapp/ia/application/usecase/`): `atender`
`:110-133` arma `paraElModelo` (`:121-123`), llama `modelo.interpretar` y encadena `ejecutar` →
`onErrorResume(Aclaracion…)` → `recordar(…, decision, respuesta, grupo)`; `recordar` `:202-224`; `ejecutar`
`:236-249`; `actuar` `:367-…` lanza `new Aclaracion("asistente.correccion.sin-cambios")` en `:377` (antes de
`cambios.apply`) y `resolver` la lanza en `:450` para una llamada sin campos; la clase privada `Aclaracion`
está en `:833` (campo `clave`). Su test, `AssistantUseCaseTest` (mismo paquete en `src/test/java`), nested
`Correccion` `:1518`, con los helpers `hayGrupo` `:1560`, `hayGrupoDeHace` `:1553`, `elModeloCorrige` `:1580`,
`respuesta` `:1584`, `aclaraSinEscribir` `:1593` y `seCorrigio` `:1588`; el caso existente
`unaCorreccionSinCambiosConGrupoRenuevaElPlazoComoCualquierAclaracion` `:1769`. El stub,
`StubAssistantAdapter` (`ia/infrastructure/adapter/out/assistant/`), `decision(String, AssistantContext)` y
`llamadas(String)`; su test, `StubAssistantAdapterTest`. Ni `GeminiAssistantAdapter`, ni el prompt, ni
`funciones.json` cambian.

## 1. El stub responde distinto con grupo y sin grupo

Skills: ninguna de la tabla.

- [x] 1.1 Test primero, fallando, en `StubAssistantAdapterTest`: con el texto
  `corregir_movimiento {…}\n--- sin grupo ---\ncrear_movimiento {…}`, con grupo en el contexto devuelve
  `ActuarSobreElGrupo` y sin grupo `CrearMovimientos`; sin la línea separadora devuelve lo mismo con y sin
  grupo (uno de los casos existentes, ahora también con grupo).
- [x] 1.2 `StubAssistantAdapter.decision`: si el texto trae la línea `--- sin grupo ---`, usar la parte de
  antes cuando `contexto.grupo()` no está vacío y la de después cuando lo está; el resto igual. Actualizar
  el javadoc de la clase con la línea (design.md de FIN-274, decisión 5).
- [x] 1.3 Verificar: `.\gradlew.bat test --tests "*StubAssistantAdapterTest"` en verde.

## 2. Reinterpretar sin el grupo cuando la corrección no cambia nada

Skills: ninguna de la tabla (no cambia la forma de puertos, adapters ni errores: es lógica privada del caso
de uso).

- [x] 2.1 Tests primero, fallando, en `AssistantUseCaseTest`, nested `Correccion` (o uno nuevo
  `RegistroRepetido` con los mismos helpers), con `modelo.interpretar` devolviendo una decisión con grupo y
  otra sin grupo (`thenAnswer` según `contexto.grupo().isEmpty()`):
  - `unaCorreccionSinCambiosSeReinterpretaSinElGrupoYRegistraElAlta`: con grupo, una corrección con datos
    iguales; sin grupo, dos `CrearMovimiento` → `CREATE_TRANSACTION` con un grupo nuevo de dos, nada
    corregido (`seCorrigio()` vacío) y `grupos.save` con el grupo nuevo. Cubre los escenarios *El registro
    repetido es un alta* y *El grupo recordado pasa a ser el nuevo*.
  - `laSegundaInterpretacionNoRecibeElGrupo`: el segundo `AssistantContext` capturado trae `grupo()` vacío y
    el mismo mensaje, la misma aclaración pendiente y las mismas cuentas y categorías.
  - `unaLlamadaSinCamposTambienSeReinterpreta`: corrección sin ningún campo (`resolver`, `:450`) → mismo
    resultado.
  - `sinGrupoTampocoRegistraYSigueLaAclaracionSinCambios`: la segunda decisión es `SinFuncion` →
    `NEEDS_CLARIFICATION` «Dime qué cambiar…», nada escrito, plazo del grupo renovado. Ajustar
    `unaCorreccionSinCambiosConGrupoRenuevaElPlazoComoCualquierAclaracion` `:1769` si su mock no cubre la
    segunda llamada (sigue pasando con la misma aserción).
  - `unaConsultaEnLaSegundaInterpretacionNoSeAtiende`: la segunda es `ConsultarSaldo` → la aclaración sin
    cambios.
  - `unaCorreccionQueCambiaAlgoNoSeReinterpreta` y `unaCorreccionRechazadaNoSeReinterpreta` (categoría
    inexistente): `verify(modelo, times(1)).interpretar(…)`.
  - `elAltaDeLaReinterpretacionQuePideAclararGuardaLaConversacion`: la segunda trae un gasto sin cuenta →
    `NEEDS_CLARIFICATION` de la cuenta, `conversaciones.save` y `grupos.delete`, como cualquier alta.
- [x] 2.2 `AssistantUseCase`: cuando `ejecutar` de un `ActuarSobreElGrupo` termina en la `Aclaracion` con
  clave `asistente.correccion.sin-cambios` y el contexto llevaba grupo, llamar otra vez a
  `modelo.interpretar(mensaje, suyo.contexto(…, List.of(), …))`; si devuelve `CrearMovimientos`, atenderla
  con `ejecutar` y pasar **esa** decisión a `recordar`; si no, responder la aclaración original con la
  decisión original (design.md de FIN-274, decisiones 1 a 4). Un método privado nuevo (p. ej.
  `reinterpretarSinGrupo`) que devuelva la decisión atendida y la respuesta; `atender` lo encadena antes de
  `recordar`. Un comentario de una línea con el porqué (el modelo lee el registro repetido como corrección,
  design.md de FIN-274).
- [x] 2.3 Verificar: `.\gradlew.bat test --tests "*AssistantUseCaseTest"` en verde.

## 3. Bruno: el registro repetido con el stub

Skills: `bruno-cli`.

- [x] 3.1 Requests nuevos en `bruno/assistant/`, con `tokenAsistente` y `seq` desde 188, escritos antes que
  2.2 o comprobados fallando contra la app sin el cambio:
  - `repetir-registro.yml`: dos `crear_movimiento` en «Efectivo» → `CREATE_TRANSACTION`; guarda
    `grupoRepetir` y los dos ids.
  - `repetir-registro-otra-vez.yml`: `corregir_movimiento {"numero":1,"monto":<el mismo>}` + `--- sin grupo ---`
    + los mismos dos `crear_movimiento` → `CREATE_TRANSACTION`, `group.id` distinto de `grupoRepetir`, dos
    gastos; guarda `grupoRepetirNuevo`.
  - `repetir-registro-anterior.yml`: `GET /api/transactions/pending` → los dos del primer grupo siguen con
    su monto y su descripción.
  - `repetir-sin-alta.yml`: una corrección sin cambios del grupo nuevo, sin separador → `NEEDS_CLARIFICATION`
    con «Dime qué cambiar».
  - `repetir-corrige-nuevo.yml`: «el 1» con otro monto → `UPDATE_TRANSACTIONS` con `grupoRepetirNuevo`.
  - `repetir-descartar.yml`: `reject` de los dos grupos (204), para dejar los pendientes del usuario como
    estaban.
- [x] 3.2 No hay request en `bruno-personal/` que replicar: el endpoint no cambia y los mensajes del stub no
  existen contra Neon. Verificar: `bru run assistant -r --env local` con la app del paso 4 (la corre
  `verificar`).

## 4. Documentación

Skills: ninguna de la tabla.

- [x] 4.1 `docs/api/asistente.md`, viñeta «Un dato igual al actual no es un cambio» (`:435-439`): si no queda
  ningún cambio, el mensaje se interpreta otra vez sin el grupo; si así registra, es un alta con grupo nuevo
  y el anterior no cambia; si no, `NEEDS_CLARIFICATION` pidiendo qué cambiar.
- [x] 4.2 `docs/verificaciones-manuales.md`, *Corregir el grupo contra Gemini* (`:692`): una fila nueva en la
  tabla de lo esperado (`:716-724`): «almuerzo 20 mil y zapatos 300 mil, los dos con la Mastercard»; «a 3
  cuotas»; el mismo registro otra vez → `CREATE_TRANSACTION` con un grupo nuevo de dos, el anterior con sus 3
  cuotas y `PENDING`, 10 de 10. Otra fila: con el 1 ya en una categoría, «el 1 en <esa categoría>» →
  `NEEDS_CLARIFICATION` «Dime qué cambiar…» y nada registrado. Sumar al párrafo «Correr esto al tocar…» la
  reinterpretación sin grupo de `AssistantUseCase`.
- [x] 4.3 Verificar: lectura del diff de los dos archivos.

## 5. Verificación

- [x] 5.1 `.\gradlew.bat build` en verde, con los conteos de tests y la cobertura.
- [x] 5.2 `pwsh -NoProfile -File .claude/scripts/verificar-bruno.ps1 -RecargarDatos` en verde, con los conteos de
  requests y aserciones.
- [x] 5.3 Verificación manual con Gemini (`probador`), con `gemini-3.5-flash-lite` y `dev@financeapp.local`, por
  `POST /api/assistant/messages`, 4 s entre envíos por el 429. Cubre los criterios 2 y 3 del issue:
  - El registro repetido de 4.2: **10 de 10** `CREATE_TRANSACTION`, y en la base el grupo anterior con sus
    dos gastos `PENDING` y 3 cuotas.
  - «el 1 en <la categoría que ya tiene>» → «Dime qué cambiar…», sin registrar nada.
  - Los escenarios de la API de *Corregir el grupo contra Gemini* (`:716-724`), en especial «el 2 por 5.000» y
    «a 3 cuotas».
  Al terminar, descartar los grupos creados y dejar las tablas del asistente de `dev@` como estaban.
- [x] 5.4 Anotar el resultado de 5.3 en una subsección «### Re-corrida tras FIN-274» de *Corregir el grupo
  contra Gemini* (fecha, modelo, cada escenario con sus corridas).

## Workflow follow-up

- Archivar el change en la rama, PR a `dev` y FIN-274 a `Por revisar` (`tareas-jira`, pasos 7 y 8).
