# Design

## Context

`AssistantController` valida JSON o termina de leer el multipart antes de pasar un `AssistantMessage` al puerto. `AsistenteDelBotAdapter` construye ese mismo mensaje a partir del chat vinculado. Ambos llaman a `AssistantUseCase.atender` con el UUID del usuario. Un mensaje puede provocar varias llamadas internas al modelo.

## Goals / Non-Goals

La unidad de consumo es un mensaje válido admitido. Los reintentos internos del modelo pertenecen al mismo mensaje. Las operaciones que van por otros puertos, como pulsar un botón de confirmación en Telegram o consultar los límites de adjuntos, conservan su comportamiento.

## Decisions

1. **Admitir en el punto común.** Dentro de un `Mono.defer` en `AssistantUseCase.atender`, comprobar y registrar el cupo antes de construir o suscribir las lecturas de contexto y antes de invocar al modelo. Un filtro web dejaría fuera los mensajes del bot. Cobrar en el cliente del modelo contaría sus llamadas internas y llegaría demasiado tarde. Una vez admitido el mensaje, un fallo posterior del proveedor sigue consumiendo ese turno.
2. **Usar instantes y dos ventanas móviles.** Mantener en memoria por UUID los instantes de admisión de las últimas 24 horas. Inyectar `Clock`; evaluar y registrar en una operación atómica, leyendo la hora dentro de la sección protegida. Un contador por minuto de calendario permitiría dos ráfagas sucesivas al cambiar el minuto. Para cada ventana llena, calcular cuándo caduca el mensaje que libera una plaza y tomar el mayor de los dos plazos. El rechazo no agrega un instante ni prolonga el bloqueo.
3. **Acotar la memoria.** Cada usuario guarda como máximo el tope diario de instantes. Retirar el historial de los usuarios inactivos cuando caduca su última admisión, incluso si el siguiente mensaje lo manda otro usuario. La limpieza y la admisión deben coordinarse para que una limpieza concurrente no pierda una admisión reciente. Los umbrales se leen de `asistente.mensajes-por-minuto` y `asistente.mensajes-por-24-horas`, ambos enteros positivos. Las ventanas se miden por duración transcurrida, independientemente de la zona horaria.
4. **Reutilizar el error compartido.** Emitir `DemasiadasPeticionesException` con una clave del asistente, el campo `data` y la duración calculada. Conservar el formato y la negociación de idioma de `WebExceptionHandler`. Centralizar el redondeo de la duración a segundos enteros para que el webhook muestre la misma espera. En `AtenderUpdateUseCase` atender esta excepción antes del fallo genérico del asistente y responder mediante los textos del perfil.
5. **Probar el tiempo con reloj controlado.** Cubrir los límites exactos y la concurrencia en JUnit sin esperar un minuto ni un día. La colección local ya envía más de diez mensajes válidos seguidos con el mismo usuario para probar otras funciones. Elevar el tope de minuto solo en el proceso que levanta el verificador y ejercitar el rechazo con un usuario de prueba aislado y el modelo stub. Un escenario dedicado puede llenar el cupo con consultas de solo lectura; se conserva la ejecución de todos los requests existentes.

## Risks / Trade-offs

- Cada instancia mantiene su propio cupo. Un reinicio lo reinicia y varias instancias reparten el tráfico. Es el alcance acordado en FIN-11.
- Un reintento mientras ambos topes están agotados podría ser prematuro si se informa el plazo más corto. La prueba de ventanas superpuestas verifica el plazo mayor y su redondeo.
- La colección puede agotar por accidente el cupo de escenarios ajenos. El escenario de saturación usa credenciales de prueba propias y los umbrales de la corrida quedan explícitos en el verificador. La validación manual del mensaje 11 usa los valores normales.
