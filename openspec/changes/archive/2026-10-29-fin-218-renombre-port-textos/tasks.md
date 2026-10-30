## 1. Renombre del port, el adaptador y sus usos

Sin skills de dominio: solo renombra lo existente. No hay test RED: el comportamiento no cambia y lo
cubren los tests que ya existen, que se renombran con las clases.

- [x] 1.1 `git mv` de `compartido/domain/port/out/TextoDeErrorPort.java` a `TextoTraducidoPort.java`;
  la interfaz se renombra y su Javadoc dice que resuelve una clave de `messages*.properties` (errores,
  asistente, bot) en el idioma pedido, y que una clave que no existe sale tal cual. Firma
  `texto(String, List<Object>, Locale)` sin cambios.
- [x] 1.2 `git mv` de `compartido/infrastructure/adapter/out/TextoDeErrorMessageSourceAdapter.java` a
  `TextoTraducidoMessageSourceAdapter.java`: clase, `implements TextoTraducidoPort`, y el `log.warn`
  de `texto(...)` pasa a «Texto sin traducir: {}». `precargar` e `idiomaDe` no cambian.
- [x] 1.3 Cambiar import y tipo en los usos de `main`: `WebExceptionHandler` (import, `@Import` y
  constructor), `UnauthenticatedEntryPoint` (campo y constructor), `SecurityConfig` (`basicEntryPoint`,
  `bearerEntryPoint`, `telegramEntryPoint`), `ErrorDetail.from`, `PendingApprovalController` (campo),
  `FailedApprovalResponse.from`, `AssistantUseCase` (campo, `frase`, `texto` y el record `DelUsuario`),
  `AtenderUpdateUseCase` (campo), `ChatDesvinculadoUseCase` (campo), `TextosDelBot` (campo y
  constructor).
- [x] 1.4 El comentario de `spring.messages` en `src/main/resources/application.yaml` dice «Los
  textos por idioma (FIN-189, FIN-200, FIN-201)» en vez de «Los textos de error por idioma (FIN-189)».
- [x] 1.5 Tests: `git mv` de `TextoDeErrorMessageSourceAdapterTest.java` a
  `TextoTraducidoMessageSourceAdapterTest.java` y de `TextosDeErrorTest.java` a
  `TextosTraducidosTest.java` (en `compartido/infrastructure/adapter/out/`), con el nombre de clase y
  la referencia `TextosDeErrorTest.class` de su método de lectura. Cambiar import y tipo en
  `ReglasDeArquitectura` (clave de `PERMITIDOS`), `TextosReales.puerto`, `TextosConArgumentosTest` y
  `AtenderUpdateUseCaseTest`. Verifica: `.\gradlew.bat test --tests "*TextoTraducidoMessageSourceAdapterTest" --tests "*TextosTraducidosTest" --tests "*TextosConArgumentosTest" --tests "*ArquitecturaTest" --tests "*AtenderUpdateUseCaseTest"` en verde.

## 2. Documentación

- [x] 2.1 `docs/arquitectura.md`, sección *Idioma*: `TextoDeErrorPort` → `TextoTraducidoPort`,
  `TextoDeErrorMessageSourceAdapter` → `TextoTraducidoMessageSourceAdapter` (párrafo de la vía 1 y
  la lista «cae en español sin avisar») y `TextosDeErrorTest` → `TextosTraducidosTest` (la guardia y
  la lista de *Agregar un idioma*). Verifica la 3.1.

## 3. Verificación

- [x] 3.1 Cubre el criterio «ningún archivo conserva el nombre viejo»: `rg -n "TextoDeError|TextosDeError" --glob '!openspec/changes/archive/**'`
  sin coincidencias.
- [x] 3.2 Cubre el criterio «sin cambio de comportamiento»: `.\gradlew.bat build` en verde, con el
  conteo de tests y la cobertura sobre el umbral.
- [x] 3.3 `pwsh -NoProfile -File .claude/scripts/verificar-bruno.ps1 -RecargarDatos` en verde (el
  equivalente de `bru run . -r --env local` con la app de la rama), con los conteos reales.
