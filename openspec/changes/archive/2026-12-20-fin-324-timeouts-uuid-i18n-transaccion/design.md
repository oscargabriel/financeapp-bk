# Design

## Context

Ver `proposal.md` para la motivación y el origen (`FIN-324`, epic `FIN-74`). Los cambios tocan cuatro
áreas independientes sin alterar esquema de base de datos ni variables de entorno:

1. Cuatro adapters HTTP salientes (`GoogleIdTokenVerifierAdapter` y `ExchangeRateApiAdapter` en
   `core`, `GeminiAssistantAdapter` en `ia`, `TelegramBotApiAdapter` en `telegram`) construyen
   `WebClient.builder()` sin `HttpClient` configurado.
2. `ExchangeRateController` en `core` duplica el parseo de fechas de `DiaDelQuery` y construye textos
   literales (`campo + " es obligatorio"`).
3. Siete controladores en `core` repiten la conversión manual de `String` a `UUID` con `DomainException`.
4. `CambiosDelGrupoAdapter` en `puente` envuelve siempre el flujo de correcciones y descartes en
   `transaccion.transactional(...)`, incluso cuando ambas listas están vacías.

## Goals / Non-Goals

**Goals:**
- Acotar el timeout de conexión TCP en Netty `HttpClient` en los cuatro adapters, el `responseTimeout`
  en Google JWKS y el buffer en memoria en Gemini.
- Eliminar la duplicación de parseo de fecha en `ExchangeRateController` y resolver todos sus errores
  de validación por i18n (`es`/`en`).
- Centralizar el parseo manual de UUID de parámetros web en `compartido`.
- Evitar transacciones R2DBC vacías en `CambiosDelGrupoAdapter`.

**Non-Goals:**
- Cambiar las firmas de puertos de entrada/salida ni las reglas de negocio de los casos de uso.
- Introducir propiedades de configuración nuevas en `application.yaml` o `deployment/Dockerfile`.

## Decisions

### 1. Timeout de conexión TCP (`CONNECT_TIMEOUT_MILLIS`) sin nuevas propiedades
Cada uno de los cuatro adapters crea un `reactor.netty.http.client.HttpClient` con
`HttpClient.create().option(ChannelOption.CONNECT_TIMEOUT_MILLIS, connectTimeoutMs)` conectado al
`WebClient.builder()` mediante `ReactorClientHttpConnector`.

El valor `connectTimeoutMs` se calcula como `Math.max(1, (int) Math.min(5_000L, timeout.toMillis()))`
(en Gemini se usa `intento`, que es el timeout por intento; en Google, Telegram y ExchangeRate-API, su
`timeout`). Así se fija un tope de 5 s para establecer la conexión TCP en producción y se respeta
cualquier timeout menor configurado en tests o entornos.

En `GoogleIdTokenVerifierAdapter` se añade además `.responseTimeout(timeout)` en el mismo `HttpClient`,
porque `NimbusReactiveJwtDecoder` ejecuta internamente la petición al JWKS y conviene que el cliente
Netty corte la lectura sin depender solo del `.timeout(timeout)` externo de Reactor.

**Alternativa descartada:** añadir claves `*.connect-timeout` en `application.yaml`,
`src/test/resources/application.yaml`, `docs/arquitectura.md` y `docs/despliegue.md`. Descartada
porque el issue no pide nuevos parámetros de despliegue y 5 s acotado por el timeout de la llamada es
suficiente para TCP connect.

**Alternativa descartada:** crear un helper compartido de `HttpClient` en `compartido`. Descartada
porque `compartido` hoy no depende de `reactor.netty.http.client.HttpClient` y cada adapter solo
requiere 3 líneas con opciones distintas (`responseTimeout` en Google, `maxInMemorySize` en Gemini y
Telegram).

### 2. Tope de buffer en memoria de `GeminiAssistantAdapter` en 1 MB
Se fija `MAX_IN_MEMORY_BYTES = 1024 * 1024` (1 MB) en
`.codecs(codecs -> codecs.defaultCodecs().maxInMemorySize(MAX_IN_MEMORY_BYTES))`, dentro del rango
pedido (512 KB–1 MB) y siguiendo el mismo patrón de `TelegramBotApiAdapter`.

**Alternativa descartada:** 512 KB. Respuestas de `generateContent` con múltiples llamadas de función o
metadatos pueden superar los 256 KB por defecto; 1 MB da holgura dentro del rango del criterio sin
abrir la puerta a respuestas ilimitadas.

