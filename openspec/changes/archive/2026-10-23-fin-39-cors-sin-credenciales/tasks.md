## 1. Política CORS sin credenciales

Skills: `java-security`.

- [x] 1.1 RED: crear `src/test/java/com/oscargabriel/financeapp/compartido/infrastructure/config/SecurityConfigTest.java`
  (unitario, sin Spring, como `JwtConfigTest`). Construye `new SecurityConfig(origenes)` y lee la
  política con `corsConfigurationSource().getCorsConfiguration(MockServerWebExchange.from(MockServerHttpRequest.get("/accounts")))`.
  Dos métodos, uno por escenario de configuración de la spec `cors`:
  - `conAsteriscoPermiteCualquierOrigenSinCredenciales`: `"*"` → `getAllowedOrigins()` es `["*"]` y
    `getAllowCredentials()` no es `TRUE`.
  - `conListaExplicitaPermiteSoloEsosOrigenesSinCredenciales`:
    `"https://uno.example.com, https://dos.example.com"` → `getAllowedOrigins()` es exactamente los
    dos, sin espacios, y `getAllowCredentials()` no es `TRUE`.
  Los dos fallan hoy por las credenciales (y el primero también por el origen, que hoy es un patrón).
- [x] 1.2 RED: en `src/test/java/com/oscargabriel/financeapp/core/infrastructure/adapter/in/web/TransactionsIT.java`,
  junto a `elPreflightDeUnPatchLoAutoriza`, agregar `elPreflightNoPermiteCredenciales`: el mismo
  `OPTIONS` a `MOVIMIENTO` con `Origin: http://localhost:5173` y
  `Access-Control-Request-Method: PATCH` → 200, `Access-Control-Allow-Origin` igual a `*` y
  `expectHeader().doesNotExist("Access-Control-Allow-Credentials")`. Es el escenario *Preflight con
  el origen en `*`*; el yaml de test ya trae `cors.allowed-origins: "*"`.
  `elPreflightDeUnPatchLoAutoriza` queda como está y prueba que `PATCH` sigue permitido.
- [x] 1.3 GREEN: en `SecurityConfig.corsConfigurationSource()`, quitar el `if ("*".equals(allowedOrigins))`
  con su `addAllowedOriginPattern("*")`: todo origen pasa por `Arrays.stream(allowedOrigins.split(",")).map(String::trim).forEach(configuration::addAllowedOrigin)`,
  y `setAllowCredentials(true)` pasa a `setAllowCredentials(false)` con un comentario de una línea
  con el porqué (el API autentica por cabecera y no usa cookies). Ver `design.md`. Verificación:
  `.\gradlew.bat test --tests "*SecurityConfigTest" --tests "*TransactionsIT"`.

## 2. Contrato

- [x] 2.1 En `docs/api/generalidades.md`, sección *CORS*: cambiar «cualquier cabecera y
  credenciales» por «cualquier cabecera, y no permite credenciales: el API autentica con la cabecera
  `Authorization` y no usa cookies». La frase «Mientras no exista frontend está en `*`…» no se toca
  (es FIN-40). Sin test: es documentación.

## 3. Verificación

- [x] 3.1 `.\gradlew.bat build` en verde, con el conteo de tests y la cobertura de línea y rama.
- [x] 3.2 `pwsh -NoProfile -File .claude/scripts/verificar-bruno.ps1 -RecargarDatos` en verde, con
  los conteos reales (criterio del issue: `bru run` sigue en verde; el change no agrega requests).
