# Design

## Context

- Las `description` nacen en tres lugares: `DomainException`/`DomainError.of` en casos de uso,
  controladores y adapters (unas 125 llamadas); el `message` de las constraints de los DTOs y el
  `default` de las constraints propias de `dto/validation/` (unas 165); y los literales de
  `WebExceptionHandler` y `UnauthenticatedEntryPoint`. Algunas se arman concatenando valores
  (`AccountUseCase.sinSeriesSiSeDesactiva`, `enUsoPor`, `CategoryUseCase`, `ResolveExchangeRateUseCase`).
- `WebExceptionHandler` también publica el mensaje crudo de una `IllegalArgumentException` y el
  `reason` de Spring en el `JSON_PARSING_ERROR`. Las `IllegalArgumentException` propias
  (`MonthRange`, `TransactionReportFilter`, `RecurrenceRule`, `AssistantFile`, `AssistantMessage`,
  `Language`) llevan texto en español.
- `compartido` no puede importar `core`, donde vive `Language`. El idioma guardado está en
  `finance.users.language` (FIN-188).
- El decoder Bearer (`JwtConfig.conSesionAbierta`) ya lee `finance.users` en cada request con
  `SesionDelTokenPort.abierta`.
- `WebExceptionHandler` recibe el exchange de arriba de la cadena de filtros: no ve el principal que
  Spring Security pone en el exchange mutado, pero sí los atributos, que comparten mapa.
- `AssistantUseCase.descripciones` mete las `description` de un rechazo del alta en el `message` de
  su 200, que sigue en español.

## Goals / Non-Goals

**Goals:** traducir en un solo punto, el borde web, sin que el dominio conozca el idioma; ninguna
consulta nueva por request; que la suite detecte una traducción faltante.

**Non-Goals:** traducir los logs; ofrecer más idiomas que `es` y `en`; cambiar `code` o `field`.

## Decisions

### 1. Claves en el dominio, texto en el borde

`DomainError` pasa a `DomainError(String code, String clave, List<Object> argumentos, String field)`,
con `of(code, clave, field)` y `of(code, clave, field, Object... argumentos)`. `DomainException`
conserva sus constructores, con la clave donde hoy va la descripción (su `getMessage()`, que solo
va al log, es la clave). Las constraints llevan la clave en `message` sin llaves
(`message = "error.cuenta.nombre-obligatorio"`): Hibernate Validator devuelve tal cual un mensaje
sin `{}`, y la clave llega a `FieldError.getDefaultMessage()`. Las `IllegalArgumentException`
propias del dominio también llevan su clave como mensaje.

El texto se resuelve solo en `WebExceptionHandler` y `UnauthenticatedEntryPoint`, con el idioma
elegido.

- Descartado: traducir en el caso de uso pasando el idioma. Cada puerto de entrada tendría que
  recibirlo y el dominio decidiría algo que es de presentación.
- Descartado: el texto español como clave y `messages_en` como tabla español→inglés. Los textos con
  `:` y `=` rompen el formato de `.properties`, y una corrección de redacción cambiaría la clave.
- Descartado: `message = "{clave}"` interpolado por Hibernate con el `MessageSource`. Hibernate
  interpola con `LocaleContextHolder`, un thread-local que en WebFlux no lleva el idioma de la
  petición.

Las claves empiezan por `error.` y siguen `error.<área>.<qué-pasa>` en minúsculas con guiones
(`error.cuenta.no-existe`, `error.validacion.fecha-formato`, `error.servidor.inesperado`).

### 2. Frases compuestas: una clave con argumentos de MessageFormat

Una descripción que hoy se arma con fragmentos pasa a una clave por variante, con `{0}` para los
valores y `{0,choice,1#…|1<…}` para el singular y el plural
(`"La cuenta tiene {0,choice,1#1 movimiento programado|1<{0} movimientos programados}…"`). No se
traducen fragmentos sueltos para pegarlos: el orden de las palabras cambia entre idiomas.
`ResolveExchangeRateUseCase` pasa la moneda y el campo como argumentos.

Spring solo aplica MessageFormat cuando hay argumentos (`alwaysUseMessageFormat` en `false`): en una
clave con argumentos un apóstrofo se escribe `''` (`doesn''t`); en una sin argumentos, `'`.

