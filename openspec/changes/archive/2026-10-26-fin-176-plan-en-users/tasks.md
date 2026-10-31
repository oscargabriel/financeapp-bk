# Tasks

«Cortesía» sigue siendo la palabra para `COURTESY`: los `docs:` de Bruno y los comentarios que dicen
«con cortesía» o «sin cortesía» no se tocan. Lo que cambia es lo que nombra la tabla
`finance.courtesies` o dice que la cortesía da `PAID`.

## 1. Bruno espera `COURTESY`

Skills: `bruno-cli`.

Riesgo, ítem 3 (valor nuevo de `plan` que consume el front): lo cubre `perfil-con-cortesia.yml`.

- [x] 1.1 `bruno/users/perfil-con-cortesia.yml`: la aserción `res.body.plan` pasa de `PAID` a
  `COURTESY`, y el `docs:` dice «Una cortesía sin fin da `COURTESY` (FIN-176)» y que el plan sale de
  `finance.users`. `bruno/users/login-gratis.yml` (`docs:`, línea 40): `gratis@` tiene `plan` `FREE`
  en `finance.users`, en vez de «no tiene fila en `finance.courtesies`». `perfil-cortesia-vencida.yml`
  (`docs:`): ejercita el mapeo de un `plan_ends_at` no nulo, en vez de `ends_at`;
  `login-cortesia-vencida.yml` (`docs:`): «tiene `plan_ends_at` de ayer». Verifica, con el código y
  la base de `dev` todavía sin cambiar:
  `pwsh -NoProfile -File .claude/scripts/verificar-bruno.ps1 -RecargarDatos -Objetivo users` falla
  solo en `perfil-con-cortesia` por `PAID` ≠ `COURTESY`.

`bruno-personal/` no se toca: ninguna ruta, cuerpo ni autenticación cambia, solo una aserción.

## 2. Base de datos

Skills: `base-de-datos`.

Riesgo, ítem 1 (columnas nuevas y `DROP TABLE finance.courtesies`): lo cubren la comparación de
esquemas de 2.2 y las sentencias rechazadas de 2.3.

- [x] 2.1 `docs/database/schema.sql`: en `CREATE TABLE finance.users` (línea 160), después de
  `google_sub`, `plan VARCHAR(16) NOT NULL DEFAULT 'FREE'` y `plan_ends_at TIMESTAMPTZ`, y las
  restricciones `ck_users_plan CHECK (plan IN ('FREE', 'COURTESY', 'PAID'))` y
  `ck_users_plan_fin CHECK (plan_ends_at IS NULL OR plan <> 'FREE')`, con un comentario SQL de una
  línea sobre la segunda (bajar a `FREE` deja la fecha nula en la misma sentencia). `COMMENT ON
  COLUMN` de las dos, después del de `google_sub` (línea 190): `plan` es el plan guardado (FIN-176),
  se asigna a mano con SQL, el alta lo deja en `FREE` y el pago de la etapa 2 escribe el mismo campo;
  `plan_ends_at` es un instante exclusivo, nulo = sin fin, y un plan vencido no se toca: la app lo
  resuelve como `FREE`. Se borra el bloque `COURTESIES` entero (líneas 226-242: tabla, trigger y
  comentarios). Verifica: 2.2.
- [x] 2.2 `docs/database/update/20261026_01_plan_en_users.sql`, con el encabezado de
  `20261020_02_celular_unico.sql` como modelo: qué hace, «Modifica tablas: REINICIA LOS DATOS DE LA
  BASE LOCAL» con `cargar-datos-local.sql`, que en producción va ANTES de desplegar la app de
  FIN-176, que no se aplica en Neon mientras la app esté en pruebas, y la línea `Rollback:` del
  *Migration Plan* de `design.md`. Cuerpo en `BEGIN`/`COMMIT`: `ALTER TABLE finance.users ADD COLUMN`
  de las dos columnas y `ADD CONSTRAINT` de las dos restricciones, los mismos `COMMENT ON COLUMN` de
  2.1, `UPDATE finance.users u SET plan = 'COURTESY', plan_ends_at = c.ends_at FROM
  finance.courtesies c WHERE c.user_id = u.id`, y `DROP TABLE finance.courtesies`. Aplicarlo en local
  (`psql -U postgres -d financeapp -v ON_ERROR_STOP=1 -f ...`) y correr la comparación de
  *Comprobar que `schema.sql` y `update/` no han divergido* de `docs/database/modelo-datos.md`.
  Verifica: la comparación sale sin diferencias.
