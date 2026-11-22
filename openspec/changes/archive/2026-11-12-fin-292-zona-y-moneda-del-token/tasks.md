# Tasks

Mapa (paquete base `com.oscargabriel.financeapp`):

- `compartido/domain/port/out/SesionDelTokenPort.idiomaDeLaSesion(UUID userId, long version, UUID
  sesion)` devuelve `Mono<String>`. Lo implementa
  `core/infrastructure/adapter/out/persistence/SesionDelTokenR2dbcAdapter` (sentencia
  `IDIOMA_DE_LA_SESION`: `SELECT u.language FROM finance.users u WHERE …` con el `EXISTS` sobre
  `finance.refresh_tokens` que dejó FIN-286).
- `compartido/domain/model/` ya existe (`DateFormat`, `NumberFormat`): ahí van los dos records nuevos.
- `compartido/infrastructure/config/JwtConfig`: `CLAIM_IDIOMA` (`:49`), `conSesionAbierta` (`:94-113`,
  llama al puerto y hace `.map(idioma -> conIdioma(jwt, idioma))`) y `conIdioma` (`:119`), que
  reconstruye el `Jwt` con el claim. Test: `JwtConfigTest` (mismo paquete), con mocks
  `when(sesiones.idiomaDeLaSesion(...))`.
- `compartido/infrastructure/config/IdiomaDelToken` (un `WebFilter` de 30 líneas, modelo del filtro
  nuevo) y `SecurityConfig.jwtSecurityFilterChain` (`:110-125`), que lo registra con
  `.addFilterAfter(new IdiomaDelToken(), SecurityWebFiltersOrder.AUTHENTICATION)` (`:120`).
  `compartido/infrastructure/config/logging/LoggingFilter` (`:36`) es el modelo de `contextWrite`.
- Soporte de tests en `compartido/support/`: `SesionSiempreAbierta` (lambda del puerto que devuelve
  `Mono.just("es")`) y `TokenMother` (`USUARIO`, `conIdiomaPropio(String)`). Mocks del puerto con
  `idiomaDeLaSesion(any(), anyLong(), any())` en `WebExceptionHandlerIT` (9) y `JwtSecurityIT` (3),
  los dos en `compartido/infrastructure/adapter/in/web/`. `JwtSecurityIT` es
  `@SpringBootTest(RANDOM_PORT)` y pide `RUTA_PROTEGIDA = "/api/eco-del-token"`, una ruta de prueba.
- `core/application/usecase/ZonaDelUsuario.de(UserRepositoryPort usuarios, UUID userId)` (20 líneas):
  `usuarios.findActiveProfile(userId).map(perfil -> ZoneId.of(perfil.timezone()))`. La llaman
  `GetHomeSummaryUseCase` (`:43`), `PendingApprovalUseCase` (`:104`), `SeriesAlDia` (`:41`),
  `PlanDeCompra` (`:52`), `RecurrenceUseCase` (`:65`, `:81`, `:96`), `TransactionUseCase` (`:102`) y
  `CreateTransactionsUseCase` (`:103`): ninguna de esas llamadas cambia. No tiene test propio.
- `core/application/usecase/TransactionReportUseCase.transactions` (`:44-53`) hace
  `Mono.zip(reportes.findBaseCurrency(userId), reportes.findByUser(userId, filtro).collectList())`;
  `findBaseCurrency` es de `core/domain/port/out/TransactionReportQueryPort` (`:16`). Test:
  `TransactionReportUseCaseTest`.
- No se tocan: `ia/` (`ReportQueryPort.findBaseCurrency`, `AssistantUseCase`), `puente/`
  (`DatosDelResumenAdapter`), `telegram/`, `PreferenceUseCase` ni `UserUseCase`.
- `docs/arquitectura.md`: el párrafo «El decoder consulta la base en cada request Bearer» (`:99-107`).
- `bruno/reports/saldo-debito-a-usd.yml` y `saldo-debito-a-cop.yml` cambian la moneda base con
  `PATCH /api/users/me/preferences`.

## 1. El decoder lee zona y moneda base

Skills: `java-architect`, `java-security`.

Arrastra: `idiomaDeLaSesion`, usado en 7 archivos.

- [x] 1.1 Tests primero, fallando, en `JwtConfigTest`: el `Jwt` que entrega el decoder trae los
  claims `zona` y `moneda` con lo que devolvió el puerto, además de `idioma`; los dos pisan los
  homónimos que traiga el token (nuevo `TokenMother.conPreferenciasPropias(zona, moneda)`, como
  `conIdiomaPropio`); y dos decodificaciones seguidas del mismo token con respuestas distintas del
  puerto entregan cada una la suya (el cambio vale desde la petición siguiente). Los tests existentes
  del decoder pasan a la operación nueva.
- [x] 1.2 `compartido/domain/model/SesionAbierta(String idioma, String zona, String monedaBase)`;
  `SesionDelTokenPort.sesionAbierta(UUID userId, long version, UUID sesion)` devuelve
  `Mono<SesionAbierta>`, con su javadoc; `SesionDelTokenR2dbcAdapter` selecciona `language`,
  `timezone` y `base_currency_code` en su única sentencia, con el mismo `WHERE`;
  `JwtConfig.CLAIM_ZONA = "zona"` y `CLAIM_MONEDA_BASE = "moneda"`, y el decoder pone los tres claims
  (design.md, decisiones 1 y 2). `SesionSiempreAbierta` devuelve una `SesionAbierta` con `es`,
  `America/Bogota` y `COP`, y los mocks de `WebExceptionHandlerIT` y `JwtSecurityIT` siguen la firma.
  Verifica: `.\gradlew.bat test --tests "*compartido*"`.