Para que el español no gane separadores de miles, los montos y decimales llegan ya formateados como
`String` (`stripTrailingZeros().toPlainString()`) y los enteros van con `{n,number,#}` o dentro de un
`choice`. Una constraint de Bean Validation no puede pasar argumentos a su clave: su `message` es la
clave pelada y el tope va escrito en el texto (`error.validacion.nombre-max-80`, las cuotas de 1 a 48,
el lote de 1 a 500); si cambia el tope, se cambia el texto, y los tests que comparan el español lo
detectan.

### 3. Dónde viven los textos: `MessageSource` de Spring Boot

`src/main/resources/messages.properties` es el español y `messages_en.properties` el inglés.
`spring.messages.basename: messages` y `spring.messages.fallback-to-system-locale: false`, para que
`es` caiga en el archivo base y no en el idioma de la máquina. El `encoding` por defecto de Boot ya
es UTF-8; los textos de hoy se copian tal cual, la mayoría sin tildes y alguno con ella
(«quedaría»), sin agregar ni quitar ninguna. La misma configuración va en
`src/test/resources/application.yaml`.

Lo consume un puerto de `compartido`, `TextoDeErrorPort` (`String texto(String clave, List<Object>
argumentos, Locale idioma)`), con su adapter `TextoDeErrorMessageSourceAdapter` en
`compartido/infrastructure/adapter/out/`. Una clave que no existe devuelve la propia clave y deja
un `log.warn`: nunca un 500 dentro del manejador de errores. El test de la decisión 6 evita que
pase.

### 4. El idioma del usuario viaja con la sesión

`SesionDelTokenPort.abierta(userId, version): Mono<Boolean>` pasa a
`idiomaDeLaSesion(userId, version): Mono<String>`, que emite el `language` del usuario si la sesión
sigue abierta y vacío si no. `SesionDelTokenR2dbcAdapter` cambia `SELECT EXISTS (...)` por
`SELECT language FROM finance.users WHERE ...` con el mismo filtro: la misma lectura por clave
primaria, sin consulta nueva.

`JwtConfig.conSesionAbierta` reconstruye el `Jwt` con un claim más, `JwtConfig.CLAIM_IDIOMA`
(`"idioma"`), que **pisa** el que trajera el token: un cliente no elige su idioma metiéndolo en un
token. Un `WebFilter` de la cadena JWT (`IdiomaDelToken`, en `compartido/infrastructure/config/`,
`addFilterAfter(..., SecurityWebFiltersOrder.AUTHENTICATION)`) lee el `Jwt` del
`ReactiveSecurityContextHolder` y guarda el idioma en el atributo `IdiomaDeLaPeticion.ATRIBUTO` del
exchange. El atributo es el canal porque `WebExceptionHandler` no ve el principal pero sí los
atributos.

- Descartado: buscar el idioma en el manejador de errores, solo al fallar. Pone una consulta dentro
  del manejo de errores, que falla justo cuando la base no responde, y necesita el usuario, que el
  manejador no ve.
- Descartado: un claim `idioma` firmado en el access token al emitirlo. Un `PATCH` del idioma no
  regiría hasta el siguiente refresh.
- Descartado: un `WebFilter` que consulte el idioma aparte: una segunda lectura de `finance.users`
  por request.

### 5. Un `LocaleContextResolver` propio decide el idioma

`IdiomaDeLaPeticion` (`compartido/infrastructure/adapter/in/web/`) implementa
`LocaleContextResolver` y se registra como bean `localeContextResolver`, que reemplaza al
`AcceptHeaderLocaleContextResolver` de Boot. Devuelve el atributo del exchange si está; si no,
`Accept-Language` reducido con `Locale.lookupTag` a `es`/`en`, y `es` si falta, no parsea o no pide
ninguno. `WebExceptionHandler` y `UnauthenticatedEntryPoint` piden
`exchange.getLocaleContext().getLocale()` y no repiten la regla. `setLocaleContext` lanza
`UnsupportedOperationException`, como el de Spring.

