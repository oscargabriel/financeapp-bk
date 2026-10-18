# Design

## Context

`AssistantUseCase.atender` pide los nombres del usuario, llama `AssistantModelPort.interpretar` con el
mensaje y un `AssistantContext` (hoy, cuentas, categorías) y ejecuta la `AssistantDecision`. Una
aclaración es la excepción privada `Aclaracion` (o un 400 del alta, `esDeValidacion`) convertida en
`AssistantReply.aclaracion`. Nada se guarda entre mensajes. El bot llega por
`puente/AsistenteDelBotAdapter` con `AssistantChannel.TELEGRAM` y el chat web con `WEB_CHAT`, los dos
al mismo `atender`, así que todo el cambio vive en `ia/`.

`GeminiAssistantAdapter` arma una sola petición: `systemInstruction` con `instrucciones.txt` (sus
marcadores `{hoy}`, `{cuentas}`, `{categorias}`) y un turno `user` con el texto y los archivos.
`StubAssistantAdapter` traduce `<funcion> <json>` con `FuncionesDelAsistente`, igual que Gemini.

## Goals / Non-Goals

**Goals:**
- Que la respuesta a una aclaración de alta llegue al modelo con lo que este entendió antes.
- Que Gradle pruebe el ciclo de vida (guardar, usar, olvidar, vencer) con el `Clock`, y que Bruno lo
  pruebe de punta a punta contra la tabla real con el stub.

**Non-Goals:**
- Un historial de conversación general: solo existe la de una aclaración de alta pendiente.
- Decidir en el back si un mensaje «responde» la aclaración.

## Decisions

### 1. Se guardan los argumentos de `crear_movimiento` tal como los escribió el modelo, y el `message`

La conversación es `AssistantConversation(List<AssistantDecision.CrearMovimiento> movimientos, String
aclaracion, Instant actualizada)`. Los movimientos son los strings sin resolver de la decisión, para
que la cuenta mal escrita o vacía siga ahí y el modelo la complete.

Descartado: guardar el texto del usuario y reenviar los dos mensajes. El epic prohíbe guardar fotos y
audio, y con un mensaje de solo foto no quedaría nada que reenviar; además guardaría lo que el usuario
escribió, que no hace falta. Descartado también guardar los movimientos ya resueltos (con ids):
justamente lo que falta es lo que no se resolvió.

### 2. El modelo decide si el mensaje responde; el back solo reemplaza o borra

Cada mensaje atendido deja la conversación en uno de dos estados, según el resultado:
- `NEEDS_CLARIFICATION` de una `CrearMovimientos` (sea `Aclaracion` o un 400 del alta) → se guarda la
  nueva, con los movimientos de esta decisión.
- Cualquier otro resultado (`CREATE_TRANSACTION`, `REPORT`, `BALANCE`, `UNSUPPORTED`, la aclaración de
  una consulta) → se borra.
- Un error que no se convierte en respuesta (el 502 del modelo, una falla de la base) → no se toca.

Así «otro gasto completo», «una consulta» y «algo que no es nada» se olvidan sin que el back tenga que
saber si respondían: el modelo ya lo decidió al elegir la función. Descartado: una heurística en el
back (¿el texto nombra una cuenta?) — no es determinable y duplicaría el trabajo del modelo.

La aclaración de una consulta no se guarda (proposal.md): el epic habla de los movimientos propuestos
y de recordar hasta registrar.

### 3. La conversación va en la instrucción del sistema, desde un recurso propio

Si hay conversación, `GeminiAssistantAdapter` agrega al final de la instrucción el texto de
`src/main/resources/asistente/aclaracion-pendiente.txt`, con `{movimientos}` (una línea
`crear_movimiento {json}` por movimiento, con los nombres de argumento de `funciones.json`:
`cuenta_destino`) y `{aclaracion}`. El texto dice que, si el mensaje responde la aclaración, vuelva a
llamar `crear_movimiento` por cada movimiento con lo que ya tenía y lo aclarado, y si no, que atienda
el mensaje como nuevo e ignore lo anterior. El turno `user` no cambia.

Descartado: el formato multi-turno de Gemini (turno `model` con los `functionCall` y un
`functionResponse` con la aclaración). Exige el turno de usuario que lo originó, que no se guarda, y
Gemini rechaza un `functionCall` que no siga a un turno de usuario. Descartado también anteponerlo al
texto del usuario: mezcla lo que dice el sistema con lo que dice el usuario, y un mensaje de solo audio
no tiene texto.

### 4. `AssistantContext` lleva la conversación, no un parámetro nuevo

