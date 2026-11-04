# Tasks

Rutas relativas a `src/{main,test}/java/com/oscargabriel/financeapp/`.

## 1. Los formatos en `compartido`

Skills: `java-architect`.

- [x] 1.1 Mover con `git mv` `core/domain/model/DateFormat.java` y `NumberFormat.java` a
  `compartido/domain/model/`, y sus tests `DateFormatTest` y `NumberFormatTest` al mismo paquete de test.
  Corregir las imports en `core`: `AuthUseCase`, `UserUseCase`, `ProfileChanges`, `User`, `UserProfile`,
  `dto/validation/Formatos`, `UserR2dbcAdapter`, `UserMother`, `AuthUseCaseTest`, `AuthControllerTest`,
  `InstallmentPurchaseUseCaseTest`, `RecurrenceUseCaseTest`, `SeriesAlDiaTest`, `UserUseCaseTest` y
  `ProfileChangesTest` (las de `core/domain/model` no la tenían: están en el mismo paquete). Se verifica
  con `ArquitecturaTest`, `DateFormatTest`, `NumberFormatTest` y `UserUseCaseTest` en verde, sin cambiar
  su comportamiento.
- [x] 1.2 `NumberFormat.forLanguage(String codigoDeIdioma)` reemplaza a `forLanguage(Language)`: `en` da
  `COMMA_DOT` y cualquier otro valor, `DOT_COMMA`. `AuthUseCase` (líneas 158 y 207) le pasa
  `language.code()`. `NumberFormatTest` con `en`, `es` y `pt` falla primero; `AuthUseCaseTest` sigue en
  verde (decisión 1 de `design.md`).
- [x] 1.3 `NumberFormat.format(BigDecimal)`: `DecimalFormat("#,##0.####")` con los símbolos fijos de cada
  constante, una instancia por llamada (decisión 2). `NumberFormatTest`, en rojo primero: `45000.5` da
  `45.000,5` y `45,000.5`, `1234567.89` da `1.234.567,89` y `1,234,567.89`, más de cuatro decimales se
  recortan a cuatro, cero da `0` y un negativo da `-45.000`.
- [x] 1.4 `DateFormat` gana su patrón por constante y `format(LocalDate, Locale)`, que quita el punto
  (decisión 3). `DateFormatTest`, en rojo primero: el 2026-11-02 da `02/11/2026`, `11/02/2026`,
  `2026-11-02`, `02/nov/2026` en `es` y `02/Nov/2026` en `en`; los doce meses de `dmy-text` en los dos
  idiomas no llevan punto.
- [x] 1.5 En la fila `compartido/` de la tabla de módulos de `AGENTS.md`, agregar «los formatos de fecha y
  número del usuario». Se verifica leyendo la fila.

## 2. El `message` del asistente

Skills: `java-architect`, `bruno-cli`.

- [x] 2.1 Requests de `bruno/assistant/`, en rojo primero, con `tokenAsistenteEn`, que es un usuario nuevo en
  cada corrida, y `seq` después del 125: `formatos-cambiar.yml` (`PATCH /users/me` con `dmy-text` y
  `dot-comma`), `formatos-saldo.yml` (`consultar_saldo {"desde":"2026-11-02","hasta":"2026-11-03"}`: `message`
  con `From 02/Nov/2026 to 03/Nov/2026`, `balance.from` `2026-11-02`), `formatos-registrar.yml`
  (`crear_movimiento` de 20000.5 como en `en-registrar.yml`: `message` en inglés con `20.000,5 COP`, `amount`
  20000.5) y `formatos-rango-invertido.yml` (`consultar_saldo` con `desde` `2026-11-03` y `hasta`
  `2026-11-02`: `NEEDS_CLARIFICATION` con `03/Nov/2026` y `02/Nov/2026`). En `en-saldo.yml` y
  `en-consultar-movimientos.yml`, agregar que `message` coincide con `/From \d{2}\/\d{2}\/\d{4} to/`. Solo se
  afirma el texto: la forma de la respuesta no cambia.
- [x] 2.2 Replicar en `bruno-personal/` los requests de 2.1 (ruta, cuerpo, autenticación), sin ejecutarlos. Al
  proponer se denegó el acceso a esa carpeta: si se vuelve a denegar, no se rodea; la tarea queda sin marcar y se
  reporta para que la haga el usuario.
- [x] 2.3 Mover con `git mv` `ia/domain/port/out/LanguageQueryPort.java` a `PreferenciasQueryPort.java`, con
  `Mono<PreferenciasDelUsuario> find(UUID)`, y
  `ia/infrastructure/adapter/out/persistence/AsistenteIdiomaR2dbcAdapter.java` a
  `AsistentePreferenciasR2dbcAdapter.java`, con `SELECT language, date_format, number_format` y
  `DateFormat.of` / `NumberFormat.of`. Crear `ia/domain/model/PreferenciasDelUsuario.java` con
  `POR_DEFECTO` (decisión 4). Sin test propio: los `*R2dbcAdapter` los verifica `bruno/assistant/`.
