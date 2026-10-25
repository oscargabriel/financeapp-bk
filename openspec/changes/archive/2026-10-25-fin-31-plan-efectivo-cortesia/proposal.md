# Proposal

Origen: FIN-31, del epic FIN-75 (Planes de usuario). Migrada de Notion, donde era FA-104.

## Why

El epic FIN-75 separa a los usuarios en dos planes, gratis y pago, y las tareas siguientes del tema
(FIN-170, FIN-171 y las del front) necesitan saber cuál tiene cada uno. Hoy `finance.users` no
guarda plan ni rol, y el acceso total solo se puede dar a mano. Esta tarea pone el modelo de la
cortesía, el punto único que calcula el plan efectivo y lo expone en `GET /api/users/me`. No
restringe ninguna función todavía.

Decisiones del epic que aplica:

- Dos planes, gratis y pago, con esos nombres; pago da acceso total (25-10-2026).
- El acceso total se obtiene por cortesía, asignada a mano con fecha de fin opcional, o en la etapa 2
  por suscripción (25-10-2026).
- El back calcula el plan efectivo en un solo punto, donde la etapa 2 conectará el proveedor de
  pagos sin cambiar a quienes lo consultan (25-10-2026).
- El plan se consulta en cada petición y no viaja en el JWT: un cambio aplica en la petición
  siguiente (25-10-2026).
- Los usuarios que existan al desplegar quedan con cortesía sin fecha de fin; el dueño baja uno a
  gratis con SQL para probar (25-10-2026).
- Los usuarios nuevos, por correo o con Google, entran en gratis; la lista de admitidos no asigna
  plan (25-10-2026).

## What Changes

- Tabla nueva `finance.courtesies`: a lo sumo una cortesía por usuario, con fecha de fin opcional.
  Va en `schema.sql`, en un script de `update/` que da cortesía sin fin a todos los usuarios no
  borrados, y en `modelo-datos.md`. Las sentencias para darla, vencerla y quitarla a mano, en
  `docs/despliegue.md`.
- Un puerto de entrada del core resuelve el plan efectivo (`FREE` o `PAID`) de un usuario. Hoy su
  única fuente es la cortesía: vigente si no tiene fin o si el fin es posterior a ahora. Una cortesía
  vencida da `FREE` sin ningún job. Es el punto donde la etapa 2 sumará la suscripción.
- El perfil (`GET` y `PATCH /api/users/me`, `DELETE /api/users/me/telegram`) suma el campo
  `plan`, con `FREE` o `PAID`. Es un campo nuevo: un cliente que ignore las claves desconocidas no se
  rompe.
- El alta por correo y con Google no cambia: como no crea cortesía, el usuario nuevo queda en `FREE`.
- `test-data.sql` da cortesía sin fin a sus usuarios actuales y suma `gratis@financeapp.local`, sin
  cortesía, y `cortesia-vencida@financeapp.local`, con una vencida. `demo-data.sql` da cortesía
  sin fin a `demo@`/`dev@` y a Carlos y Valentina, y deja a Andrés en gratis.
- `AGENTS.md` dice que el plan solo se resuelve con ese puerto, y suma los dos usuarios nuevos de
  `test-data.sql`.

## Capabilities

### New Capabilities

- `planes`: el plan efectivo de un usuario, de dónde sale (la cortesía) y el plan con el que entra
  un usuario nuevo. FIN-170 y FIN-171 sumarán aquí qué restringe cada plan.

### Modified Capabilities

- `usuarios`: *Forma del perfil* suma el campo `plan`.

## Fuera de alcance

- Restringir funciones por plan: finanzas compartidas es FIN-170, el bot de Telegram es FIN-171.
- El front que lee el plan: FIN-172 y FIN-173.
- Del epic: la integración con el proveedor de pagos (etapa 2), que el usuario cambie de plan desde
  la app, y limitar el uso del chat web en gratis.
- Un endpoint o pantalla para administrar cortesías: se dan a mano con SQL, como la lista de
  admitidos.

## Impact

- Base: tabla nueva, script `docs/database/update/20261025_01_cortesias.sql`. Al aplicarlo en local
  se recargan los datos con `cargar-datos-local.sql`. En Neon no se aplica: la promoción recrea el
  esquema (decisión del epic FIN-13), y la demo trae su cortesía.
- API: campo nuevo `plan` en las tres respuestas que presentan el perfil. `docs/api/usuarios.md` y
  la fila de `GET /api/users/me` en `contrato-api.md`.
- Código del core: un enum y un record de dominio, un puerto de entrada con su caso de uso, un puerto
  de salida con su adapter R2DBC, y `UserPort`/`UserUseCase`/`UserProfileResponse` para componer el
  plan con el perfil.
- Bruno: `bruno/users/` comprueba el plan de un usuario recién registrado, uno con cortesía, uno
  sin cortesía y uno con la cortesía vencida; `bruno/auth-google/` el del registrado con Google.
