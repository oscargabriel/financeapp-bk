# Tasks

Mapa: `GeminiAssistantAdapter` (`src/main/java/com/oscargabriel/financeapp/ia/infrastructure/adapter/out/assistant/`)
arma el cuerpo en `cuerpo(AssistantMessage, AssistantContext)` `:136-143`, con el modo en la línea `:142`
(`Map.of("mode", "AUTO")`). Su test, `GeminiAssistantAdapterTest` (mismo paquete en `src/test/java`), comprueba
el modo en `mandaLasReglasConLaFechaYLosNombresLasCuatroFuncionesYElModoAuto` `:151-171` y la sección del grupo
en `laSeccionDelGrupoTraeLasVinetasDeConfirmarYDescartar` `:603-609`, con el helper `instruccionConGrupo`. La
viñeta a quitar está en `src/main/resources/asistente/grupo-recordado.txt` `:18-20`. Ni el stub ni
`FuncionesDelAsistente` cambian.

## 1. Llamadas validadas

Skills: ninguna de la tabla.

- [x] 1.1 Test primero, fallando: en `GeminiAssistantAdapterTest`, renombrar
  `mandaLasReglasConLaFechaYLosNombresLasCuatroFuncionesYElModoAuto` a `…YElModoValidated` y esperar
  `"VALIDATED"` en `toolConfig.functionCallingConfig.mode` (`:171`). Agregar
  `conGrupoLaPeticionTambienPideElModoValidated`: con un grupo en el contexto (como
  `conUnGrupoRecordadoLaPeticionDeclaraCorregirMovimiento` `:462`), el modo es `VALIDATED`.
- [x] 1.2 `GeminiAssistantAdapter.cuerpo()`: `"mode", "VALIDATED"` en `:142`, con un comentario de una línea
  que diga el porqué (con `AUTO` Gemini no hace cumplir `required`: design.md de FIN-272, decisión 1).
- [x] 1.3 Verificar: `.\gradlew.bat test --tests "*GeminiAssistantAdapterTest"` en verde.

## 2. La sección del grupo sin el ejemplo de categoría

Skills: ninguna de la tabla.

- [x] 2.1 Test primero, fallando: `laSeccionDelGrupoNoTraeEjemplosConCategoria` en `GeminiAssistantAdapterTest`,
  junto a `:603`: con un grupo, la instrucción no contiene «el 2 en Mercado y guarda todos» ni «Una corrección y
  una confirmación». `laSeccionDelGrupoTraeLasVinetasDeConfirmarYDescartar` sigue en verde sin cambios.
- [x] 2.2 `grupo-recordado.txt`: quitar la viñeta de `:18-20` («- Una corrección y una confirmación o un descarte
  en el mismo mensaje son dos llamadas…»). Las demás viñetas quedan igual.
- [x] 2.3 Verificar: `.\gradlew.bat test --tests "*GeminiAssistantAdapterTest"` en verde.

## 3. Verificación manual documentada

Skills: ninguna de la tabla.

- [x] 3.1 `docs/verificaciones-manuales.md`, sección «Confirmar y descartar el grupo contra Gemini» (`:846`):
  - En el párrafo de «Correr esto al tocar…» (`:853-856`), sumar el modo de llamadas de `GeminiAssistantAdapter`.
  - Tres filas nuevas en la tabla de lo esperado (`:862-867`): el registro de tres gastos con grupo, 20 veces
    seguidas (`CREATE_TRANSACTION` las 20, ninguna aclaración); «el 2 en Mercado y descarta el 1» tras dos gastos
    (`UPDATE_TRANSACTIONS`, el 2 en Mercado y pendiente, el 1 descartado); y un saludo («hola») →
    `UNSUPPORTED`.
  - Cómo correr las 20: un bucle en Git Bash que antes de cada envío borra la aclaración pendiente de `dev@`
    en `WEB_CHAT` (`delete from finance.assistant_conversations where user_id = '<id de dev@>' and channel =
    'WEB_CHAT'`, para que una falla no contamine el envío siguiente), manda el mensaje con la función `m`, cuenta
    los `intent` y guarda cada `group.id` para descartarlo al final; 4 s entre envíos, por el 429 de Gemini.
  - Reemplazar la «Observación fuera de lo que prueba la sección» (`:890-896`) por una subsección «### La
    medición de FIN-272 (07-11-2026)» con la tabla de mediciones de `design.md` (fallas por configuración) y una
    línea con la causa de cada falla.
- [x] 3.2 Verificar: la sección nombra las tres filas nuevas y la subsección de la medición (lectura del diff).

## 4. Verificación

- [x] 4.1 `.\gradlew.bat build` en verde, con los conteos de tests y la cobertura.
- [x] 4.2 `pwsh -NoProfile -File .claude/scripts/verificar-bruno.ps1 -RecargarDatos` en verde, con los conteos de
  requests y aserciones (el stub no cambia; confirma que nada se rompió).
- [x] 4.3 Verificación manual con Gemini (`probador`), con `gemini-3.5-flash-lite` y `dev@financeapp.local`, por
  `POST /api/assistant/messages`. Cubre los criterios 1 y 2 del issue y los escenarios «con el modelo real» de la
  delta:
  - Las tres filas nuevas de 3.1: el registro con grupo **20 de 20** `CREATE_TRANSACTION`, «el 2 en Mercado y
    descarta el 1» y el saludo.
  - Los escenarios de la API de «Confirmar y descartar el grupo contra Gemini» (`:862-867`), incluido «el 2 en
    Mercado y confirma todos», que depende de la viñeta quitada.
  - Los escenarios de la API de «Corregir el grupo contra Gemini» (`:716-724`).
  - «La respuesta a una aclaración contra Gemini» (`:443`), porque el modo cambia toda llamada.
  - Un recibo de *Recibos por producto* (`:361`, `recibo-2.png` con «con la Nequi»): productos con `recibo`,
    `total_recibo` y `categoria_recibo`, que son opcionales.
  Al terminar, descartar los grupos creados y dejar las tablas del asistente de `dev@` como estaban.
- [x] 4.4 Anotar el resultado de 4.3 en la subsección de la medición de 3.1 (fecha, modelo y cada escenario con
  sus corridas): es el criterio 3 del issue.
