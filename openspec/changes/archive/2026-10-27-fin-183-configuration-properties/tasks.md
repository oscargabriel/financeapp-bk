# Tasks

Rutas relativas a `src/main/java/com/oscargabriel/financeapp/` y `src/test/java/com/oscargabriel/financeapp/`.
Los records, sus prefijos y sus restricciones están en la decisión 2 de `design.md`.

## 1. Los records y su validación

Skills: `java-architect`.

Cada test de record sigue el patrón de `compartido/infrastructure/config/R2dbcCredentialsCheckTest`:
un `ApplicationContextRunner` con `AutoConfigurations.of(ValidationAutoConfiguration.class)`
(Boot 4: `org.springframework.boot.validation.autoconfigure`) y una configuración anidada del test
con `@EnableConfigurationProperties(<Record>.class)`. «Nombra la clave» se comprueba sobre los
mensajes de toda la cadena de la falla: contiene la clave con guiones (`status.check-timeout`), o el
prefijo y el componente (`status` y `checkTimeout`), según cómo la escriba Spring (riesgo 2 de
`design.md`).

- [x] 1.1 `compartido/support/FallaDeArranque.java` (test): `static List<String> mensajes(Throwable)`,
  los mensajes de la falla y de todas sus causas, como el `mensajes` privado de
  `R2dbcCredentialsCheckTest` (ese test no se toca). Lo usan los cinco tests de abajo.
- [x] 1.2 `core/application/config/StatusProperties.java`: record `@ConfigurationProperties("status")`
  `@Validated`, `@NotNull @DurationMin(nanos = 1) Duration checkTimeout`. Test
  `core/application/config/StatusPropertiesTest`: `conDosSegundosArranca` (`2s` → 2 s, el default de
  Cloud Run), `sinLaClaveNoArrancaYLaNombra`, `conUnValorQueNoEsDuracionNoArranca` (`rapido`),
  `@ParameterizedTest` `conUnPlazoQueNoEsMayorQueCeroNoArranca` (`0s`, `-1s`). Cubre el riesgo
  ítem 5 del issue (propiedades de los perfiles) junto con 1.3 a 1.6.
- [x] 1.3 `core/application/config/SesionProperties.java`: prefijo `spring.security.jwt`,
  `@NotNull @DurationMin(nanos = 1) Duration refreshExpiration`. Test `SesionPropertiesTest` con los
  mismos cuatro casos: `24h` arranca; sin la clave; `mañana`, que el error nombra como
  `spring.security.jwt.refresh-expiration`; `0s` y `-1h`. Además
  `ignoraLasOtrasClavesDelPrefijo`: con `spring.security.jwt.secret` e `issuer` presentes, arranca.
- [x] 1.4 `core/application/config/TasasProperties.java`: prefijo `tasas`,
  `@NotNull @DurationMin(nanos = 0) Duration reintentoTrasFallo`. Test `TasasPropertiesTest`: `1h`
  arranca; `0s` arranca; sin la clave no arranca; `-1h` no arranca; `una-hora` no arranca. Todos
  nombran la clave.
- [x] 1.5 `core/application/config/AdmitidosProperties.java`: prefijo `registro.admitidos`,
  `@NotNull Boolean enabled` (`Boolean`, decisión 3). Test `AdmitidosPropertiesTest`: `true` y
  `false` arrancan con ese valor; sin la clave no arranca y la nombra (prueba que no cae en `false`);
  `quizas` no arranca.
- [x] 1.6 `ia/application/config/ConversacionProperties.java`: prefijo `asistente.conversacion`,
  `@NotNull @DurationMin(nanos = 1) Duration vence`. Test `ia/application/config/ConversacionPropertiesTest`:
  `10m` arranca; sin la clave; `pronto`; `@ParameterizedTest` con `PT0S` y `-PT1M`, los valores del
  test que hoy está en `AssistantUseCaseTest.unPlazoQueNoEsMayorQueCeroNoDejaConstruirlo`.
- [x] 1.7 Verificar: `.\gradlew.bat test --tests "*.application.config.*"` en verde.

## 2. Las cinco clases reciben su record

Sin skills de dominio: aplica la regla de constructores de `AGENTS.md`.

En cada clase: quitar el import de `@Value` y el constructor explícito, poner `@AllArgsConstructor`
(`lombok.AllArgsConstructor`), un campo `private final <Record> <nombre>` en el lugar del `Duration`
o el `boolean`, y leer el componente donde hoy se lee el campo. Los tests existentes de cada clase
cambian solo cómo la construyen, y pasan sin otro cambio: son los que prueban que el comportamiento
sigue igual.

