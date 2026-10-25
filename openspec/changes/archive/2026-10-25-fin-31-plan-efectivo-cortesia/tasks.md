# Tasks

Rutas de Java relativas a `src/main/java/com/oscargabriel/financeapp/core/` y a su espejo en
`src/test/java/...`. Decisiones en `design.md`.

## 1. Esquema y datos (riesgo, ítem 1 del issue)

Skills: `base-de-datos` (el DDL y el script de `update/`).

- [x] 1.1 `docs/database/schema.sql`: tabla `finance.courtesies` de la decisión 1 del design, después
  del bloque de `REGISTRATION_ALLOWLIST`, con su encabezado de sección, el trigger
  `trg_courtesies_updated_at` y `COMMENT ON` de la tabla (acceso total asignado a mano; una por
  usuario; el plan efectivo lo calcula la app) y de `ends_at` (instante exclusivo; nulo = sin fin;
  vencida no se borra). Verificación: el camino 1 de la comparación de esquemas de `modelo-datos.md`
  crea la base sin error.
- [x] 1.2 `docs/database/update/20261025_01_cortesias.sql`, con el encabezado de
  `20261020_02_celular_unico.sql`: crea la tabla igual que 1.1 y da cortesía sin fin a los usuarios
  con `deleted_at IS NULL` (decisión 7). El encabezado dice que reinicia los datos locales, que va
  antes de desplegar la app de FIN-31 y que no se aplica en Neon mientras la promoción recree el
  esquema. En un `BEGIN; … COMMIT;`. Verificación: la comparación de esquemas de `modelo-datos.md`
  (camino 1 contra camino 2) sale limpia.
- [x] 1.3 `docs/database/modelo-datos.md`: sección `### Cortesías` después de
  `### Correos admitidos en el registro`, con el porqué de la tabla aparte, el instante exclusivo, que
  no hay job y que el plan lo resuelve la app en un solo puerto, donde la etapa 2 suma la suscripción
  (criterio 2 del issue); y la tabla en el diagrama de `## Diagrama`, relacionada con `users`.
- [x] 1.4 `docs/despliegue.md`: en `### Correos admitidos` o en una sección `### Cortesías` al lado,
  las sentencias `psql -X -c` para dar una cortesía sin fin, darla con fin, vencerla ya
  (`ends_at = now()`), quitarla (`DELETE`) y listarlas con el correo del usuario.
- [x] 1.5 `docs/database/test-data.sql`: sumar `gratis@financeapp.local` y
  `cortesia-vencida@financeapp.local` al `DELETE` de la línea 71 y crearlos con el hash de
  `prueba@`, sin celular ni categorías, al lado de `inactivo@`. Al final, antes del `\echo`: cortesía
  sin fin para todos los usuarios del escenario salvo esos dos y los borrados, y
  `ends_at = now() - interval '1 day'` para `cortesia-vencida@`. Verificación: `psql -U postgres -d
  financeapp -v ON_ERROR_STOP=1 -f docs/database/cargar-datos-local.sql` sin error.
- [x] 1.6 `docs/database/demo-data.sql`: después del alta de las personas afiliadas (línea ~602),
  cortesía sin fin para `:'uid'`, `:'carlos'` y `:'valentina'`; Andrés sin cortesía. Actualizar el
  comentario de cabecera (líneas 17-23) con quién queda en gratis. Verificación: la misma carga de 1.5.
- [x] 1.7 `AGENTS.md`, sección *Base de datos*: sumar `gratis@` y `cortesia-vencida@` a la fila
  *Back* de la tabla de usuarios. En *Arquitectura* > *Módulos*, un párrafo: el plan efectivo lo
  resuelve solo `ResolvePlanPort` del core, y ningún módulo copia la regla en SQL; `telegram` e `ia`
  llegan a él por `puente/`.

## 2. Plan efectivo

Skills: `java-architect`.

- [x] 2.1 `domain/model/Plan.java`: enum `FREE`, `PAID`. `domain/model/Courtesy.java`: record
  `Courtesy(Instant endsAt)` con `boolean activeAt(Instant ahora)` (`endsAt == null ||
  endsAt.isAfter(ahora)`). Verificación: `CourtesyTest` nuevo — sin fin, fin futuro, fin pasado y fin
  igual a `ahora` (no vigente: el instante es exclusivo).
- [x] 2.2 `domain/port/out/CourtesyQueryPort.java`: `Mono<Courtesy> findByUserId(UUID userId)`, vacío
  sin fila. `infrastructure/adapter/out/persistence/CourtesyR2dbcAdapter.java` (`@Repository`,
  `@AllArgsConstructor`, `DatabaseClient`): `SELECT ends_at FROM finance.courtesies WHERE user_id =
  :userId`, con `ends_at` leído como `OffsetDateTime` y pasado a `Instant` (nulo se conserva).
  Excluido de la cobertura por el patrón `*R2dbcAdapter`; lo verifican los requests de 3.1.
