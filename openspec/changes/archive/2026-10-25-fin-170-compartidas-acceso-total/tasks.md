# Tasks

Rutas de código relativas a `src/main/java/com/oscargabriel/financeapp/core/` (y `src/test/java/...`
para los tests) salvo que se diga otra cosa. Usuarios sembrados con la contraseña de siempre
(`claveDePrueba123`, el hash de `gratis@` en `test-data.sql`).

## 1. Usuarios sembrados con cortesía para las carpetas que comparten

Skills: `bruno-cli`. Va primero y con el código de hoy: deja la colección en verde antes de que el
plan empiece a rechazar (design.md, decisión 8).

- [x] 1.1 `docs/database/test-data.sql`: sembrar con cortesía sin fin y con las categorías por
  defecto (el `INSERT … SELECT … FROM finance.default_categories` que ya usa `saldo@`) los usuarios
  de las cinco carpetas, con el nombre y el apellido que hoy manda cada registro, `COP` y
  `America/Bogota`: `afiliados-a@`, `afiliados-b@`, `afiliados-c@` (Ana Afiliada, Beto Afiliado,
  Carla Ajena), `compartidos-a@`, `-b@`, `-c@` (Ana Paga, Beto Debe, Carla Debe), `saldos-a@`,
  `-b@`, `-c@` (Ana, Beto y Caro Saldo), `lote-a@`, `-b@`, `-c@` (Ana, Beto y Carla Lote) y
  `aprobar-a@`, `-b@` (Ana y Beto Aprobar), todos `@financeapp.local`. Agregarlos a la lista del
  `DELETE` inicial y a la del `INSERT INTO finance.courtesies`, y actualizar el comentario de las
  cortesías (que hoy dice que los usuarios de `bruno/` entran en gratis). Verificar:
  `psql -U postgres -d financeapp -v ON_ERROR_STOP=1 -f docs/database/test-data.sql` sin error,
  dos veces seguidas, y `check-saldos.sql` sin filas.
- [x] 1.2 Migrar `bruno/affiliations/`, `bruno/shares/`, `bruno/affiliate-balances/`,
  `bruno/pending-batch/` y `bruno/pending-approve-batch/`: borrar `alta-*.yml` (en `affiliations/`)
  y `registro-*.yml` (en las demás), mover el script `before-request` del `alta-a`/`registro-a` al
  `login-a.yml` de la carpeta con los correos fijos de 1.1 en vez de los de `Date.now()` (los
  correos sin cuenta, como `emailAfiliadoNadie`/`emailCompNadie`, y las descripciones siguen con
  `ts`), cambiar la contraseña de los `login-*.yml` a `claveDePrueba123` y reajustar los `seq`.
  Verificar con el código de hoy: `pwsh -NoProfile -File .claude/scripts/verificar-bruno.ps1
  -RecargarDatos -Objetivo <carpeta>` en verde para cada una de las cinco.
- [x] 1.3 `AGENTS.md`, sección *Base de datos*: sumar los usuarios de 1.1 y los de 2.1 a la fila
  «Back» de la tabla de usuarios, y decir que esas cinco carpetas y `shared-plan/` **solo pasan con
  `test-data.sql` recién cargado**, como `bruno/pending/`. Verificar releyendo el párrafo.

## 2. El rechazo por plan

Skills: `java-exceptions`, `java-architect`.

- [x] 2.1 `test-data.sql`, escenario de `shared-plan/` (design.md, decisión 8): `pausa@financeapp.local`
  sin cortesía y `pausa-par@financeapp.local` con cortesía, con categorías por defecto y una cuenta
  de débito en `COP` cada uno; una afiliación `ACCEPTED` entre los dos con id fijo; un gasto
  `CONFIRMED` de `pausa-par@` con una parte `PENDING` (`finance.expense_shares`) para `pausa@` y el
  pendiente compartido de `pausa@` (sin cuenta, con `shared_by_user_id` y `share_id`, grupo propio);
  y dos pendientes propios de `pausa@` con cuenta. Ids fijos para la afiliación y los tres
  pendientes, para que los requests los usen. Verificar: la carga de 1.1 sin error y
  `check-saldos.sql` sin filas.
