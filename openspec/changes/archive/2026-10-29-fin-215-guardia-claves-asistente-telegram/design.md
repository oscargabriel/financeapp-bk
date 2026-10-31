# Design

## Context

`TextosDeErrorTest` recorre `src/main/java` línea por línea con `CLAVE_EN_EL_CODIGO` y compara cada
literal con los dos `.properties`. Hoy hay 264 claves `error.*`, 28 `asistente.*` y 44 `telegram.*`;
todas las `asistente.*` y `telegram.*` aparecen como literal en `AssistantUseCase` o en
`TextosDelBot`. Al ampliar el patrón a los tres prefijos aparecen cuatro literales que no son claves
de texto sino nombres de propiedades de configuración:

| Literal | Dónde |
|---|---|
| `asistente.conversacion` | `@ConfigurationProperties` de `ConversacionProperties:12` |
| `asistente.proveedor` | `@ConditionalOnProperty` de `GeminiAssistantAdapter:50` y `StubAssistantAdapter:38` |
| `telegram.proveedor` | `@ConditionalOnProperty` de `StubTelegramBotAdapter:28` y `TelegramBotApiAdapter:41` |

Los `@Value("${telegram.…}")` no coinciden porque el patrón exige la comilla pegada a la clave.

## Decisions

### Las propiedades de configuración se excluyen por la anotación

La guardia salta las líneas con `@ConfigurationProperties` o `@ConditionalOnProperty`.

Descartado:

- **Una lista de nombres de propiedades excluidos.** Un adaptador nuevo con
  `@ConditionalOnProperty(name = "telegram.algo")` rompería la guardia hasta que alguien lo agregue a
  la lista, y la lista se desactualiza sola.
- **Saltar toda línea que empieza por `@`.** Las constraints llevan claves `error.*` en
  `message = "error.…"` dentro de anotaciones: la guardia dejaría de verlas.
- **Buscar solo los argumentos de `textos.texto(…)` y de `new Aclaracion(…)`.** El asistente pasa
  claves por variables (`String titulo = "asistente.titulo.cuentas"`, `SUJETO_CUENTA`) y el bot por
  sus propios auxiliares: el patrón tendría que seguir el flujo de datos.

Una anotación partida en varias líneas con el nombre en la segunda escaparía al filtro y haría
fallar la guardia; se ve en el acto y se corrige poniendo el nombre en la línea de la anotación.

### La lista blanca de la guardia inversa nace vacía

Todas las claves `asistente.*` y `telegram.*` se usan hoy como literal. La lista blanca
(`CLAVES_SIN_LITERAL`) existe para una clave que el código arme en tiempo de ejecución; cada entrada
lleva el porqué en un comentario. Las claves `error.*` quedan fuera de la guardia inversa, como pide
la tarea.

### Los textos ingleses se prueban en `AssistantUseCaseTest.EnIngles`

Con `TextosReales.puerto()`, el mismo `MessageSource` que en producción, cada test arma la decisión
del modelo que lleva a la rama y compara el `message` completo. Se descartó probar las claves contra
`TextoDeErrorMessageSourceAdapter` con argumentos inventados: no probaría que el caso de uso pasa los
argumentos que el texto espera, ni en el orden de sus `{n}`.