- [x] 2.3 `domain/port/in/ResolvePlanPort.java`: `Mono<Plan> effective(UUID userId)`, con javadoc que
  dice que es el único punto que calcula el plan y que la etapa 2 suma ahí la suscripción.
  `application/usecase/ResolvePlanUseCase.java` (`@Service`, `@AllArgsConstructor`, con
  `CourtesyQueryPort` y `Clock`): `findByUserId` → `activeAt(clock.instant())` → `PAID`, si no
  `FREE`. Verificación: `ResolvePlanUseCaseTest` nuevo con `RelojFijo` — sin cortesía `FREE`, sin fin
  `PAID`, fin futuro `PAID`, fin pasado `FREE`, fin en el instante del reloj `FREE`; y dos llamadas
  seguidas consultan el puerto dos veces (no hay caché: escenario *Se quita la cortesía con el token
  vigente*).

## 3. El plan en el perfil (riesgo, ítem 3 del issue)

Skills: `java-architect`, `bruno-cli`.

- [x] 3.1 Bruno primero, fallando. En `bruno/users/`, desde `seq: 42`, copiando el login de
  `login-perfil.yml` con `TEST_USER_PASSWORD` de `bruno/.env`: `login-con-cortesia.yml` (`prueba@`)
  y `perfil-con-cortesia.yml` (`plan` `PAID`); `login-gratis.yml` y `perfil-gratis.yml` (`FREE`);
  `login-cortesia-vencida.yml` y `perfil-cortesia-vencida.yml` (`FREE`). En `ver-perfil.yml`, sumar
  `plan` a la lista exacta de claves y afirmar `FREE` (usuario recién registrado por correo); en
  `modificar-perfil.yml`, afirmar `plan` `FREE`; en `bruno/auth-google/registro-perfil.yml`, afirmar
  `plan` `FREE` (registrado con Google). Verificación: `pwsh -NoProfile -File
  .claude/scripts/verificar-bruno.ps1 -RecargarDatos -Objetivo users` falla en esos asserts.
- [x] 3.2 `domain/model/ProfileWithPlan.java`: record `(UserProfile profile, Plan plan)`.
  `domain/port/in/UserPort.java`: `get`, `update` y `unlinkTelegram` devuelven
  `Mono<ProfileWithPlan>`. `application/usecase/UserUseCase.java`: campo `ResolvePlanPort planes`;
  `get` resuelve el plan después de `findActiveProfile` (vacío sigue siendo 401 sin consultar el plan);
  `update` y `unlinkTelegram` lo resuelven después de `avisar(...)`, en un método privado
  `conPlan(UUID, UserProfile)`. Verificación: `UserUseCaseTest` — mock de `ResolvePlanPort`; los tests
  existentes de `get`, `update` y `unlinkTelegram` comparan el `ProfileWithPlan`; uno nuevo: usuario
  inactivo da 401 y no llama a `planes`.
- [x] 3.3 `infrastructure/adapter/in/web/dto/UserProfileResponse.java`: componente `String plan` al
  final; `from(ProfileWithPlan)` con `plan().name()`; actualizar el javadoc. `UserController` no
  cambia (sigue con `UserProfileResponse::from`). Verificación: `UserControllerTest` — la lista de
  `containsOnlyKeys` (línea ~100) suma `plan`, y `GET`, `PATCH` y `DELETE /telegram` traen `$.plan`;
  `UsersIT` con el `UserPort` mockeado devolviendo `ProfileWithPlan`. Los tests que construyen
  `UserProfile` a mano para otros casos de uso (`InstallmentPurchaseUseCaseTest`,
  `RecurrenceUseCaseTest`, `SeriesAlDiaTest`) no cambian: `UserProfile` no cambia.
- [x] 3.4 Verificación del escenario *El token no trae el plan*: `JwtTokenIssuerAdapterTest` afirma
  que el token emitido no tiene un claim `plan`.
- [x] 3.5 `docs/api/usuarios.md`: `plan` en el ejemplo de `GET /api/users/me` y un párrafo: `FREE` o
  `PAID`, sale de la cortesía, se calcula en cada petición (un cambio aplica sin renovar el token), y
  también viene en `PATCH` y `DELETE /telegram`. `docs/api/contrato-api.md`: la descripción de la
  fila de `GET /api/users/me` dice «Perfil y plan del usuario del token».
- [x] 3.6 `bruno-personal/users/`: el request del perfil no cambia de ruta, cuerpo ni autenticación,
  así que no se replica nada; los requests nuevos de 3.1 son de prueba con usuarios del escenario y
  no van a esa colección. Confirmarlo sin ejecutarla.
- [x] 3.7 Con 3.2 a 3.4 listos, los requests de 3.1 pasan:
  `verificar-bruno.ps1 -RecargarDatos -Objetivo users` y `-Objetivo auth-google` en verde.

## 4. Verificación

- [x] 4.1 `.\gradlew.bat build` en verde, con el conteo de tests y la cobertura de línea y rama.
- [x] 4.2 `pwsh -NoProfile -File .claude/scripts/verificar-bruno.ps1 -RecargarDatos` (la colección
  entera, equivalente a `bru run . -r --env local` con los stubs y los chequeos de saldos y refresh)
  en verde, con los conteos de requests y asserts.

## Workflow follow-up

- Archivar el change en la rama (`/opsx:archive`): la delta crea `openspec/specs/planes/` y modifica
  *Forma del perfil* de `usuarios`.
- El PR destaca que el update reinicia los datos de la base local, para el front.