## 2. La petición las lleva y los casos de uso las usan

Skills: `java-architect`, `java-security`.

- [x] 2.1 Tests primero, fallando. `PreferenciasDeLaPeticionTest` (`compartido/domain/model/`):
  `de(userId)` emite las preferencias si el contexto las trae y son de ese usuario, y vacío sin
  contexto o si son de otro usuario. `PreferenciasDelTokenTest` (`compartido/infrastructure/config/`):
  con un `JwtAuthenticationToken` que trae `zona` y `moneda`, el resto de la cadena ve las
  preferencias en el contexto y la cadena se llama una sola vez; sin autenticación JWT, la cadena
  sigue una vez y sin preferencias. En `JwtSecurityIT`: una petición Bearer a la ruta de prueba
  devuelve la zona y la moneda que respondió el puerto, leídas con
  `PreferenciasDeLaPeticion.de(TokenMother.USUARIO)` dentro del handler (la ruta de prueba se amplía
  o se agrega otra al lado).
- [x] 2.2 `compartido/domain/model/PreferenciasDeLaPeticion(UUID userId, ZoneId zona, String
  monedaBase)`, sin Spring, con `de(UUID userId)` y la forma de escribirse en el contexto;
  `compartido/infrastructure/config/PreferenciasDelToken` (`WebFilter`), que llama a
  `chain.filter(exchange)` una sola vez (design.md, decisión 3), registrado en
  `SecurityConfig.jwtSecurityFilterChain` junto a `IdiomaDelToken`. Verifica: los tests de 2.1 y
  `ArquitecturaTest`.
- [x] 2.3 Tests primero, fallando: `ZonaDelUsuarioTest` y `MonedaBaseDelUsuarioTest`
  (`core/application/usecase/`): con las preferencias del mismo usuario en el contexto devuelven la
  zona o la moneda sin tocar el puerto (`verifyNoInteractions`); sin contexto, o con las de otro
  usuario, leen el puerto como hoy (el camino de Telegram y del asistente). En
  `TransactionReportUseCaseTest`: con las preferencias en el contexto, `transactions` arma el reporte
  con esa moneda y no llama a `findBaseCurrency`.
- [x] 2.4 `ZonaDelUsuario.de` lee de `PreferenciasDeLaPeticion.de(userId)` con respaldo diferido a
  `findActiveProfile`; `MonedaBaseDelUsuario.de(TransactionReportQueryPort reportes, UUID userId)`,
  nuevo y con la misma forma, con respaldo a `findBaseCurrency`; `TransactionReportUseCase.transactions`
  lo usa (design.md, decisión 4). Verifica: los tests de 2.3 y
  `.\gradlew.bat test --tests "*core.application.usecase*"`, sin cambiar ningún test existente de los
  casos de uso.
- [x] 2.5 Tras `code-review`. Test primero, fallando, en `PreferenciasDelTokenTest`: con un token
  cuya `zona` no es una zona IANA válida, la cadena sigue una vez y sin preferencias en el contexto,
  sin error. `PreferenciasDelToken.preferencias` trata esa zona como «sin preferencias».
  `SesionDelTokenR2dbcAdapter` lee `language`, `timezone` y `base_currency_code` por nombre de
  columna. El javadoc de `PreferenciasDeLaPeticion` y el párrafo de `docs/arquitectura.md` dicen que
  dentro de la misma petición que cambia la zona o la moneda, quien las pida después ve las
  anteriores. Verifica: `.\gradlew.bat test --tests "*PreferenciasDelTokenTest"`.

## 3. Documentos y colección

Skills: `bruno-cli`.

- [x] 3.1 `docs/arquitectura.md`, en el párrafo del decoder: la misma sentencia trae idioma, zona y
  moneda base; la zona y la moneda llegan a los casos de uso por el contexto de Reactor
  (`PreferenciasDelToken`), y se piden solo con `ZonaDelUsuario` y `MonedaBaseDelUsuario`, que leen la
  base cuando no hay petición Bearer o el usuario es otro. Líneas de hasta 100 columnas. Verifica:
  lectura del diff.
- [x] 3.2 `bruno/`: comprobar leyendo que después de `reports/saldo-debito-a-usd.yml` y de
  `saldo-debito-a-cop.yml` algún request pide `GET /api/reports/transactions` y afirma la moneda
  nueva en la respuesta (el cambio de moneda vale desde la petición siguiente). Si ninguno lo hace,
  agregar ese request detrás del cambio, sin renumerar más de lo necesario; ningún valor esperado de
  la colección existente cambia. `bruno-personal/` no cambia: ninguna ruta, cuerpo ni autenticación
  lo hace. Verifica:
  `pwsh -NoProfile -File .claude/scripts/verificar-bruno.ps1 -RecargarDatos -Objetivo reports` en
  verde.

## 4. Verificación

- [x] 4.1 `.\gradlew.bat build` en verde, con el conteo de tests y la cobertura; `ArquitecturaTest`
  incluido.
- [x] 4.2 `pwsh -NoProfile -File .claude/scripts/verificar-bruno.ps1 -RecargarDatos` (equivale a
  `bru run . -r --env local` con la app de la rama) en verde, con los conteos reales y sin cambiar
  ningún valor esperado: es la prueba de que ninguna respuesta del API cambia y de que `telegram/` y
  `assistant/` siguen igual.