- [x] 2.2 `ErrorCodes`: agregar `FULL_ACCESS_REQUIRED`. Crear
  `application/usecase/AccesoTotal.java`, clase de paquete (design.md, decisión 4), con
  `static Mono<Void> exigir(ResolvePlanPort planes, UUID userId)` (vacío en `PAID`, error en `FREE`)
  y `static BadRequestException rechazo(String field)` (403, `FULL_ACCESS_REQUIRED`, descripción
  «Requiere acceso total»). Test nuevo `AccesoTotalTest`: `PAID` completa vacío, `FREE` falla con
  403, el code y el field `plan`, y `rechazo("ids[1]")` lleva ese field. `WebExceptionHandler` no
  cambia: `BadRequestException` ya sale con su estado.
- [x] 2.3 `docs/api/generalidades.md`, tabla de *Errores*: fila `403 FULL_ACCESS_REQUIRED` («el plan
  del usuario no incluye la función: `field` `plan`, o `ids[i]` en el rechazo en lote; dentro del
  400 del alta, sobre `[i].shares[j].affiliationId`, cuando la persona de esa parte no tiene acceso
  total»). `AGENTS.md`, párrafo de `ResolvePlanPort`: hoy lo consumen el perfil, las afiliaciones,
  el alta con partes y los pendientes compartidos, y el 403 sale de `AccesoTotal`. Verificar
  releyendo.

## 3. Afiliaciones con acceso total, y `fullAccess`

Skills: `java-architect`, `bruno-cli`. Riesgo del issue: ítem 2 (permisos) lo cubren
`AffiliationUseCaseTest` y `shared-plan/`; ítem 3 (el campo nuevo) `AffiliationControllerTest` y
`affiliations/`.

- [x] 3.1 Bruno primero, fallando. Carpeta nueva `bruno/shared-plan/` (`folder.yml` con
  `auth: inherit` como las demás) con `login-pausa.yml`, `login-pausa-par.yml` y `login-vencida.yml`
  (`cortesia-vencida@`). Con `pausa@`: `afiliaciones-gratis.yml` (`GET /api/affiliations` → 403
  `FULL_ACCESS_REQUIRED`/`plan`), `enviar-gratis.yml` (`POST
  /api/affiliations` con correo válido → 403/`plan`), `enviar-gratis-correo-invalido.yml` (→ 400
  `VALIDATION_ERROR`/`email`), `aceptar-id-mal-formado-gratis.yml` (`POST /api/affiliations/abc/accept`
  → 400 `VALIDATION_ERROR`/`id`), `desvincular-gratis.yml` (la afiliación sembrada → 403/`plan`),
  `cancelar-ajena-gratis.yml` (id de una relación de otros → 403/`plan`), `saldos-gratis.yml` y
  `detalle-gratis.yml` (→ 403/`plan`); con `cortesia-vencida@`, `afiliaciones-vencida.yml` (→ 403/`plan`); con `pausa-par@`, `afiliaciones-de-pausa-par.yml` (la
  afiliación sigue `ACCEPTED` y trae `person.fullAccess` `false`). En `affiliations/`: asserts de
  `fullAccess` `true` en `listar-aceptada.yml` y `aceptar.yml`, y `null` en `enviar.yml`,
  `listar-enviadas.yml` y `listar-recibida.yml`.
- [x] 3.2 `domain/model/AffiliationView.java`: componente `UUID personId` (la otra persona en una
  `ACCEPTED`, `null` en las demás; no se serializa) y `sent(...)` con `null`. Record nuevo
  `domain/model/AffiliationWithAccess.java` (`AffiliationView affiliation, Boolean fullAccess`).
  `infrastructure/adapter/out/persistence/AffiliationR2dbcAdapter.java`: en `VISTA`,
  `CASE WHEN a.status = 'ACCEPTED' THEN o.id END AS person_id`, y leerlo en `toView`. Lo verifica
  Bruno (3.1).
- [x] 3.3 `domain/port/in/AffiliationPort.java`: `list` → `Flux<AffiliationWithAccess>`, `send` y
  `accept` → `Mono<AffiliationWithAccess>`. `application/usecase/AffiliationUseCase.java`: recibe
  `ResolvePlanPort planes`; las ocho operaciones empiezan con `AccesoTotal.exigir(planes, userId)`
  antes de leer nada; un método privado `conAcceso(AffiliationView)` resuelve con `concatMap` el plan
  de `personId` no nulo (`PAID` → `true`) y deja `null` en el resto. Tests en
  `AffiliationUseCaseTest`: cada una de las ocho en `FREE` da 403 y no llama a
  `AffiliationRepositoryPort` ni a `AffiliateBalanceQueryPort` (`verifyNoInteractions`); `list` con
  una aceptada con persona `PAID`, otra `FREE` y una `REQUESTED` da `true`, `false` y `null` sin
  pedir el plan de la `REQUESTED`; `accept` trae el `fullAccess` de quien envió; `send` trae `null`.
  Los tests que ya existen mockean el plan en `PAID`.
