# Proposal

Origen: `FIN-324` (epic `FIN-74`, Calidad y mantenimiento; lote `lote-2026-12-15-raiz`).

Decisiones del epic `FIN-74` que aplica este change:
- Los errores del dominio no conocen HTTP y `WebExceptionHandler` traduce la categoría a status y
  resuelve las claves de mensaje en el idioma de la petición (26-10-2026).
- ArchUnit hace cumplir las fronteras entre módulos del back (26-10-2026).
- Nombres del back: vocabulario de negocio en español sin sufijo, rol técnico en inglés con sufijo
  (26-10-2026).

## Why

Cuatro piezas de deuda técnica detectadas en la auditoría del back dejan flancos de resiliencia,
duplicación, internacionalización y uso innecesario de conexiones R2DBC: los clientes HTTP salientes
(`GoogleIdTokenVerifierAdapter`, `GeminiAssistantAdapter`, `TelegramBotApiAdapter` y
`ExchangeRateApiAdapter`) dependen del timeout de conexión por defecto del sistema operativo (y
Gemini del buffer de 256 KB de WebClient), `ExchangeRateController` duplica `DiaDelQuery.parse` y
emite literales en español sin i18n, siete controladores repiten el mismo parseo manual de UUID y
`CambiosDelGrupoAdapter` abre una transacción R2DBC incluso cuando no hay correcciones ni descartes.

## What Changes

- Configurar `ChannelOption.CONNECT_TIMEOUT_MILLIS` en el Netty `HttpClient` de
  `GoogleIdTokenVerifierAdapter`, `GeminiAssistantAdapter`, `TelegramBotApiAdapter` y
  `ExchangeRateApiAdapter`, añadir `responseTimeout` al `HttpClient` de
  `GoogleIdTokenVerifierAdapter` y fijar un `maxInMemorySize` explícito de 1 MB en
  `GeminiAssistantAdapter`.
- Reemplazar `parseDay` en `ExchangeRateController` por `DiaDelQuery.parse` y sustituir los literales
  `"from es obligatorio"` / `"to es obligatorio"` por claves i18n (`messages.properties` y
  `messages_en.properties`).
- Centralizar el parseo manual de UUID de path/query params en `UuidDelParametro` dentro de
  `compartido` y delegar en él los siete controladores (`AccountController`, `AffiliationController`,
  `CategoryController`, `InstallmentPurchaseController`, `PendingApprovalController`,
  `RecurrenceController` y `TransactionController`).
- Evitar abrir `transaccion.transactional(...)` en `CambiosDelGrupoAdapter.apply` cuando
  `correcciones` y `descartar` están vacíos.

## Capabilities

### New Capabilities

### Modified Capabilities
- `tasas-de-cambio`: los errores de validación por parámetros obligatorios ausentes en
  `GET /api/exchange-rates` (`from`, `to`, `date`) se resuelven mediante claves i18n en el idioma de
  la petición en lugar de literales en español, y `date` comparte la misma validación y clave que
  `DiaDelQuery`.

## Impact

- Código:
  - `core`: `GoogleIdTokenVerifierAdapter`, `ExchangeRateApiAdapter`, `ExchangeRateController`, los
    7 controladores con `parseId`/`uuid`, `messages.properties` y `messages_en.properties`.
  - `ia`: `GeminiAssistantAdapter`.
  - `telegram`: `TelegramBotApiAdapter`.
  - `compartido`: nueva clase `UuidDelParametro` en `infrastructure/adapter/in/web/`.
  - `puente`: `CambiosDelGrupoAdapter`.
- API: `GET /api/exchange-rates` mantiene status 400, `code: VALIDATION_ERROR` y `field` (`from`,
  `to`, `date`), pero `description` pasa a salir traducida según el idioma de la petición.
- Sin cambios de base de datos ni nuevas variables de entorno.

## Fuera de alcance

- Exponer propiedades `connect-timeout` nuevas en `application.yaml` para los cuatro adapters.
  Descartado al proponer: el timeout de conexión se acota a 5 s (o al `timeout` del adapter si es
  menor) sin añadir variables de despliegue.
- Refactorizar `TransactionReportController.parseAll`, que parsea listas genéricas con un
  `Function<String, T>` y no duplica el patrón `parseId`/`uuid`. Descartado al proponer: no es el
  mismo patrón duplicado.
