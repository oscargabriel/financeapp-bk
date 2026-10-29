# Tasks

Paquete base: `src/main/java/com/oscargabriel/financeapp/ia/`. Test principal:
`src/test/java/com/oscargabriel/financeapp/ia/application/usecase/AssistantUseCaseTest.java`, que
construye el caso de uso en `useCase()` (`:153`) con `TextosReales.puerto()` (los `properties`
reales) y prepara los mocks en `escenario()` (`:135`). Las cuentas del usuario de prueba salen de
`ia/support/AsistenteMother.java` (`Efectivo`, COP).

## 1. El idioma del usuario llega al caso de uso

Skills: `java-architect`.

- [x] 1.1 Puerto `domain/port/out/LanguageQueryPort.java`: `Mono<Locale> findLanguage(UUID userId)`,
  `es` o `en` (design, decisión 1).
- [x] 1.2 Adapter `infrastructure/adapter/out/persistence/AsistenteIdiomaR2dbcAdapter.java`
  (`@Component`, `@AllArgsConstructor`, `DatabaseClient` como los otros `Asistente*R2dbcAdapter`):
  `SELECT language FROM finance.users WHERE id = :userId` con bind, `trim` del `CHAR(2)` y
  `Locale.of(...)`; sin fila, vacío. Sin test en la suite: lo verifica el grupo 4.
- [x] 1.3 `AssistantUseCase`: campo `private final LanguageQueryPort idiomas`; `atender` lo suma al
  `Mono.zip` (`:94-96`) con `defaultIfEmpty(Locale.of("es"))`, y el `Locale` viaja a `ejecutar`,
  `crear`, `consultarMovimientos`, `consultarSaldo` y a la resolución de las aclaraciones. En
  `AssistantUseCaseTest`: mock `idiomas`, `escenario()` lo deja en `es` y `useCase()` lo pasa.
  Verificar con un test nuevo `sinIdiomaGuardadoRespondeEnEspanol` (el puerto vacío) y con la clase
  entera en verde sin tocar sus aserciones en español.

## 2. Los textos del asistente en los dos idiomas

Skills: ninguna de la tabla (no cambia la forma de puertos ni de errores: mueve textos a claves).

- [x] 2.1 Claves `asistente.…` al final de `src/main/resources/messages.properties` y
  `messages_en.properties`, una por texto de hoy (design, decisión 2): no soportado (`NO_SOPORTADO`),
  ambas fechas (`AMBAS_FECHAS`), rango invertido y fecha inválida (`rango`, `dia`), tipo faltante y
  tipo no entendido (`tipo`), monto (`monto`), descripción (`descripcion`), registro de uno y de
  varios (`mensaje`), las tres frases (`Resuelto.frase`), los dos resúmenes (`resumen`), el prefijo de
  `descripciones`, «Movimiento {0}: {1}», falta, no encontré, varias opciones (`DelUsuario`), los
  sujetos («la cuenta», «la cuenta destino», «la categoria») y los títulos («Tus cuentas», «Tus
  categorias», «Tus categorias de gasto», «Tus categorias de ingreso»), y `asistente.recibo.otros`
  («Otros» / «Other»). El español copia el texto de hoy carácter por carácter; el inglés va sin
  apóstrofos.
- [x] 2.2 `AssistantUseCase`: `Aclaracion` pasa a llevar `clave` y `argumentos` (design, decisión 3) y
  se resuelve con `textos.texto(clave, argumentos, idioma)` en los dos `onErrorResume` de `atender`;
  `crear` envuelve con `asistente.aclaracion.movimiento-n`. `NO_SOPORTADO`, `AMBAS_FECHAS`, `mensaje`,
  `resumen` (los dos), `frase`, `rango`, `dia`, `tipo`, `monto`, `descripcion` y los mensajes de
  `DelUsuario.cuenta`, `categoria`, `categoriaPara` y `resolver` usan las claves. `descripciones`
  resuelve en el idioma del usuario y se borra su comentario de la decisión 8 de FIN-189; la
  constante `ESPANOL` sale si queda sin uso. Los nombres de cuentas y categorías y lo que dijo el
  modelo entran como argumentos, sin traducir.
- [x] 2.3 `dinero` recibe el idioma: `es-CO` para `es`, `en-US` para `en` (design, decisión 4);
  `Resuelto.frase` y los `resumen` lo reciben.
- [x] 2.4 `otros(...)` y `conOtros(...)` reciben la descripción ya resuelta de
  `asistente.recibo.otros` (design, decisión 5).
- [x] 2.5 Tests nuevos en `AssistantUseCaseTest`, un `@Nested` `EnIngles` con el puerto en `en`, que
  comparan el `message` inglés completo: `registraEnIngles` (uno y varios, con monto 20000.5 →
  «20,000.5 COP»), `pideLaCuentaEnIngles` (nombra «Efectivo» tal cual), `elSegundoDeDosEnIngles`
  (prefijo del movimiento 2), `consultaMovimientosEnIngles`, `consultaElSaldoEnIngles`,
  `noSoportadoEnIngles`, `loQueRechazaElAltaEnIngles` (un `DomainException` `INVALID_INPUT` del
  `PendingMovementPort` con una clave `error.…` existente), `fechasInvertidasEnIngles`,
  `elOtrosDelReciboEnIngles` («Other»), `laDescripcionNoSeTraduce` («almuerzo» en el
  `NewMovement` y en el mensaje inglés), `laAclaracionPorTelegramEnIngles` (canal `TELEGRAM`) y
  `completaLaAclaracionTrasCambiarDeIdioma` (conversación guardada con la aclaración española,
  puerto en `en`, `CREATE_TRANSACTION` en inglés). En español: `montoEnEspanol` (20000.5 →
  «20.000,5 COP») y `mensajeEnInglesDeUnUsuarioEnEspanol` (descripción «lunch», `message` en
  español). Verificar con `--tests "*AssistantUseCaseTest*"`.

