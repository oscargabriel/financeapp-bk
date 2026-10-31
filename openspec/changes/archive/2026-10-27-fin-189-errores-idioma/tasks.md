# Tasks

Rutas de `src/main/java/com/oscargabriel/financeapp/` abreviadas desde el módulo; los tests van en
el mismo paquete bajo `src/test/java`. Las claves siguen la decisión 1 de `design.md`
(`error.<área>.<qué-pasa>`) y el español copia el literal de hoy tal cual, sin tildes nuevas. Al
convertir un archivo, todos sus textos de error van en el mismo paso: claves en el código, la línea
en `messages.properties` y su traducción en `messages_en.properties`.

## 1. Textos por idioma y errores con clave

Skills: `java-architect`, `java-exceptions`.

- [x] 1.1 `src/main/resources/messages.properties` y `messages_en.properties` (vacíos de entrada, se
  llenan por grupo); `spring.messages.basename: messages` y `fallback-to-system-locale: false` en
  `src/main/resources/application.yaml` y en `src/test/resources/application.yaml`. Verifica:
  `CloudRunConfigTest` sigue verde y el test de 1.3.
- [x] 1.2 `compartido/domain/exceptions/DomainError.java`: `record DomainError(String code, String
  clave, List<Object> argumentos, String field)` con `of(code, clave, field)` y `of(code, clave,
  field, Object... argumentos)`. `DomainException`: los tres constructores conservan su forma, con
  la clave donde iba la descripción; `getMessage()` es la clave del primer error. Ajustar
  `compartido/infrastructure/adapter/in/web/dto/ErrorDetail.java` (`from(DomainError)` sale: lo
  reemplaza la resolución de 2.4). Verifica: `DomainExceptionTest`.
- [x] 1.3 Puerto `compartido/domain/port/out/TextoDeErrorPort.java` (`String texto(String clave,
  List<Object> argumentos, Locale idioma)`) y adapter
  `compartido/infrastructure/adapter/out/TextoDeErrorMessageSourceAdapter.java` sobre el
  `MessageSource` de Boot: con argumentos, MessageFormat; clave inexistente → devuelve la clave y
  `log.warn`. Verifica: `TextoDeErrorMessageSourceAdapterTest` (es, en, con argumento y `choice`,
  clave inexistente).
- [x] 1.4 `TextosDeErrorTest` en `src/test/java/.../compartido/infrastructure/adapter/out/` con los
  puntos 1 a 3 de la decisión 6 (mismas claves, mismos `{n}`, todo literal `"error.…"` de
  `src/main/java` existe). El punto 4 se agrega en 6.3, cuando ya no quedan literales. Criterio
  «Un test falla si algún texto no existe en los dos idiomas». Verifica: el test, viéndolo fallar
  con una clave solo en español antes de dejarlo verde.
- [x] 1.5 Soporte `compartido/support/TextoEnEspanol.java` (`es(DomainError)`, `es(String clave,
  Object... argumentos)`) sobre `messages.properties`, y `compartido/support/Violaciones.java` que
  resuelve cada mensaje con él (decisión 7). Verifica: los tests que ya usan `Violaciones` siguen
  verdes a medida que se convierten los DTOs.

## 2. El idioma de la petición

Skills: `java-security`, `java-architect`, `java-exceptions`, `bruno-cli`. Ítem 3 del `## Riesgo` del
issue: este grupo cambia el código de errores que comparten todos los endpoints; lo cubren
`WebExceptionHandlerTest`, `WebExceptionHandlerIT` y `JwtSecurityIT`.

- [x] 2.1 Bruno primero, fallando: carpeta `bruno/errors/` (`folder.yml` con el `seq` siguiente al
  último). `alta-en.yml` (POST `/auth/register` con `Accept-Language: en-US,en;q=0.9`, correo
  `errores-<Date.now()>@bruno.local`, como `bruno/users/idioma-alta-en.yml`), `login.yml` (guarda
  `tokenErrores`), `sin-token-en.yml` (GET `/accounts` sin token con `Accept-Language: en` → 401
  `UNAUTHENTICATED` `authorization` con el texto inglés), `sin-token-sin-cabecera.yml` (→
  "Autenticacion requerida"), `sin-token-fr.yml` (`fr-FR` → español), `sin-token-mal-formada.yml`
  (`;;;` → español). Verifica: `bru run errors --env local` falla en los casos en inglés.