- [x] 2.1 `FinanceappBkApplication.java`: `@ConfigurationPropertiesScan` (decisión 4).
- [x] 2.2 `core/application/usecase/AperturaDeSesion.java` (líneas 39-52; usos en 69 y 76, y el
  javadoc de la 55): campo `SesionProperties sesion`, `sesion.refreshExpiration()`. Tests:
  `AperturaDeSesionTest.java:117` y `AuthUseCaseTest.java:783` pasan `new SesionProperties(...)`.
- [x] 2.3 `core/application/usecase/CheckSystemStatusUseCase.java` (líneas 24-32; uso en 46): campo
  `StatusProperties status`, `status.checkTimeout()`; sin el `List.copyOf` (decisión 5). Tests:
  `CheckSystemStatusUseCaseTest.java` líneas 40, 59, 77 y 89 pasan `new StatusProperties(TIMEOUT)`.
- [x] 2.4 `core/application/usecase/ConsultasAlProveedor.java` (líneas 22-29; uso en 35): el campo
  `intentos` con inicializador queda como está, `@AllArgsConstructor` no lo incluye por estar
  inicializado — si Lombok lo incluyera, usar `@RequiredArgsConstructor` y decirlo en el reporte.
  Campo `TasasProperties tasas`, `tasas.reintentoTrasFallo()`. Tests:
  `ConsultasAlProveedorTest.java:19` y `ResolveExchangeRateUseCaseTest.java:63`.
- [x] 2.5 `core/application/usecase/ReglasDelAlta.java` (líneas 21-32; uso en 36): campo
  `AdmitidosProperties admitidosProperties` (el nombre `admitidos` ya es el
  `RegistrationAllowlistPort`), `admitidosProperties.enabled()`. Tests: `AuthUseCaseTest.java`
  líneas 773, 777 y 782 pasan `new AdmitidosProperties(true|false)`.
- [x] 2.6 `ia/application/usecase/AssistantUseCase.java` (líneas 79-105; uso en 128): campo
  `ConversacionProperties conversacion`, `conversacion.vence()`; sale la validación de las líneas
  92-95. Tests: `AssistantUseCaseTest.useCase()` (línea 153) pasa
  `new ConversacionProperties(VENCE)`, y se borra `unPlazoQueNoEsMayorQueCeroNoDejaConstruirlo`
  (líneas 1046-1055), que cubre ahora `ConversacionPropertiesTest`.
- [x] 2.7 Verificar el criterio «ningún archivo de `application/` usa `@Value`»:
  `Select-String -Path (Get-ChildItem src/main/java -Recurse -Filter *.java | ? FullName -match '\\application\\') -Pattern '@Value|annotation\.Value'`
  no devuelve nada. Y `.\gradlew.bat test` completo en verde: los `*IT` con `@SpringBootTest`
  levantan el contexto con los records ligados desde `src/test/resources/application.yaml`, que ya
  tiene las cinco claves.

## 3. La configuración de Cloud Run y `AGENTS.md`

Sin skills de dominio.

- [x] 3.1 `compartido/infrastructure/config/CloudRunConfigTest.java`: test
  `elTimeoutDelEstadoEsDeDosSegundosSinVariable`, junto a `elReintentoDeLasTasasTrasUnFalloEsDeUnaHoraSinVariable`
  (línea 174), que comprueba `status.check-timeout` = `2s`. Las otras cuatro claves ya tienen el
  suyo (líneas 138, 174, 182 y 200): con este, el criterio «las claves, sus valores y sus variables no
  cambian» queda cubierto, y `src/main/resources/application*.yaml` no se edita. Verificar:
  `.\gradlew.bat test --tests "*CloudRunConfigTest*"`.
- [x] 3.2 `AGENTS.md`, sección *Capas dentro de cada módulo*: en el diagrama, `application/` lleva
  `usecase, config`; en el párrafo de constructores (línea 124, «el constructor explícito solo con un
  `@Value`…»), agregar que la configuración que lee `application/` llega como record
  `@ConfigurationProperties` con `@Validated` en `application/config/` del módulo, y que `@Value` queda
  para `infrastructure/`. Sección *Tests* (línea 218): «toda propiedad nueva con `@Value` o en un
  record `@ConfigurationProperties` se replica ahí». Sin historia ni clave de la tarea. Se verifica
  leyendo las dos secciones.

## 4. Verificación

- [x] 4.1 `.\gradlew.bat build` en verde, con el conteo de tests y la cobertura (línea ≥ 85 %, rama
  ≥ 90 %).
- [x] 4.2 `pwsh -NoProfile -File .claude/scripts/verificar-bruno.ps1 -RecargarDatos` en verde, con
  los conteos: `system/`, `auth/`, `assistant/` y `exchange-rates/` ejercitan las cinco claves contra
  la app real.