## 3. El prompt

Skills: ninguna de la tabla.

- [x] 3.1 `src/main/resources/asistente/instrucciones.txt`: la primera oración dice que los mensajes
  llegan en cualquier idioma, y la regla 4 o una regla nueva dice que la descripción va con las
  palabras del usuario, en el idioma en que la dijo, sin traducirla (design, decisión 6). Verificar
  con `--tests "*GeminiAssistantAdapterTest*"` en verde, sin cambios en sus aserciones.
- [x] 3.2 `docs/verificaciones-manuales.md`: sección nueva *El idioma contra Gemini* después de *La
  respuesta a una aclaración contra Gemini*, con la app levantada como en *La corrida*
  (`servidores.ps1 -Levantar ASISTENTE_PROVEEDOR=gemini`, puerto 8081) y el token de `dev@` en `$T`:
  (a) con `dev@` en `es`, «lunch 20k cash» → `CREATE_TRANSACTION` o `NEEDS_CLARIFICATION` en español
  y, si registra, descripción en inglés; (b) `PATCH /api/users/me` con `language` `en`, «almuerzo 20
  mil» → aclaración en inglés pidiendo la cuenta, y «de nequi» → `CREATE_TRANSACTION` en inglés con
  la descripción en español; (c) `PATCH` de vuelta a `es` y descartar los grupos creados. Tabla de
  esperado y resultado, como las demás. Agregar `instrucciones.txt` a la lista de lo que obliga a
  correrla. La corre el `probador` con el paso 6 en verde, junto con *La respuesta a una aclaración
  contra Gemini*, que también se corre al tocar `instrucciones.txt`.

## 4. Bruno: un usuario en inglés

Skills: `bruno-cli`.

Todo en `bruno/assistant/`, después del `seq` 108, con un usuario propio en inglés para no cambiar
la conversación que `bruno/telegram/` espera del usuario del asistente. Se escriben antes del grupo 2
y se ven fallar (`message` en español).

- [x] 4.1 `usuario-en-alta.yml` (`seq` 109): `POST /auth/register` con `Accept-Language: en-US,en;q=0.9`,
  correo `asistente-en-<timestamp>@bruno.local`, `baseCurrencyCode` COP, como
  `catalogs/alta-en.yml`; `usuario-en-login.yml` (110) deja `tokenAsistenteEn`;
  `cuenta-en-efectivo.yml` (111) crea la cuenta «Efectivo» (nombre en español a propósito: no se
  traduce).
- [x] 4.2 `en-registrar.yml` (112): `crear_movimiento` EXPENSE 20000.5 en Efectivo con descripción
  «almuerzo» y sin categoría → `CREATE_TRANSACTION`, `message` en inglés con «20,000.5 COP»,
  «Efectivo», «Other expenses», y la descripción «almuerzo» en el `group`.
- [x] 4.3 `en-aclaracion.yml` (113): `crear_movimiento` sin cuenta → `NEEDS_CLARIFICATION` en inglés que
  nombra «Efectivo»; `en-completar.yml` (114): `completar {"cuenta":"Efectivo","cuenta_dicha":"efectivo"}`
  → `CREATE_TRANSACTION` en inglés.
- [x] 4.4 `en-consultar-movimientos.yml` (115) y `en-saldo.yml` (116): `message` en inglés con montos
  `en-US`; `en-no-soportado.yml` (117): un texto sin función → `UNSUPPORTED` en inglés;
  `en-recibo-otros.yml` (118): dos productos de `recibo` 1 con un total que pide más → el tercero lleva
  la descripción «Other».
- [x] 4.5 `es-accept-language-en.yml` (119): con `tokenAsistente` (usuario en `es`) y
  `Accept-Language: en`, `consultar_saldo` → `message` en español; `es-descripcion-en-ingles.yml`
  (120): `crear_movimiento` con descripción «lunch» → `message` en español y «lunch» en el `group`.
- [x] 4.6 Párrafo en `bruno/assistant/folder.yml` (`docs`) sobre los `seq` 109 a 120 y el usuario en
  inglés.
- [x] 4.7 Replicar los requests de 4.1 a 4.5 en `bruno-personal/` (ruta, cuerpo, cabeceras y
  autenticación), sin ejecutarlos.

## 5. Contrato

Skills: ninguna de la tabla.

- [x] 5.1 `docs/api/asistente.md` `:142-144`: `message` sale en el idioma guardado del usuario (no el
  del mensaje ni `Accept-Language`), con los montos en `es-CO` o `en-US`; las descripciones y los
  nombres no se traducen; el «Otros» del recibo es «Other» en inglés. Un ejemplo de `message` en
  inglés junto al de `:99`.
- [x] 5.2 `docs/api/contrato-api.md` `:63`: la fila de `POST /api/assistant/messages` dice que responde
  en el idioma del usuario.

## 6. Verificación

- [x] 6.1 `gradlew build` y `bru run . -r --env local` (con `verificar`), con los conteos reales.
- [x] 6.2 *El idioma contra Gemini* y *La respuesta a una aclaración contra Gemini*
  (`docs/verificaciones-manuales.md`) con el `probador`, con el resultado anotado en las tablas.