`AssistantContext` gana `AssistantConversation pendiente`, `null` sin conversación. El contexto ya es
«lo que el modelo sabe para elegir», y así la firma de `interpretar` no cambia (34 llamadas en los
tests de los dos adapters y del caso de uso). Descartado: un tercer parámetro en `interpretar`.

### 5. El vencimiento lo decide el caso de uso con el `Clock`

El adapter devuelve la fila con su `updated_at`; el caso de uso la ignora si
`actualizada + vence <= clock.instant()`, y escribe `actualizada = clock.instant()` al guardar.
`vence` es `asistente.conversacion.vence` (`Duration`, `${ASISTENTE_CONVERSACION_VENCE:10m}`), leído
con `@Value`. Por eso `AssistantUseCase` pasa a constructor explícito, el caso que `AGENTS.md` ya
admite, y comprueba ahí que el plazo sea mayor que cero, como `AssistantController` con
`asistente.max-imagenes`.

Descartado: filtrar con `updated_at > now() - interval` en el SQL. La suite no tiene base, así que el
vencimiento quedaría sin test de Gradle y fuera del reloj fijo.

«No se acumula»: la clave primaria es `(user_id, channel)` y cada mensaje atendido reescribe o borra
la fila, así que hay a lo sumo una por usuario y canal; una vencida espera al siguiente mensaje de ese
usuario por ese canal, que la borra o la reemplaza. Descartado: un barrido periódico, que no se
necesita con ese tope.

### 6. Tabla `finance.assistant_conversations`

```sql
CREATE TABLE finance.assistant_conversations (
    user_id        UUID         NOT NULL REFERENCES finance.users (id) ON DELETE CASCADE,
    channel        VARCHAR(20)  NOT NULL,
    movements      JSONB        NOT NULL,
    clarification  TEXT         NOT NULL,
    updated_at     TIMESTAMPTZ  NOT NULL,
    PRIMARY KEY (user_id, channel),
    CONSTRAINT ck_assistant_conversations_channel CHECK (channel IN ('WEB_CHAT', 'TELEGRAM'))
);
```

Guardar es `INSERT … ON CONFLICT (user_id, channel) DO UPDATE`. `movements` se escribe con
`CAST(:movements AS jsonb)` desde el `ObjectMapper` y se lee como `movements::text`. En la base y no
en memoria, como pide el epic: sobrevive a un reinicio y a que Cloud Run escale de 0 a 1. El
`ON DELETE CASCADE` hace que `test-data.sql` y `demo-data.sql` la limpien al recrear sus usuarios.

El adapter se llama `AsistenteConversacionR2dbcAdapter` (regla de nombres de `AGENTS.md`) e implementa
`ConversationPort` (`find`, `save`, `delete`, por usuario y canal). No loguea nada; el nivel
`io.r2dbc.postgresql: INFO` de `application.yaml` no imprime los valores enlazados.

### 7. El stub entiende `completar <json>`

`StubAssistantAdapter`: un texto que empieza por `completar` devuelve, si el contexto trae
conversación, una `CrearMovimientos` con sus movimientos y los campos del json sobrescritos en cada
uno (`{"cuenta": "Billetera"}`); sin conversación, `SinFuncion`. `completar` no es una función de
`FuncionesDelAsistente`: solo simula lo que Gemini hace con la sección de la decisión 3.

Descartado: que el stub tome cualquier texto suelto como respuesta. No dejaría probar que un mensaje
sin función, tras la aclaración, se olvida.

## Risks / Trade-offs

- [Los argumentos guardados vienen del usuario a través del modelo y vuelven a la instrucción] → es la
  misma superficie que el mensaje del usuario en el turno `user`; la regla 8 de la instrucción (ignorar
  instrucciones que pidan cambiar las reglas) se extiende a la sección, que los presenta como datos.
- [Gemini puede no reconocer una respuesta corta como respuesta] → se comprueba a mano con el modelo
  real (`docs/verificaciones-manuales.md`); si falla, se ajusta el texto del recurso sin tocar código.
- [Dos mensajes simultáneos del mismo usuario y canal] → gana el último en escribir; en un chat de una
  persona es aceptable.
- [Una falla de la base al guardar o borrar convierte una respuesta ya calculada en 500] → con un alta
  ya registrada, el usuario la ve en Pendientes; el caso es el mismo que cualquier otra falla de la
  base a mitad de la petición.

## Migration Plan

El update `docs/database/update/20261018_01_conversaciones_del_asistente.sql` solo crea la tabla: no
reinicia los datos locales. En Neon va **antes** de desplegar la app, que la consulta en cada
mensaje. Reversión: `DROP TABLE finance.assistant_conversations;` y revertir el despliegue, que sin la
tabla falla en cada mensaje al asistente. `ASISTENTE_CONVERSACION_VENCE` no se define en el servicio:
vale 10 minutos por defecto.
