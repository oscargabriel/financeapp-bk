# Design

## Context

Ver [proposal.md](proposal.md) para la motivación y las decisiones de `FIN-11` que aplica este cambio.
El asistente hace una sola llamada a Gemini por mensaje (sin `functionResponse`), redacta las respuestas con plantillas en el backend y comparte el cupo en memoria entre el chat web y Telegram en una sola instancia de Cloud Run.

## Goals / Non-Goals

**Goals:**
- Acotar la memoria de `CupoDeMensajes` y eliminar el `synchronized` global sobre los hilos de Reactor.
- Alinear el límite de texto/pie de Telegram (1000 caracteres) con el del chat web sin truncamiento ni llamadas innecesarias a Telegram o Gemini.
- Blindar la construcción de `systemInstruction` en `GeminiAssistantAdapter` y fijar `maxOutputTokens` en 8192.
- Acotar los recursos por turno en `AssistantUseCase` (25 `crear_movimiento`, 1 año y 500 filas en `consultarMovimientos`).

**Non-Goals:**
- Rate limit para chats no vinculados de Telegram (FIN-320).
- Cambiar el esquema JSON de `POST /api/assistant/messages` (`report` conserva exactamente sus campos actuales).
- Cambiar el número de llamadas al modelo por mensaje (sigue siendo una sola llamada).

## Decisions

### 1. `CupoDeMensajes` acotado con `ConcurrentHashMap` sin `synchronized` global
- **Decisión:** Reemplazar `LinkedHashMap` + `synchronized` en `admitir(UUID)` por `ConcurrentHashMap<UUID, List<Instant>>` con listas inmutables y `AtomicReference<Instant>` para `mayorInstanteObservado`. Agregar `maxEntradas` (`@Positive int`, default `10000` en `asistente.cupo-max-entradas`) a `CupoDeMensajesProperties`.
  - Si el usuario ya existe en el mapa, `computeIfPresent` actualiza solo su bucket sin ningún bloqueo global.
  - Si el usuario no existe, se purgan las entradas vencidas (`!ultimo.isAfter(haceUnDia)`). Si `historiales.size() >= maxEntradas`, se desaloja la entrada con último instante más antiguo antes de insertar; para serializar únicamente el desalojo cuando el mapa está al tope sin bloquear a usuarios existentes, se usa un `ReentrantLock` solo dentro del bloque de desalojo/alta cuando el mapa alcanza `maxEntradas`.
- **Alternativa descartada:** `synchronized` global (bloquea todos los usuarios sobre el event loop) o añadir Caffeine (dependencia externa innecesaria; el repo ya resuelve el mismo patrón con `ConcurrentHashMap` en `IntentosDeLogin`).

### 2. Tope de 1000 caracteres en Telegram y en el dominio `AssistantMessage`
- **Decisión:**
  - `AssistantMessage` define `public static final int MAX_TEXTO = 1000` y rechaza textos más largos con `ArgumentoInvalidoException("error.asistente.mensaje-max-1000")`. `AssistantMessageRequest.TOPE` referencia esa misma constante.
  - `AtenderUpdateUseCase.respuestaVinculada(...)` comprueba `mensaje.texto() != null && mensaje.texto().length() > MensajeDeTelegram.TOPE_TEXTO` (1000) **antes** de descargar cualquier adjunto o llamar a `AsistenteDelBotPort`, devolviendo `textosDelUsuario.textoDemasiadoLargo()` (`telegram.texto-largo` en `es`/`en`).
  - `AsistenteDelBotAdapter.atender(...)` comprueba también `conTexto != null && conTexto.length() > AssistantMessage.MAX_TEXTO` y devuelve `new RespuestaDelAsistente.TextoDemasiadoLargo()`, que `AtenderUpdateUseCase.respuesta(...)` traduce al mismo texto (defensa en profundidad, igual que `ArchivoNoAdmitido`).
- **Alternativa descartada:** Validar solo en el puente `AsistenteDelBotAdapter` descargaría fotos/audios de Telegram antes de rechazar un pie largo; truncar el texto silenciosamente incumple el contrato de FIN-319.

