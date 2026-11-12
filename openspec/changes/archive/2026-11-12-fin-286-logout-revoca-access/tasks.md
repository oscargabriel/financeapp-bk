# Tasks

Mapa (paquete base `com.oscargabriel.financeapp`):

- `compartido/infrastructure/config/JwtConfig`: `CLAIM_VERSION_DE_SESION = "sv"` (`:40`), el bean
  `jwtDecoder` (`:71-83`) y `conSesionAbierta(Jwt, SesionDelTokenPort)` (`:89-102`), que rechaza con
  `BadJwtException` y llama a `sesiones.idiomaDeLaSesion(usuario, version)`. Test: `JwtConfigTest`
  (mismo paquete; `elDecoderRechazaUnTokenSinVersionDeSesionSinConsultarLaBase` en `:123` es el
  modelo del rechazo sin consulta).
- `compartido/domain/port/out/SesionDelTokenPort.idiomaDeLaSesion(UUID userId, long version)`. Lo
  implementa `core/infrastructure/adapter/out/persistence/SesionDelTokenR2dbcAdapter` (sentencia
  `IDIOMA_DE_LA_SESION`, un `SELECT language FROM finance.users` por clave primaria).
- `core/domain/port/out/TokenIssuerPort.issueFor(UUID userId, long tokenVersion)`, implementado por
  `core/infrastructure/adapter/out/security/JwtTokenIssuerAdapter.issueFor` (`:48-66`). Test:
  `JwtTokenIssuerAdapterTest`.
- `core/application/usecase/AperturaDeSesion.abrir` (`:48-67`): arma `NewRefreshToken` con
  `UuidV7.from(ahora)` como `familyId` (tercer componente) y llama a `emisor.issueFor(userId,
  tokenVersion)`. Test: `AperturaDeSesionTest` (`:61`).
- `core/application/usecase/AuthUseCase.refresh` (`:158-172`) emite con
  `emisor.issueFor(sesion.userId(), sesion.tokenVersion())`; `logout` (`:178-181`) tiene un comentario
  que dice que el access sigue sirviendo. Test: `AuthUseCaseTest` (`issueFor` en `:599`, `:680` y
  `:994`; `new RotatedSession(ID, VERSION, FIN_DE_LA_SESION)` en `:1001` y `:1012`).
- `core/domain/model/RotatedSession(UUID userId, long tokenVersion, Instant expiresAt)`; lo arma
  `core/infrastructure/adapter/out/persistence/SesionR2dbcAdapter.rotar` (`:88-99`) desde `ROTAR`
  (`:37-57`), cuyo `RETURNING` final es `user_id, token_version, expires_at`. `REVOCAR_SESION`
  (`:59-64`) marca `revoked_at` en todas las filas de la familia.
- Soporte de tests en `compartido/support/`: `TokenMother` (firma con `sv`; `sinVersionDeSesion()` es
  el modelo de un token al que le falta un claim) y `SesionSiempreAbierta` (lambda de dos
  argumentos). Mocks del puerto con `idiomaDeLaSesion(any(), anyLong())` en `WebExceptionHandlerIT`
  (9 líneas) y `JwtSecurityIT` (`:87`, `:185`), los dos en `compartido/infrastructure/adapter/in/web/`.
- `bruno/auth/` tiene 37 requests con `seq` de 1 a 36 y Basic en su `folder.yml`. La sesión principal
  vive en las variables `accessToken` y `refreshToken`: `refresh.yml` (13) y `refresh-encadenado.yml`
  (14) las cambian, `refresh-reusado.yml` (15) revoca esa sesión, `refresh-tras-reuso.yml` (16) lo
  comprueba y `login-segunda-sesion.yml` (17) las vuelve a llenar con una sesión nueva, que es la que
  usa el resto de la colección. `login-sesion-a-cerrar.yml` (28) guarda `refreshACerrar`, `logout.yml`
  (29) la cierra y `refresh-tras-logout.yml` (30) lo comprueba. Un request Bearer de modelo:
  `bruno/users/perfil-tras-clave-equivocada.yml`.
