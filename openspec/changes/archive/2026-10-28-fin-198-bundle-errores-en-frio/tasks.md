# Tasks

Todo está en `compartido`. Rutas cortas: `adapter/out/` es
`src/main/java/com/oscargabriel/financeapp/compartido/infrastructure/adapter/out/`, y `support/` es
`src/test/java/com/oscargabriel/financeapp/compartido/support/`.

## 1. Los textos de error precargados

Sin skills de dominio: no cambia la forma de ningún puerto, adapter ni error.

- [x] 1.1 RED. En `support/BloqueosPermitidos.java#applyTo`, quitar el `allowBlockingCallsInside` de
  `ResourceBundleMessageSource`/`loadBundle` con su comentario (las otras dos excepciones quedan). En
  `TextoDeErrorMessageSourceAdapterTest` agregar, con un adapter propio sobre `TextosReales.fuente()`
  armado después de `ResourceBundle.clearCache(ClassUtils.getDefaultClassLoader())` y con
  `precargar()` llamado en el hilo del test:
  - `precargadoNoLeeElDiscoEnUnHiloNoBloqueante`: `texto("error.servidor.inesperado", List.of(), …)`
    en `es` y en `en` dentro de `Mono.fromCallable(...).subscribeOn(Schedulers.parallel())` con
    `StepVerifier`; espera los textos de `messages.properties` y `messages_en.properties`.
  - `unaVarianteDelIdiomaUsaElBundleYaCargado`: lo mismo con `es-CO` y `fr` (texto en español) y
    `en-GB` (texto en inglés).
  Para que fallen por la razón correcta y no por compilación, agregar antes en el adapter un
  `precargar()` vacío. Verificación: los dos tests fallan con `BlockingOperationError`.
- [x] 1.2 GREEN. En `adapter/out/TextoDeErrorMessageSourceAdapter.java`: constantes `ESPANOL` e
  `INGLES`; `@PostConstruct public void precargar()` que resuelve una clave en cada idioma (con un
  comentario de por qué: la primera resolución lee del disco y no puede pasar en el event loop);
  `texto(...)` resuelve con `idiomaDe(idioma)` (idioma `en` → `INGLES`, otro o `null` → `ESPANOL`),
  en lugar del ternario actual. Se mantiene `@AllArgsConstructor`; actualizar el javadoc. Verificación:
  `.\gradlew.bat test --tests "*TextoDeErrorMessageSourceAdapterTest"`, nuevos y existentes en verde
  (`sinIdiomaResuelveEnEspanol` y los de `Locale.ENGLISH` cubren que nada cambia).
- [x] 1.3 En `support/TextosReales.java#puerto`, llamar a `precargar()` sobre el adapter antes de
  devolverlo. Verificación: `.\gradlew.bat test --tests "*WebExceptionHandler*" --tests "*JwtSecurityIT"`
  en verde, incluido `JwtSecurityIT.devuelve401ConUnTokenDeOtroEmisor` sin la excepción de
  `BloqueosPermitidos`.

## 2. Verificación

- [x] 2.1 `.\gradlew.bat build` en verde (suite completa con BlockHound y umbral de cobertura), con
  el conteo de tests.
- [x] 2.2 `pwsh -NoProfile -File .claude/scripts/verificar-bruno.ps1 -RecargarDatos` en verde, con los
  conteos reales (no hay requests nuevos: confirma que los textos de error no cambiaron).