### 3. Claves i18n en `ExchangeRateController` y reutilización de `DiaDelQuery.parse`
`ExchangeRateController` reemplaza `parseDay(date)` por `DiaDelQuery.parse(date, "date")`, que ya usa
`error.validacion.fecha-obligatoria-formato` y `error.validacion.fecha-dia-existente`. Para `from` y
`to` ausentes o en blanco, se añaden dos claves en `messages.properties` y `messages_en.properties`:
- `error.validacion.moneda-origen-obligatoria`:
  - `es`: `La moneda de origen es obligatoria`
  - `en`: `Source currency is required`
- `error.validacion.moneda-destino-obligatoria`:
  - `es`: `La moneda de destino es obligatoria`
  - `en`: `Target currency is required`

**Alternativa descartada:** una sola clave parametrizada (`{0} es obligatorio`). Descartada porque
dejaría el nombre técnico del query param (`from`/`to`) incrustado en prosa en español e inglés, en
contra del criterio de texto natural en ambos idiomas y del estilo del resto de `messages*.properties`.

### 4. Helper `UuidDelParametro` en `compartido`
Se crea `UuidDelParametro` en
`com.oscargabriel.financeapp.compartido.infrastructure.adapter.in.web`, junto a `DiaDelQuery` y
`UsuarioDelToken`, con dos métodos estáticos:
- `parse(String valor, String descripcion, String campo)` — valida que `valor` no sea `null` ni
  inválido para `UUID.fromString`, lanzando `DomainException(INVALID_INPUT, VALIDATION_ERROR,
  descripcion, campo, causa)`.
- `parseId(String valor, String descripcion)` — atajo que delega en `parse(valor, descripcion, "id")`.

Los siete controladores (`AccountController`, `AffiliationController`, `CategoryController`,
`InstallmentPurchaseController`, `PendingApprovalController`, `RecurrenceController`,
`TransactionController`) eliminan sus métodos privados `parseId`/`uuid` y llaman a `UuidDelParametro`,
conservando exactamente las mismas claves `error.validacion.id-*-uuid` y campos (`"id"`, `"groupId"`).

**Alternativa descartada:** ponerlo en `core/infrastructure/adapter/in/web/`. Descartada porque el
criterio pide centralizarlo en `compartido`, donde ya viven `DiaDelQuery` y `UsuarioDelToken`, para
que cualquier módulo pueda reutilizarlo sin violar fronteras de ArchUnit.

### 5. Omitir transacción R2DBC en `CambiosDelGrupoAdapter`
En `CambiosDelGrupoAdapter.apply(UUID userId, GroupChanges cambios)`, cuando
`cambios.correcciones().isEmpty() && cambios.descartar().isEmpty()`, se omite
`transaccion.transactional(...)` y se ejecuta directamente `Mono.defer(() -> confirmar(userId,
cambios.confirmar()))`. Si hay al menos una corrección o un descarte, el flujo transaccional se
mantiene idéntico al actual.

## Risks / Trade-offs

- [Excepción de `responseTimeout` en `GoogleIdTokenVerifierAdapter`] → `NimbusReactiveJwtDecoder`
  envuelve los errores de red del `WebClient` en `IllegalStateException`, que `verificar()` ya mapea a
  `UPSTREAM_FAILURE` (`EXTERNAL_SERVICE_ERROR`, 502). El test existente
  `responde502SiGoogleTardaMasQueElTimeout` verifica de punta a punta que el timeout sigue devolviendo
  502.
- [Cambio de texto de error en `GET /api/exchange-rates` cuando falta `from`, `to` o `date`] → Los
  clientes y la colección Bruno (`bruno/exchange-rates/falta-from.yml`, `fecha-invalida.yml`) validan
  `status = 400`, `code = VALIDATION_ERROR` y `field`, no el texto literal; el contrato
  (`docs/api/tasas-de-cambio.md`) no fija texto literal.
- [Tests unitarios de `CONNECT_TIMEOUT_MILLIS`] → Probar el timeout de conexión contra una IP no
  ruteable es lento y poco determinista; exponer un método estático package-private `crearHttpClient`
  en cada adapter permite verificar `ChannelOption.CONNECT_TIMEOUT_MILLIS` (y `responseTimeout` en
  Google) de forma determinista sobre `httpClient.configuration()`.
