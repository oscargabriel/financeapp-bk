# Tasks

Solo se toca documentación. Ningún grupo nombra skills de dominio.

## 1. La sección «Idioma»

Archivo: `docs/arquitectura.md`. La sección `## Idioma` va justo antes de `## Configuración`
(hoy `:103`), después de `## Seguridad`. Sigue el estilo del archivo: prosa corta, clases entre
backticks, la clave del issue entre paréntesis donde se decidió, sin repetir las reglas de
`AGENTS.md`. Las rutas son relativas a `src/main/java/com/oscargabriel/financeapp/`; las líneas son
para ubicar al escribir, no van en el documento.

- [x] 1.1 **El idioma de la petición** (FIN-189). `IdiomaDeLaPeticion` es el
  `LocaleContextResolver` de WebFlux, registrado por `IdiomaConfig` con el nombre de bean que busca
  `WebHttpHandlerBuilder`. Orden: el atributo `IdiomaDeLaPeticion.ATRIBUTO` del exchange si vale `es`
  o `en`; si no, `Accept-Language` reducido a esos dos con `Locale.lookupTag`; ausente, mal formado
  o sin ninguno de los dos, `es` (`compartido/infrastructure/adapter/in/web/IdiomaDeLaPeticion.java:23-48`).
  El atributo lo pone `IdiomaDelToken`, filtro que `SecurityConfig` mete justo después de la
  autenticación de la cadena JWT (`compartido/infrastructure/config/SecurityConfig.java:117`), desde
  el claim `idioma` que el decoder de `JwtConfig` escribe con el valor de la base y que pisa el que
  traiga el token (`JwtConfig.java:104-116`): un cliente no elige su idioma en el token, y un
  `PATCH /users/me` rige desde la siguiente petición. Va como atributo y no se lee del principal
  porque `WebExceptionHandler` ve los atributos del exchange y no el principal. Consecuencia por
  cadena: Basic (`/auth/*`, `/status`) y el webhook de Telegram resuelven solo por
  `Accept-Language`; el alta guarda ese mismo idioma con `IdiomaPreferido`
  (`core/infrastructure/adapter/in/web/IdiomaPreferido.java`), que reusa `IdiomaDeLaPeticion.codigoDe`.
  Enlazar lo que ve el cliente: `[El idioma de description](api/generalidades.md#el-idioma-de-description)`.
- [x] 1.2 **El asistente y el bot no usan ese resolver** (FIN-200, FIN-201). El asistente lee el
  idioma guardado con su propio `LanguageQueryPort` (`AsistenteIdiomaR2dbcAdapter`, `es` si no hay
  fila; `ia/application/usecase/AssistantUseCase.java:96`): `Accept-Language` no lo cambia. El
  modelo nunca redacta el `message`: devuelve una `AssistantDecision` y el back arma el texto con
  claves `asistente.*`, así que `asistente/instrucciones.txt` sigue en español y un idioma nuevo no
  lo toca. El bot usa el idioma del usuario vinculado; sin vincular, el `language_code` de Telegram:
  inglés si empieza por `en`, si no español (`telegram/domain/model/EventoDeTelegram.java:17-18`).
- [x] 1.3 **Vía 1: claves en `messages*.properties`, resueltas en el borde** (FIN-189). Errores
  (`error.*`), asistente (`asistente.*`) y bot (`telegram.*`). El dominio lanza la clave con sus
  argumentos y no arma frases; la resuelven `WebExceptionHandler` y `UnauthenticatedEntryPoint` con
  el `Locale` de la petición, y `AssistantUseCase` y `TextosDelBot` con el del usuario, todos por
  `TextoDeErrorPort` (`compartido/domain/port/out/`), que cumple `TextoDeErrorMessageSourceAdapter`
  sobre el `MessageSource` de Spring. `spring.messages.fallback-to-system-locale: false`
  (`src/main/resources/application.yaml:33-36`) hace que `es` caiga en `messages.properties` y no en
  el idioma de la máquina. Una clave que no existe sale tal cual y deja un `warn`: el handler nunca
  falla por un texto. El adapter precarga los dos bundles en `@PostConstruct` porque la primera
  lectura de un bundle va al disco y en el event loop la corta BlockHound. Guardia:
  `TextosDeErrorTest` (mismas claves y mismos `{n}` en los dos archivos, ningún texto vacío, toda
  clave del código existe, ninguna clave no de error sin uso, ningún literal en constraints y
  validadores; FIN-189, FIN-215).
