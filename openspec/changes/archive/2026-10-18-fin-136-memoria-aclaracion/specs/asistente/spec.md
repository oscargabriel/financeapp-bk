## ADDED Requirements

### Requirement: Conversación de una aclaración
Cuando un alta termina en `NEEDS_CLARIFICATION`, el asistente SHALL guardar una conversación para ese
usuario y ese canal (chat web o bot): los movimientos que entendió el modelo, tal como los escribió, y
el `message` de la aclaración. SHALL NOT guardar el texto, las imágenes ni el audio del usuario. Cada
usuario y canal SHALL tener a lo sumo una conversación: la nueva reemplaza a la anterior.

#### Scenario: Falta la cuenta en el chat web
- **WHEN** el modelo llama `crear_movimiento` sin cuenta por `POST /api/assistant/messages`
- **THEN** la respuesta es 200 con `"intent": "NEEDS_CLARIFICATION"`, no se crea nada, y queda la conversación de ese usuario en el chat web con el movimiento entendido y la aclaración

#### Scenario: Con una imagen
- **WHEN** un mensaje con una foto termina en `NEEDS_CLARIFICATION` de alta
- **THEN** la conversación guarda los movimientos que entendió el modelo y la aclaración, y no la foto ni el texto del mensaje

#### Scenario: Otra aclaración reemplaza a la anterior
- **WHEN** hay una conversación y el mensaje siguiente termina en otra aclaración de alta
- **THEN** queda solo la conversación nueva, con los movimientos que entendió el modelo en ese mensaje

#### Scenario: La aclaración de una consulta no se guarda
- **WHEN** el modelo llama `consultar_movimientos` con una categoría que el usuario no tiene
- **THEN** la respuesta es `NEEDS_CLARIFICATION` y el usuario queda sin conversación en ese canal

### Requirement: La respuesta a una aclaración
El mensaje siguiente del mismo usuario por el mismo canal SHALL llegar al modelo junto con la
conversación guardada, y se atiende con lo que el modelo decida: si responde la aclaración, el modelo
vuelve a pedir el alta completa; si no, el mensaje se atiende como uno nuevo. La conversación de un
usuario SHALL NOT llegar al modelo con el mensaje de otro, ni la del bot con la del chat web.

#### Scenario: La respuesta completa el gasto en el chat web
- **WHEN** tras «Falta la cuenta» el usuario responde por el chat web con la cuenta que faltaba
- **THEN** la respuesta es `CREATE_TRANSACTION` con el gasto que se había entendido, en esa cuenta, y `GET /api/transactions/pending` lo muestra con origen `WEB_CHAT`

#### Scenario: La respuesta completa el gasto en el bot
- **WHEN** tras «Falta la cuenta» el usuario responde por el chat vinculado de Telegram con la cuenta que faltaba
- **THEN** el gasto que se había entendido queda pendiente en esa cuenta con origen `TELEGRAM`

#### Scenario: La respuesta todavía deja un dato sin resolver
- **WHEN** tras «Falta la cuenta» el usuario responde con una cuenta que no tiene
- **THEN** la respuesta es `NEEDS_CLARIFICATION` nombrando sus cuentas, y la conversación sigue con el movimiento entendido, de modo que una tercera respuesta con una cuenta válida lo registra

#### Scenario: Otro canal no la ve
- **WHEN** el usuario tiene una conversación en el bot y responde por el chat web
- **THEN** el mensaje del chat web llega al modelo sin conversación, y la del bot sigue disponible para el bot

#### Scenario: Otro usuario no la ve
- **WHEN** un usuario tiene una conversación en el chat web y otro usuario escribe por el chat web
- **THEN** el mensaje del segundo usuario llega al modelo sin conversación

#### Scenario: Sin conversación
- **WHEN** el usuario no tiene conversación en el canal
- **THEN** el mensaje llega al modelo como hasta ahora, sin nada del anterior

### Requirement: Cuándo se olvida la conversación
Un mensaje que no termina en una aclaración de alta SHALL borrar la conversación de ese usuario y
canal: al registrar, al responder una consulta, con `UNSUPPORTED` o con la aclaración de una consulta.
Una falla del modelo SHALL dejarla como estaba. El mensaje que sigue a un olvido llega al modelo sin
conversación.

