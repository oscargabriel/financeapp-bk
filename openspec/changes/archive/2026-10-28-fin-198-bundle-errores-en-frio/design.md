# Design

## Context

Boot crea un `ResourceBundleMessageSource` (`spring.messages.basename: messages`, UTF-8, sin
fallback al idioma de la máquina y sin `cache-duration`). Ese source guarda un bundle por `Locale`
exacto y lo carga la primera vez que se pide: `es`, `es_CO` y `fr` son tres cargas distintas, aunque
las tres terminan en `messages.properties`. El JDK tiene además su propia caché de `ResourceBundle`
por classloader, así que en la suite solo la primera resolución de la JVM toca el disco: por eso el
fallo dependía del orden y solo lo vio un test.

Los idiomas que llegan hoy al puerto: `IdiomaDeLaPeticion` ya reduce a `es`/`en`; el bot y el
asistente arman `Locale.of(language)` con el valor guardado del usuario.

## Goals / Non-Goals

**Goals:** ninguna resolución de texto lee del disco después del arranque, venga el `Locale` que
venga.

**Non-Goals:** cambiar la firma síncrona de `TextoDeErrorPort` ni el `MessageSource` de Boot.

## Decisions

### Precargar en el adapter con `@PostConstruct`

`TextoDeErrorMessageSourceAdapter` gana un `@PostConstruct public void precargar()` que resuelve una
clave en `es` y otra en `en`: resolver una clave carga su bundle aunque la clave no exista. Corre en
el hilo de arranque, durante el refresh del contexto, antes de que Netty abra el puerto. Conserva
`@AllArgsConstructor`, y `ReactorMdcHook` ya usa `@PostConstruct` del mismo modo.

Descartadas:
- **Precargar en el constructor.** Garantiza que toda instancia nazca caliente, pero obliga a un
  constructor explícito que `AGENTS.md` no admite para este caso (solo `@Value`, `@Qualifier` o algo
  que se construye con la dependencia), y el epic deja `AGENTS.md` a la raíz.
- **Resolver en `boundedElastic`.** Cambia `TextoDeErrorPort` a reactivo y toca a todos sus
  consumidores (entry point, handler, bot, asistente, aprobación de pendientes) por una lectura que
  pasa una vez por instancia.
- **Un `MessageSource` propio que lea todo al arrancar.** Reemplaza el de Boot y su configuración por
  más código, para el mismo resultado.
- **Escuchar `ApplicationReadyEvent`.** Llega después de que el servidor ya acepta peticiones: deja
  una ventana.

### Reducir el idioma a `es` o `en` en el adapter

`texto(...)` pasa el `Locale` por `idiomaDe(Locale)`: idioma `en` → `INGLES`, cualquier otro o `null`
→ `ESPANOL`. Sin esto, la precarga cubre `es` y `en` pero un `es-CO` del bot cargaría su propio
bundle en el event loop. El resultado es el mismo texto que hoy: `messages_es_CO` y `messages_fr` no
existen y esas variantes ya caían en el bundle base o en el de inglés.

Descartada: precargar cada variante posible, que no es una lista cerrada.

### `TextosReales.puerto()` llama a `precargar()`

Las instancias armadas a mano en tests no pasan por Spring. Llamar a `precargar()` ahí las deja como
el bean, y un test que arme el handler a mano no depende de que otro test haya calentado la caché del
JDK.

### Cómo se prueba

`TextoDeErrorMessageSourceAdapterTest` vacía la caché del JDK
(`ResourceBundle.clearCache(ClassUtils.getDefaultClassLoader())`), arma el adapter sobre
`TextosReales.fuente()`, llama a `precargar()` en el hilo del test y resuelve en
`Schedulers.parallel()`, que BlockHound trata como no bloqueante: sin precarga o sin la reducción del
idioma, sale `BlockingOperationError`. `JwtSecurityIT` y la suite completa prueban el bean real sin la
excepción de `BloqueosPermitidos`.

## Risks / Trade-offs

- [Alguien configura `spring.messages.cache-duration`] → el source volvería a mirar el archivo al
  vencer la caché, en el hilo de la petición. Hoy no está puesto; BlockHound lo haría fallar en la
  suite.
- [Un idioma nuevo además de `es` y `en`] → hay que agregarlo a `idiomaDe` y a `precargar()`, como a
  `IdiomaDeLaPeticion`. Sin eso sale en español, sin fallar.
- [`clearCache` en un test] → solo obliga a recargar a quien pida después; la suite no corre en
  paralelo (`junit-platform.properties`).