- [x] 2.2 `compartido/infrastructure/adapter/in/web/IdiomaDeLaPeticion.java`: `LocaleContextResolver`
  de la decisión 5, con `ATRIBUTO` y `static String codigoDe(String acceptLanguage)`; bean
  `localeContextResolver` en una configuración nueva, `compartido/infrastructure/config/IdiomaConfig.java`. `core/infrastructure/
  adapter/in/web/IdiomaPreferido.java` delega en `codigoDe`. Verifica: `IdiomaDeLaPeticionTest`
  (atributo gana a la cabecera, `en-US`, `fr-FR`, ausente, `;;;`) y el test existente de
  `IdiomaPreferidoTest`.
- [x] 2.3 `SesionDelTokenPort.abierta` → `Mono<String> idiomaDeLaSesion(UUID userId, long version)`
  (vacío si la sesión no está abierta); `core/infrastructure/adapter/out/persistence/
  SesionDelTokenR2dbcAdapter.java` cambia la consulta a `SELECT language ...` con el mismo filtro.
  `compartido/infrastructure/config/JwtConfig.java`: `CLAIM_IDIOMA = "idioma"` y
  `conSesionAbierta` reconstruye el `Jwt` con ese claim, pisando el que traiga el token. Filtro
  `compartido/infrastructure/config/IdiomaDelToken.java` agregado en
  `SecurityConfig.jwtSecurityFilterChain` con `addFilterAfter(..., SecurityWebFiltersOrder.AUTHENTICATION)`,
  que copia el claim al atributo. `compartido/support/SesionSiempreAbierta.java` devuelve `"es"`.
  Verifica: `JwtConfigTest` (claim desde la base; un token con `idioma` propio queda con el de la
  base; sesión cerrada sigue siendo 401) y `SecurityConfigTest`.
- [x] 2.4 `WebExceptionHandler`: cada `ErrorDetail` se arma con `TextoDeErrorPort` y
  `request.exchange().getLocaleContext().getLocale()`; los `FieldError` y los
  `ParameterValidationResult` resuelven su `getDefaultMessage()` como clave. Sus literales pasan a
  claves (`error.peticion.cuerpo-invalido`, `error.peticion.numero-invalido`,
  `error.peticion.argumento-invalido`, `error.peticion.recurso-no-encontrado`,
  `error.peticion.cuerpo-grande`, `error.peticion.no-procesada`, `error.servidor.inesperado`),
  también el del `onErrorResume` de `respond`. `ServerWebInputException` usa siempre
  `error.peticion.cuerpo-invalido`; `IllegalArgumentException` resuelve su mensaje si es una clave
  existente y si no usa `error.peticion.argumento-invalido` y loguea el mensaje (decisión 9).
  `UnauthenticatedEntryPoint` y `UsuarioDelToken` usan `error.autenticacion.requerida`; el entry
  point recibe el `TextoDeErrorPort` por constructor desde `SecurityConfig`. Verifica:
  `WebExceptionHandlerTest` (500 en inglés sin el mensaje, IAE sin clave, IAE con clave,
  `JSON_PARSING_ERROR` fijo), `WebExceptionHandlerIT` (400 acumulado en inglés con un usuario `en`;
  `Accept-Language: es` no gana al idioma guardado), `JwtSecurityIT` (401 en inglés, `fr-FR`, sin
  cabecera, mal formada, Bearer mal firmado con `en`), `telegram/.../TelegramWebhookIT` (401 con
  `Accept-Language: en`) y los requests de 2.1 en verde.

## 3. core: casos de uso, dominio y adapters de salida

Skills: `java-exceptions`, `bruno-cli`.

- [x] 3.1 Bruno primero, fallando, en `bruno/errors/`: `login-fallido-en.yml` (POST `/auth/login`
  con el correo de `alta-en` y otra contraseña, `Accept-Language: en` → 401 `INVALID_CREDENTIALS`
  `credentials` en inglés) y `cuenta-ajena-en.yml` (DELETE `/accounts/<uuid v7 inexistente>` con
  `tokenErrores` → 404 `NOT_FOUND` `id` en inglés). `bruno/accounts/borrar-cuenta-con-programado.yml`
  ya prueba "1 movimiento programado" en español y no cambia.
