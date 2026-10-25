# Design

## Context

`finance.users` no tiene plan ni rol, y la lista de admitidos solo guarda `entry`. El JWT ya se
valida contra la base en cada petición (`JwtConfig.conSesionAbierta`), pero solo para la versión de
sesión. El perfil lo arma `UserR2dbcAdapter` con la consulta `PERFIL_ACTIVO`, que calcula
`hasPassword`, `googleLinked` y `telegramLinked`, y `UserUseCase` lo devuelve tal cual en `get`,
`update` y `unlinkTelegram`. `UserProfileResponse` es la forma común de las tres respuestas.

FIN-170 (casos de uso del core: afiliaciones, compartir, pendientes) y FIN-171 (el bot, en
`telegram`, que llega al core por `puente/`) van a preguntar el plan. Por eso el plan necesita un
puerto que los dos puedan consumir, y no una columna más en el perfil.

## Goals / Non-Goals

**Goals:**

- Un único lugar con la regla del plan efectivo, testeable sin base.
- Que la etapa 2 sume la suscripción tocando solo ese lugar y un puerto de salida nuevo.

**Non-Goals:**

- Ningún consumidor restringe nada todavía: el plan solo se lee en el perfil.
- Historial de cortesías: una fila por usuario, que se modifica o se borra.

## Decisions

### 1. Tabla `finance.courtesies`, no columnas en `users`

```sql
CREATE TABLE finance.courtesies (
    user_id     UUID        PRIMARY KEY REFERENCES finance.users (id) ON DELETE CASCADE,
    ends_at     TIMESTAMPTZ,
    created_at  TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at  TIMESTAMPTZ NOT NULL DEFAULT now()
);
```

Con trigger `trg_courtesies_updated_at` (`finance.set_updated_at()`), porque renovar es un `UPDATE`
de `ends_at`. La clave primaria es `user_id`: una cortesía por usuario.

Descartado: una columna `courtesy_ends_at` en `users`. Para distinguir «sin cortesía» de «cortesía
sin fin» haría falta otra columna booleana o el valor `'infinity'` de Postgres, que el driver R2DBC
no convierte a `Instant` de forma fiable. Además, la etapa 2 traerá su propia tabla de suscripciones,
y las dos fuentes del plan quedan paralelas en vez de una dentro de `users` y otra fuera.

### 2. `ends_at` es un instante exclusivo, no una fecha

La cortesía está vigente mientras `ends_at` sea nulo o posterior al instante de la consulta. El dueño
escribe el instante con su zona (`'2026-12-01 00:00-05'`).

Descartado: un `DATE` inclusivo en la zona del usuario. Obliga a cortar el día con
`users.timezone` en cada consulta, y el fin de una cortesía lo decide el dueño, no es una vista por
mes del usuario: un instante no tiene ambigüedad.

### 3. La regla vive en Java con el `Clock`, no en el SQL

`CourtesyQueryPort.findByUserId` trae la fila, vencida o no. El record de dominio
`Courtesy(Instant endsAt)` decide con `activeAt(Instant)`, y `ResolvePlanUseCase` le pasa
`clock.instant()`.

Descartado: filtrar con `ends_at > now()` en la consulta. La suite no tiene base, así que la regla
del vencimiento quedaría sin test de Gradle, y la combinación de la etapa 2 (cortesía **o**
suscripción) tendría que estar en el mismo SQL.

### 4. `ResolvePlanPort` aparte, como `ResolveExchangeRatePort`

`domain/port/in/ResolvePlanPort` con `Mono<Plan> effective(UUID userId)`, implementado por
`ResolvePlanUseCase` (`@Service`), que consume `CourtesyQueryPort`
(`CourtesyR2dbcAdapter`). Sigue la regla de `AGENTS.md` para un caso de uso con lógica propia que usan
otros: `UserUseCase` lo consume, y FIN-170 y FIN-171 (por un adapter de `puente/`) lo harán igual.

En la etapa 2, `ResolvePlanUseCase` suma un `SubscriptionQueryPort` y devuelve `PAID` si cualquiera de
las dos fuentes está vigente. Ni el puerto ni sus consumidores cambian. Lo dice el javadoc del puerto.