- [x] 3.4 `infrastructure/adapter/in/web/dto/AffiliationResponse.java`: `Person` suma
  `Boolean fullAccess`, y `from` recibe `AffiliationWithAccess`. `AffiliationController`: `list`,
  `send` y `accept` mapean el record nuevo. `AffiliationControllerTest`: `fullAccess` sale `true`,
  `false` y `null` (presente como `null`, no ausente).
- [x] 3.5 `docs/api/afiliaciones.md`: el 403 en la tabla de errores y en la introducción (las ocho
  rutas exigen acceso total, y el 403 va antes del 404 y del 409), `fullAccess` en el ejemplo de
  `GET /api/affiliations` y en la tabla de `person`; `docs/api/contrato-api.md`: las ocho filas de
  `/api/affiliations` dicen «con acceso total». Verificar: `verificar-bruno.ps1 -RecargarDatos
  -Objetivo shared-plan` y `-Objetivo affiliations` en verde.

## 4. Compartir en el alta exige acceso total de las dos personas

Skills: `java-exceptions`, `bruno-cli`. Riesgo ítem 2: `CreateTransactionsUseCaseTest` y
`shared-plan/`.

- [x] 4.1 Bruno primero, fallando, en `shared-plan/`: `compartir-gratis.yml` (`pausa@` registra un
  gasto con una parte para la afiliación sembrada → 403/`plan`), `lote-mixto-gratis.yml` (dos
  gastos, solo el segundo con `shares` → 403/`plan`), `gasto-sin-partes-gratis.yml` (→ 201),
  `compartir-con-gratis.yml` (`pausa-par@` comparte con `pausa@` → 400, un error
  `FULL_ACCESS_REQUIRED` en `[0].shares[0].affiliationId`), `transferir-a-gratis.yml` (transferencia
  compartida → 400, mismo error) y `compartir-con-gratis-y-cuenta-ajena.yml` (elemento 0 con parte
  para `pausa@`, elemento 1 con la cuenta de `pausa@` → 400 con los dos errores, comparando por
  contenido). El escenario de una afiliación inexistente ya lo cubre `shares/afiliacion-inexistente.yml`.
- [x] 4.2 `application/usecase/CreateTransactionsUseCase.java`, `create`: recibe
  `ResolvePlanPort planes`; si algún elemento trae `shares`, `AccesoTotal.exigir` de quien registra
  antes de leer cuentas y categorías; con las afiliadas ya leídas, un método privado
  `sinAccesoTotal(lote, afiliadas)` resuelve una vez por persona distinta de las partes y devuelve
  el `Set<UUID>` de las que están en `FREE`. Sin partes, ninguna consulta de plan.
  `TransactionBatchValidator`: el constructor recibe ese conjunto, y `destinatarios` agrega
  `ErrorDetail.of(FULL_ACCESS_REQUIRED, …, "[i].shares[j].affiliationId")` para una persona del
  conjunto. Tests en `CreateTransactionsUseCaseTest`: gratis con partes → 403 sin llamar a
  `TransactionRepositoryPort.saveAll`; lote mixto → 403; gratis sin partes → entra y no pide el
  plan; pago con una persona `FREE` en la segunda parte → 400 con el error en
  `[0].shares[1].affiliationId`; ese error junto con uno de cuenta ajena; dos partes de la misma
  persona en dos elementos piden su plan una sola vez. Los tests que ya existen mockean `PAID`.
- [x] 4.3 `docs/api/compartidos.md` (*Movimientos compartidos*): compartir exige acceso total de
  quien registra y de cada persona, con los dos errores; `docs/api/transacciones.md`: las dos filas
  nuevas en la tabla de errores de `POST /api/transactions`. Verificar:
  `verificar-bruno.ps1 -RecargarDatos -Objetivo shared-plan` y `-Objetivo shares` en verde.

## 5. Pendientes compartidos de un usuario gratis

Skills: `java-exceptions`, `bruno-cli`. Riesgo ítem 2: `TransactionUseCaseTest` y `shared-plan/`.