- [x] 2.3 Con la base local actualizada, cada una de estas falla por su restricción y no cambia
  nada: `UPDATE finance.users SET plan_ends_at = now() WHERE email = 'gratis@financeapp.local'`
  (`ck_users_plan_fin`) y `UPDATE finance.users SET plan = 'GOLD' WHERE email =
  'gratis@financeapp.local'` (`ck_users_plan`), las dos dentro de `BEGIN; ... ROLLBACK;`. Verifica: el
  error de psql nombra cada restricción. Cubre los escenarios *Gratis con fecha de fin* y *Valor de
  plan desconocido* de la spec `planes`.
- [x] 2.4 `docs/database/test-data.sql`, bloque *Cortesias (FIN-31)* (líneas 883-906): el `INSERT
  INTO finance.courtesies (user_id) SELECT ...` pasa a `UPDATE finance.users SET plan = 'COURTESY'
  WHERE deleted_at IS NULL AND email IN (...)` con la misma lista, y el de `cortesia_vencida` a
  `UPDATE finance.users SET plan = 'COURTESY', plan_ends_at = now() - INTERVAL '1 day' WHERE id =
  :'cortesia_vencida'::uuid`. El comentario del bloque y el de la línea 153-155 dicen `plan` donde
  dicen fila o `ends_at`; el título queda *Planes (FIN-31, FIN-176)*.
  `docs/database/demo-data.sql` (línea 640-643): `UPDATE finance.users SET plan = 'COURTESY' WHERE id
  IN (:'uid'::uuid, :'carlos'::uuid, :'valentina'::uuid)`; el encabezado (líneas 25-26) dice plan
  `COURTESY` en vez de «cortesía sin fin, es decir plan PAID». Verifica:
  `psql -U postgres -d financeapp -v ON_ERROR_STOP=1 -f docs/database/cargar-datos-local.sql` sin
  errores, y `SELECT plan, count(*) FROM finance.users GROUP BY plan` da `COURTESY` y `FREE`, sin
  `PAID`.

## 3. El plan sale de `finance.users`

Skills: `java-architect` (el record de dominio cambia de forma y el puerto de salida cambia de
contrato).

- [x] 3.1 `PlanTest`: `cortesiaDaAccesoTotal` (`COURTESY` → `true`), y verlo fallar por no compilar.
  `core/domain/model/Plan.java`: `COURTESY(true)` entre `FREE` y `PAID`; el javadoc dice los tres
  valores (FIN-31, FIN-176). Verifica: `gradlew test --tests "*PlanTest"`.
- [x] 3.2 `git mv` de `core/domain/model/Courtesy.java` → `StoredPlan.java` y de
  `src/test/.../core/domain/model/CourtesyTest.java` → `StoredPlanTest.java`. Primero el test, que no
  compila: `record StoredPlan(Plan plan, Instant endsAt)`, `Plan effectiveAt(Instant ahora)`. Un test
  por rama de la regla: `gratisEsGratis` (`FREE`, nulo), `cortesiaSinFinEsCortesia` (`COURTESY`,
  nulo), `cortesiaConFinFuturoEsCortesia`, `pagoConFinFuturoEsPago`, `cortesiaVencidaEsGratis`,
  `pagoVencidoEsGratisYNoVuelveALaCortesia` y `conFinIgualAAhoraEsGratisPorqueElInstanteEsExclusivo`.
  Después el record: devuelve `plan` si `endsAt` es nulo o posterior a `ahora`, `FREE` si no; el
  javadoc dice que es el plan guardado del usuario (FIN-176) con su fin exclusivo. Verifica:
  `gradlew test --tests "*StoredPlanTest"`.
