# Tasks

Mapa (paquete `com.oscargabriel.financeapp.core`):

- `domain/port/out/PasswordHasherPort`: `hash(String)` y `matches(String, String)`. Lo implementa solo
  `infrastructure/adapter/out/security/BCryptPasswordHasherAdapter` (`@Component`,
  `@AllArgsConstructor`, un campo `PasswordEncoder`). Su test es `BCryptPasswordHasherAdapterTest`, que
  lo construye con `new BCryptPasswordEncoder()`.
- `application/usecase/AuthUseCase.login` (`:78-84`): la cadena
  `findActiveByEmail → filter(passwordHash != null && hasher.matches) → switchIfEmpty(credencialesInvalidas) → aperturaDeSesion.abrir`.
  `UserCredentials(id, passwordHash, tokenVersion, googleSub)`.
- Su test es `AuthUseCaseTest`, nested `Login` (`:344`), con `hasher` como `@Mock`, el helper
  `loginPosible()` (`:466`) y `useCaseConAperturaReal()`. Dos tests de hoy afirman lo contrario de este
  change: `devuelve401AUnUsuarioSinContrasena` (`:377`) termina con
  `verifyNoInteractions(hasher, emisor, generador, sesiones)`, y
  `devuelve401CuandoNoHayUsuarioQuePuedaAutenticarse` (`:426`) no stubbea el hasher.
- `UserUseCase` también usa `hasher` (`:109`, `:111`, `:129`, `:165`) y no cambia; `UserUseCaseTest` lo
  mockea y no necesita el método nuevo.
- No cambian `docs/api/`, `bruno/`, `bruno-personal/`, `messages*.properties` ni `application.yaml`.

## 1. El señuelo en el puerto y el adapter

Skills: `java-architect`.

- [x] 1.1 Test primero, fallando, en `BCryptPasswordHasherAdapterTest`: `decoyHash()` devuelve un hash
  que el `PasswordEncoder` reconoce como propio y con su mismo costo (`encoder.upgradeEncoding(hash)` es
  falso); dos llamadas devuelven el mismo valor; y dos adapters distintos devuelven valores distintos
  (no es una constante).
- [x] 1.2 `PasswordHasherPort.decoyHash()`, con su comentario: para qué existe y que su resultado nunca
  autentica. `BCryptPasswordHasherAdapter`: constructor explícito que guarda el encoder y calcula el
  señuelo hasheando un valor aleatorio que no conserva (design.md, decisión 1). Verificar:
  `.\gradlew.bat test --tests "*BCryptPasswordHasherAdapterTest"` en verde.

## 2. El login verifica en todos los caminos

Skills: ninguna de la tabla.

- [x] 2.1 Tests primero, fallando, en `AuthUseCaseTest.Login`, con `hasher.decoyHash()` stubbeado a un
  valor reconocible:
  - `devuelve401CuandoNoHayUsuarioQuePuedaAutenticarse`: además del 401, `verify(hasher)` de
    `matches(clave, señuelo)`.
  - `devuelve401AUnUsuarioSinContrasena`: el 401, `matches(clave, señuelo)` llamado, y
    `verifyNoInteractions(emisor, generador, sesiones)` (el hasher sale de esa lista).
  - Nuevo, `elSenueloNoAbreSesion`: sin usuario y con `hasher.matches` devolviendo `true`, el resultado
    es el 401 `INVALID_CREDENTIALS` y no hay interacción con `emisor`, `generador` ni `sesiones`.
  - Nuevo, `elLoginCorrectoVerificaUnaSolaVez`: `verify(hasher, times(1)).matches(...)` contra el hash
    guardado y `verify(hasher, never()).matches(anyString(), eq(señuelo))`.
  - Siguen iguales y en verde: `devuelve401CuandoLaClaveNoCoincide`,
    `noDistingueElCorreoDesconocidoDeLaClaveIncorrecta` y `verificaLaClaveContraElHashGuardado`.
- [x] 2.2 `AuthUseCase.login`: la verificación se llama siempre, contra el hash guardado o contra
  `hasher.decoyHash()`, y solo cuenta si había hash guardado; la llamada a `matches` va antes del `&&`
  y fuera de cualquier `defaultIfEmpty` (design.md, decisión 2). Actualizar el Javadoc de `login`.
  Verificar: `.\gradlew.bat test --tests "*AuthUseCaseTest"` en verde.

## 3. Verificación

- [x] 3.1 `.\gradlew.bat build` en verde, con el conteo de tests y la cobertura sobre el umbral.
- [x] 3.2 `pwsh -NoProfile -File .claude/scripts/verificar-bruno.ps1 -RecargarDatos` en verde, con los
  conteos reales; `bruno/auth/login-usuario-inexistente`, `login-usuario-inactivo` y
  `login-password-incorrecta` siguen respondiendo el mismo 401.
