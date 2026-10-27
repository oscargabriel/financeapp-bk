# Proposal

Origen: FIN-176, del epic FIN-75 (Planes de usuario).

## Why

Hoy el plan efectivo sale de una fuente aparte, `finance.courtesies`, y solo tiene dos valores:
`PAID` si hay una cortesía vigente y `FREE` si no. El plan es un dato del usuario, y la decisión del
epic del 26-10-2026 lo reemplaza por un campo de `finance.users` con tres valores, donde `COURTESY`
dice que el acceso total se asignó a mano y `PAID` queda para el pago de la etapa 2.

Decisiones del epic que aplica:

- «El plan es un dato del usuario con tres valores, `FREE`, `COURTESY` y `PAID`. `COURTESY` y `PAID`
  dan acceso total; un plan con fecha de fin vencida cuenta como `FREE`. El pago reemplaza a la
  cortesía» (26-10-2026), que reemplaza la de «Dos planes, gratis y pago» del 25-10-2026.
- «El back calcula el plan efectivo en un solo punto» (25-10-2026): sigue siendo `ResolvePlanPort`.
- «El plan se consulta en cada petición, no viaja en el JWT» (25-10-2026).
- «Los usuarios nuevos, por correo o con Google, entran en gratis. La lista de admitidos no asigna
  plan» (25-10-2026): el alta no escribe `plan` y la columna nace `FREE`.
- «Bajar a gratis no borra ni cambia nada» (25-10-2026): las specs de lo compartido pasan de «con
  cortesía» a «con acceso total», sin cambiar la regla.

## What Changes

- `finance.users` gana `plan` (`VARCHAR(16) NOT NULL DEFAULT 'FREE'`) y `plan_ends_at`
  (`TIMESTAMPTZ`, nulo = sin fin), con `ck_users_plan` y `ck_users_plan_fin`, en `schema.sql` y en el
  update `docs/database/update/20261026_01_plan_en_users.sql`. El update pasa cada cortesía a
  `plan = 'COURTESY'` con su `ends_at`. **BREAKING** para la base: se borra `finance.courtesies`
  con su trigger.
- `Plan` gana `COURTESY`, que da acceso total. `ResolvePlanPort` lee el plan guardado y su fecha de
  fin de `finance.users`: `FREE` si el guardado es `FREE` o venció, el guardado si no tiene fin o el
  fin es posterior al instante de la consulta.
- `GET`/`PATCH /api/users/me` y `DELETE /api/users/me/telegram` devuelven `COURTESY` donde hoy
  devuelven `PAID`. **BREAKING** para el front, que compara contra `PAID`: lo consume FIN-177.
- La siembra (`test-data.sql`, `demo-data.sql`) da la cortesía con `UPDATE finance.users`.
- Documentación al modelo nuevo: `modelo-datos.md`, `despliegue.md` (las sentencias para dar,
  vencer y quitar el plan), `AGENTS.md`, `docs/api/usuarios.md`, `docs/api/telegram.md` y los
  `docs:` de `bruno/users/`, `bruno/shared-plan/` y `bruno/telegram/` que nombran la cortesía.

## Capabilities

### New Capabilities

Ninguna.

### Modified Capabilities

- `planes`: el plan efectivo tiene tres valores y sale del plan guardado del usuario; un plan
  vencido da `FREE` sin cambiar lo guardado; un usuario tiene un solo plan y el pago pisa la
  cortesía; `COURTESY` pasa las rutas de acceso total.
- `usuarios`: `plan` del perfil es `FREE`, `COURTESY` o `PAID`, y no trae la fecha de fin.
- `afiliaciones`: `person.fullAccess` es `true` con `COURTESY` o `PAID`.
- `compartidos`: se comparte con personas en `COURTESY` o `PAID`.
- `telegram`: vincular el chat exige `COURTESY` o `PAID`.

## Fuera de alcance

- Exponer `planEndsAt` o un campo con la fuente del acceso en el API (epic, *Fuera de alcance*,
  26-10-2026).
- Integración con el proveedor de pagos, y que el usuario cambie de plan desde la app (epic, 25-10-2026).
- Un historial de planes, o un job que baje a `FREE` lo vencido: un plan vencido se queda guardado.
- Aplicar el update en Neon: mientras la app esté en pruebas, la promoción recrea el esquema con
  `schema.sql`.
- El front (FIN-177).

## Impact

- Código: `core/domain/model/Plan`, `Courtesy` (pasa a `StoredPlan`), `CourtesyQueryPort` (pasa a
  `PlanQueryPort`), `CourtesyR2dbcAdapter` (pasa a `PlanR2dbcAdapter`), `ResolvePlanUseCase`, y los
  javadoc de `ResolvePlanPort` y `UserProfileResponse`. Ningún consumidor del puerto cambia: las
  seis comparaciones ya pasan por `Plan.daAccesoTotal()` (FIN-175).
- Base: `schema.sql`, el update nuevo, `test-data.sql`, `demo-data.sql`. El update reinicia los
  datos locales.
- API: un valor nuevo de `plan`, sin campos nuevos ni errores nuevos.
- Bruno: `bruno/users/perfil-con-cortesia.yml` espera `COURTESY`.