- [x] 3.3 `git mv` de `core/domain/port/out/CourtesyQueryPort.java` → `PlanQueryPort.java`:
  `Mono<StoredPlan> findByUserId(UUID userId)`, javadoc «el plan guardado del usuario, vencido o no;
  vacío si el usuario no existe. La vigencia la decide el dominio». `git mv` de
  `core/infrastructure/adapter/out/persistence/CourtesyR2dbcAdapter.java` → `PlanR2dbcAdapter.java`:
  `SELECT plan, plan_ends_at FROM finance.users WHERE id = :userId`, mapeado con
  `Plan.valueOf(row.get("plan", String.class))` y `plan_ends_at` como `OffsetDateTime` → `Instant`
  (nulo se queda nulo). Verifica: compila; la consulta la prueba `bruno/users/` en 3.5.
- [x] 3.4 `ResolvePlanUseCaseTest`: el mock pasa a `PlanQueryPort planes` y los casos a
  `StoredPlan`: `sinFilaEsGratis` (vacío → `FREE`), `gratisEsGratis`, `cortesiaSinFinEsCortesia`,
  `cortesiaConFinFuturoEsCortesia`, `pagoConFinFuturoEsPago`, `cortesiaVencidaEsGratis`,
  `conFinEnElInstanteDelRelojEsGratis` y `noCacheaElPlanYConsultaElPuertoEnCadaLlamada` (`COURTESY`
  y después `FREE`). Verlo fallar. `ResolvePlanUseCase`: campo `private final PlanQueryPort planes`,
  `Mono.defer(() -> planes.findByUserId(userId)).map(guardado ->
  guardado.effectiveAt(clock.instant())).defaultIfEmpty(Plan.FREE)`. `ResolvePlanPort` (javadoc): la
  fuente es el plan guardado en el usuario; el TODO de la etapa 2 dice que el pago escribe `PAID` en
  ese mismo campo, sin cambiar este puerto ni sus consumidores. `UserProfileResponse` (javadoc, línea
  10): `plan` es `FREE`, `COURTESY` o `PAID` (FIN-31, FIN-176). Verifica:
  `gradlew test --tests "*ResolvePlanUseCaseTest" --tests "*PlanTest" --tests "*StoredPlanTest"`, y
  `grep -rn "Courtesy\|courtesies" src` sin resultados.
- [x] 3.5 Con la base de 2.4: `verificar-bruno.ps1 -RecargarDatos -Objetivo users` en verde
  (`perfil-con-cortesia` → `COURTESY`, `perfil-cortesia-vencida` → `FREE`, `perfil-gratis` → `FREE`,
  `ver-perfil` recién registrado → `FREE`). Verifica: los conteos del script.

## 4. Documentación y contrato

Sin skills: solo texto.

- [x] 4.1 `docs/api/usuarios.md` (línea 36): `plan` (FIN-31, FIN-176) es `FREE`, `COURTESY` o
  `PAID`; `COURTESY` y `PAID` dan acceso total, `COURTESY` es el asignado a mano y `PAID` el de pago
  (hoy no lo tiene nadie); un plan con fecha de fin vencida sale `FREE`; la fecha de fin no se
  expone. Aviso: comparar contra `PAID` para decidir el acceso es un error; el acceso total es
  cualquier valor distinto de `FREE`. `docs/api/telegram.md` (líneas 55-56): «plan `PAID`» pasa a
  «acceso total, `COURTESY` o `PAID`»; línea 139 igual si nombra `PAID`. `docs/api/contrato-api.md`:
  la fila de `GET /api/users/me` (línea 22) sigue valiendo; se revisa que ninguna otra fila nombre
  `PAID` como plan. Verifica: `grep -n "PAID" docs/api/usuarios.md docs/api/telegram.md` solo
  devuelve el texto nuevo.