La reducción de `Accept-Language` es la misma que `core/.../IdiomaPreferido` hace para el alta;
`IdiomaPreferido` pasa a delegar en el método estático de `IdiomaDeLaPeticion`
(`IdiomaDeLaPeticion.codigoDe(String acceptLanguage)`), que `core` puede importar de `compartido`.

Un 401 de la cadena Bearer nunca llega al filtro de la decisión 4, así que usa `Accept-Language`
sin regla aparte, como pide el contrato.

### 6. El test de completitud

`TextosDeErrorTest` (`src/test/java/.../compartido/infrastructure/adapter/out/`) carga los dos
`.properties` y falla si:

1. no tienen exactamente las mismas claves, o alguna tiene valor vacío;
2. una clave no lleva los mismos índices `{n}` en los dos idiomas;
3. un literal `"error.…"` de `src/main/java` (recorrido con `Files.walk` y una expresión regular)
   no existe en los archivos;
4. un `message = "…"` o un `String message() default "…"` de `src/main/java` no es una clave
   `error.` (detecta un texto que se quedó en español sin convertir).

El mensaje de falla nombra la clave o el archivo y la línea.

### 7. Los tests siguen comparando el español de hoy

`Violaciones.de` resuelve cada mensaje contra `messages.properties`, y un soporte nuevo,
`compartido/support/TextoEnEspanol` (`es(DomainError)`, `es(String clave, Object... args)`), resuelve
una clave con el mismo archivo. Los tests que hoy comparan `description()` o los mensajes de
`Violaciones` cambian `e.description()` por `TextoEnEspanol.es(e)` y conservan el texto esperado:
así prueban, de paso, que el español no cambió. Los `*IT` que comparan la `description` del JSON
no cambian.

### 8. El asistente sigue en español

`AssistantUseCase.descripciones` resuelve cada `DomainError` con `TextoDeErrorPort` y
`Locale.of("es")`: el `message` de su 200 queda fuera de alcance y sigue en español.

El otro 200 que lleva `DomainError`s, el de `POST /transactions/pending/approve`, no pasa por
`WebExceptionHandler`: `FailedApprovalResponse.from` y `ErrorDetail.from` reciben el
`TextoDeErrorPort` y el idioma de la petición, y `TransactionController.approveBatch` los resuelve
en el idioma de la petición como cualquier error.

### 9. `JSON_PARSING_ERROR` e `IllegalArgumentException`

El `JSON_PARSING_ERROR` sale siempre con `error.peticion.cuerpo-invalido` ("Cuerpo de la peticion
invalido"): el `reason` de Spring es texto técnico en inglés, no traducible, y hoy ya filtra detalle
del parser. La `IllegalArgumentException` se resuelve como clave si su mensaje es una clave
conocida; si no, sale `error.peticion.argumento-invalido` y el mensaje crudo va al log.

Las del dominio cuyo texto lleva valores (`MonthRange`, `TransactionReportFilter`, `Language`,
`AssistantFile`, `AssistantMessage`) lanzan `ArgumentoInvalidoException`
(`compartido/domain/exceptions/`), una `IllegalArgumentException` con `clave()` y `argumentos()`
cuyo `getMessage()` es la clave. Los casos de uso que la atrapan arman el `DomainError` con sus
argumentos, y `WebExceptionHandler` los usa si llega sin atrapar.

## Risks / Trade-offs

- [Unos 90 archivos cambian a la vez y un literal puede quedar sin convertir] → el punto 4 del test
  de la decisión 6 y los `*IT` y Bruno, que siguen comparando el español.
- [Una clave mal escrita en el código sale tal cual en la respuesta] → el punto 3 del test.
- [El claim `idioma` lo podría mandar un cliente] → el decoder lo pisa siempre con el de la base; un
  test de `JwtConfigTest` lo prueba.
- [Apóstrofos de MessageFormat en inglés] → la regla de la decisión 2, y los `*IT` en inglés de las
  claves con argumentos.
- [Reemplazar el `localeContextResolver` de Boot cambia `exchange.getLocaleContext()` para todo el
  API] → hoy nadie lo lee; el alta sigue usando su propia lectura de la cabecera vía `IdiomaPreferido`.

## Migration Plan

Sin cambios de esquema ni de datos. Un usuario existente tiene `language` `es`, así que su respuesta
no cambia. Revertir es revertir el commit.
