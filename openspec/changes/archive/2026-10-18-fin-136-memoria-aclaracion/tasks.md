# Tasks

Mapa de lo explorado: `ia/application/usecase/AssistantUseCase.java` (`atender`, `ejecutar`, `crear`,
`esDeValidacion`, record `DelUsuario.contexto`), `ia/domain/model/AssistantContext.java`,
`ia/domain/port/out/AssistantModelPort.java`, `ia/infrastructure/adapter/out/assistant/`
(`GeminiAssistantAdapter.instruccion`, `StubAssistantAdapter.interpretar` y `llamadas`,
`FuncionesDelAsistente`), `src/main/resources/asistente/instrucciones.txt`. Tests:
`AssistantUseCaseTest` (construye el caso de uso en la línea ~135 con `RELOJ`),
`GeminiAssistantAdapterTest` y `StubAssistantAdapterTest` (constante `CONTEXTO` con
`new AssistantContext(...)`). El bot no cambia: `puente/AsistenteDelBotAdapter` ya pasa `TELEGRAM`.

## 1. Base de datos

- [x] 1.1 `docs/database/schema.sql`: tabla `finance.assistant_conversations` de design.md (decisión 6), con
      `COMMENT ON` de la tabla y cada columna, en una sección propia después de `TELEGRAM_UPDATES`. Verificar
      cargándola en la base local (tarea 1.2).
- [x] 1.2 `docs/database/update/20261018_01_conversaciones_del_asistente.sql` con el mismo DDL, el encabezado al
      estilo de `20261017_02_updates_de_telegram.sql` (solo crea una tabla, no reinicia datos; en producción
      ANTES de desplegar) y la reversión comentada. Aplicarlo en local con
      `psql -U postgres -d financeapp -v ON_ERROR_STOP=1 -f …` y correr la comparación de esquemas de
      `docs/database/modelo-datos.md` (*Comprobar que schema.sql y update/ no han divergido*) sin diferencias.
- [x] 1.3 `docs/database/modelo-datos.md`: la entidad en el diagrama (junto a `telegram_updates`, ~línea 206) y
      una sección `### Conversaciones del asistente` después de *Updates de Telegram atendidos* (~línea 546):
      qué guarda, que nunca guarda el mensaje del usuario, una fila por usuario y canal, cuándo se reescribe o
      se borra, por qué el vencimiento lo decide la app, y el enlace al design.md de este change.

## 2. Bruno, primero y fallando

Skills: `bruno-cli`.

Se escriben antes del código y se ven fallar con `verificar-bruno.ps1 -RecargarDatos`: hoy el stub
responde `UNSUPPORTED` a `completar`. Se ven pasar en el grupo 7.

- [x] 2.1 `bruno/assistant/`, al final (`seq` 88 en adelante), con `tokenAsistente` y sus cuentas `Efectivo` y
      `Ahorros`: aclaración (`crear_movimiento` de gasto sin cuenta → `NEEDS_CLARIFICATION`);
      `completar {"cuenta":"Bancolombia"}` → `NEEDS_CLARIFICATION` que nombra sus cuentas;
      `completar {"cuenta":"Efectivo"}` → `CREATE_TRANSACTION` con el monto y la descripción del primer mensaje;
      pendientes con ese gasto y origen `WEB_CHAT`; `completar` otra vez → `UNSUPPORTED` (se olvidó al
      registrar); nueva aclaración; `consultar_saldo` → `BALANCE`; `completar` → `UNSUPPORTED` (se olvidó con la
      consulta); nueva aclaración (otro gasto sin cuenta) → `NEEDS_CLARIFICATION`, que se deja pendiente a
      propósito para la tarea 2.2.
