# Proveedores: lo propio de cada uno frente al concepto

Las reglas de la skill son agnósticas; los nombres de campos no. Esta tabla dice qué es de quién para
que el adaptador o el proxy encierre lo propio y el dominio hable de conceptos. Las APIs cambian:
**antes de escribir contra un proveedor, comprobar cada fila en su documentación vigente.** Lo
marcado *verificar* es un detalle que cambia con frecuencia o que no se pudo confirmar al escribir.

## Gemini (`generateContent`) frente al concepto

| Concepto | Gemini |
|---|---|
| Endpoint | `POST {base}/v1beta/models/{modelo}:generateContent` (el modelo va en la ruta: validarlo) |
| Autenticación | Header `x-goog-api-key`. La API también acepta `?key=`: no usarlo |
| Instrucción de sistema | `systemInstruction: { parts: [{ text }] }` |
| Turnos | `contents: [{ role: "user" \| "model", parts: [...] }]` |
| Texto | Parte `{ text }` |
| Imagen, audio, PDF inline | Parte `{ inlineData: { mimeType, data } }` con `data` en base64. Límite de tamaño de la petición: *verificar* |
| Archivos grandes | Files API: guarda el archivo del lado del proveedor (ver `privacidad-y-logs.md`) |
| Declarar funciones | `tools: [{ functionDeclarations: [{ name, description, parameters }] }]` |
| Modo de llamada | `toolConfig.functionCallingConfig.mode`: `AUTO`, `ANY`, `NONE` (y `allowedFunctionNames` con `ANY`) |
| Llamada en la respuesta | Parte `{ functionCall: { name, args } }`; `args` es un objeto. Puede haber varias en orden |
| Salida JSON | `generationConfig.responseMimeType: "application/json"` con `responseJsonSchema` (JSON Schema) o `responseSchema` (subconjunto OpenAPI) |
| Texto de la respuesta | `candidates[0].content.parts[]`; se unen las partes `text` **descartando las que traen `thought: true`** (razonamiento del modelo, no la respuesta) |
| Motivo de fin | `candidates[0].finishReason`: `STOP`, `MAX_TOKENS`; de seguridad `SAFETY`, `BLOCKLIST`, `PROHIBITED_CONTENT`, `SPII`, `IMAGE_SAFETY` (lista completa: *verificar*) |
| Bloqueo de la entrada | Sin `candidates` y con `promptFeedback.blockReason` |
| Errores HTTP | 400 argumento inválido, 403 permiso, 404 modelo inexistente, 429 cuota, 500/503 del servicio |
| Versión del modelo usada | `modelVersion` en la respuesta |

## Mapeo a OpenAI y Anthropic

OpenAI tiene dos APIs vigentes (Chat Completions y Responses) con formas distintas; la tabla usa
Chat Completions y anota Responses donde difiere. *Verificar* cuál recomienda el proveedor al
momento de escribir.

| Concepto | OpenAI (Chat Completions) | Anthropic (Messages API) |
|---|---|---|
| Endpoint | `POST https://api.openai.com/v1/chat/completions` (Responses: `/v1/responses`) | `POST https://api.anthropic.com/v1/messages` |
| Autenticación | `Authorization: Bearer <clave>` | `x-api-key: <clave>` + `anthropic-version: <fecha>` (versión de API fechada; *verificar* la vigente) |
| Modelo | Campo `model` del cuerpo | Campo `model` del cuerpo; `max_tokens` es obligatorio |
| Instrucción de sistema | Mensaje con `role: "system"` (o `"developer"`); en Responses, `instructions` | Campo `system` de nivel superior (texto o bloques) |
| Turnos | `messages: [{ role, content }]` | `messages: [{ role: "user" \| "assistant", content: [...] }]` |
| Imagen inline | Parte `{ type: "image_url", image_url: { url: "data:image/jpeg;base64,..." } }` | Bloque `{ type: "image", source: { type: "base64", media_type, data } }` |
| PDF inline | *Verificar* (parte de archivo, según la API) | Bloque `{ type: "document", source: { type: "base64", media_type: "application/pdf", data } }` |
| Audio inline | Parte `input_audio` solo en modelos con audio; *verificar* | *Verificar* si se admite; si no, transcribir antes con otro servicio |
| Declarar funciones | `tools: [{ type: "function", function: { name, description, parameters } }]` | `tools: [{ name, description, input_schema }]` (opcional `strict: true`) |
| Modo de llamada | `tool_choice`: `"auto"`, `"none"`, `"required"` o una función concreta | `tool_choice: { type: "auto" \| "any" \| "tool" \| "none" }`; algunos modelos recientes rechazan `any` y `tool` (*verificar*) |
| Llamada en la respuesta | `choices[0].message.tool_calls[].function` con `arguments` **como string JSON**: hay que parsearlo | Bloques `{ type: "tool_use", id, name, input }` en `content`; `input` es un objeto |
| Salida JSON | `response_format: { type: "json_schema", json_schema: { name, schema, strict } }`; en Responses, `text.format` | `output_config.format` con un JSON Schema (*verificar*; reemplazó a un parámetro anterior) |
| Texto de la respuesta | `choices[0].message.content` | Bloques `{ type: "text" }` de `content`, descartando los de `type: "thinking"` |
| Motivo de fin | `finish_reason`: `stop`, `length`, `tool_calls`, `content_filter` | `stop_reason`: `end_turn`, `max_tokens`, `stop_sequence`, `tool_use`, `pause_turn`, `refusal` |
| Bloqueo / negativa | `finish_reason: "content_filter"` o campo `message.refusal` | `stop_reason: "refusal"` (HTTP 200) |
| Cuota | 429 | 429 (`rate_limit_error`, con `retry-after`) |
| Sobrecarga | 5xx | 529 (`overloaded_error`) y 5xx |
| Rechazo | 400, 401, 403 | 400 (`invalid_request_error`), 401, 403, 413 (petición demasiado grande) |
| Parámetros de muestreo | `temperature` según el modelo (*verificar*: los de razonamiento lo restringen) | Versiones recientes de la API rechazan `temperature`/`top_p`/`top_k` (*verificar*) |
| Reintentos del SDK | Trae reintentos por defecto (*verificar* cuántos) | Trae 2 reintentos por defecto: fijarlos a mano |

## Cómo se traduce al dominio

Cualquiera sea el proveedor, el adaptador entrega lo mismo:

| Del proveedor | Al dominio |
|---|---|
| Una o más llamadas de función reconocidas | La decisión correspondiente, con los argumentos como texto |
| Llamada a una función desconocida, o ninguna | «Sin función» → la app responde «no soportado» |
| JSON de salida estructurada | El objeto crudo, que la app valida campo por campo |
| Bloqueo o negativa (`blockReason`, `finishReason` de seguridad, `content_filter`, `refusal`) | `bloqueado` (o «sin función», si así se decidió) |
| Fin por tope de tokens con JSON cortado | `respuesta-invalida` |
| Status de error | La taxonomía de `errores.md` |

El texto libre que el modelo agregue junto a una llamada o un JSON se descarta en todos los casos.

## Cambiar de proveedor

Cambia el adaptador (o el proxy), su configuración, sus tests de petición y respuesta, y las
respuestas fijas de la lógica (con una verificación manual nueva). No cambian el puerto, la
validación, la resolución ni los mensajes al usuario. Si un cambio de proveedor obliga a tocar el
dominio, algo propio del proveedor se filtró hacia adentro.
