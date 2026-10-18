## Context

Neon tiene hoy el `schema.sql` de `970844c` (hasta `20261011_02`) con la demo de FIN-43, y el
servicio corre `c122550`. El commit que se promueve trae once updates más, hasta `20261017_02`, y una
demo que escribe filas que la app vieja no conoce. Varios encabezados de esos updates fijan un
momento respecto del despliegue:

| Update | Momento | Por qué importa aquí |
|---|---|---|
| `20261012_01`, `20261013_02`, `20261014_01`, `20261016_01`, `20261017_01`, `20261017_02` | Antes | La app nueva lee esas tablas, columnas o vistas: no puede arrancar contra el esquema viejo |
| `20261013_03` (CHECK de grupo en pendientes) | Después | La app vieja crea pendientes sin grupo: con el CHECK, su asistente falla |
| `20261015_02` y `20261017_01` (orígenes `EMAIL` y `WEB_CHAT`) | La demo se recarga después del update y del despliegue | La app vieja no conoce esos orígenes y falla al leer los movimientos de la demo |

Recrear con `schema.sql` aplica todos de una vez, así que el momento único no existe: hay que elegir
qué ventana se acepta.

## Goals / Non-Goals

**Goals:**

- Que la app nueva arranque ya contra el esquema que necesita.
- Que la demo exista cuando se prueba `GET /api/reports/home`, cargada por la app correcta.
- Que la comparación de esquemas pruebe que Neon quedó como `schema.sql` antes del merge.

**Non-Goals:**

- Mantener la app vieja funcionando con datos durante la promoción: no hay usuarios reales.

## Decisions

### Recrear el esquema antes del merge y cargar la demo después del despliegue

Antes del merge: snapshot, `DROP SCHEMA`, `schema.sql`, `seed.sql`, la tasa y la comparación.
Después de que la revisión nueva esté activa: `demo-data.sql` y `check-saldos.sql`.

Entre la recreación y la demo, la app vieja corre contra una base sin usuarios. El CHECK de
`20261013_03` y los orígenes nuevos no la alcanzan porque no hay nada que leer ni nadie que cree
pendientes. Lo que se pierde es la demo durante unos minutos.

Descartadas:

- **Todo antes del merge, demo incluida** (como en FIN-43). Entre la carga y el despliegue, la app
  vieja leería filas `EMAIL` y `WEB_CHAT` de `demo@`: los reportes del front de producción fallarían
  en esa ventana. Es lo que piden evitar los encabezados de `20261015_02` y `20261017_01`.
- **Todo después del despliegue.** La revisión nueva arrancaría contra el esquema viejo: el
  `DatabaseStartupCheck` solo hace `SELECT 1` y la dejaría levantar, pero el login fallaría al no
  existir `refresh_tokens`, y `/api/status` daría 200 sobre una app rota. Además el criterio 3 de la
  tarea pide la comparación antes del merge.

### La tasa USD→COP va antes del merge, con el esquema

La tasa no depende de la app y `demo-data.sql` la necesita. Cargarla junto con el esquema deja el
paso posterior al despliegue en dos scripts que no hay que preparar.

### Las variables nuevas se agregan antes del merge sobre la imagen vieja

`gcloud run services update` crea una revisión con la imagen de `c122550` y las variables nuevas.
Esa app no lee `GOOGLE_CLIENT_ID` ni las de Telegram, así que arranca igual, y el despliegue del
merge solo cambia la imagen (`deployment/cloudbuild.yaml`). Agregarlas después del merge dejaría la
primera revisión del pipeline sin poder arrancar.

### La cuenta propia se registra desde el front, al probar FIN-135

La propuesta registraba la cuenta con `POST /api/auth/register` y la Basic, porque FIN-135 publica
el front después de esta tarea. **Decisión del usuario del 17-10-2026, ya en apply:** la registra
desde el front publicado, para validarlo en el mismo recorrido, y prueba ahí la vinculación del chat
y el mensaje al asistente; si algo falla, lo avisa. FIN-134 se entrega con el webhook registrado y el
bot respondiendo a un chat sin vincular, que es lo que el back puede comprobar solo. Se descartó
esperar a FIN-135 con esta tarea abierta: FIN-135 depende de esta, así que las dos quedarían
esperándose.

## Risks / Trade-offs

- **Sin snapshot no hay vuelta atrás de la base.** El snapshot va primero; si el usuario lo omite
  como en FIN-43, se anota.
- **La comparación necesita Docker o el PostgreSQL 18 local.** En FIN-43 se hizo con el local
  porque Docker no corría; el procedimiento acepta los dos.
- **Revertir el merge no revierte la base.** La app vieja contra el esquema nuevo con la demo
  cargada falla en los reportes de `demo@`. Revertir exigiría además recrear Neon con el
  `schema.sql` de `970844c`. Se acepta: la app está en pruebas.
- **El webhook se registra después del despliegue.** Hasta entonces Telegram no envía nada, así que
  no hay updates que fallen con 401.