Descartado: calcular el plan en `PERFIL_ACTIVO` como `telegramLinked`. Pondría la regla en el SQL del
perfil, y FIN-170 y FIN-171 tendrían que copiarla, como ya pasa con las reglas que `ia` copia del
core.

### 5. El perfil compone el plan en `UserUseCase`

`UserPort.get`, `update` y `unlinkTelegram` pasan a devolver `Mono<ProfileWithPlan>`, un record de
dominio nuevo `ProfileWithPlan(UserProfile profile, Plan plan)`. `UserUseCase` resuelve el plan
después de leer o guardar el perfil, con `ResolvePlanPort`. `UserProfileResponse.from` recibe el
`ProfileWithPlan` y suma `plan` como `String` con el nombre del enum.

El orden en `get` no cambia: primero `findActiveProfile` (vacío → 401), después el plan. Un usuario
inactivo no llega a consultar la cortesía.

Descartado: un componente `plan` en `UserProfile`. El adapter que arma `UserProfile` no conoce el
plan, y `update` construye un `UserProfile` nuevo a partir del parche: el campo quedaría nulo o
inventado en la mitad de los caminos.

Las tres respuestas llevan `plan` porque comparten `UserProfileResponse`, y el front reemplaza su
perfil con la respuesta del `PATCH`: sin el campo ahí, perdería el plan.

### 6. Contrato: `plan` es un texto, `FREE` o `PAID`

El valor sigue el estilo de los demás enums del API (`CASH`, `REQUESTED`). No se exponen el origen
(cortesía o suscripción) ni la fecha de fin: el usuario no puede actuar sobre ellos (cambiar de plan
desde la app está fuera de alcance del epic). Sumar un campo después no rompe a nadie.

Descartado: un objeto `{name, source, endsAt}`, por lo mismo.

### 7. Los usuarios existentes, en el script de `update/`

`20261025_01_cortesias.sql` crea la tabla y hace
`INSERT INTO finance.courtesies (user_id) SELECT id FROM finance.users WHERE deleted_at IS NULL`.
Los borrados no la reciben: no pueden entrar. Va antes de desplegar la app de FIN-31, que lee la
tabla. Mientras la app siga en pruebas no se aplica en Neon: la promoción recrea el esquema con
`schema.sql` y la demo trae la cortesía de `demo@`.

Crea una tabla y la llena, así que el encabezado dice que reinicia los datos de la base local:
`test-data.sql` y `demo-data.sql` siembran cortesías propias.

### 8. Datos de prueba

- `test-data.sql`: cortesía sin fin para todos sus usuarios actuales, para que las carpetas que
  FIN-170 y FIN-171 van a restringir sigan pasando. Dos usuarios nuevos con la clave de siempre:
  `gratis@financeapp.local`, sin cortesía (el usuario gratis que pide el issue), y
  `cortesia-vencida@financeapp.local`, con `ends_at = now() - interval '1 day'`, que ejercita en
  Bruno el mapeo de un `ends_at` no nulo.
- `demo-data.sql`: cortesía sin fin para el usuario (`demo@` o `dev@`) y para Carlos y Valentina,
  que comparten gastos con él. Andrés, que solo tiene una solicitud sin responder, queda en gratis.

## Risks / Trade-offs

- [Una consulta más en cada `GET`/`PATCH /users/me`] → es una lectura por clave primaria; el perfil
  no está en un camino caliente.
- [Un consumidor futuro que calcule el plan por su cuenta en SQL] → `AGENTS.md` dice que el plan se
  resuelve solo con `ResolvePlanPort`, y FIN-170/FIN-171 lo nombran.
- [Usuarios registrados en Neon por amigos antes del despliegue] → la promoción recrea el esquema
  y los borra de todas formas (decisión de FIN-13); quien se registre después entra en gratis y el
  dueño le da la cortesía con la sentencia de `docs/despliegue.md`.

## Migration Plan

Local: aplicar el update y correr `cargar-datos-local.sql`. Neon: la promoción recrea el esquema con
el `schema.sql` del commit y carga la demo. Revertir es revertir el commit; la tabla sobrante no
estorba a la app anterior.
