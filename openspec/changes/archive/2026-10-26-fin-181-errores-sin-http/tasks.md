# Tasks

Rutas relativas a `src/main/java/com/oscargabriel/financeapp/` y `src/test/java/com/oscargabriel/financeapp/`. La
tabla `HttpStatus` → `ErrorCategory` está en `design.md`; toda la migración la aplica uno a uno.

## 1. Tipos nuevos y su traducción en el handler

Skills: `java-exceptions`, `java-architect`. `java-exceptions` describe la forma anterior (`BadRequestException` con
`HttpStatus`): donde choque con `design.md`, manda `design.md`.

- [x] 1.1 Crear `compartido/domain/exceptions/ErrorCategory.java` (enum con `INVALID_INPUT`, `UNAUTHENTICATED`,
  `FORBIDDEN`, `NOT_FOUND`, `CONFLICT`, `UPSTREAM_FAILURE`), `compartido/domain/exceptions/DomainError.java` (record
  `code`, `description`, `field` con `of(...)`) y `compartido/domain/exceptions/DomainException.java` (`@Getter`,
  `category`, `errors`, los tres constructores de `design.md`), sin imports de Spring ni de Jackson. Test:
  `compartido/domain/exceptions/DomainExceptionTest` con los dos casos de `BadRequestExceptionTest` (sin detalles el
  mensaje es genérico; con detalles, la descripción del primero) y uno de la causa conservada.
- [x] 1.2 `ErrorDetail.from(DomainError)` en `compartido/domain/exceptions/responses/ErrorDetail.java` (se mueve en el
  grupo 2). En `compartido/infrastructure/adapter/in/web/WebExceptionHandler.java`: `case DomainException` antes de
  `BadRequestException` (convive hasta el grupo 2), `private static HttpStatus statusDe(ErrorCategory)` con `switch`
  sin `default`, y `cuerpoDe(DomainException)` que arma el `ErrorResponse` con `ErrorDetail::from`. Tests en
  `WebExceptionHandlerTest`: `@ParameterizedTest` con `@CsvSource` de las seis categorías y su status, y uno con dos
  errores, uno de `field` nulo, que comprueba el cuerpo completo. Cubre el ítem 3 de *Riesgo* (status y cuerpo).

## 2. Migración de main y tests en un solo paso

Sin skills: reemplazo mecánico por la tabla de `design.md`.

- [x] 2.1 Mover con `git mv` `compartido/domain/exceptions/responses/ErrorResponse.java` y `ErrorDetail.java` a
  `compartido/infrastructure/adapter/in/web/dto/`, cambiando solo el paquete. Ajustar el import en
  `WebExceptionHandler`, `UnauthenticatedEntryPoint` y `core/infrastructure/adapter/in/web/dto/FailedApprovalResponse.java`;
  éste mapea `fallido.errors()` con `ErrorDetail::from`.
- [x] 2.2 `ErrorDetail` → `DomainError` (tipo, `of`, y los getters `getCode()`/`getDescription()`/`getField()` →
  `code()`/`description()`/`field()`) en el dominio y los casos de uso: `core/domain/model/FailedApproval.java`,
  `core/domain/model/RecurrenceRule.java` (`errores`, `error`), `core/application/usecase/AccesoTotal.java`,
  `AccountUseCase.java`, `AprobacionDePendientes.java` (`enOrden`, `deEstado`, `invalido`, `rechazarSiHay`),
  `CategoryUseCase.java`, `InstallmentPurchaseUseCase.java`, `RecurrenceUseCase.java`, `ReferenciasDelUsuario.java`,
  `SaldoNoNegativo.java` (`faltantes`, `insuficiente`), `TransactionBatchValidator.java`, `TransactionUseCase.java`, y
  `ia/application/usecase/AssistantUseCase.java`, `puente/GruposDelBotAdapter.java`.