- [x] 2.2 `bruno/telegram/`, después de `pendientes-tras-falla.yml` (`seq` 43), renumerando
      `perfil-par-sin-vincular`, `parche-nombre-conserva` y `parche-celular-desvincula` a 48-50: 44 webhook con
      un gasto sin cuenta (update_id nuevo); 45 `POST /api/assistant/messages` con `tokenTelegram` y
      `completar {"cuenta":"Billetera"}` → `UNSUPPORTED` (ni la del bot ni la del chat web de `tokenAsistente`
      llegan); 46 webhook con `completar {"cuenta":"Billetera"}`; 47 pendientes de `tokenTelegram` con un
      movimiento más que en `pendientes-tras-falla` y el gasto del primer mensaje en `Billetera`, origen
      `TELEGRAM`. Ajustar el `docs` de `folder.yml` si nombra los `seq`.
- [x] 2.3 Replicar en `bruno-personal/` el par de dos mensajes con la ruta y la autenticación de
      `bruno/assistant/`, pero en lenguaje natural, porque esa colección habla con Gemini y no con el stub:
      «almuerzo 20 mil» y después «de <cuenta>». Sin ejecutarlo.

## 3. Dominio y caso de uso

Skills: `java-architect`.

- [x] 3.1 Record `ia/domain/model/AssistantConversation(List<AssistantDecision.CrearMovimiento> movimientos,
      String aclaracion, Instant actualizada)` y componente `AssistantConversation pendiente` (nullable) en
      `AssistantContext`; ajustar las tres construcciones (`DelUsuario.contexto` y la constante `CONTEXTO` de
      `GeminiAssistantAdapterTest` y `StubAssistantAdapterTest`). Puerto
      `ia/domain/port/out/ConversationPort` con `Mono<AssistantConversation> find(UUID userId,
      AssistantChannel canal)` (vacío si no hay), `Mono<Void> save(UUID, AssistantChannel,
      AssistantConversation)` y `Mono<Void> delete(UUID, AssistantChannel)`. Verifica: compila y la suite
      actual sigue en verde.
- [x] 3.2 `AssistantUseCase`: constructor explícito con `ConversationPort` y
      `@Value("${asistente.conversacion.vence}") Duration vence`, que lanza `IllegalStateException` si no es
      mayor que cero; en `atender`, pedir la conversación junto con los nombres, descartarla si
      `actualizada + vence <= clock.instant()`, pasarla en el contexto; tras la respuesta, `save` con los
      movimientos de la decisión y `clock.instant()` si fue `NEEDS_CLARIFICATION` de una `CrearMovimientos`
      (por `Aclaracion` o por `esDeValidacion`), `delete` con cualquier otra respuesta, y nada si el
      `Mono` termina en error. Agregar `asistente.conversacion.vence: 10m` a
      `src/test/resources/application.yaml`. Verifica en `AssistantUseCaseTest` (test primero, con
      `ConversationPort` mockeado): la conversación llega al modelo en el contexto; sin conversación llega
      `null`; vencida (justo en el plazo) no llega; dentro del plazo sí; la aclaración de alta guarda los
      movimientos sin resolver y el `message`; la aclaración de un 400 del alta también guarda; registrar,
      `REPORT`, `BALANCE`, `UNSUPPORTED` y la aclaración de una consulta borran; un 502 del modelo no guarda ni
      borra; `find`, `save` y `delete` se llaman con el usuario y el canal de `atender`; un plazo de cero o
      negativo lanza al construir.
- [x] 3.3 `src/main/resources/application.yaml`: bajo `asistente`, `conversacion.vence:
      ${ASISTENTE_CONVERSACION_VENCE:10m}` con su comentario (FIN-136). Verifica en `CloudRunConfigTest`: sin
      la variable resuelve `10m`, y con `ASISTENTE_CONVERSACION_VENCE=30m` resuelve `30m`.

## 4. Adapters del modelo

Skills: ninguna.

