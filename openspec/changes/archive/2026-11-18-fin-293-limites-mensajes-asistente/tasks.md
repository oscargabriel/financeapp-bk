# Tasks

## 1. Cupo por usuario y respuesta web

Skills: `java-architect`, `java-exceptions`, `bruno-cli`.

- [x] 1.1 Escribir primero el escenario local en `bruno/assistant-cupo/` con `folder.yml`, alta y login propios y `limite-de-mensajes.yml`. Enviar consultas de saldo al stub hasta el tope conocido de la corrida y verificar cada admisión y el siguiente 429, `errors[0].code`, `field` y `Retry-After` positivo. Ver el RED por el 200 adicional. En `.claude/scripts/verificar-bruno.ps1` fijar un tope por minuto suficiente para la carpeta histórica y pasar a la colección el umbral efectivo para su preparación. Aprovechar el tope diario de 200 como límite determinista en la corrida completa si el llenado dura más de un minuto. Documentar en `docs/verificacion.md` la diferencia con el arranque local normal.
- [x] 1.2 En `ia/application/config/CupoDeMensajesProperties.java` declarar los dos enteros positivos. Agregar sus valores 10/200 y variables `ASISTENTE_MENSAJES_POR_MINUTO` y `ASISTENTE_MENSAJES_POR_24_HORAS` en `src/main/resources/application.yaml`, replicarlos en el YAML de test y documentarlos en «Configuración local» de `docs/arquitectura.md`. Verificar con `CloudRunConfigTest` los defaults y con `CupoDeMensajesPropertiesTest` la validación.
- [x] 1.3 Crear `ia/application/usecase/CupoDeMensajes.java` con la operación `admitir(UUID)` y reloj inyectado. Con `CupoDeMensajesTest` cubrir 10/11, 200/201 con el minuto libre, liberación al vencer exactamente cada ventana, plazo mayor si ambas están llenas, rechazos que no alargan la espera, aislamiento, limpieza de usuarios vencidos y dos admisiones simultáneas para la última plaza.
- [x] 1.4 En `ia/application/usecase/AssistantUseCase.java`, integrar el cupo al inicio de `atender` dentro de la suscripción. En `AssistantUseCaseTest` alternar WEB_CHAT y TELEGRAM para el mismo UUID, comprobar que el rechazo no lee ni modifica contexto ni invoca al modelo y que varios intentos internos de interpretar el mensaje consumen un turno. Mantener las pruebas existentes de aclaración y registro.
- [x] 1.5 Emitir `DemasiadasPeticionesException` con campo `data` y descripción propia del asistente en `src/main/resources/messages.properties` y `messages_en.properties`. Mover el cálculo de `WebExceptionHandler.segundosDe` a `DemasiadasPeticionesException.segundosDeEspera()` y usarlo para la cabecera. Con `AssistantControllerTest` comprobar 429 y localización ES/EN en JSON y multipart y la precedencia de 400, 413 y 401 sobre la admisión. Cubrir con el handler real el redondeo fraccionario y conservar el caso de login en `WebExceptionHandlerTest`. Verificar `GET /api/assistant/limits` tras agotar el cupo.
- [x] 1.6 Actualizar `docs/api/asistente.md` y la fila de mensajes de `docs/api/contrato-api.md` con el error, el campo, la espera y el alcance por usuario e instancia. Pasar a verde el escenario de 1.1. Replicar en `bruno-personal/` la ruta, cuerpo y autenticación del request de mensajes, sin ejecutar la ráfaga contra Neon.

## 2. Aviso de Telegram

Skills: `java-exceptions`, `bruno-cli`.

- [x] 2.1 Antes de cambiar el bot, extender el escenario de `bruno/assistant-cupo/` para usar un chat vinculado de prueba: enviar un mensaje válido por Telegram con un único cupo libre y comprobar el 200 del webhook y el 429 web para esa cuenta. Enviar otro update distinto con el cupo agotado y comprobar el 200. Mantener el usuario de esta prueba separado de las conversaciones de `bruno/assistant/` y `bruno/telegram/`. Replicar el request de webhook en `bruno-personal/` sin ejecutarlo.
- [x] 2.2 En `telegram/application/usecase/AtenderUpdateUseCase.java`, capturar la excepción de cupo en `vinculado` antes del error genérico. En `TextosDelBot.java` agregar un aviso con los segundos de espera y su traducción ES/EN en ambos ficheros de mensajes. Probar con `AtenderUpdateUseCaseTest` y `TextosDelBotTest` el texto enviado al chat en el idioma del perfil, la espera redondeada y el tratamiento existente de un fallo distinto. Conservar en `TelegramWebhookIT` los casos de autenticación y validación.
- [x] 2.3 Actualizar `docs/api/telegram.md` y la fila del webhook en `docs/api/contrato-api.md` con el 200 y el aviso de espera. Verificar el escenario compartido de 2.1 y el texto exacto con los tests del bot.

## 3. Verificación

- [x] 3.1 Ejecutar `.\gradlew.bat build` con la suite completa y los umbrales de JaCoCo. Registrar el conteo real de tests y la cobertura.
- [x] 3.2 Ejecutar `.claude/scripts/verificar-bruno.ps1 -RecargarDatos -Puerto 8081` con la colección completa, los stubs y la base local. Registrar requests, aserciones y comprobaciones finales.

## Workflow follow-up

- Antes del pase, el usuario comprueba en el chat web local con los topes por defecto que el mensaje 11 se rechaza. Tras el despliegue comprueba en Telegram el aviso con la espera.