### 3. `maxOutputTokens = 8192` en `GeminiAssistantAdapter` sin `thinkingConfig`
- **Decisión:** Añadir `"generationConfig", Map.of("maxOutputTokens", 8192)` al cuerpo de `generateContent`.
- **Alternativa descartada:** Enviar `thinkingConfig.thinkingBudget`. `GEMINI_MODEL` es configurable por entorno y modelos sin thinking (p. ej. `gemini-2.0-flash`) rechazan `thinkingConfig` con HTTP 400. Fijar `maxOutputTokens` en 8192 es compatible con todos los modelos Gemini y ofrece margen amplio para thinking + function calls sin cortar la respuesta.

### 4. Sustitución de marcadores en una sola pasada y `enUnaLinea()` en `GeminiAssistantAdapter`
- **Decisión:** Introducir un método `plantilla(String texto, Map<String, String> valores)` basado en `Pattern.compile("\\{([a-z]+)\\}")` y `Matcher.replaceAll` con `Matcher.quoteReplacement`, usado en `instruccion(...)`, `aclaracion(...)` y `grupo(...)`. Aplicar `enUnaLinea(...)` en `lista(...)` (cuentas, tarjetas, categorías) y en `pendiente.aclaracion()`.
- **Alternativa descartada:** Mantener `.replace()` secuenciales (vulnerable a re-expansión si un nombre contiene `{categorias}`, `{tarjetas}` o `{aclaracion}`) o `String.replaceAll` sin `quoteReplacement` (falla con `$` o `\`).

### 5. Límites en `AssistantUseCase`: 25 `crear_movimiento`, 1 año y 500 filas en `consultarMovimientos()`
- **Decisión:**
  - En `crear(...)`: si `llamadas.size() > MAX_MOVIMIENTOS_POR_TURNO` (25) —verificado antes y después de `conOtros(...)`— responder `NEEDS_CLARIFICATION` (`asistente.demasiados-movimientos`) sin crear movimientos y **sin** guardar la conversación pendiente en `conversaciones` (flag `sinRecordar` en `Atendida`, para no persistir ni reinyectar listas masivas en `systemInstruction`).
  - En `consultarMovimientos(...)`:
    - Validar `rango.desde().plusYears(1).isBefore(rango.hasta())` antes de `series.catchUp(userId)` y lanzar `Aclaracion("asistente.rango.max-un-anio")`.
    - Cambiar `ReportQueryPort.findMovements(UUID userId, ReportFilter filter, Instant asOf, int limit)` para añadir `LIMIT :limit` en `AsistenteReporteR2dbcAdapter`. `AssistantUseCase` solicita `MAX_FILAS_CONSULTA + 1` (501): si llegan más de 500 filas, recorta a 500 y añade al `message` de `resumen(...)` el aviso traducido (`asistente.resumen.movimientos-truncados`).
- **Alternativa descartada:** Segunda query `COUNT(*)` (doble consulta a BD); devolver el resultado a Gemini para redactar (rompe el diseño de una llamada por mensaje de `integracion-llm`); agregar campo `truncated` al JSON de `AssistantReport` (fuera del contrato de FIN-319).

## Risks / Trade-offs

- **Desalojo bajo presión en `CupoDeMensajes`** → Si más de 10 000 usuarios activos simultáneos envían mensajes en la misma ventana de 24 h, el usuario con actividad más antigua puede ser desalojado y perder su historial diario. Mitigación: se purgan primero los vencidos, y el tope es configurable en `asistente.cupo-max-entradas`.
- **Cambio en `GeminiAssistantAdapter` (petición a Gemini)** → Al tocar el cuerpo enviado a Gemini (`generationConfig.maxOutputTokens` y `systemInstruction`), conviene ejecutar la verificación manual contra el modelo real (`integracion-llm/references/evals.md`) tras la implementación, además de los tests con servidor falso.
- **Totales en consulta truncada a 500 filas** → `AssistantReport.of(...)` suma sobre las 500 filas devueltas; el mensaje de resumen avisa explícitamente que solo se muestran los 500 movimientos más recientes y sugiere acotar el rango.
