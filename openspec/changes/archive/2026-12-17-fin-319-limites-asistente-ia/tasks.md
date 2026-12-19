# Tasks

## 1. Acotar `CupoDeMensajes` sin `synchronized` global

Skills: `java-architect`
Arrastra: `CupoDeMensajesProperties`, usado en 4 archivos (`CupoDeMensajesProperties`, `CupoDeMensajes`, `CupoDeMensajesPropertiesTest`, `CupoDeMensajesTest`).

- [x] 1.1 Añadir `@Positive int cupoMaxEntradas` a `src/main/java/com/oscargabriel/financeapp/ia/application/config/CupoDeMensajesProperties.java` y configurar `asistente.cupo-max-entradas` (default `10000`) en `src/main/resources/application.yaml` y `src/test/resources/application.yaml`. Verificar con `CupoDeMensajesPropertiesTest` (incluyendo valor positivo y rechazo de 0/negativo) y `CloudRunConfigTest`.
- [x] 1.2 Reescribir `src/main/java/com/oscargabriel/financeapp/ia/application/usecase/CupoDeMensajes.java` (`admitir`, `observarInstante`, `liberarLugar`) con `ConcurrentHashMap<UUID, List<Instant>>`, `AtomicReference<Instant>` y tope `propiedades.cupoMaxEntradas()` sin `synchronized` global (evicción de vencidos primero y luego del usuario con actividad más antigua). Cubre riesgo de consumo de cuota/memoria. Verificar con `CupoDeMensajesTest` (todos los escenarios existentes más tope de entradas, purga de vencidos antes de desalojo y concurrencia entre usuarios distintos).

## 2. Blindar `systemInstruction` y fijar `maxOutputTokens` en `GeminiAssistantAdapter`

Skills: ninguna (de la tabla de `proponer.md`; revisar `integracion-llm` al tocar la petición a Gemini).