- [x] 3.2 Convertir `core/application/usecase/`: `AccesoTotal`, `AccountUseCase`
  (`sinSeriesSiSeDesactiva`, `impedimentos`, `enUsoPor`, `seriesActivas`, `invalido`, `enUso`, con
  la decisión 2 para el singular y el plural), `AffiliationUseCase`, `AprobacionDePendientes`,
  `AuthUseCase`, `CategoryUseCase` (la frase de «la usa/la usan» con `choice`), `ConversorDeMontos`,
  `GetMonthlySpendingUseCase` y `TransactionReportUseCase` (el `e.getMessage()` de `MonthRange` pasa
  como clave), `InstallmentPurchaseUseCase`, `RecurrenceUseCase`, `ReferenciasDelUsuario`,
  `ReglasDelAlta`, `ResolveExchangeRateUseCase` (moneda, campo y monedas como argumentos),
  `SaldoNoNegativo`, `TransactionBatchValidator`, `TransactionUseCase`, `UserUseCase`. Verifica:
  sus `*UseCaseTest` y `AccesoTotalTest`, con `e.description()` cambiado por
  `TextoEnEspanol.es(e)` y el texto esperado intacto.
- [x] 3.3 Convertir `core/domain/model/`: `Language`, `MonthRange`, `RecurrenceRule`,
  `TransactionReportFilter` (mensajes de `IllegalArgumentException` como clave). Y los adapters de
  salida: `core/infrastructure/adapter/out/exchangerate/ExchangeRateApiAdapter` (`NO_DISPONIBLE`),
  el de Google (`GoogleIdTokenVerifierAdapter`), `persistence/AccountR2dbcAdapter`,
  `AffiliationR2dbcAdapter`, `CategoryR2dbcAdapter`, `SinTasaDeCambio`, `UserR2dbcAdapter`.
  Verifica: `RecurrenceTest`, `ExchangeRateApiAdapterTest`, `SinTasaDeCambioTest`, `MonthRangeTest` y los de 3.1 en verde.

## 4. core: controladores, DTOs y validadores

Skills: `java-exceptions`, `bruno-cli`.

- [x] 4.1 Bruno primero, fallando, en `bruno/errors/`: `cuenta-sin-campos-en.yml` (POST `/accounts`
  con `{}` y `tokenErrores` → 400 con `VALIDATION_ERROR` sobre `name`, `type` y `currencyCode`,
  todas en inglés, comparadas por contenido), `cuenta-cabecera-es.yml` (lo mismo con
  `Accept-Language: es` → sigue en inglés), `idioma-a-es.yml` (PATCH `/users/me` con
  `{"language":"es"}`) y `cuenta-sin-campos-es.yml` (el mismo POST → "El nombre es obligatorio" y
  los demás en español).
- [x] 4.2 Convertir los `message` de `core/infrastructure/adapter/in/web/dto/`:
  `ChangePasswordRequest`, `CreateAccountRequest`, `CreateCategoryRequest`,
  `CreateInstallmentPurchaseRequest`, `CreateRecurrenceRequest`, `CreateTransactionRequest`,
  `FirstPasswordRequest`, `GoogleLoginRequest`, `GoogleRegisterRequest`, `LoginRequest`,
  `PendingBatchRequest`, `RefreshTokenRequest`, `RegisterUserRequest`, `SendAffiliationRequest`,
  `ShareRequest`, `UpdateAccountRequest`, `UpdateCategoryRequest`,
  `UpdateInstallmentPurchaseRequest`, `UpdateRecurrenceRequest`, `UpdateTransactionRequest`,
  `UpdateUserProfileRequest`; y de `dto/validation/`: los `default` de `CamposDeCredito`, `Fecha`,
  `FechaConOffset`, `ReglasDePartes`, `ReglasDeSerie`, `ReglasDeTransferencia`,
  `SaldoInicialSegunElTipo`, `SinRepetidos`, `TasaMensual`, `ZonaIana`, los textos que pasan a
  `buildConstraintViolationWithTemplate`, y las constantes `Formatos.MENSAJE_CELULAR` y
  `Tasas.FUERA_DE_RANGO`. Verifica: los `*RequestTest` y los tests de `dto/validation/` (vía
  `Violaciones`, que resuelve en español), `UpdateInstallmentPurchaseRequestTest`.