- [x] 4.2 `docs/database/modelo-datos.md`: en el diagrama, fuera la relación `users ||--o|
  courtesies` (línea 35) y la entidad `courtesies` (líneas 210-215), y `users` gana `varchar plan` y
  `timestamptz plan_ends_at` si la entidad lista sus columnas. La sección *Cortesías* (línea 572)
  pasa a *Plan del usuario*: `plan` y `plan_ends_at` en `users` (FIN-176), por qué columnas y no una
  tabla (el valor distingue «sin cortesía» de «cortesía sin fin», y el pago escribe el mismo campo:
  no hay dos fuentes), por qué no una tabla catálogo (un plan no tiene atributos ni lo referencia
  otra tabla), `plan_ends_at` exclusivo, y las consecuencias de la spec `planes` (todo usuario nace
  `FREE`, una cortesía vencida se queda `COURTESY` y ningún proceso la toca, `PAID` pisa la cortesía
  y al vencer queda `FREE`, sin historial). El párrafo de `ResolvePlanPort` se conserva y nombra el
  change `fin-176-plan-en-users`. Verifica: `grep -n "courtesies" docs/database/modelo-datos.md` sin
  resultados.
- [x] 4.3 `docs/despliegue.md`, sección *Cortesías* (línea 265): el acceso total se asigna con un
  `UPDATE` de `finance.users`. Las sentencias: cortesía sin fin (`SET plan = 'COURTESY', plan_ends_at
  = NULL`), con fin (`plan_ends_at = '2026-12-01 00:00-05'`), vencerla ya (`SET plan_ends_at =
  now()`, el plan se queda `COURTESY` y sale `FREE`), quitarla (`SET plan = 'FREE', plan_ends_at =
  NULL`, las dos en la misma sentencia por `ck_users_plan_fin`) y verlas (`SELECT email, plan,
  plan_ends_at FROM finance.users WHERE plan <> 'FREE' ORDER BY email`), todas con `WHERE lower(email)
  = 'ana@correo.com' AND deleted_at IS NULL`. El registro de updates aplicados (línea 233) no se
  toca. Si algún enlace del repo apunta a `#cortesías`, se ajusta al nombre nuevo de la sección.
  Verifica: `grep -n "courtesies" docs/despliegue.md` solo devuelve el registro histórico, si lo
  nombra.
- [x] 4.4 `AGENTS.md` (líneas 140-141): `(FREE, COURTESY o PAID)` y «lee el plan guardado en
  `finance.users` con su fecha de fin; el pago de la etapa 2 escribirá ese mismo campo» en vez de
  «ahí se suma cada fuente de acceso total (hoy la cortesía de `finance.courtesies`; la suscripción
  en la etapa 2)». `openspec/specs/planes/spec.md`, `## Purpose` (líneas 3-5): el plan de cada
  usuario, `FREE`, `COURTESY` o `PAID`, guardado en el usuario con una fecha de fin opcional.
  Verifica: `grep -rn "courtesies" AGENTS.md openspec/specs docs/api` sin resultados.

## 5. Verificación

- [x] 5.1 `gradlew build` en verde, con el conteo de tests y la cobertura.
- [x] 5.2 `verificar-bruno.ps1 -RecargarDatos` en verde, con los conteos. Cubre que un usuario
  `COURTESY` pasa las rutas de acceso total (`bruno/affiliations/`, `shares/`, `affiliate-balances/`,
  `pending-batch/`, `pending-approve-batch/`), que sus afiliados salen con `fullAccess` `true`, que
  el bot le responde (`bruno/telegram/`), que la cortesía vencida rechaza (`bruno/shared-plan/`) y que
  un alta por correo o con Google nace `FREE` (`bruno/users/ver-perfil.yml`,
  `bruno/auth-google/registro-perfil.yml`).