- Documentos: `docs/api/auth.md` (logout en `:322-335`), `docs/api/generalidades.md` (`:90-94` y
  `:236`), `docs/arquitectura.md` (`:99-105`) y `AGENTS.md` (`:227`).

## 1. El access lleva su sesión

Skills: `java-architect`, `java-security`.

Arrastra: `issueFor`, usado en 7 archivos; `RotatedSession`, usado en 4.

- [x] 1.1 Tests primero, fallando: en `JwtTokenIssuerAdapterTest`, el token emitido trae el claim
  `sid` con la sesión recibida, como texto UUID, y conserva `sub`, `sv`, `iss` y el vencimiento; en
  `AperturaDeSesionTest`, el emisor recibe como sesión el mismo `familyId` de la fila que se guardó;
  en `AuthUseCaseTest` (refresco), el emisor recibe el `familyId` que devolvió la rotación.
- [x] 1.2 `JwtConfig.CLAIM_SESION = "sid"`; `TokenIssuerPort.issueFor(UUID userId, long tokenVersion,
  UUID sesion)` y `JwtTokenIssuerAdapter` pone el claim; `AperturaDeSesion.abrir` genera el
  `familyId` una vez y lo pasa a la fila y al emisor; `RotatedSession` gana `familyId`, `ROTAR` lo
  devuelve en su `RETURNING` final y `AuthUseCase.refresh` lo pasa al emisor (design.md, decisión 1).
  El comentario de `AuthUseCase.logout` deja de decir que el access sigue sirviendo. Verifica: los
  tests de 1.1 más `AuthUseCaseTest`, `AperturaDeSesionTest` y `JwtTokenIssuerAdapterTest` completos.

## 2. El decoder exige la sesión abierta

Skills: `java-security`, `java-architect`, `bruno-cli`.

Arrastra: `idiomaDeLaSesion`, usado en 7 archivos; `TokenMother` lo usan unos 35 tests, que no cambian
porque sus tokens válidos pasan a traer `sid`.

- [x] 2.1 Requests de `bruno/auth/` primero, fallando contra la app sin el cambio. Van al final de
  la carpeta, desde `seq: 37`, como un bloque que abre su propia sesión: ningún `seq` existente se
  renumera. `login-sesion-con-refresco.yml` (login del usuario del escenario, guarda `accessDeLogin`
  y `refreshDeCierre`), `refresh-sesion-con-refresco.yml` (refresca con `refreshDeCierre`, lo
  reemplaza y guarda `accessDeRefresco`), `logout-sesion-con-refresco.yml` (logout con
  `refreshDeCierre` → 204) y cuatro `GET {{baseUrl}}/users/me` con Bearer explícito:
  `perfil-tras-logout.yml` con `{{accessDeLogin}}` → 401 `UNAUTHENTICATED` en `authorization`,
  `perfil-refrescado-tras-logout.yml` con `{{accessDeRefresco}}` → 401 igual,
  `perfil-otra-sesion-tras-logout.yml` con `{{accessToken}}` → 200 con el correo del usuario del
  escenario, y `perfil-tras-reuso.yml` con `{{accessDeSesionReusada}}` → 401 igual. Esa última
  variable la guarda `refresh-encadenado.yml` (14) con el access que entrega, el último de la sesión
  que `refresh-reusado.yml` (15) revoca. El `docs:` de `refresh-tras-reuso.yml` deja de decir que el
  access sigue sirviendo. Verifica: esos requests, que cubren los escenarios «El access no sirve
  después del logout», «El access de un refresco tampoco…», «Otra sesión del mismo usuario sigue
  sirviendo» y «Access de una sesión revocada por reuso».
- [x] 2.2 Tests primero, fallando. `TokenMother`: constante `SESION` y claim `sid` en todos los
  tokens que hoy llevan `sv`, más `sinSesion()` (con `sv`, sin `sid`: el access de antes de este
  cambio) y `conSesionQueNoEsUuid()`. En `JwtConfigTest`: el decoder rechaza un token sin `sid` y uno
  con `sid` que no es UUID sin consultar el puerto; pasa al puerto el usuario, la versión y la sesión
  del token; y consulta el puerto exactamente una vez por token (criterio «una sola consulta»). En
  `JwtSecurityIT`: una ruta Bearer con `TokenMother.sinSesion()` responde 401 `UNAUTHENTICATED` en
  `authorization` con el mismo cuerpo y `WWW-Authenticate: Bearer` que el resto de 401, y con la
  sesión cerrada (puerto vacío) también.