- [x] 4.3 Convertir los literales de los controladores de `core/infrastructure/adapter/in/web/`:
  `AccountController`, `AffiliationController`, `CatalogController`, `CategoryController`,
  `ExchangeRateController`, `InstallmentPurchaseController`, `MonthlySpendingController`,
  `RecurrenceController`, `TransactionController`, `TransactionReportController`,
  `UserController`. Verifica: sus `*IT`/`*ControllerTest` sin cambios en el texto esperado, y los
  requests de 4.1 en verde.

## 5. ia y telegram

Skills: `java-exceptions`.

- [x] 5.1 Convertir `ia/domain/model/AssistantFile` y `AssistantMessage` (IAE),
  `ia/infrastructure/adapter/in/web/LectorDeMensajeMultipart` (sus constantes `SIN_MENSAJE`,
  `TEXTO_LARGO` con el tope como argumento, `TEXTO_REPETIDO`, `TIPO_NO_ADMITIDO`, `ARCHIVO_GRANDE`,
  `TOTAL_GRANDE`, `ARCHIVO_VACIO`, `AUDIO_REPETIDO`), `dto/AssistantMessageRequest`,
  `adapter/out/assistant/GeminiAssistantAdapter` (`NO_DISPONIBLE`) y `StubAssistantAdapter`. No se
  tocan `AssistantUseCase.NO_SOPORTADO` ni `AMBAS_FECHAS`: son del 200. Verifica:
  `LectorDeMensajeMultipartTest` con `TextoEnEspanol`, y un caso de 502 en inglés en `AssistantControllerTest`.
- [x] 5.2 `ia/application/usecase/AssistantUseCase.descripciones` resuelve cada `DomainError` con
  `TextoDeErrorPort` y `Locale.of("es")` (decisión 8); el puerto entra por su `@AllArgsConstructor`.
  Verifica: el test existente de `AssistantUseCaseTest` sobre el rechazo del alta sigue con el
  texto español; `bruno/assistant/` sin cambios.
- [x] 5.3 Convertir `telegram/infrastructure/adapter/in/web/dto/TelegramUpdateRequest`,
  `adapter/out/telegram/StubTelegramBotAdapter` y `TelegramBotApiAdapter` (`NO_ENVIADO`,
  `NO_DESCARGADO`, `noDisponible`). `TextosDelBot` no se toca. Verifica: los tests de telegram.

## 6. Contrato, reglas y cierre de la conversión

- [x] 6.1 `docs/api/generalidades.md`, sección Errores: cómo se elige el idioma de `description`
  (Bearer → idioma guardado; sin Bearer válido → `Accept-Language`, `es` por defecto), que `code` y
  `field` no cambian, y que el `JSON_PARSING_ERROR` sale con un texto fijo. Verifica: lectura.
- [x] 6.2 `AGENTS.md`, sección Errores: «Un texto de error es una clave `error.…` con su línea en
  `messages.properties` y `messages_en.properties`; el dominio no arma frases, las resuelve
  `WebExceptionHandler` en el idioma de la petición». Verifica: lectura.
- [x] 6.3 Agregar a `TextosDeErrorTest` el punto 4 de la decisión 6 (ningún `message = "…"` ni
  `default "…"` de `src/main/java` fuera de una clave `error.`), y `grep` de los literales en
  español que queden en `new DomainException(` y `DomainError.of(`. Verifica: `TextosDeErrorTest`
  verde.
- [x] 6.4 Replicar `bruno/errors/` en `bruno-personal/errors/` (rutas, cuerpos, cabeceras,
  autenticación) sin ejecutarla. Verifica: los archivos existen.

## 7. Verificación

- [x] 7.1 `.\gradlew.bat build` en verde (suite y cobertura 85/90), con los conteos reales.
- [x] 7.2 `pwsh -NoProfile -File .claude/scripts/verificar-bruno.ps1 -RecargarDatos` en verde, con
  los conteos reales; `bruno/errors/` incluida.