#### Scenario: Al registrar
- **WHEN** la respuesta a una aclaración registra el gasto
- **THEN** el usuario queda sin conversación en ese canal, y un mensaje siguiente que solo diga una cuenta llega al modelo sin nada del anterior

#### Scenario: Al responder una consulta
- **WHEN** tras una aclaración el usuario pide su saldo
- **THEN** la respuesta es `GET_BALANCE` y el usuario queda sin conversación en ese canal

#### Scenario: Otro gasto completo
- **WHEN** tras una aclaración el usuario manda otro gasto con todos sus datos
- **THEN** se registra ese gasto, no el anterior, y el usuario queda sin conversación en ese canal

#### Scenario: Un mensaje no soportado
- **WHEN** tras una aclaración el modelo no llama ninguna función
- **THEN** la respuesta es `UNSUPPORTED` y el usuario queda sin conversación en ese canal

#### Scenario: El modelo falla
- **WHEN** tras una aclaración el modelo responde un error
- **THEN** la respuesta es 502 `EXTERNAL_SERVICE_ERROR` y la conversación sigue disponible para el mensaje siguiente

### Requirement: Vencimiento de la conversación
Una conversación SHALL vencer cuando pasa el plazo configurado desde la aclaración que la guardó, con
10 minutos si no se define, y SHALL poder cambiarse con `ASISTENTE_CONVERSACION_VENCE` sin recompilar.
Una vencida SHALL NOT llegar al modelo. Un plazo de cero o negativo SHALL impedir que la app arranque.

#### Scenario: Respuesta dentro del plazo
- **WHEN** el usuario responde 9 minutos después de la aclaración, con el plazo por defecto
- **THEN** el mensaje llega al modelo con la conversación

#### Scenario: Respuesta fuera del plazo
- **WHEN** el usuario responde 10 minutos o más después de la aclaración, con el plazo por defecto
- **THEN** el mensaje llega al modelo sin conversación, y la vencida no se vuelve a usar

#### Scenario: Con la variable
- **WHEN** el servicio arranca con `ASISTENTE_CONVERSACION_VENCE=30m`
- **THEN** una respuesta 20 minutos después de la aclaración llega al modelo con la conversación

#### Scenario: Un plazo que no sirve
- **WHEN** la app arranca con `ASISTENTE_CONVERSACION_VENCE=0s`
- **THEN** el contexto no levanta y el error dice que el vencimiento de la conversación tiene que ser mayor que cero

### Requirement: Lo que recibe el modelo con una conversación
Con una conversación, la instrucción del modelo SHALL incluir los movimientos entendidos y la
aclaración pedida, y SHALL decir que, si el mensaje la responde, vuelva a pedir cada movimiento con
los datos que ya tenía y lo aclarado, y que si no la responde atienda el mensaje como uno nuevo. Lo
guardado SHALL NOT aparecer en los logs.

#### Scenario: La instrucción con una conversación
- **WHEN** el asistente arma la instrucción para un mensaje con conversación
- **THEN** la instrucción trae los movimientos entendidos con sus argumentos, el texto de la aclaración y las dos reglas, y el mensaje del usuario va como siempre

#### Scenario: La instrucción sin conversación
- **WHEN** el asistente arma la instrucción para un mensaje sin conversación
- **THEN** la instrucción no trae la sección de la aclaración

#### Scenario: Respuesta a la aclaración con el modelo real
- **WHEN** con Gemini, tras «Falta la cuenta» por un gasto de 20 mil en almuerzo, el usuario responde «de bancolombia nomina» y tiene esa cuenta
- **THEN** la respuesta es `CREATE_TRANSACTION` con el gasto de 20000 en almuerzo en esa cuenta

#### Scenario: Una consulta tras la aclaración, con el modelo real
- **WHEN** con Gemini, tras «Falta la cuenta», el usuario pregunta «cuánto llevo gastado este mes»
- **THEN** la respuesta es `GET_BALANCE` o `LIST_TRANSACTIONS`, no se crea el gasto anterior, y un mensaje siguiente con solo la cuenta no lo registra
