# Tasks

## 1. Timeouts de WebClient y buffer en memoria en adapters salientes

Skills: ninguna.

- [x] 1.1 Configurar `ChannelOption.CONNECT_TIMEOUT_MILLIS` y `responseTimeout` en Netty `HttpClient` en `src/main/java/com/oscargabriel/financeapp/core/infrastructure/adapter/out/google/GoogleIdTokenVerifierAdapter.java` (constructor y método package-private `crearHttpClient(Duration timeout)` conectado con `ReactorClientHttpConnector`). Verificar en `src/test/java/com/oscargabriel/financeapp/core/infrastructure/adapter/out/google/GoogleIdTokenVerifierAdapterTest.java` con test de `crearHttpClient` (comprobando `CONNECT_TIMEOUT_MILLIS` acotado a `min(5000, timeout)` y `responseTimeout`) y con el test existente `responde502SiGoogleTardaMasQueElTimeout`.
- [x] 1.2 Configurar `ChannelOption.CONNECT_TIMEOUT_MILLIS` en Netty `HttpClient` y `maxInMemorySize` de 1 MB (`1024 * 1024`) en `src/main/java/com/oscargabriel/financeapp/ia/infrastructure/adapter/out/assistant/GeminiAssistantAdapter.java` (constructor y método package-private `crearHttpClient(Duration timeoutIntento)`). Verificar en `src/test/java/com/oscargabriel/financeapp/ia/infrastructure/adapter/out/assistant/GeminiAssistantAdapterTest.java` con test de `crearHttpClient` (comprobando `CONNECT_TIMEOUT_MILLIS`), un test que lea una respuesta > 256 KB (ej. ~300 KB) sin fallar y un test que rechace una respuesta > 1 MB como `EXTERNAL_SERVICE_ERROR`.
- [x] 1.3 Configurar `ChannelOption.CONNECT_TIMEOUT_MILLIS` en Netty `HttpClient` en `src/main/java/com/oscargabriel/financeapp/telegram/infrastructure/adapter/out/telegram/TelegramBotApiAdapter.java` (constructor y método package-private `crearHttpClient(Duration timeout)`). Verificar en `src/test/java/com/oscargabriel/financeapp/telegram/infrastructure/adapter/out/telegram/TelegramBotApiAdapterTest.java` con test de `crearHttpClient` (comprobando `CONNECT_TIMEOUT_MILLIS`) y la suite existente del adapter.
- [x] 1.4 Configurar `ChannelOption.CONNECT_TIMEOUT_MILLIS` en Netty `HttpClient` en `src/main/java/com/oscargabriel/financeapp/core/infrastructure/adapter/out/exchangerate/ExchangeRateApiAdapter.java` (constructor y método package-private `crearHttpClient(Duration timeout)`). Verificar en `src/test/java/com/oscargabriel/financeapp/core/infrastructure/adapter/out/exchangerate/ExchangeRateApiAdapterTest.java` con test de `crearHttpClient` (comprobando `CONNECT_TIMEOUT_MILLIS`) y la suite existente del adapter.

## 2. Reutilizar `DiaDelQuery.parse` e i18n en `ExchangeRateController`

Skills: `java-exceptions`.

- [x] 2.1 Añadir las claves `error.validacion.moneda-origen-obligatoria` y `error.validacion.moneda-destino-obligatoria` en `src/main/resources/messages.properties` (`La moneda de origen es obligatoria` / `La moneda de destino es obligatoria`) y `src/main/resources/messages_en.properties` (`Source currency is required` / `Target currency is required`). Verificar que `src/test/java/com/oscargabriel/financeapp/compartido/infrastructure/adapter/in/web/WebExceptionHandlerTest.java` (o el test de paridad de `messages*.properties` si existe) y `ExchangeRateControllerTest` las resuelven en ambos idiomas.
- [x] 2.2 Actualizar `src/main/java/com/oscargabriel/financeapp/core/infrastructure/adapter/in/web/ExchangeRateController.java`: eliminar `FORMATO_DIA` y `parseDay`, usar `DiaDelQuery.parse(date, "date")`, y actualizar `obligatorio(String valor, String campo, String clave)` para lanzar las claves `error.validacion.moneda-origen-obligatoria` y `error.validacion.moneda-destino-obligatoria` sin literales en español. Verificar en `src/test/java/com/oscargabriel/financeapp/core/infrastructure/adapter/in/web/ExchangeRateControllerTest.java` comprobando `status = 400`, `code = VALIDATION_ERROR`, `field` y `description` traducida en `es` (por defecto) y en `en` (`Accept-Language: en`) para `from`, `to` y `date` ausentes o inválidos.

## 3. Centralizar parseo de UUID en `compartido`

Skills: ninguna.

- [x] 3.1 Crear `src/main/java/com/oscargabriel/financeapp/compartido/infrastructure/adapter/in/web/UuidDelParametro.java` con `parse(String valor, String descripcion, String campo)` y `parseId(String valor, String descripcion)`. Verificar con `src/test/java/com/oscargabriel/financeapp/compartido/infrastructure/adapter/in/web/UuidDelParametroTest.java` (UUID válido, texto inválido y `null`, verificando `ErrorCategory.INVALID_INPUT`, `ErrorCodes.VALIDATION_ERROR`, clave y campo).
- [x] 3.2 Reemplazar `parseId`/`uuid` por `UuidDelParametro` en los 7 controladores de `src/main/java/com/oscargabriel/financeapp/core/infrastructure/adapter/in/web/`: `AccountController.java`, `AffiliationController.java`, `CategoryController.java`, `InstallmentPurchaseController.java`, `PendingApprovalController.java`, `RecurrenceController.java` y `TransactionController.java`. Verificar corriendo sus tests de controlador (`AccountControllerTest`, `AffiliationControllerTest`, `CategoryControllerTest`, `InstallmentPurchaseControllerTest`, `PendingApprovalControllerTest`, `RecurrenceControllerTest`, `TransactionControllerTest`) y `ArquitecturaTest`.

## 4. Omitir transacción vacía en `CambiosDelGrupoAdapter`

Skills: ninguna.

- [x] 4.1 Actualizar `apply(UUID userId, GroupChanges cambios)` en `src/main/java/com/oscargabriel/financeapp/puente/CambiosDelGrupoAdapter.java` para omitir `transaccion.transactional(...)` cuando `correcciones` y `descartar` están vacíos y ejecutar directamente `confirmar(userId, cambios.confirmar())`. Verificar en `src/test/java/com/oscargabriel/financeapp/puente/CambiosDelGrupoAdapterTest.java` comprobando `verifyNoInteractions(transaccion)` cuando `correcciones` y `descartar` están vacíos (con y sin confirmaciones), y que sí se invoca `transaccion.transactional(...)` cuando hay correcciones o cuando solo hay descartes.

## 5. Verificación

Skills: `verificar`.

- [x] 5.1 Correr `.\gradlew.bat build` y `pwsh -NoProfile -File .claude/scripts/verificar-bruno.ps1 -RecargarDatos` (vía `verificar`) y reportar los conteos reales en verde.