- [x] 4.1 `src/main/resources/asistente/aclaracion-pendiente.txt` con `{movimientos}` y `{aclaracion}` y las
      dos reglas de design.md (decisión 3), presentando lo guardado como datos (regla 8). En
      `GeminiAssistantAdapter`: leerlo en el constructor y, en `instruccion`, agregarlo al final si
      `contexto.pendiente()` no es `null`, con una línea `crear_movimiento {json}` por movimiento y los nombres
      de argumento de `funciones.json` (`cuenta_destino`); los campos `null` no se escriben. Verifica en
      `GeminiAssistantAdapterTest` (test primero): con conversación, el `systemInstruction` del cuerpo enviado
      trae los movimientos con sus argumentos, la aclaración y las dos reglas, y el turno `user` no cambia;
      sin conversación, no trae la sección.
- [x] 4.2 `StubAssistantAdapter`: un texto que empieza por `completar` devuelve, con `contexto.pendiente()`, una
      `CrearMovimientos` con los movimientos guardados y los campos del json (`tipo`, `monto`, `cuenta`,
      `cuenta_destino`, `categoria`, `descripcion`, `fecha`) sobrescritos en cada uno; sin conversación,
      `SinFuncion`; actualizar el javadoc. Verifica en `StubAssistantAdapterTest`: completa la cuenta de un
      movimiento, la de dos, sobrescribe un campo ya presente, y sin conversación es `SinFuncion`.

## 5. Persistencia

Skills: `java-architect`.

- [x] 5.1 `ia/infrastructure/adapter/out/persistence/AsistenteConversacionR2dbcAdapter` (`@Component`,
      `@AllArgsConstructor`, `DatabaseClient` y `ObjectMapper`) que implementa `ConversationPort` con el SQL de
      design.md (decisión 6): `SELECT movements::text, clarification, updated_at … WHERE user_id = :userId AND
      channel = :channel`, el upsert con `CAST(:movements AS jsonb)` y el `DELETE`. Sin logs. Queda fuera de la
      cobertura por el patrón `*R2dbcAdapter`; lo verifica `bruno/` del grupo 2.

## 6. Documentación

Skills: ninguna.

- [x] 6.1 `docs/api/asistente.md` (~línea 159): reemplazar «Cada mensaje es independiente…» por la regla nueva
      (una aclaración de alta se recuerda por usuario y canal hasta registrar, responder una consulta, un mensaje
      que no la responde, o 10 minutos; no se guarda el mensaje del usuario; el hilo del chat web sigue sin
      guardarse). Sin cambios en `contrato-api.md`: el endpoint no cambia.
- [x] 6.2 `docs/despliegue.md`, junto a `ASISTENTE_MAX_IMAGENES` (~línea 428): `ASISTENTE_CONVERSACION_VENCE`
      no se define, vale 10 minutos; y el update de la tarea 1.2 se aplica antes de desplegar.
- [x] 6.3 `docs/verificaciones-manuales.md`, sección *El asistente con audio e imagen contra Gemini* o una nueva
      junto a ella: la respuesta «de <cuenta>» tras «Falta la cuenta» registra, y una consulta tras la
      aclaración no registra el gasto anterior (escenarios con el modelo real de la delta).


## 7. Verificación

- [x] 7.1 `.\gradlew.bat build` en verde, con el conteo real de tests y la cobertura por encima de 85 % de línea
      y 90 % de rama.
- [x] 7.2 `pwsh -NoProfile -File .claude/scripts/verificar-bruno.ps1 -RecargarDatos` en verde, con el conteo
      real de requests y tests, sin omitidos y sin cuentas descuadradas.
- [x] 7.3 Con Gemini real (`ASISTENTE_PROVEEDOR=gemini`), el procedimiento de la tarea 6.3; si no se puede
      correr en la sesión, se deja dicho en la entrega.

## Workflow follow-up

- Archivar el change en la rama `feature/fin-136-memoria-aclaracion` antes del PR.
- PR a `dev` destacando que el update solo crea una tabla y va antes del despliegue.
