## Context

`AssistantUseCase` arma todo `message` con texto fijo en español: constantes (`NO_SOPORTADO`,
`AMBAS_FECHAS`), concatenaciones en `mensaje`, `resumen`, `rango`, `dia`, `tipo`, `monto`,
`descripcion`, `Resuelto.frase` y `DelUsuario` (cuenta, categoría y sus listas), y el prefijo
«Movimiento N:». Los montos salen con `dinero`, fijo en `es-CO`. Lo que rechaza el alta lo resuelve
`descripciones` con `TextoDeErrorPort` y `Locale.of("es")` (decisión 8 de FIN-189, que este change
retira). El modelo no escribe nada que llegue al usuario: solo llama funciones.

El idioma del usuario vive en `finance.users.language` (FIN-188). En el chat web la cadena JWT lo
deja en el claim de idioma; en Telegram no hay JWT: el bot conoce al usuario vinculado y llama a
`AssistantPort.atender` por `AsistenteDelBotAdapter`, que reenvía tal cual el `message` de las
aclaraciones y de lo no soportado.

## Goals / Non-Goals

**Goals:**

- Un solo punto que decide el idioma del asistente, válido para los dos canales.
- Los textos españoles de hoy quedan idénticos: `bruno/assistant/` y `bruno/telegram/` los comparan.

**Non-Goals:**

- Los textos propios del bot (FIN-201).
- Que el modelo responda texto libre o conozca el idioma del usuario.

## Decisions

### 1. El caso de uso lee el idioma por el `userId`, con un puerto de salida propio de `ia`

`LanguageQueryPort.findLanguage(UUID userId)` devuelve `Mono<Locale>` (`es` o `en`), y lo cumple
`AsistenteIdiomaR2dbcAdapter` con `SELECT language FROM finance.users WHERE id = :userId`; sin fila,
`es`. `atender` lo pide en el mismo `Mono.zip` que las cuentas, las categorías y la conversación, así
que no suma una ida y vuelta.

Descartado:

- **Un parámetro de idioma en `AssistantPort.atender`**, tomado del claim del JWT en el controlador.
  El bot no tiene JWT: `telegram` tendría que leer el idioma por su cuenta y el puente pasarlo, y la
  regla quedaría repartida en dos llamadores. Leerlo en `ia` cubre los dos canales con una consulta.
- **Un puente a un puerto de entrada del core** (el perfil del usuario): trae mucho más de lo que hace
  falta, y `ia` ya lee con consultas propias (`Asistente*R2dbcAdapter`). Leer una columna no copia
  ninguna regla del core.

### 2. Los textos van a `messages*.properties` con claves `asistente.…`

Cada texto del asistente es una clave con su línea en `messages.properties` y en
`messages_en.properties`, resuelta con `TextoDeErrorPort` en el idioma del usuario. Los montos se
pasan ya formateados como texto; los enteros (posición, cuántos movimientos, topes) como
`{0,number,#}`, como las claves `error.asistente.…`.

Con argumentos, `MessageFormat` toma el apóstrofo como comilla: los textos en inglés van sin
contracciones («could not», no «couldn't») o con `''`. Los españoles se copian tal cual, sin tildes
donde hoy no las tienen («Registre», «Confirmalo»): cambiarlos rompería las aserciones de Bruno, y no
es parte de esta tarea.

Descartado: **una clase con los textos de los dos idiomas en Java**. Abriría un segundo lugar para las
traducciones, cuando FIN-189 ya dejó las del API en los `properties`. Tampoco se renombra
`TextoDeErrorPort`, aunque ahora resuelva textos que no son errores: es otra tarea.

### 3. La aclaración lleva clave y argumentos, y se resuelve al volverse respuesta

`Aclaracion` deja de llevar el texto armado: lleva la clave y sus argumentos. Se resuelve en el
idioma del usuario donde hoy se convierte en `AssistantReply.aclaracion`. El prefijo de un
movimiento entre varios es otra `Aclaracion` (`asistente.aclaracion.movimiento-n`) cuyo segundo
argumento es la aclaración interna, resuelta primero. Los sujetos y títulos que hoy se concatenan
(«la cuenta», «la cuenta destino», «Tus cuentas», «Tus categorias de gasto»…) son claves propias,
resueltas antes de pasarlas como argumento.

Los nombres de cuentas y categorías y la fecha o el valor que dijo el modelo entran como argumentos
sin traducir.

### 4. El formato de los montos sigue al idioma

`dinero` recibe el `Locale` del usuario y usa `es-CO` para `es` y `en-US` para `en`, con hasta
cuatro decimales, como hoy. Las fechas del resumen siguen en ISO (`2026-10-01`) en los dos idiomas.

### 5. El «Otros» del recibo se describe en el idioma del usuario

La descripción del gasto que cuadra un recibo la escribe el sistema, no el usuario ni el modelo:
sale de la clave `asistente.recibo.otros` («Otros» / «Other»). Una vez registrada es un dato y no se
traduce si el usuario cambia de idioma.

Descartado: dejarla siempre en «Otros», que dejaría un texto en español en la lista de un usuario en
inglés, cuando la categoría de respaldo de ese usuario ya se llama «Other expenses».

### 6. El modelo no recibe el idioma del usuario

`instrucciones.txt` cambia «Recibes mensajes en español» por mensajes en cualquier idioma, y agrega
que la descripción se copia con las palabras del usuario, sin traducirla. El idioma del usuario no
entra en el prompt: el modelo no escribe nada que llegue al usuario, y la descripción tiene que salir
con sus palabras, no traducida a su configuración.

### 7. Telegram hereda el idioma sin cambios en el puente

Las aclaraciones y lo no soportado que el bot reenvía son el `message` del caso de uso, y ya salen
en el idioma del usuario vinculado. El registro, el saldo y los movimientos del bot los arma
`TextosDelBot` con los datos estructurados: siguen en español hasta FIN-201.

## Risks / Trade-offs

- [Una consulta más por mensaje] → va en paralelo con las tres que ya hay, por clave primaria.
- [El adapter R2DBC no se prueba en la suite] → lo cubre el usuario en inglés de `bruno/assistant/`:
  si el idioma no se lee, sus `message` salen en español y la carpeta falla.
- [Un apóstrofo en un texto inglés con argumentos desaparece en silencio] → los tests del caso de uso
  comparan el texto inglés completo de cada clave que usan.
- [Que Gemini traduzca la descripción] → la regla nueva del prompt, y el registro contra Gemini de
  `docs/verificaciones-manuales.md` lo comprueba con un mensaje en otro idioma.