- [x] 5.1 Bruno primero, fallando, en `shared-plan/`, con `pausa@` y en este orden:
  `pendientes-gratis.yml` (`GET /api/transactions/pending` → los dos propios, sin el compartido),
  `pendientes-de-pausa-par.yml` (`?sharedBy=pausa-par@financeapp.local` → `[]`),
  `aprobar-compartido-gratis.yml` (con cuenta → 403/`plan`), `rechazar-compartido-gratis.yml`
  (→ 403/`plan`), `rechazar-inexistente-gratis.yml` (→ 404 `NOT_FOUND`/`id`),
  `confirmar-grupo-compartido-gratis.yml` y `descartar-grupo-compartido-gratis.yml` (→ 403/`plan`),
  `rechazar-lote-gratis.yml` (`[propio 1, compartido]` → 403, `FULL_ACCESS_REQUIRED` en `ids[1]`),
  `rechazar-lote-ajeno-gratis.yml` (`[id ajeno, compartido]` → 404 en `ids[0]`),
  `aprobar-lote-gratis.yml` (`[propio 1, compartido]` → 200, el propio en `approved` y el compartido
  en `failed` con `FULL_ACCESS_REQUIRED`/`plan`), `aprobar-propio-gratis.yml` (propio 2 → 200
  `CONFIRMED`); y con `pausa-par@`, `saldos-de-pausa-par.yml` (`GET /api/affiliations/balances`: la
  parte pendiente con `pausa@` sigue como se sembró).
- [x] 5.2 `application/usecase/TransactionUseCase.java`: recibe `ResolvePlanPort planes`.
  `pending`: resuelve el plan y en `FREE` filtra `!pendingShared()`. `approve` y `reject`: después de
  `pendienteDelUsuario`, si `pendingShared()`, `AccesoTotal.exigir`. `rejectBatch`: después del 404
  y del 409, si hay compartidos y el plan es `FREE`, 403 con `AccesoTotal.rechazo("ids[i]")` por
  cada uno, sin borrar. `approveBatch`: si hay compartidos y el plan es `FREE`, los compartidos van a
  `fallidos` con el rechazo sobre `plan` y no entran en `AprobacionDePendientes.enOrden`.
  `approveGroup` y `rejectGroup`: después de `pendientesDelGrupo`, si alguno es compartido,
  `AccesoTotal.exigir`. Sin compartidos, ninguna consulta de plan. Tests en `TransactionUseCaseTest`:
  cada camino en `FREE` (y que no escribe: sin `confirm`, `confirmWith`, `payShare`, `deletePending`,
  `deleteAllPending`, `confirmPendingIn`, `confirmAll` ni `deletePendingIn`), el mismo camino en
  `PAID` sigue como hoy, un id ajeno sigue 404 sin pedir el plan, y un pendiente propio en `FREE` se
  aprueba sin pedir el plan. Los tests que ya existen mockean `PAID`.
- [x] 5.3 `docs/api/transacciones.md`, sección de pendientes: en gratis la lista deja fuera los
  compartidos, y el 403 en aprobar, rechazar, el grupo y los dos lotes (con su orden respecto del
  404 y el 409); `docs/api/compartidos.md`: un párrafo sobre la pausa de lo compartido en gratis;
  `contrato-api.md`: las filas de `/api/transactions/pending*` nombran el filtro. Verificar:
  `verificar-bruno.ps1 -RecargarDatos -Objetivo shared-plan` y `-Objetivo pending-batch` en verde.

## 6. Verificación

- [x] 6.1 `.\gradlew.bat build` en verde, con el conteo de tests y la cobertura de línea y rama.
- [x] 6.2 `pwsh -NoProfile -File .claude/scripts/verificar-bruno.ps1 -RecargarDatos` con la
  colección entera en verde, con los conteos de requests y asserts, sin omitidos y sin cuentas
  descuadradas.
- [x] 6.3 Ida y vuelta con psql (spec `planes`, *Bajar a gratis no cambia lo compartido*), con la
  app de la rama arriba: guardar `GET /api/affiliations` de `pausa-par@` y la fila del compartido de
  `pausa@`; `INSERT INTO finance.courtesies (user_id)` para `pausa@`; con su token,
  `GET /api/affiliations` trae la afiliación `ACCEPTED` y `GET /api/transactions/pending` vuelve a
  traer el compartido con el mismo id, monto y grupo; borrar la cortesía y recargar `test-data.sql`.
  Anotar las respuestas en el reporte.
- [x] 6.4 `bruno-personal/`: ningún endpoint cambia ruta, cuerpo ni autenticación, así que no se
  replica nada; los requests nuevos de `shared-plan/` prueban rechazos con usuarios sembrados que no
  existen en Neon. Confirmarlo en el reporte.

## Workflow follow-up

- Archivar el change en la rama y entregar (pasos 7 y 8 de `tareas-jira`).