- [x] 1.4 **Vía 2: `switch` sin `default` en los catálogos** (FIN-191).
  `CatalogItemResponse.from(AccountType, Language)` y `from(TransactionType, Language)` (`switch`
  por idioma y dentro por tipo) y `CurrencyResponse.from(Currency, Language)` (en `ES` el `name`
  guardado; en `EN` el mapa `NOMBRES_EN`, y si la moneda no está, el `name` guardado), en
  `core/infrastructure/adapter/in/web/dto/`. Por qué: un tipo o un idioma nuevo no compila hasta
  tener su texto, mientras que una clave `catalogo.*` faltante saldría como la clave y pediría un
  test que recorra los enums contra los dos archivos; para nueve tipos y nueve monedas el `switch`
  es más corto. Es presentación, así que vive en la capa web, sin puerto ni caso de uso. Citar el
  `design.md` de FIN-191 como origen.
- [x] 1.5 **Los datos no se traducen** (FIN-188). Descripciones de movimientos, nombres de cuentas y
  categorías salen tal como están. La semilla de categorías tiene una fila por idioma en
  `finance.default_categories` (`language`) y el alta copia la del idioma del usuario. La excepción
  son las dos categorías de respaldo (`is_fallback`, una por tipo): al cambiar el idioma,
  `UserUseCase` pide `updateProfile(perfil, true)` (`core/application/usecase/UserUseCase.java:73-79`)
  y `UserR2dbcAdapter.renombrarRespaldo` les da, en la misma transacción, el nombre de la de su tipo
  en la semilla del idioma nuevo, salvo a la que chocaría con otra categoría viva del usuario, que
  conserva el suyo (`core/infrastructure/adapter/out/persistence/UserR2dbcAdapter.java:227-240, 351`).
- [x] 1.6 **Agregar un idioma**, en dos listas:
  - *Lo señalan el compilador o la suite*: la constante en `Language` (rompe la compilación de los
    tres `switch` de 1.4; `NOMBRES_EN` necesita su par); `messages_<xx>.properties` con todas las
    claves, más su comparación en `TextosDeErrorTest`, que hoy solo compara `es` con `en`
    (`TextosDeErrorTest.java:64-76`).
  - *Cae en español sin avisar*: `IdiomaDeLaPeticion.ADMITIDOS`; `Formatos.IDIOMA`
    (`core/infrastructure/adapter/in/web/dto/validation/Formatos.java:44`); `idiomaDe` y
    `precargar` de `TextoDeErrorMessageSourceAdapter`; el formato de montos `es-CO` / `en-US` de
    `AssistantUseCase.dinero` y `TextosDelBot` (`"en".equals(...) ? Locale.US : COLOMBIA`); la regla
    del `language_code` de `EventoDeTelegram`; en la base, los `CHECK` `ck_users_language` y
    `ck_default_categories_language` y la semilla de categorías en el idioma nuevo (`schema.sql`,
    `seed.sql` y su `update/`); el contrato de `docs/api/`.
  Cerrar con el coste: la vía 1 es traducir un archivo; la vía 2 son unas líneas que el compilador
  pide; lo caro es la segunda lista, que nadie avisa.
- [x] 1.7 Comprobar contra el código cada nombre citado en la sección (clase, método, clave de
  configuración, constraint): `grep -rn "<nombre>" src/main docs/database` devuelve al menos una
  línea por nombre.

## 2. El enlace desde `AGENTS.md`

- [x] 2.1 En `AGENTS.md`, sección *Errores*, la frase «Un texto de error es una clave `error.…` con
  su línea en `messages.properties` y `messages_en.properties`; el dominio no arma frases, las
  resuelve `WebExceptionHandler` en el idioma de la petición.» termina con
  `([Idioma](docs/arquitectura.md#idioma))`. Verificación: el ancla existe (`grep -n "^## Idioma"
  docs/arquitectura.md`).

## 3. Verificación

- [x] 3.1 `.\gradlew.bat build` en verde, con el conteo de tests y la cobertura.
- [x] 3.2 `pwsh -NoProfile -File .claude/scripts/verificar-bruno.ps1 -RecargarDatos` en verde, con
  los conteos de `bru`.