- [x] 2.3 `new BadRequestException(HttpStatus.X, …)` → `new DomainException(ErrorCategory.Y, …)` en todo `main`:
  `compartido/infrastructure/adapter/in/web/UsuarioDelToken.java`; en `core/application/usecase/` los casos de uso
  del 2.2 más `AffiliationUseCase`, `AuthUseCase`, `ConversorDeMontos`, `GetMonthlySpendingUseCase`,
  `ResolveExchangeRateUseCase`, `TransactionReportUseCase`, `UserUseCase`, `ReglasDelAlta`; en
  `core/infrastructure/adapter/in/web/` `AccountController`, `AffiliationController`, `CatalogController`,
  `CategoryController`, `ExchangeRateController`, `InstallmentPurchaseController`, `MonthlySpendingController`,
  `RecurrenceController`, `TransactionController`, `TransactionReportController`, `UserController`; en
  `core/infrastructure/adapter/out/` `exchangerate/ExchangeRateApiAdapter`, `google/GoogleIdTokenVerifierAdapter`,
  `persistence/AccountR2dbcAdapter`, `AffiliationR2dbcAdapter`, `CategoryR2dbcAdapter`, `SinTasaDeCambio`,
  `UserR2dbcAdapter`; en `ia/` `infrastructure/adapter/in/web/LectorDeMensajeMultipart`,
  `infrastructure/adapter/out/assistant/GeminiAssistantAdapter` y `StubAssistantAdapter`; en `telegram/`
  `infrastructure/adapter/out/telegram/TelegramBotApiAdapter` y `StubTelegramBotAdapter`. Antes de empezar,
  `grep -rl BadRequestException src/main` da la lista exacta; al terminar tiene que salir vacía salvo la propia clase.
  Quitar el import de `HttpStatus` donde quede sin uso.
- [x] 2.4 Las cuatro inspecciones comparan la categoría: `ConversorDeMontos.sinTasa` y `UserUseCase.sinTasa`
  (`NOT_FOUND`), `AssistantUseCase.esDeValidacion` (`INVALID_INPUT`) y `descripciones` (`getErrors()`,
  `DomainError::description`), `GruposDelBotAdapter.yaNoPendiente` (`NOT_FOUND`, y `CONFLICT` con `field()` igual a
  `status`). Las cubren sin cambiar sus asserts de comportamiento `CreateTransactionsUseCaseTest` (el 502 sin
  tasa de `ConversorDeMontos`), `UserUseCaseTest`, `AssistantUseCaseTest` y `GruposDelBotAdapterTest`.
- [x] 2.5 Javadoc que nombra la clase y el status: `core/domain/port/out/AccountRepositoryPort.java`,
  `CategoryRepositoryPort.java`, `ia/domain/port/out/AssistantModelPort.java` y `PendingMovementPort.java` pasan a
  `DomainException` con su categoría.
- [x] 2.6 Migrar los 37 archivos de test (`grep -rlE "BadRequestException|ErrorDetail|ErrorResponse" src/test`):
  construcción con `ErrorCategory`, `getHttpStatus()` → `getCategory()`, `getErrorResponse().getErrors()` →
  `getErrors()`, `ErrorDetail` → `DomainError` y sus accessors, salvo en `WebExceptionHandlerTest`, que sigue usando
  el `ErrorDetail` web. Los `*ControllerTest` y `*IT` que comprueban el status HTTP real con `WebTestClient`
  (`expectStatus()`) **no cambian esos asserts**: son los que prueban que la tabla se aplicó bien.
- [x] 2.7 Borrar con `git rm` `compartido/domain/exceptions/BadRequestException.java` y su
  `BadRequestExceptionTest.java` (sus casos ya están en `DomainExceptionTest`), y quitar el `case BadRequestException`
  de `WebExceptionHandler`. Verificación: `.\gradlew.bat test` en verde y
  `grep -rlE "import (org\.springframework|com\.fasterxml)" src/main/java --include=*.java | grep /domain/` vacío.

## 3. Documentación

Sin skills.

- [x] 3.1 `docs/arquitectura.md`, sección *Multipart*: `LectorDeMensajeMultipart` lanza `DomainException` con
  categoría `INVALID_INPUT`. En *El 401* no cambia nada (sigue nombrando `WebExceptionHandler` y
  `UnauthenticatedEntryPoint`). `docs/api/` no se toca. Verificación: `git diff --stat docs/api` vacío.

## 4. Verificación

- [x] 4.1 `.\gradlew.bat build` en verde, con los conteos de tests y la cobertura (85 % línea, 90 % rama).
- [x] 4.2 `pwsh -NoProfile -File .claude/scripts/verificar-bruno.ps1 -RecargarDatos` en verde con `git diff --stat bruno`
  vacío: la colección pasa sin tocar sus asserts.
