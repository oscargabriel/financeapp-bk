## Why

FIN-134, del epic FIN-13 (*Despliegue y operación*). Pedido desde la raíz el 17-10-2026: «Quiero
crear dos tareas para hacer un despliegue en main de back y front». Esta es la parte del back; la
del front es FIN-135, que depende de esta.

`origin/dev` (`3c0ec71`, PR #120) va por delante de `origin/main` (`c122550`, PR #76, desplegado el
13-10-2026 en FIN-43) con todo lo hecho de FIN-47 a FIN-61: sesiones con refresh, metas en moneda de
la persona, finanzas compartidas, pendientes en grupo, login con Google, teléfonos admitidos, origen
de correo y de chat web, saldo en moneda base y el bot de Telegram con el asistente. Nada de eso está
en producción. La copia local de `dev` tiene además sin commitear la reorganización de `tareas-jira`
en referencias por etapa y los ajustes de `.claude/` y `openspec/config.yaml`.

Como en FIN-43, el merge a `main` y los cambios en Neon, GCP, Google Cloud Console y Telegram los
hace el usuario. La sesión prepara y ensaya los comandos, abre los PR, verifica lo que se puede
verificar sin credenciales de producción y deja el registro escrito.

Decisiones del epic FIN-13 que aplica:

- **Neon se recrea, no recibe los `update/`** mientras la app siga en pruebas: se borran las tablas y
  se cargan `schema.sql`, `seed.sql`, una tasa USD→COP y la demo (17-10-2026).
- **La promoción lleva todo `dev`**, incluidas las tareas que siguen en `Por revisar` (17-10-2026).
- **El bot de Telegram entra en producción con esta promoción**: se crean el bot, sus secretos y el
  webhook (17-10-2026).