- [x] 2.4 `ia/application/usecase/AssistantUseCase.java`: `atender` usa `preferencias.find(...)
  .defaultIfEmpty(POR_DEFECTO)`; `ejecutar`, `crear`, `mensaje`, `consultarMovimientos`, `consultarSaldo`,
  `rango`, los dos `resumen`, `dinero` y `Resuelto.frase` reciben las preferencias; `rango` pasa las fechas
  ya formateadas a `asistente.rango.invertido`; `resumen` formatea `from` y `to`; `dinero` usa
  `NumberFormat.format`. Quitar `ESPANOL` y `COLOMBIA`. `asistente.dia.invalido` no cambia.
  **Riesgo, ítem 3 del issue (el texto de `message` que muestra el front)**: lo cubren en
  `AssistantUseCaseTest`, en rojo primero, los tests nuevos de cada `dateFormat` en `ConsultarSaldo` y
  `ConsultarMovimientos`, los de `dmy-text` en `es` y en `en`, el de `en` con `dot-comma` en `CrearMovimiento`,
  el del rango invertido, y uno con `AssistantChannel.TELEGRAM`, además de `balance.from` y `report.from`
  intactos. Ajustar el mock `idiomas` (líneas 116, 145, 208, 215, 1077), los esperados de `EnIngles` (`From
  01/10/2026 to 08/10/2026`, línea 1135) y `esAclaracion` de la línea 846. `sinIdiomaGuardadoRespondeEnEspanol`
  comprueba además `dmy` y `dot-comma`.
- [x] 2.5 `docs/api/asistente.md`: líneas 146-150 (los montos y las fechas siguen `numberFormat` y
  `dateFormat`, no el idioma) y los ejemplos de las líneas 181 y 254 (`Del 01/10/2026 al 31/10/2026`).
  `docs/api/generalidades.md`, líneas 184-186: los montos y las fechas van en los formatos del usuario. Se
  verifica con `grep -n "es-CO\|en-US" docs/api/asistente.md`, sin resultados, y con los ejemplos iguales a
  lo que devuelve `formatos-saldo.yml`.

## 3. El bot de Telegram

Skills: `java-architect`.

- [x] 3.1 `telegram/domain/model/UsuarioDelBot.java` gana `DateFormat fechas` y `NumberFormat numeros`.
  `TelegramChatR2dbcAdapter`: `USUARIO_DEL_CHAT` y `USUARIO_CON_EL_TELEFONO` piden `u.date_format` y
  `u.number_format`, y `usuario(Row)` los lee con `of`. `TelegramMother.ana(idioma)` queda en `dmy` con
  `NumberFormat.forLanguage(idioma)`, y un `ana(idioma, DateFormat, NumberFormat)` nuevo para los tests. Se
  verifica con los flujos de `bruno/telegram/`, que dependen de esa consulta, y con la suite compilando.
- [x] 3.2 `telegram/application/usecase/TextosDelBot.java`: constructor nuevo con los dos formatos, y el de
  dos argumentos con `dmy` y `NumberFormat.forLanguage(idioma.getLanguage())` (decisión 5). `FECHA`,
  `COLOMBIA`, `MAX_DECIMALES` y `formatoDeMontos` salen; `bloque`, `linea` y `rango` usan
  `DateFormat.format(..., idioma)` (`bloque` y `linea` con `m.fecha().atZone(zona).toLocalDate()`) y `dinero`,
  `NumberFormat.format`. `TextosDelBotTest`, en rojo primero: saldo con `mdy` y `comma-dot` en español, registro con
  `iso`, movimientos con `dmy-text` en `es` y en `en`, `en` con `dot-comma`, y sin usuario con `en` y con
  `pt` (el `Locale` que da `EventoDeTelegram`); los tests actuales en español y en inglés siguen en verde.
- [x] 3.3 `AtenderUpdateUseCase.textosDe(UsuarioDelBot)` usa el constructor nuevo. `AtenderUpdateUseCaseTest`, en
  rojo primero: dos updates del mismo chat con `chats.usuarioDelChat` devolviendo formatos distintos envían el
  rango en cada formato (se lee en cada update), y un `RespuestaDelAsistente.Texto` sale tal cual.
- [x] 3.4 `TelegramWebhookIT`: `@MockitoBean AsistenteDelBotPort` y un test con un chat vinculado en `dmy-text` y
  `comma-dot` (`PlanDelBotPort` con acceso total) cuya respuesta de saldo llega a `bot.enviar` con `/oct/` y
  `45,000.5`, en un hilo de Netty con BlockHound.
- [x] 3.5 `docs/api/telegram.md`: líneas 50-52 (los montos y las fechas siguen `numberFormat` y `dateFormat`
  del usuario, leídos en cada update; sin usuario, `dmy` y el separador del idioma de Telegram), la tabla de
  las líneas 99-102 (`fecha` en su formato). Se verifica con `grep -n "es-CO\|en-US COP\|dd/mm/aaaa" docs/api/telegram.md`
  sin resultados, salvo los `language_code` de ejemplo.
- [x] 3.6 `docs/verificaciones-manuales.md`, sección *El bot en inglés con los stubs*: agregar `date_format`
  y `number_format` a lo que se guarda y se restaura de `dev@`, nombrar FIN-236 en la lista de cuándo correrla,
  y sumar filas: saldo con rango con `dmy-text` y `comma-dot` en inglés (`02/Nov/2026`), cambiar `date_format`
  a `iso` por SQL y repetir (vale desde el mensaje siguiente), `language` `es` con `dmy-text` (`02/nov/2026`) y
  `number_format` `dot-comma` con un registro.

## 4. Verificación

- [x] 4.1 Skill `verificar`: `gradlew build` y `verificar-bruno.ps1 -RecargarDatos` (equivale a
  `bru run . -r --env local` contra la app de la rama) en verde, con los conteos reales.
- [x] 4.2 Con 4.1 en verde, el `probador` corre *El bot en inglés con los stubs* con las filas de 3.6 y reporta
  cada una, más los criterios del issue. Lleva en el prompt lo de `front-usa-base-local`.

## Workflow follow-up

- Archivar el change en la rama, abrir el PR a `dev` y mergear: FIN-236 pasa a `Por revisar`.
- FIN-237 reutiliza `DateFormat.format` y `NumberFormat.format`; FIN-239 trae la copia de los contratos.
