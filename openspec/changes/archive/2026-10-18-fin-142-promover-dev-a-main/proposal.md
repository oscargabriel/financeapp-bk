## Why

FIN-142, del epic FIN-13 (*Despliegue y operación*). Encargo suelto del usuario del 18-10-2026:
«Vamos a crear un despliegue en main». FIN-141, la promoción del front, espera a esta: llama a
`POST /api/transactions/pending/approve` (FIN-139) y lee `originalAmount` de
`GET /api/reports/transactions` (FIN-98), que hoy solo existen en `dev`.

`origin/dev` (`d4f93fa`, PR #128) lleva 12 commits sobre `origin/main` (`0351994`, PR #122,
desplegado el 18-10-2026 en FIN-134): el registro de FIN-134 (#123), la aprobación en lote
(FIN-139, #124), la memoria de la aclaración del asistente (FIN-136, #125), el recibo por producto
(FIN-137, #126), el monto original en el reporte (FIN-98, #127) y el contrato del asistente
(FIN-64, #128).

Como en FIN-134, el merge a `main` y los cambios en Neon los hace el usuario. La sesión prepara y
ensaya los scripts, abre el PR, verifica lo que se puede verificar sin credenciales de producción y
deja el registro escrito.

Decisiones del epic FIN-13 que aplica:

- **Neon se recrea, no recibe los `update/`** mientras la app siga en pruebas (17-10-2026). El
  usuario lo confirmó para esta promoción el 18-10-2026, aunque el tramo trae un solo update que
  crea una tabla: se prefirió la regla del epic a conservar lo creado en producción desde el
  17-10-2026.
- **La promoción lleva todo `dev`**, incluidas las tareas que siguen en `Por revisar` (17-10-2026):
  FIN-139, FIN-136, FIN-137, FIN-98 y FIN-64 lo están.

## What Changes

### 1. Verificación sobre el commit que se promueve

`gradlew build` y `verificar-bruno.ps1 -RecargarDatos` en verde sobre `origin/dev` (`d4f93fa`), que
es exactamente lo que va a `main`.

### 2. Neon recreado antes del merge (usuario)

Todo antes del merge, demo incluida (ver `design.md`): snapshot, `DROP SCHEMA finance CASCADE`,
`schema.sql` y `seed.sql` de `d4f93fa`, la tasa USD→COP de ExchangeRate-API, `demo-data.sql`, la
comprobación de datos de prueba y `check-saldos.sql`. Después, la comparación de esquemas con
`$hasta = '20261018_01'`: `sin diferencias`.

Los scripts se ensayan antes contra una base local desechable, con psql y en su versión para el
editor SQL de Neon (la demo pasada a SQL plano), que es la que el usuario usó en FIN-134.

### 3. Merge y despliegue

La sesión abre el PR `dev` → `main` con las tareas que entran y la confirmación de que Neon tiene el
esquema nuevo. **No lo mergea**: es del usuario. Después, Cloud Build en verde y la revisión activa
de `financeapp-bk-git` con la etiqueta `commit-sha` del merge.

El servicio no cambia de configuración: la única propiedad nueva de `application.yaml`,
`ASISTENTE_CONVERSACION_VENCE`, tiene default (`10m`), y no hay secretos nuevos.

### 4. Pruebas contra producción (usuario, con los comandos que da la sesión)

Los comandos toman la Basic de Secret Manager en la terminal del usuario, sin imprimirla.

- `GET /api/status` con la Basic: 200 y `UP`.
- Login con `demo@`, `GET /api/reports/home`: 200, y `GET /api/reports/transactions` con
  `originalAmount` y `originalCurrencyCode` en cada movimiento.

### 5. Repositorio

Va a `dev` **al final**, en un PR con este change archivado. Llega a `main` en la siguiente
promoción.

- `docs/despliegue.md`: «Estado al» con el PR, el commit, el build y la revisión; el registro
  reiniciado con la recreación (commit de `schema.sql` y `seed.sql`, la tasa, la demo, el snapshot o
  su ausencia y la comparación), y `$hasta = '20261018_01'` en el script de comparación.

## Capabilities

### New Capabilities

Ninguna.

### Modified Capabilities

Ninguna. Es despliegue, base de producción y documentación. El change lleva `skip_specs: true`.

## Cobertura de los criterios

| Criterio de FIN-142 | Cómo se cumple |
|---|---|
| 1. `gradlew build` y `bru run` en verde sobre el commit que se promueve | Paso 1 |
| 2. Neon recreado antes del merge con `schema.sql`, `seed.sql` y una tasa; comparación con `$hasta = '20261018_01'` en `sin diferencias` | Paso 2 |
| 3. PR `dev` → `main` mergeado por el usuario, Cloud Build en verde, revisión con el `commit-sha` | Paso 3 |
| 4. La demo de `demo@` cargada, sin datos de `test-data.sql` y sin cuentas descuadradas | Paso 2, antes del merge (ver `design.md`) |
| 5. `/api/status` 200 `UP`; `/reports/home` de `demo@` 200; `/reports/transactions` con el monto original | Paso 4 |
| 6. `docs/despliegue.md` al día | Paso 5 |

## Impact

- Producción: Neon se borra y se recrea. Se pierde todo lo creado desde el 17-10-2026, salvo la
  demo, que se vuelve a cargar: si el usuario ya registró su cuenta propia (FIN-135) o vinculó un
  chat de Telegram, tiene que volver a agregar su correo y su teléfono a `registration_allowlist`,
  registrarse y vincular el chat. El webhook de Telegram no se toca: vive en Telegram, no en la
  base. El servicio pasa de `0351994` al merge de `dev`, sin cambios de configuración.
- Repo: al final, `docs/despliegue.md`. Sin código, ni esquema, ni Bruno.
- FIN-141 (front) queda desbloqueada cuando esta pase a `Por revisar`.

## Fuera de alcance

- Publicar el front: FIN-141.
- Volver a registrar la cuenta propia del usuario y vincular su chat: lo hace el usuario cuando
  quiera, con *Correos admitidos* de `docs/despliegue.md`.
- CORS con orígenes explícitos (FIN-40), entorno `prod` de Bruno (FIN-19), rol de mínimos
  privilegios (FIN-23), regiones (FIN-24), Flyway (FIN-25), caché AOT (FIN-20).
