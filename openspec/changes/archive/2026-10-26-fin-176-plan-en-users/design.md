# Design

## Context

El modelo de datos y el contrato vienen decididos en FIN-176 (`## Modelo de datos`, `## Contrato`) y
se aplican sin cambios. Hoy `ResolvePlanUseCase` lee `CourtesyQueryPort` → `CourtesyR2dbcAdapter`
(`SELECT ends_at FROM finance.courtesies`) y mapea una `Courtesy` vigente a `PAID`. Todos los
consumidores del plan ya preguntan `Plan.daAccesoTotal()` (FIN-175), así que agregar `COURTESY` no
toca ninguno.

`docs/database/modelo-datos.md` justificaba la tabla aparte en que «sin cortesía» y «cortesía sin
fin» no se distinguían con una sola columna de fecha. Con `plan` eso lo dice el valor (`FREE` frente
a `COURTESY` con `plan_ends_at` nulo), y la suscripción de la etapa 2 ya no trae una fuente
paralela: el pago escribe el mismo campo.

## Goals / Non-Goals

**Goals:** la regla de los cuatro casos vive en un solo método de dominio, probado sin base; la
lectura es una sola consulta por clave primaria.

**Non-Goals:** escribir el plan desde la app. El alta no nombra `plan` y la columna nace `FREE` por
su `DEFAULT`; nadie más lo escribe.

## Decisions

### `Courtesy` pasa a `StoredPlan`, con la regla adentro

`record StoredPlan(Plan plan, Instant endsAt)` con `Plan effectiveAt(Instant ahora)`: devuelve `plan`
si `endsAt` es nulo o posterior a `ahora`, y `FREE` si no. Con `plan` `FREE` el resultado es `FREE`
en las dos ramas, y la base impide `FREE` con fecha (`ck_users_plan_fin`), así que no hace falta una
rama propia para `FREE`; el test sí cubre ese caso. `ResolvePlanUseCase` queda en
`findByUserId(...).map(g -> g.effectiveAt(clock.instant())).defaultIfEmpty(FREE)`.

Se hace con `git mv` de `Courtesy`, `CourtesyQueryPort`, `CourtesyR2dbcAdapter` y `CourtesyTest`,
porque cada uno sigue cumpliendo el mismo papel con otro nombre: `StoredPlan`, `PlanQueryPort`,
`PlanR2dbcAdapter`, `StoredPlanTest`. Ningún otro módulo tiene una clase `PlanR2dbcAdapter` (los
nombres de bean no chocan).

Descartado:

- Dejar la regla en `ResolvePlanUseCase` con un `filter`: la regla de los cuatro casos quedaría
  repartida entre el caso de uso y el mapeo de `Plan`, y el test del instante exacto tendría que
  pasar por el mock del puerto.
- Leer el plan con `UserRepositoryPort`: es el puerto de escritura y perfil del usuario, y mezclar
  ahí la fuente del plan haría que `ResolvePlanUseCase` dependa de todo el repositorio por dos
  columnas. Un puerto de consulta propio sigue la forma de `CourtesyQueryPort`.
- Traer `plan` en la misma consulta del perfil de `UserUseCase`: ahorra una consulta en `/users/me`,
  pero el plan dejaría de calcularse en un solo punto, contra la decisión del epic del 25-10-2026.

### `defaultIfEmpty(FREE)` se queda

Sin fila (un id que no existe) el plan es `FREE`, como hoy sin cortesía. El usuario del token
siempre existe, pero `AffiliationUseCase` resuelve el plan de la otra persona, y el resultado seguro
de una fila ausente es negar el acceso.

### `Plan.valueOf` en el adapter

El adapter mapea el texto con `Plan.valueOf`. `ck_users_plan` garantiza que solo llegan los tres
valores; un valor fuera de esos haría fallar la petición, que es lo correcto ante una base que viola
su propia restricción.

### La siembra no agrega usuarios

`prueba@` y el resto del bloque de cortesías pasan a `COURTESY` sin fin; `cortesia-vencida@`, a
`COURTESY` con `plan_ends_at` de ayer, que sigue ejercitando el mapeo de una fecha no nula contra la
base real. `COURTESY` con fin futuro y `PAID` se prueban en `StoredPlanTest` y
`ResolvePlanUseCaseTest`: la regla es la misma para los dos valores y la consulta no distingue el
valor, así que un usuario más en `test-data.sql` no probaría nada que los tests no prueben.

### Lo que queda con `courtesies`

El update `20261025_01_cortesias.sql`, los changes archivados y el registro de despliegue son
historia y no se editan. Todo lo demás (código, specs, docs, siembra, `docs:` de Bruno) deja de
nombrar la tabla.

## Risks / Trade-offs

- [El front compara `plan === 'PAID'` y deja sin acceso a un `COURTESY`] → FIN-177 lo resuelve; el
  PR lo destaca y el contrato avisa que comparar contra `PAID` es un error.
- [Una cortesía vencida queda guardada como `COURTESY` y alguien la lee en SQL como vigente] → el
  comentario de la columna y `despliegue.md` dicen que la vigencia es `plan_ends_at`.
- [El update borra `courtesies` y un rollback pierde las fechas] → el rollback del encabezado
  recrea la tabla desde `users` antes de quitar las columnas.

## Migration Plan

Update `20261026_01_plan_en_users.sql`, en una transacción: `ADD COLUMN` de las dos columnas (quedan
después de `google_sub`, que es la última), las dos restricciones y sus comentarios; `UPDATE
finance.users ... FROM finance.courtesies` a `COURTESY` con `ends_at`; `DROP TABLE
finance.courtesies` (el trigger cae con ella). En local se aplica y después se corre
`cargar-datos-local.sql`. En Neon no se aplica mientras la app esté en pruebas. Rollback, en el
encabezado: recrear `courtesies` con `INSERT ... SELECT id, plan_ends_at FROM finance.users WHERE plan
<> 'FREE'` y quitar las columnas.