- [x] 2.3 `SesionDelTokenPort.idiomaDeLaSesion(UUID userId, long version, UUID sesion)` con su
  javadoc; `JwtConfig.conSesionAbierta` exige `sid` con forma de UUID antes de consultar (design.md,
  decisión 3) y lo pasa al puerto; `SesionDelTokenR2dbcAdapter` suma el `EXISTS` sobre
  `finance.refresh_tokens` a su única sentencia (design.md, decisión 2); `SesionSiempreAbierta` y los
  mocks de `WebExceptionHandlerIT` y `JwtSecurityIT` siguen la firma. Verifica: los tests de 2.2 y
  `.\gradlew.bat test --tests "*compartido*"`.
- [x] 2.4 `bruno-personal/`: ningún request cambia de ruta, cuerpo ni autenticación; se revisa que el
  `docs:` de su logout, si lo tiene, no diga que el access sigue sirviendo, sin ejecutarla. Verifica:
  la revisión, dicha en el reporte.
- [x] 2.5 `bruno/auth-google/`: la verificación del tramo falló en cinco requests
  (`cambiar-clave-sin-clave` 26, `cambiar-correo-sin-clave` 27, `cambiar-correo-sin-clave-ni-actual`
  28, `modificar-nombre-sin-clave` 29 y `perfil-tras-intentos` 30) porque entran con
  `{{accessGoogle}}`, el access de la sesión que `logout.yml` (23) ya cerró: recibían 200 o 409 y
  ahora 401, que es lo correcto. Después de `refresh-tras-logout.yml` (24) van dos requests nuevos:
  `perfil-tras-logout.yml` (`GET {{baseUrl}}/users/me` con `{{accessGoogle}}` → 401
  `UNAUTHENTICATED` en `authorization`: la sesión de Google se cierra igual que la del login) y
  `login-tras-logout.yml` (login con Google con `{{tokenGoogle}}`, como `login.yml`, → 200, que
  vuelve a guardar `accessGoogle` y `refreshGoogle`). Los `seq` desde 25 se corren lo necesario para
  que los dos queden entre el 24 y `cambiar-clave-sin-clave`, sin crear `seq` repetidos nuevos; los
  cinco requests no cambian. Verifica:
  `pwsh -NoProfile -File .claude/scripts/verificar-bruno.ps1 -RecargarDatos -Objetivo auth-google`
  en verde.

## 3. Contrato y documentos

Skills: ninguna.

- [x] 3.1 `docs/api/auth.md`: el texto del 204 del logout dice que el access de esa sesión responde
  401 desde ese momento, también el que entregó un refresco, y que las otras sesiones siguen
  abiertas; el texto del reuso del refresh dice lo mismo de su access. `docs/api/generalidades.md`:
  la viñeta de `:90-92` suma el logout y el reuso, la de `:93-94` dice que un access emitido antes de
  FIN-286 responde 401 y se renueva con el refresh, y se quita «Revocar el access en el logout» de lo
  que el API no tiene (`:236`). `docs/api/contrato-api.md` no cambia. Verifica: lectura del diff
  contra el `## Contrato` del issue (proposal.md).
- [x] 3.2 `docs/arquitectura.md` (`:99-105`): el decoder exige `sv` y `sid`, y el puerto responde si
  el usuario sigue activo con esa versión y si la sesión del token no está revocada, en una sola
  sentencia. `AGENTS.md` (`:227`): «(claims `sv` y `sid`, y `SesionDelTokenPort`)». Verifica: lectura
  del diff.

## 4. Verificación

- [x] 4.1 `.\gradlew.bat build` en verde, con el conteo de tests y la cobertura.
- [x] 4.2 `pwsh -NoProfile -File .claude/scripts/verificar-bruno.ps1 -RecargarDatos` (equivale a
  `bru run . -r --env local` con la app de la rama) en verde, con los conteos reales.