Decisiones del usuario registradas en la tarea (17-10-2026): la promoción espera a FIN-61 (ya en
`Por revisar`, PR #120), y el chat del bot se vincula con su cuenta propia registrada en producción,
no con `demo@`.

## What Changes

### 1. La configuración de agentes entra en `dev`

PR a `dev` con lo que hoy está sin commitear: `.claude/rules/claude-code.md`, `.claude/settings.json`,
`.claude/skills/tareas-jira/` (`SKILL.md` reducido a núcleo, `references/proponer.md`, `aplicar.md`,
`entregar.md` y `notion.md` nuevas, `crear-issue.md`, `descartar.md` y `jira-falla.md` ajustadas,
`md2adf.ps1` borrado porque vive en `1-finanzas/.claude/scripts/`) y `openspec/config.yaml`. Este
change no va en ese PR: va en el del paso 7, archivado.

### 2. Verificación sobre el commit que se promueve

`gradlew build` y `verificar-bruno.ps1 -RecargarDatos` en verde sobre el `origin/dev` que resulta
del paso 1, que es exactamente lo que va a `main`.

### 3. Configuración del servicio antes del merge (usuario)

`application.yaml` de `dev` lee doce propiedades sin default; el servicio ya tiene nueve. Faltan
tres, y sin cualquiera de ellas la revisión no arranca:

- `GOOGLE_CLIENT_ID`, en texto plano: el Client ID de un OAuth Client de tipo *Aplicación web* de
  Google Cloud Console con `https://financeapp-fr.vercel.app` como origen de JavaScript autorizado.
  El mismo ID lo usa el front en FIN-135.
- `telegram-bot-token` y `telegram-webhook-secret` en Secret Manager, enlazados como
  `TELEGRAM_BOT_TOKEN` y `TELEGRAM_WEBHOOK_SECRET`. El bot se crea con @BotFather (`/newbot`); el
  secreto, al azar con `openssl rand -hex 32`.

Además, `GEMINI_TIMEOUT=30s`, que `docs/despliegue.md` deja «pendiente de definir» desde FIN-113:
con varios archivos en un mensaje, los 20 s del default se quedan cortos. No impide arrancar, pero
el asistente de esta versión es el que lo necesita.

Las tres variables nuevas se agregan con `gcloud run services update`, que crea una revisión con la
imagen actual (`c122550`): esa app no lee las propiedades nuevas, así que la revisión arranca igual.

### 4. Neon recreado antes del merge, demo después del despliegue (usuario)

Ver `design.md`: la recreación va en dos tiempos porque el esquema nuevo y la demo nueva no son
compatibles con la app vieja.

- **Antes del merge:** snapshot, `DROP SCHEMA finance CASCADE`, `schema.sql`, `seed.sql` y la tasa
  USD→COP de ExchangeRate-API. Comparación de esquemas con `$hasta = '20261017_02'`, el último update
  del commit que se promueve: `sin diferencias`.
- **Después del despliegue:** `demo-data.sql`, la comprobación de datos y `check-saldos.sql`.

Antes de dárselo al usuario, el script se ensaya contra una base local desechable con los archivos
del commit que se promueve.

### 5. Merge y despliegue

La sesión abre el PR `dev` → `main` con las tareas que entran y la confirmación de que el servicio
tiene las variables y Neon el esquema nuevo. **No lo mergea**: es del usuario. Después, Cloud Build
en verde y la revisión activa de `financeapp-bk-git` con la etiqueta `commit-sha` del merge.

### 6. Pruebas contra producción (usuario, con los comandos que da la sesión)

La sesión no lee secretos de producción: los comandos los toman de Secret Manager en la terminal del
usuario, sin imprimirlos.

- `GET /api/status` con la Basic: 200 y `UP`.
- Login con `demo@` y `GET /api/reports/home`: 200.
- Webhook registrado con `setWebhook` y comprobado con `getWebhookInfo`.
- El usuario agrega su correo y su teléfono E.164 a `registration_allowlist`, se registra con
  ese `phone`, comparte su contacto con el bot para vincular el chat y le escribe un mensaje que el
  asistente responde (por ejemplo, el saldo). **Decisión del usuario del 17-10-2026, en apply:**
  el registro, la vinculación y el mensaje los hace desde el front publicado al probar FIN-135, y
  avisa si fallan (ver `design.md`).

### 7. Repositorio

Va a `dev` **al final**, en un PR con este change archivado, porque lo que registra no existe hasta
entonces. Llega a `main` en la siguiente promoción.

- `docs/despliegue.md`:
  - «Estado al» con el PR, el commit, el build y la revisión;
  - el registro reiniciado con la recreación: commits de `schema.sql` y `seed.sql`, la tasa, la demo
    y la comparación;
  - `$hasta = '20261017_02'`;
  - `GOOGLE_CLIENT_ID`, `telegram-bot-token` y `telegram-webhook-secret` sin «pendiente de crear», y
    `GEMINI_TIMEOUT` con su valor;
  - la comparación de propiedades sin default, de nueve a doce, con la fecha;
  - *Crear la base desde cero*: la decisión del epic (recrear mientras la app siga en pruebas) y el
    orden en dos tiempos cuando la demo nueva no es compatible con la app vieja.
- `AGENTS.md`: la frase «Van `schema.sql`, `seed.sql` y los `update/`, aplicados a mano» nombra que,
  mientras la app siga en pruebas, las promociones recrean la base (FIN-13).

## Capabilities

### New Capabilities

Ninguna.

### Modified Capabilities

Ninguna. Es despliegue, base de producción, configuración del servicio y del repo, y documentación.
El change lleva `skip_specs: true`.

## Cobertura de los criterios

| Criterio de FIN-134 | Cómo se cumple |
|---|---|
| 1. Configuración de agentes subida a `dev` por PR antes de promover | Paso 1 |
| 2. `gradlew build` y `bru run` en verde sobre el commit que se promueve | Paso 2 |
| 3. Neon recreado con el `schema.sql` del commit; comparación con `$hasta` en su último update en `sin diferencias` | Paso 4, `$hasta = '20261017_02'` |
| 4. OAuth Client Web con el origen de Vercel y `GOOGLE_CLIENT_ID` en el servicio antes del merge | Paso 3 |
| 5. Bot creado y los dos secretos en Secret Manager enlazados antes del merge | Paso 3 |
| 6. PR `dev` → `main` mergeado por el usuario, Cloud Build en verde, revisión con el `commit-sha` | Paso 5 |
| 7. `/api/status` 200 `UP` y `GET /api/reports/home` de `demo@` 200 | Paso 6, con la demo del paso 4 |
| 8. Webhook registrado; correo y teléfono admitidos; cuenta propia registrada; chat vinculado y un mensaje que llega al asistente | Paso 6, **en parte**: el webhook y la respuesta a un chat sin vincular aquí; la lista, el registro, la vinculación y el mensaje al asistente los prueba el usuario desde el front al probar FIN-135 (decisión del 17-10-2026) |
| 9. `docs/despliegue.md` al día | Paso 7 |

## Impact

- Producción: Neon se borra y se recrea. Se pierden los datos que haya, salvo la demo, que se
  vuelve a cargar; la cuenta propia del usuario se crea de nuevo en el paso 6. El servicio pasa de
  `c122550` al merge de `dev`, con tres variables nuevas y el webhook de Telegram activo. Entre la
  recreación y la carga de la demo, `demo@` no existe.
- Repo: la configuración de agentes (paso 1); al final, `docs/despliegue.md` y `AGENTS.md`. Sin
  código, ni esquema, ni Bruno.
- FIN-135 (front) queda desbloqueada cuando esta pase a `Por revisar`; necesita el mismo Client ID.

## Fuera de alcance

- Publicar el front y definir `FINANCEAPP_GOOGLE_CLIENT_ID` en Vercel: FIN-135.
- CORS con orígenes explícitos: FIN-40; el servicio sigue con `*`.
- Rotar la Basic: FIN-14.
- Entorno `prod` de Bruno (FIN-19), rol de mínimos privilegios en Neon (FIN-23), regiones (FIN-24),
  Flyway (FIN-25), caché AOT (FIN-20).
- Cambiar la contraseña de `demo@` o quitar `@front.local` de la lista: riesgos ya aceptados en FIN-43.