- [x] 2.1 En `src/main/java/com/oscargabriel/financeapp/ia/infrastructure/adapter/out/assistant/GeminiAssistantAdapter.java`, añadir `"generationConfig", Map.of("maxOutputTokens", 8192)` en `cuerpo(...)`. Cubre riesgo de consumo de cuota de Gemini. Verificar con `GeminiAssistantAdapterTest` comprobando `generationConfig.maxOutputTokens == 8192` en el JSON enviado al servidor falso.
- [x] 2.2 En `src/main/java/com/oscargabriel/financeapp/ia/infrastructure/adapter/out/assistant/GeminiAssistantAdapter.java`, aplicar `enUnaLinea(...)` en `lista(...)` y sobre `pendiente.aclaracion()` en `aclaracion(...)`, e introducir sustitución de marcadores en una sola pasada (`plantilla(String, Map<String, String>)` con `Matcher.replaceAll` y `Matcher.quoteReplacement`) en `instruccion(...)`, `aclaracion(...)` y `grupo(...)`. Cubre riesgo de seguridad (prompt injection). Verificar con `GeminiAssistantAdapterTest` probando saltos de línea en cuentas/categorías/aclaración, nombres con `{categorias}`/`{aclaracion}` y nombres con `$` y `\`.

## 3. Límites de `crear_movimiento` y `consultarMovimientos()` en `AssistantUseCase`

Skills: `java-architect`
Arrastra: `ReportQueryPort.findMovements`, usado en 4 archivos (`ReportQueryPort`, `AsistenteReporteR2dbcAdapter`, `AssistantUseCase`, `AssistantUseCaseTest`).

- [x] 3.1 En `src/main/java/com/oscargabriel/financeapp/ia/application/usecase/AssistantUseCase.java` (`crear`, `atendida`, `recordar`), rechazar con `NEEDS_CLARIFICATION` (`asistente.demasiados-movimientos` en `src/main/resources/messages.properties` y `src/main/resources/messages_en.properties`) cuando un turno supera 25 `crear_movimiento` (antes o después de `conOtros`), sin registrar movimientos ni guardar conversación pendiente. Cubre riesgo de consumo de cuota y abuso por turno. Verificar con `AssistantUseCaseTest` (26 movimientos rechazados sin crear ni guardar conversación; 25 movimientos admitidos).
- [x] 3.2 En `src/main/java/com/oscargabriel/financeapp/ia/domain/port/out/ReportQueryPort.java` y `src/main/java/com/oscargabriel/financeapp/ia/infrastructure/adapter/out/persistence/AsistenteReporteR2dbcAdapter.java` (`findMovements`), añadir parámetro `int limit` y cláusula `LIMIT :limit` en el SQL. En `AssistantUseCase.java` (`consultarMovimientos`, `resumen`), rechazar con `NEEDS_CLARIFICATION` (`asistente.rango.max-un-anio`) rangos mayores a 1 año antes de `series.catchUp`, solicitar `501` filas, truncar a `500` y añadir el aviso `asistente.resumen.movimientos-truncados` (en `messages.properties` y `messages_en.properties`) cuando hubo truncamiento. Verificar con `AssistantUseCaseTest` (rango > 1 año, rango == 1 año, > 500 filas con aviso de truncamiento, <= 500 filas sin aviso).

## 4. Límite de 1000 caracteres en Telegram, contrato y Bruno

Skills: `java-architect`, `bruno-cli`
Arrastra: `RespuestaDelAsistente`, usado en 8 archivos (`RespuestaDelAsistente`, `AsistenteDelBotPort`, `AsistenteDelBotAdapter`, `AtenderUpdateUseCase`, `TextosDelBot`, `AsistenteDelBotAdapterTest`, `AtenderUpdateUseCaseTest`, `TextosDelBotTest`).

- [x] 4.1 Escribir primero (RED) el request Bruno `bruno/telegram/webhook-texto-largo.yml` que envía a `POST /api/telegram/webhook` un mensaje vinculado de más de 1000 caracteres y comprueba 200 sin crear pendientes. Replicar el request en `bruno-personal/telegram/webhook-texto-largo.yml` sin ejecutarlo.
- [x] 4.2 Definir `MAX_TEXTO = 1000` en `src/main/java/com/oscargabriel/financeapp/ia/domain/model/AssistantMessage.java` (validando longitud con `error.asistente.mensaje-max-1000`) y referenciarlo desde `AssistantMessageRequest.java`; añadir `TextoDemasiadoLargo` a `src/main/java/com/oscargabriel/financeapp/telegram/domain/model/RespuestaDelAsistente.java` y comprobar el tope en `src/main/java/com/oscargabriel/financeapp/puente/AsistenteDelBotAdapter.java` (`atender`) sin llamar a `AssistantPort`. Verificar con `AssistantMessageTest` (o test del modelo) y `AsistenteDelBotAdapterTest`.
- [x] 4.3 Añadir `TOPE_TEXTO = 1000` en `src/main/java/com/oscargabriel/financeapp/telegram/domain/model/MensajeDeTelegram.java`, el texto fijo `telegram.texto-largo` en `src/main/resources/messages.properties` y `src/main/resources/messages_en.properties`, `textoDemasiadoLargo()` en `src/main/java/com/oscargabriel/financeapp/telegram/application/usecase/TextosDelBot.java`, y la comprobación previa en `src/main/java/com/oscargabriel/financeapp/telegram/application/usecase/AtenderUpdateUseCase.java` (`respuestaVinculada` y `respuesta`) para responder sin descargar archivo ni llamar al asistente. Cubre riesgo de contrato y cuota de Gemini. Verificar con `AtenderUpdateUseCaseTest` (texto > 1000 en `es`, pie de foto > 1000 en `en` sin descargar, texto == 1000 admitido), `TextosDelBotTest` y `TelegramWebhookIT`.
- [x] 4.4 Actualizar `docs/api/telegram.md` documentando el rechazo de textos y pies de más de 1000 caracteres en las tablas de mensajes de chat vinculado y *Textos en inglés*. Verificar coherencia con `messages.properties` y `messages_en.properties`.

## 5. Verificación final

Skills: ninguna.

- [x] 5.1 Correr `gradlew build` (compilación, suite completa y cobertura JaCoCo >= 85 % línea / >= 90 % rama) y `pwsh -NoProfile -File .claude/scripts/verificar-bruno.ps1 -RecargarDatos`, reportando los conteos reales en verde.
