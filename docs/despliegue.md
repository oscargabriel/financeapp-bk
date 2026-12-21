# Despliegue

Cloud Run (`financeapp-bk-git`, región `europe-west1`) contra Neon. Los dos en plan gratuito y con
escala a 0: hay un solo usuario.

**Estado al 04-11-2026:** el servicio corre el merge de `dev` a `main` del PR #61 (commit
`af1a0f8`, build `165f8ecf`, revisión `financeapp-bk-git-00026-4rf`), con los formatos de fecha y
números del usuario (FIN-233, FIN-236, FIN-237), los parches solapados del perfil (FIN-240) y
`PATCH /api/users/me/preferences` (FIN-255, que saca el idioma, los formatos y la moneda base de
`PATCH /api/users/me`). Antes corrieron el del PR #53 (`816b3cd`, build `f1beafa3`, revisión
`00025-ttx`, 01-11-2026) y el del PR #49 (`957a89b`, revisión `00024-dfd`, 31-10-2026). Neon se
recreó por última vez el 24-11-2026 con la línea base de FIN-312 y
desde ahí recibe los `update/` (ver el registro), con la demo de `demo@financeapp.local` cargada
ese día (ver *La demo en Neon*). Desde FIN-134 el servicio tiene login con Google y el bot de Telegram (ver *Webhook
de Telegram*).

## Base de datos (Neon)

Sin Flyway (decisión y porqué en `docs/database/modelo-datos.md`; su reevaluación es FA-71), la base
de producción se mantiene a mano con psql. Esta sección es el procedimiento.

### El proyecto

| | |
|---|---|
| Plan | Gratuito |
| Región | AWS `us-east-1`. Cloud Run está en `europe-west1`: cada consulta cruza el Atlántico (FA-70) |
| PostgreSQL | 18 (18.6 al 05-10-2026) |
| Base | `neondb`, esquema `finance` |
| Rol | `neondb_owner`, el dueño del proyecto. La app usa el mismo rol (FA-69) |
| Host | El **directo**, sin `-pooler` (FA-44). Es la variable `DB_HOST` del servicio |

### Conectarse

Los valores salen del servicio de Cloud Run y de Secret Manager, los mismos que lee la app, así que
la contraseña no se escribe ni se imprime:

```powershell
$vars = (gcloud run services describe financeapp-bk-git --region europe-west1 --format=json | ConvertFrom-Json).spec.template.spec.containers[0].env
$env:PGHOST     = ($vars | Where-Object name -eq 'DB_HOST').value
$env:PGDATABASE = ($vars | Where-Object name -eq 'DB_NAME').value
$env:PGUSER     = ($vars | Where-Object name -eq 'DB_USERNAME').value
$env:PGPASSWORD = gcloud secrets versions access latest --secret=db-password
$env:PGSSLMODE  = 'require'
$env:PGOPTIONS  = '-c default_transaction_read_only=on'   # solo lectura: quítalo solo para aplicar un update
```

Con `PGOPTIONS` así, la sesión rechaza cualquier escritura, aunque se pegue un `UPDATE` por error.
Para inspeccionar, se deja puesto. Al terminar, `Remove-Item env:PGPASSWORD`.

### Crear la base desde cero

**La base de producción ya no se recrea** (decisión del usuario, 02-11-2026): cada promoción aplica
los `update/` pendientes con *Aplicar un `update/` nuevo* y los datos se conservan. Reemplaza a la
decisión del epic FIN-13, por la que las promociones hasta el 31-10-2026 borraban el esquema y lo
cargaban de nuevo. El usuario hizo una excepción el 24-11-2026 (FIN-312), como las de FIN-134,
FIN-142 y la del 31-10-2026, con el procedimiento de *Recrear la base*; la regla para las
promociones siguientes no cambia. Esta sección queda solo para un proyecto de Neon nuevo.

En la consola de Neon, **New project**, con PostgreSQL 18. De **Connect**, con *Connection pooling*
apagado, se toman host, base, rol y contraseña. Después:

```powershell
psql -X -v ON_ERROR_STOP=1 -f docs/database/schema.sql
psql -X -v ON_ERROR_STOP=1 -f docs/database/seed.sql
```

- **`seed.sql` es obligatorio.** Trae las monedas y las 22 `default_categories`, y sin ellas el
  registro de usuario falla, porque las copia dentro de su transacción.
- **`test-data.sql` no se carga nunca.** Es el escenario de Bruno, con usuarios y movimientos falsos.
- El `schema.sql` del día ya incluye todos los `update/` emitidos hasta entonces: **no se
  aplican**. El registro de abajo se reinicia, con la línea base cargada, no con un commit.
- La demo va después: ver *La demo en Neon*.
- Actualizar las variables `DB_*` y el secreto `db-password`, que cambiaron (ver *Variables en
  texto plano* y *Rotar un secreto*).

Para comprobar que no hay datos de `test-data.sql`, en solo lectura:

```powershell
psql -X -c "SELECT count(*) AS de_prueba FROM finance.users WHERE (email LIKE '%@financeapp.local' OR email LIKE '%@bruno.local') AND email <> 'demo@financeapp.local'"
```

Tiene que dar `0`.

El editor SQL de la consola de Neon no sirve para estos scripts: no entiende los comandos de psql
(`\set`, `\if`) y parte los bloques `DO $$ … $$` en cada `;`, así que `demo-data.sql` y
`check-saldos.sql` fallan ahí. Se corren con psql y la conexión de arriba. Si hay que usar el
editor, `demo-data.sql` se pasa a SQL plano corriéndolo en una base local desechable con
`psql -e -o NUL`, que imprime cada sentencia con las variables ya resueltas, y quitando el
`SELECT … AS dominio` del `\gset` (FIN-134). `check-saldos.sql` se reemplaza por su consulta sin
el `DO`, que cuenta las cuentas cuyo `current_balance` difiere del saldo esperado.

### Recrear la base

Excepción a la regla de arriba, solo por decisión del usuario (la última, FIN-312, el 24-11-2026).
Borra el esquema `finance` y lo carga de nuevo desde el archivo de línea base de `update/`
(`docs/database/update/20261122_01_linea_base.sql`: el `schema.sql` y el `seed.sql` de entonces en un
solo archivo). Que Neon quede igual a `schema.sql` lo comprueba la comparación del paso 7; la
recreación de FIN-312 no la corrió (ver el registro).

**Qué se pierde:** todos los datos, incluida la cuenta real, sus sesiones, su vinculación de Telegram
y `registration_allowlist`. Hay que registrarse, volver a vincular el bot y volver a agregar los
correos admitidos. **El servicio falla mientras corre**, entre `drop.sql` y la línea base (segundos):
con un solo usuario y escala a 0 se acepta, y Telegram reintenta lo que recibe con error.

1. **Snapshot.** En la consola de Neon, en el branch de producción, **Backup & Restore → Create
   snapshot**. Las recreaciones anteriores no lo tuvieron; es la única forma de recuperar la cuenta
   real si algo sale mal.
2. **Conectarse** como en *Conectarse* y quitar la solo lectura:

   ```powershell
   Remove-Item env:PGOPTIONS
   ```

3. **Borrar** lo que `schema.sql` crea:

   ```powershell
   psql -X -v ON_ERROR_STOP=1 -f docs/database/drop.sql
   ```

   Va dentro de su transacción. Si falla, no borró nada: el error dice qué objeto hay en Neon que
   `schema.sql` no crea (FIN-78). Se lee antes de decidir; `DROP SCHEMA finance CASCADE` queda como
   salida, no como primer paso.
4. **Cargar la línea base**, que trae el esquema y la semilla:

   ```powershell
   psql -X -v ON_ERROR_STOP=1 -f docs/database/update/20261122_01_linea_base.sql
   ```

5. **La tasa, la demo y los saldos**, con los comandos de *La demo en Neon* (sin la solo lectura).
6. **Comprobar los datos de prueba**: con la solo lectura de vuelta
   (`$env:PGOPTIONS = '-c default_transaction_read_only=on'`), la consulta de *Crear la base desde
   cero* tiene que dar `0`.
7. **Comparar** con *Comparar Neon con el esquema esperado* y `$hasta = '20261122_01'`:
   `sin diferencias`.
8. **Contar para el registro**, en solo lectura:

   ```powershell
   psql -X -A -t -c "SELECT (SELECT count(*) FROM finance.users), (SELECT count(*) FROM finance.exchange_rates), (SELECT count(*) FROM finance.accounts), (SELECT count(*) FROM finance.transactions)"
   ```

   Usuarios, tasas, cuentas y movimientos van a la segunda fila del *Registro de updates aplicados*.

Desde el editor SQL de Neon (así se hizo en FIN-312): `drop.sql` sin sus líneas `\set` y `\echo`, la
línea base tal cual (no trae comandos de psql), la demo pasada a SQL plano como dice *Crear la base
desde cero* y las comprobaciones de los pasos 5, 6 y 8 como un solo `SELECT`. La comparación del
paso 7 necesita `pg_dump`: se corre desde la terminal, en solo lectura.

### La demo en Neon

Desde FIN-43 (12-10-2026, decisión del usuario) Neon tiene la demo del front para
`demo@financeapp.local`, para mostrar la app. Desde FIN-30 la acompañan sus tres personas
afiliadas —`carlos@`, `valentina@` y `andres@demo.financeapp.local`— con lo que comparten con
`demo@`. No van `dev@` ni `test-data.sql`. Con la base recién creada, y sin la solo lectura:

```powershell
$cop = (Invoke-RestMethod 'https://open.er-api.com/v6/latest/USD').rates.COP
"INSERT INTO finance.exchange_rates (from_currency_code, to_currency_code, rate, rate_date) VALUES ('USD', 'COP', :'tasa'::numeric, (now() AT TIME ZONE 'America/Bogota')::date) ON CONFLICT DO NOTHING;" |
    psql -X -v ON_ERROR_STOP=1 -v tasa="$cop" -f -
psql -X -v ON_ERROR_STOP=1 -f docs/database/demo-data.sql
psql -X -v ON_ERROR_STOP=1 -f docs/database/check-saldos.sql
```

- **La tasa real va primero, aunque no es obligatoria.** Los movimientos de la demo necesitan una
  tasa USD→COP. Si el par no tiene ninguna, `demo-data.sql` inserta una de respaldo, 4000 `MANUAL`
  fechada el día 1 de hace doce meses (FIN-45, FIN-97); si ya hay alguna, no toca la tabla. Se
  recomienda traer antes la real de ExchangeRate-API, la misma fuente que usa la app: como `usd_rate`
  usa la primera posterior cuando no hay una anterior, una alcanza para los doce meses. Sin ella, la de
  respaldo queda como la tasa de toda la demo.
- **Las fechas no avanzan.** Se calculan al cargar: al cambiar de mes, el mes en curso queda sin
  movimientos, y una promoción ya no la renueva. Recargar es correr de nuevo `demo-data.sql`, que
  borra a `demo@`, a sus personas y a los `@front.local` y los recrea; la tasa ya existe. Lo que se
  haya aprobado o rechazado entre ellos desde el front se pierde con la recarga.
- **Riesgos aceptados por el usuario** el 12-10-2026:
  - La contraseña de `demo@` es `claveDePrueba123`, escrita en el repo, que es público. Con la
    Basic, que ve quien abra el front, cualquiera entra a la demo y puede usar el asistente, que
    gasta cuota de Gemini. Desde el 15-10-2026 (FIN-30) vale lo mismo para sus tres personas
    afiliadas, que tienen esa contraseña. Sus correos `*@demo.financeapp.local` no están en la
    lista de admitidos y no coinciden con la comprobación de datos de prueba de arriba.
  - `demo-data.sql` agrega `@front.local` a `registration_allowlist`: con la Basic, cualquiera se
    registra en producción con un correo `@front.local` inventado.

### Comparar Neon con el esquema esperado

Construye en un `postgres:18` desechable el archivo de línea base de `update/` más los `update/`
posteriores hasta el último aplicado, y compara su estructura con la de Neon. Con `$hasta` en el último update del registro, el
resultado es el `schema.sql` que Neon debería tener. Necesita Docker y la conexión de arriba. Sin
Docker, el esperado se arma igual en una base desechable del PostgreSQL 18 local, como en FIN-43 y
FIN-134.

```powershell
$hasta = '20261122_01'   # AAAAMMDD_NN del último update aplicado en Neon, según el registro
# Sin esto, con la consola en 437 u 850, PowerShell decodifica pg_dump con esa página y los
# COMMENT ON con tildes salen como diferencias falsas (FIN-43).
[Console]::OutputEncoding = [Text.UTF8Encoding]::new($false)
$env:PGCLIENTENCODING = 'UTF8'

# La línea base es el único archivo *_linea_base.sql de update/ (FIN-312); sin uno solo no hay
# con qué construir el esperado, y se sale antes de levantar el contenedor.
$lb = @(Get-ChildItem docs/database/update/*_linea_base.sql)
if ($lb.Count -ne 1) { 'SIN COMPARACIÓN: no hay un único archivo de línea base' } else {

$ruido = 'restrict |Dumped from database version'   # cambia en cada volcado o según el build del servidor
function Volcar($db) {
    pg_dump --schema-only --no-owner --no-privileges -n finance $db |
        Where-Object { $_ -notmatch $ruido -and $_.Trim() -ne '' }
}
$neon = Volcar $env:PGDATABASE

$guardadas = 'PGHOST','PGPORT','PGDATABASE','PGUSER','PGPASSWORD','PGSSLMODE','PGOPTIONS' |
    ForEach-Object { [pscustomobject]@{ n = $_; v = [Environment]::GetEnvironmentVariable($_) } }
$clave = [guid]::NewGuid().ToString('N')
$cid = docker run --rm -d -e POSTGRES_PASSWORD=$clave -p 127.0.0.1:55432:5432 postgres:18
$env:PGHOST = '127.0.0.1'; $env:PGPORT = '55432'; $env:PGUSER = 'postgres'; $env:PGPASSWORD = $clave
Remove-Item env:PGSSLMODE, env:PGOPTIONS, env:PGDATABASE -ErrorAction SilentlyContinue
do { Start-Sleep 1; psql -X -q -d postgres -c 'SELECT 1' *> $null } until ($LASTEXITCODE -eq 0)

psql -X -q -d postgres -c 'CREATE DATABASE esperado'
# La línea base, más cada update de nombre mayor que ella y hasta $hasta, en orden
$fallos = @($lb[0].FullName) + @(Get-ChildItem docs/database/update/*.sql |
    Where-Object { $_.Name -gt $lb[0].Name -and $_.Name.Substring(0, 11) -le $hasta } |
    Sort-Object Name | ForEach-Object FullName) | Where-Object {
        psql -X -q -v ON_ERROR_STOP=1 -d esperado -f $_ | Out-Null; $LASTEXITCODE -ne 0 }
$esperado = Volcar esperado

docker stop $cid | Out-Null
$guardadas | ForEach-Object { [Environment]::SetEnvironmentVariable($_.n, $_.v) }

"Neon: $(@($neon).Count) líneas · esperado: $(@($esperado).Count) líneas"
if ($fallos -or -not $neon -or -not $esperado) { 'SIN COMPARACIÓN: falló un script o un lado quedó vacío'; $fallos }
elseif ($dif = Compare-Object $esperado $neon) { 'HAY DIFERENCIAS (=> solo en Neon)'; $dif }
else { 'sin diferencias' }

}
```

La línea base es el archivo `*_linea_base.sql` de `update/`, el mismo de la comprobación de
`modelo-datos.md`. Si sale una diferencia, hay un update aplicado que no está en el registro, o uno
del registro que no se aplicó. `SIN COMPARACIÓN` no dice nada de Neon: hasta el 04-11-2026 el bloque
partía de `00c3b63`, que no existe en el repo; la base esperada quedaba vacía, `Compare-Object`
fallaba y el bloque imprimía `sin diferencias` igual. Si no hay un único archivo de línea base, el
bloque lo dice antes de levantar el contenedor.

### Aplicar un `update/` nuevo

Una promoción aplica todos los que falten en el registro de abajo. Antes del primero se corre
*Comparar Neon con el esquema esperado*, con `$hasta` en el último del registro, para no aplicar
sobre una base que ya se apartó.

1. **Elegir el momento.** El encabezado del script dice si va *antes* o *después* del despliegue de
   su app:
   - *Antes*: se aplica antes del merge a `main`.
   - *Después*: se aplica cuando el pipeline haya desplegado el commit.
     `gcloud run revisions list --service financeapp-bk-git --region europe-west1` muestra la
     etiqueta `commit-sha` de cada revisión.
   - Si el encabezado pide un paso previo, ese paso va aquí. Por ejemplo (los dos casos que
     siguen ya no están pendientes: la base recreada en FA-128 los incluye, y esos archivos están
     en el historial de git desde FIN-312, que los reemplazó por la línea base),
     `20261010_01_moneda_del_servicio.sql` (FA-122) va **inmediatamente después** del despliegue y
     necesita que antes exista una tasa `USD→COP`. Se obtiene pidiendo
     `GET /api/exchange-rates?from=USD&to=COP&date=<hoy>` al servicio con un token. Sin esa tasa,
     el script aborta sin cambiar nada. Entre el despliegue y el script, el reporte y el saldo
     fallan.
   - Si en un mismo despliegue van updates de los dos tipos, se respeta cada uno. Con FA-122 y FA-51
     juntos: `20261010_02_monto_original.sql` (FA-51, aditivo) **antes** del merge a `main`, y
     `20261010_01_moneda_del_servicio.sql` después del despliegue, con su paso previo. El orden de los
     nombres no es el de aplicación: `_02` no depende de `_01`.
   - Un cambio que no cabe en un solo momento va en dos updates. FIN-58:
     `20261013_02_grupo_de_pendientes.sql` (la columna `group_id`) **antes** del merge a `main`, porque
     la app nueva la escribe; `20261013_03_grupo_de_pendientes_check.sql` (el `CHECK` que exige grupo
     a todo pendiente) **después** del despliegue, porque la app vieja crea pendientes sin grupo.
     Entre los dos, los pendientes viejos salen con `groupId` `null` y solo se aprueban uno a uno; el
     `_03` les da un grupo a cada uno.
2. **Snapshot.** En la consola de Neon, en el branch de producción, **Backup & Restore → Create
   snapshot**. Reemplaza al anterior (ver *Respaldo*).
3. **Conectarse** como arriba y quitar la solo lectura: `Remove-Item env:PGOPTIONS`.
4. **Aplicar:**

   ```powershell
   psql -X -v ON_ERROR_STOP=1 -f docs/database/update/<archivo>.sql
   ```

   Cada script trae su `BEGIN`/`COMMIT`. `ON_ERROR_STOP` corta en el primer error, dentro de la
   transacción, y la base queda como estaba. La salida tiene que terminar en `COMMIT`.
5. **Comparar**, con la solo lectura de vuelta y `$hasta` en el update recién aplicado:
   `sin diferencias`.
6. **Anotarlo** en el registro, en el mismo PR que lo emitió si ya estaba aplicado, o en uno
   posterior.

Para deshacer un update, cada script trae al final su reversión comentada. Si eso no alcanza, se
restaura el snapshot del paso 2.

### Registro de updates aplicados

Es la única tabla de control que existe. La comparación de arriba es la que comprueba que dice la
verdad.

| Update | Aplicado en Neon | Notas |
|---|---|---|
| `20261106_01`, `20261107_01`, `20261113_01` y `20261113_02` (promoción del PR #72) | 22-11-2026, desde el editor SQL de Neon | Sin snapshot ni comparación de esquemas |
| Base recreada con `20261122_01_linea_base.sql` (FIN-312) | 24-11-2026, desde el editor SQL de Neon con los scripts en SQL plano | Sin snapshot ni comparación de esquemas. Saldos cuadrados, `0` datos de prueba; 4 usuarios, 1 tasa, 11 cuentas, 393 movimientos |

Esa es la última recreación: desde ahí, cada update aplicado lleva su fila.

Los registros anteriores y los 35 updates que la línea base reemplazó están en la historia de git de
este archivo y de `docs/database/update/`. Desde FIN-312 la comparación parte del archivo de línea
base.

### Correos admitidos

Con la restricción del alta encendida (FA-103), `POST /api/auth/register` solo registra correos
que estén en `finance.registration_allowlist`. No hay pantalla ni endpoint para la lista: se mantiene
con estas sentencias, conectado como arriba y sin la solo lectura (`Remove-Item env:PGOPTIONS`).

```powershell
# Agregar un invitado. El CHECK exige minúsculas: un correo con mayúsculas falla, no queda sin efecto.
psql -X -c "INSERT INTO finance.registration_allowlist (entry) VALUES ('ana@correo.com')"

# Quitarlo. Si ya se registró, sigue entrando: el login no consulta la lista. Para cortarle el
# acceso se pone is_active = false en finance.users.
psql -X -c "DELETE FROM finance.registration_allowlist WHERE entry = 'ana@correo.com'"

# Ver la lista
psql -X -c "SELECT entry, created_at FROM finance.registration_allowlist ORDER BY created_at"
```

Una entrada sin nada antes de la `@` (`@correo.com`) admite **cualquier** cuenta de ese dominio.
En producción solo van correos exactos: una fila `@gmail.com` abriría el registro a todo Gmail. La
única excepción es `@front.local`, que deja la demo (ver *La demo en Neon*).

### Cortesías

Un usuario nuevo entra en el plan gratis (FIN-31). El acceso total se asigna a mano con un `UPDATE`
de `finance.users` (`plan` y `plan_ends_at`, FIN-176), igual que la lista de admitidos: no hay
pantalla ni endpoint. La app consulta el usuario en cada petición, así que un cambio aplica en la
siguiente sin renovar el token. `plan_ends_at` es un instante exclusivo; escríbelo con su zona. Un
plan vencido se queda guardado, y lo que decide es `plan_ends_at`. Conectado como arriba y sin la solo
lectura.

```powershell
# Cortesía sin fin
psql -X -c "UPDATE finance.users SET plan = 'COURTESY', plan_ends_at = NULL WHERE lower(email) = 'ana@correo.com' AND deleted_at IS NULL"

# Con fin: vale hasta ese instante, sin incluirlo. Si ya tenía una, se renueva.
psql -X -c "UPDATE finance.users SET plan = 'COURTESY', plan_ends_at = '2026-12-01 00:00-05' WHERE lower(email) = 'ana@correo.com' AND deleted_at IS NULL"

# Vencerla ya (el plan se queda COURTESY y sale FREE)
psql -X -c "UPDATE finance.users SET plan_ends_at = now() WHERE lower(email) = 'ana@correo.com' AND deleted_at IS NULL"

# Quitarla (las dos columnas en la misma sentencia, por ck_users_plan_fin)
psql -X -c "UPDATE finance.users SET plan = 'FREE', plan_ends_at = NULL WHERE lower(email) = 'ana@correo.com' AND deleted_at IS NULL"

# Ver los planes distintos de FREE
psql -X -c "SELECT email, plan, plan_ends_at FROM finance.users WHERE plan <> 'FREE' ORDER BY email"
```

### Respaldo

Lo que da el plan gratuito, según la documentación de Neon consultada el 05-10-2026
([precios](https://neon.com/pricing), [ventana de historia](https://neon.com/docs/postgres/backup-restore/history-window),
[backup y restore](https://neon.com/docs/guides/backup-restore)):

- **Ventana de historia de 6 horas**, con tope de 1 GB de WAL. Dentro de ella, el branch se
  restaura a cualquier instante (*instant restore*). Cubre **0,25 días**: un error que se note al
  día siguiente ya no se recupera así.
- **1 snapshot manual.** Sin snapshots programados. Uno nuevo reemplaza al anterior.

Por eso el paso 2 de *Aplicar un update*: el snapshot es lo único que cubre más de 6 horas, y solo
hasta el último que se tomó. Si algún día hay que sacar los datos de Neon, el camino es `pg_dump`
con la conexión de arriba, sabiendo que el archivo contiene los datos financieros reales.

## Pipeline

`deployment/cloudbuild.yaml` lo ejecuta un disparador de Cloud Build en cada push a `main`. Tres
pasos, y si uno falla los siguientes no corren:

1. **imagen**: `docker build -f deployment/Dockerfile`. La etapa de compilación corre
   `./gradlew build`: un test rojo o la cobertura bajo sus umbrales (85 % de línea,
   90 % de rama) terminan aquí.
2. **publicar**: sube la imagen a `europe-west1-docker.pkg.dev/<proyecto>/cloud-run-source-deploy/financeapp-bk-git`
   con dos etiquetas, el SHA corto del commit y `latest`.
3. **desplegar**: `gcloud run deploy` con la imagen del SHA. Solo cambia la imagen: variables,
   secretos, cuenta y escalado se quedan como están en el servicio. La revisión lleva la etiqueta
   `commit-sha`, así que `gcloud run revisions list --service financeapp-bk-git --region europe-west1`
   dice qué commit corre cada una.

Región, repositorio y servicio son sustituciones con default (`_REGION`, `_REPOSITORY`,
`_SERVICE`); el proyecto sale de `PROJECT_ID`. Cada build corre la suite completa dentro de Docker,
así que consume minutos de Cloud Build. Al ritmo de merges a `main` de este proyecto no debería
salirse de la cuota gratuita; si cambia, revisar el consumo en **Facturación → Informes**.

Antes del merge, cada PR a `dev` o `main`, y cada push a `dev`, corre `.github/workflows/verificacion.yml`
en GitHub Actions con el JDK 25 de Microsoft, el mismo que compila la imagen. No usa secretos ni
base, y no publica ni despliega: el despliegue sigue saliendo solo de `main`, por Cloud Build. El
workflow tiene dos jobs: `verificacion` (`./gradlew build`, cuya caché de Gradle la escribe
únicamente la corrida de `dev` y los PRs la leen; los de `dev` a `main` corren en frío, y su
diagnóstico se lee igual que en *Un test rojo en Cloud Build*) y `seguridad`, que compila
`./gradlew bootJar` (caché en solo lectura) y escanea `build/libs` con Trivy (`CRITICAL,HIGH`,
`ignore-unfixed: true`, fallando si encuentra vulnerabilidades corregibles).

Para proteger la cadena de suministro, todas las GitHub Actions del workflow van fijadas por commit
SHA de 40 caracteres (con comentario de versión) y las imágenes base de `deployment/Dockerfile` y
los pasos de `deployment/cloudbuild.yaml` por digest `@sha256:`. `.github/dependabot.yml` actualiza
semanalmente hacia `dev` los ecosistemas `github-actions` (`/`) y `docker` (`/deployment`), sin
habilitar Gradle Dependency Locking (`cloudbuild.yaml` se renueva a mano).

### Un test rojo en Cloud Build

Un test que falla en el paso **imagen** deja en el log del build, bajo `> Task :test`, la línea
`<Clase> > <método>() FAILED` y debajo la excepción completa con su cadena `Caused by`. Desde FIN-143
esa excepción es siempre un `AssertionError` que envuelve la original (que queda como causa) y cuya
primera línea es el diagnóstico:

```
[diagnostico FIN-143] duracion=451 ms jvm=7357 ms gc=0 pausas, 0 ms vigia=0 ms
```

- `duracion`: lo que tardó el método. Un timeout de 10 s con una duración de unos 10 s es el request
  que no respondió; con una duración mucho menor, otra cosa falló antes.
- `jvm`: la edad del proceso de tests. Un valor bajo apunta al primer request frío de la suite.
- `gc`: pausas de GC y milisegundos que sumaron durante el test.
- `vigia`: el mayor retraso de un hilo que duerme 100 ms en bucle. Si el proceso entero se detiene,
  también se atrasa.

Si la causa es una `TimeoutException`, debajo de la línea va además un `Volcado de hilos:` con lo que
hacía cada hilo al fallar.

| Lo que dice | Qué pasó | Qué hacer |
|---|---|---|
| `vigia` cerca de la duración del test y `gc` bajo | El proceso o la VM se detuvieron fuera de la JVM | Reintentar el build. Si se repite, decidir con el usuario una máquina fija en `options.machineType` de `deployment/cloudbuild.yaml`, que tiene su propio costo |
| `gc` cerca de la duración | El GC detuvo la JVM | Revisar el heap del worker de tests y qué test acumuló memoria |
| `vigia` bajo y `duracion` larga, con timeout | Un request colgado dentro de la app | El volcado ubica los hilos: abrir un issue con el volcado |

La investigación que llevó a esto y lo que descartó están en el `design.md` del change
`fin-143-timeout-jwtsecurityit-cloud-build`, archivado en `openspec/changes/archive/`. La causa del
fallo de FIN-142 sigue abierta hasta que vuelva a ocurrir con este diagnóstico.

### La imagen

La etapa final de `deployment/Dockerfile` entrena un caché AOT de Java 25 (JEP 483, 514 y 515,
FIN-20): arranca la app una vez durante el `docker build` y guarda en `/app/app.aot` las clases ya
cargadas y enlazadas. El `ENTRYPOINT` lo usa con `-XX:AOTCache=app.aot`, y la JVM se salta ese
trabajo en cada arranque en frío.

- **Cómo se entrena.** Un `RUN` con `-XX:AOTCacheOutput=app.aot` y
  `-Dspring.context.exit=onRefresh`: el contexto se levanta completo y la JVM sale antes de abrir
  el puerto. Los secretos van como `-D` de mentira, con `startup.db-check.enabled=false` y la base en
  `127.0.0.1:1`: Cloud Build no llega a Neon y nada debe intentarlo. Los avisos `[warning][aot]` del
  log (proxies, clases de jars multi-release, verificaciones fallidas de clases que la app no usa)
  son normales: esas clases se cargan como siempre.
- **Por qué en la etapa final.** El caché solo vale con la misma build del JDK que lo usa, y si no
  coincide la JVM lo ignora sin fallar. `jdk:25-ubuntu` y `jdk:25-distroless` no garantizan la
  misma build.
- **Por qué sin `--launcher`.** El caché solo admite jars en el classpath. `extract --layers` sin
  `--launcher` deja `app.jar` con un `Class-Path` hacia `lib/`, y las capas siguen igual.
  `app.aot` es una capa más, que cambia en cada commit.
- **Qué hay que mantener.** Un placeholder nuevo sin default en `application.yaml` va también como
  `-D` en el `RUN` de entrenamiento, o el build falla. Un bean que se conecte a algo durante el
  refresh rompe el build o lo cuelga: los clientes de Gemini, Google, Telegram y las tasas son
  perezosos, y tienen que seguir siéndolo.
- **El contexto del build.** Es la **raíz del repo**, no `deployment/`. El `.dockerignore` de la
  raíz es una **lista de lo permitido** (`gradlew`, `gradle/`, `build.gradle`, `settings.gradle`,
  `src/`), que además excluye los dos yaml sin versionar (`application-local.yaml` y
  `application-prod.yaml`). Un archivo nuevo que el build necesite fuera de esas rutas hay que
  agregarlo ahí, o el `COPY` falla.
- **Un repositorio fuera de Maven Central.** `openpdf` llega del repositorio de Jaspersoft
  (`jaspersoft.jfrog.io`), filtrado en `build.gradle` a ese módulo (FIN-209): `jasperreports-pdf` pide
  su fork, que Central no tiene. Si ese host no responde, la compilación falla en Cloud Build y en el
  CI igual que sin red.
- **La imagen base.** Es el Java de Microsoft (`mcr.microsoft.com/openjdk`): compila en
  `jdk:25-ubuntu` y corre en `jdk:25-distroless`. Es una decisión, no la opción por defecto: no se
  cambia por Temurin u otra por tamaño. La distroless **no tiene shell**. El usuario es el `app` que
  ya trae la imagen, y para inspeccionarla se usa `docker export`, no
  `docker run --entrypoint sh`.
- **`freetype` en la distroless.** JasperReports mide el texto con AWT aun en headless, y
  `libfontmanager.so` del JDK enlaza `libfreetype.so.6`, que la distroless no trae: sin ella el PDF
  del resumen se cuelga con `UnsatisfiedLinkError` (FIN-209). Una etapa `librerias-fuentes` del
  `Dockerfile`, sobre `azurelinux/base/core:3.0` (la base de la distroless, misma libc), instala
  `freetype` y la etapa final copia `libfreetype.so.6` y las que esta pide y la distroless no tiene
  (`libpng16`, `libbz2`, `libbrotlidec`, `libbrotlicommon`; `libz` ya está) a `/usr/lib`. Sin
  fontconfig ni fuentes, AWT además falla con `Fontconfig head is null`: `deployment/fontconfig.properties`
  (versión y una secuencia vacía, listado en el `.dockerignore`) se copia a `/app` y la JVM lo lee con
  `-Dsun.awt.fontconfig`, el mismo flag en el `RUN` de entrenamiento y en el `ENTRYPOINT`. Las fuentes
  del PDF siguen dentro del jar: no se instala ninguna del sistema. Si el JDK de la distroless cambia
  lo que enlaza `libfontmanager.so`, se revisa con `docker export` y `readelf -d`. Se comprueba
  levantando la imagen y pidiendo `GET /api/reports/summary/pdf`: responde 200 con un PDF y el log no
  trae `UnsatisfiedLinkError`.

Medido el 22-10-2026 en local, con `docker run --cpus 1 --memory 512m` contra la base local; el
arranque es el `process running for` de la línea `Started FinanceappBkApplication`, tres corridas.
El tamaño es `docker save <imagen> | gzip -c | wc -c`:

| | Arranque | Tamaño comprimido |
|---|---|---|
| Sin caché | 19,4 a 21,2 s | 237,5 MB |
| Con caché | 10,3 a 10,4 s | 255,9 MB |

Los 18 MB de más se descargan en una fracción de segundo dentro de la región. Las cifras absolutas
dependen de la máquina y del método: en FA-45 la imagen sin caché arrancó en 9,9 a 12,1 s en otra
máquina y midió 158,5 MB sin dejar escrito cómo; lo que vale es la comparación con el mismo método.

Para comprobar que el caché se usa, se arranca con `-e JAVA_TOOL_OPTIONS=-XX:AOTMode=on`: con
`on`, la JVM aborta si no puede usar el caché, en vez de ignorarlo en silencio.

### Artifact Registry

Repositorio `cloud-run-source-deploy` en `europe-west1`, la misma región del servicio: la descarga
de la imagen hacia Cloud Run no sale de la región. Tiene una política de limpieza que **conserva
solo la versión más reciente** (FA-46): unos 227 MB comprimida (medido el 05-10-2026), dentro de los 0,5 GB gratuitos. El caché AOT
(FIN-20) le suma unos 18 MB.

```powershell
gcloud artifacts repositories describe cloud-run-source-deploy --location europe-west1   # tamaño y política
```

La limpieza corre una vez al día, así que tras un despliegue la versión anterior puede durar unas
horas.

### Crear el disparador (una vez)

La cuenta del disparador es la misma del servicio, `financeapp@` (decisión de FA-48). Además de
`run.admin` e `iam.serviceAccountUser`, necesita publicar imágenes y escribir los logs del build:

```powershell
$p = gcloud config get project
$sa = "serviceAccount:financeapp@$p.iam.gserviceaccount.com"
gcloud projects add-iam-policy-binding $p --member=$sa --role=roles/artifactregistry.writer
gcloud projects add-iam-policy-binding $p --member=$sa --role=roles/logging.logWriter
```

En la consola, **Cloud Build → Activadores → Crear activador**:

| Campo | Valor |
|---|---|
| Región | `europe-west1` |
| Evento | Enviar a una rama |
| Repositorio | `oscargabriel/financeapp-bk` (la primera vez, *Conectar repositorio* con GitHub) |
| Rama | `^main$` |
| Configuración | Archivo de configuración de Cloud Build, ubicación *Repositorio*, `deployment/cloudbuild.yaml` |
| Cuenta de servicio | `financeapp@<proyecto>.iam.gserviceaccount.com` |

Comprobar que quedó: `gcloud builds triggers list --region europe-west1`.

### Desplegar

Lo normal es mergear a `main`. A mano, solo en una emergencia, porque despliega lo que haya en la
copia local y no lo que está en `main`:

```powershell
gcloud builds submit --config deployment/cloudbuild.yaml --region europe-west1 `
  --substitutions=SHORT_SHA=$(git rev-parse --short HEAD) `
  --service-account="projects/$p/serviceAccounts/financeapp@$p.iam.gserviceaccount.com"
```

#### Verificar tras cada despliegue

También tras un merge a `main`, cuando el build termina. Es un único request, `GET /api/status` con
la Basic, desde la colección de Bruno (`bruno/system/status.yml`). Desde la raíz del repo, en una
consola interactiva de PowerShell (`Get-Credential` no funciona con `!`):

```powershell
$servicio = gcloud run services describe financeapp-bk-git --region europe-west1 --format='value(status.url)'
$c = Get-Credential -Message "Basic de prod"
Push-Location bruno
bru run system/status.yml --env prod --env-var "host=$servicio" --env-var "basicUser=$($c.UserName)" --env-var "basicPass=$($c.GetNetworkCredential().Password)"
Pop-Location
Remove-Variable c
```

La URL la da `gcloud` para la revisión activa y la Basic se pide en el momento, así que ninguna
queda en el historial. `bru` sale distinto de 0 si el request falla o si no se cumple alguna de las
tres aserciones: 200, `status: UP` y `services.postgres: UP`. Es solo ese request por decisión del
epic FIN-13 (18-10-2026): sin login ni requests de `demo@`, para que no falle cuando se quite la demo
y no gaste peticiones del plan gratuito de Cloud Run. El mismo comando está en la sección
*Ambientes* de `bruno/opencollection.yml`.

### Revertir

Como solo se conserva una imagen, **revertir es revertir el commit en `main`** y dejar que el
pipeline reconstruya. Con escala a 0, cada arranque en frío vuelve a descargar la imagen de la
revisión, así que pasar el tráfico a una revisión cuya imagen ya se borró deja el servicio sin
poder arrancar.

Solo en las horas siguientes a un despliegue, mientras la limpieza no haya borrado la imagen
anterior, se puede devolver el tráfico a la revisión previa:

```powershell
gcloud run revisions list --service financeapp-bk-git --region europe-west1
gcloud run services update-traffic financeapp-bk-git --region europe-west1 --to-revisions=<revisión>=100
```

Eso fija el tráfico en esa revisión: los despliegues siguientes ya no lo reciben hasta volver con
`gcloud run services update-traffic financeapp-bk-git --region europe-west1 --to-latest`.

## Secretos y configuración del servicio

Los valores nunca se escriben aquí ni en ningún archivo del repo. El proyecto de GCP es el de
`gcloud config get project`.

### Secretos

Todos en Secret Manager, montados como variables de entorno con la versión `latest`.
`application.yaml` los lee **sin default**: si falta uno, la app no arranca (verificado en FA-48 con
la imagen de `deployment/Dockerfile`, ver abajo).

Solo van aquí los valores que dan acceso por sí mismos. El nivel gratuito de Secret Manager cubre
6 versiones activas, y son exactamente estos seis: el 21-10-2026 el host, el puerto, la base, el
rol de Neon y el usuario de la Basic pasaron a texto plano (ver la tabla siguiente), porque sin la
contraseña no abren nada y cada versión de más costaba 0,06 USD al mes. Un secreto nuevo sale del
nivel gratuito.

| Secreto | Variable | Propiedad de `application.yaml` | Qué es |
|---|---|---|---|
| `db-password` | `DB_PASSWORD` | `spring.r2dbc.password` | Contraseña del rol de Neon con el que se conecta la app |
| `jwt-secret` | `JWT_SECRET` | `spring.security.jwt.secret` | Clave HS256 de los tokens. 32 bytes o más, o `JwtConfig` aborta el arranque |
| `basic-password` | `BASIC_PASSWORD` | `spring.security.basic.password` | Contraseña de la credencial compartida de `/auth/*` y `/status`. En blanco la app no arranca, y en `prod` exige al menos 32 bytes en UTF-8 (o `SecurityConfig` aborta el arranque) |
| `gemini-api-key` | `GEMINI_API_KEY` | `asistente.gemini.api-key` | Key de Google AI Studio para el asistente (FA-77). Hoy es la misma que la de local (decisión del 10-10-2026, FA-100) |
| `telegram-bot-token` | `TELEGRAM_BOT_TOKEN` | `telegram.bot-token` | Token del bot que entrega @BotFather (FIN-89). Creado el 17-10-2026 (FIN-134) |
| `telegram-webhook-secret` | `TELEGRAM_WEBHOOK_SECRET` | `telegram.webhook-secret` | Secreto con el que Telegram autentica cada update del webhook: 32 a 256 caracteres de `A-Z`, `a-z`, `0-9`, `_` y `-`, o `SecurityConfig` aborta el arranque (FIN-89). Creado el 17-10-2026 (FIN-134) |

Comparadas el 17-10-2026 (FIN-134) con `application.yaml` de `0ab5e6f`: el servicio tiene las doce
propiedades sin default (las ocho de los entonces secretos que lo son, más `SPRING_PROFILES_ACTIVE`,
`CORS_ALLOWED_ORIGINS`, `GEMINI_MODEL` y `GOOGLE_CLIENT_ID` de la siguiente), y también `DB_HOST`,
`DB_PORT` y `DB_NAME`, que tienen default pero apuntarían a `localhost`. Ningún `@Value` del código
pide otra sin default. Una propiedad sin default nueva se agrega al servicio **antes** del merge que
la trae: `gcloud run services update` crea una revisión con la imagen vigente, que no la lee y
arranca igual.

Si falta cualquiera de estas variables, la revisión no arranca y el log dice
`Could not resolve placeholder '<VARIABLE>'`. Con `DB_USERNAME` y `DB_PASSWORD` pasa lo mismo, aunque
`STARTUP_DB_CHECK_ENABLED` esté en `false` (FA-53).

Producción y local **no deben** compartir `JWT_SECRET` ni la credencial Basic: así un token emitido
en local no vale en producción, y quien tenga la Basic de desarrollo no puede registrarse en
producción.

### Variables en texto plano

| Variable | Valor | Por qué |
|---|---|---|
| `SPRING_PROFILES_ACTIVE` | `prod` | La imagen ya lo trae; el servicio lo repite |
| `DB_HOST` | Host **directo** de Neon, sin `-pooler` (FA-44) | Host de `spring.r2dbc.url`. Secreto hasta el 21-10-2026 |
| `DB_PORT` | `5432` | Puerto de `spring.r2dbc.url`. Secreto hasta el 21-10-2026 |
| `DB_NAME` | Base de Neon | Base de `spring.r2dbc.url`. Secreto hasta el 21-10-2026 |
| `DB_USERNAME` | Rol de Neon con el que se conecta la app | `spring.r2dbc.username`, sin default. Secreto hasta el 21-10-2026 |
| `BASIC_USERNAME` | Usuario de la credencial compartida de `/auth/*` y `/status` | `spring.security.basic.username`, sin default; en blanco la app no arranca. Secreto hasta el 21-10-2026 |
| `CORS_ALLOWED_ORIGINS` | `*` | Provisional mientras no haya frontend (26-09-2026). Se reemplaza en FA-65 |
| `GEMINI_MODEL` | `gemini-3.5-flash-lite` | Elegido en FA-100 (10-10-2026): el de la prueba contra Gemini real de FA-101. Desde FIN-164 (24-10-2026) el local usa el mismo: 3.1 daba 503 y colas de hasta 39 s. El asistente solo elige una de tres funciones y extrae sus argumentos; `gemini-3.5-flash` quedó descartado por costo. Cambiarlo no requiere desplegar |
| `GOOGLE_CLIENT_ID` | El ID del OAuth Client *Aplicación web* de Google Cloud Console, con `https://financeapp-fr.vercel.app` como origen autorizado | El mismo que usa el front (FIN-52). Es público, pero va sin default: con uno ajeno la app aceptaría tokens de otro cliente. El *Client secret* de ese cliente no se usa y no se guarda. Definido el 17-10-2026 (FIN-134) |
| `TELEGRAM_BOT_USERNAME` | El usuario del bot sin `@` (el que entregó @BotFather; 5 a 32 caracteres de `A-Za-z0-9_`) | `telegram.enlace.bot-username`, sin default: la app no arranca sin él (FIN-206). Con él se arma la `url` de `POST /api/users/me/telegram/link` (`https://t.me/<bot>?start=<token>`). Es público, pero va en el servicio y no en el repo. Se agrega **antes** del merge que trae la propiedad, como toda propiedad sin default |
| `GEMINI_TIMEOUT` | `30s` | Tope de toda la llamada a Gemini, con el reintento incluido (FIN-164); el default de `application.yaml` también es 30 s desde entonces. FIN-113: con varios archivos en un mensaje, el default de 20 s que tenía antes se quedaba corto. Definido el 17-10-2026 (FIN-134). Medido el 17-10-2026 con `gemini-3.1-flash-lite`: casi todos responden entre 2 y 16 s, pero dos recibos con una nota de voz llegaron una vez a los 20 s (502), y una nota WebM sola tardó 25 s en el peor de tres intentos (`docs/verificaciones-manuales.md`). Cambiarlo no requiere desplegar |

`GOOGLE_PROVEEDOR` no se define: vale `google` por defecto, y el stub de `bruno/auth-google/` no
existe con el perfil `prod` aunque se pida (FIN-52).

`ASISTENTE_PROVEEDOR` no se define: vale `gemini` por defecto, y el stub de `bruno/` no existe con el
perfil `prod` aunque se pida (FA-77).

`TELEGRAM_PROVEEDOR` no se define: vale `telegram` por defecto, y el stub de `bruno/telegram/` no
existe con el perfil `prod` aunque se pida (FIN-89).

`REGISTRO_ADMITIDOS_ENABLED` tampoco se define: vale `true` por defecto, y el registro queda
restringido a la lista de *Correos admitidos* (FA-103). Para abrirlo a cualquiera, se define en
`false` en el servicio, sin desplegar.

`LOGIN_INTENTOS_MAX_FALLOS`, `LOGIN_INTENTOS_VENTANA`, `LOGIN_INTENTOS_MAX_ENTRADAS`,
`LOGIN_INTENTOS_MAX_FALLOS_IP` y `LOGIN_INTENTOS_VENTANA_IP` tampoco se definen: valen `5`, `15m`,
`10000`, `30` y `15m` por defecto, y fijan los límites de intentos del login: cuántos fallos del
mismo correo e IP bloquean, en cuánto tiempo se cuentan (y cuánto dura el bloqueo desde el último),
cuántas entradas recuerda cada uno de los dos mapas en memoria (el de pares correo+IP y el de IPs),
cuántos fallos desde la misma IP bloquean sin importar el correo y en qué ventana se cuentan. Se
ajustan en el servicio, sin desplegar; las ventanas llevan el formato de `Duration` de Spring
(`15m`, `900s`). Un valor menor que 1 en cualquiera de los límites numéricos, o una ventana de cero o
negativa, impide que la revisión arranque.

`ASISTENTE_MAX_IMAGENES` tampoco se define: vale `3` por defecto, y es cuántas imágenes admite un
mensaje del chat web, además de un audio (FIN-113). Se ajusta en el servicio tras probar con el
usuario, sin desplegar. Un valor menor que 1 impide que la revisión arranque.

`GEMINI_TIMEOUT_INTENTO` tampoco se define: vale `15s` por defecto, y es el tope de cada uno de los
dos intentos a Gemini (FIN-164). Se ajusta en el servicio, sin desplegar, si las corridas con varios
archivos se cortan seguido.

`ASISTENTE_CONVERSACION_VENCE` tampoco se define: vale `10m` por defecto, y es cuánto espera el
asistente la respuesta a una aclaración de alta antes de olvidarla (FIN-136). Se ajusta en el
servicio sin desplegar, con el formato de `Duration` de Spring (`30m`, `90s`). Un valor de cero o
negativo impide que la revisión arranque. La tabla que la guarda,
`finance.assistant_conversations`, la crea `schema.sql`.

`TELEGRAM_ENLACE_VIGENCIA` tampoco se define: vale `10m` por defecto, y es cuánto sirve el enlace
que pide `POST /api/users/me/telegram/link` (FIN-206). Se ajusta en el servicio sin desplegar, con
el formato de `Duration` de Spring (`15m`, `90s`). Un valor de cero o negativo impide que la
revisión arranque. La tabla que guarda los pedidos, `finance.telegram_link_requests`, y el índice
parcial de `users.phone` los crea `schema.sql`.

El resto de propiedades (`DB_SSL_MODE`, `DB_POOL_MAX_ACQUIRE_TIME`, `DB_STATEMENT_TIMEOUT`, `JWT_EXPIRATION`, `APP_TIMEZONE`, `STARTUP_DB_CHECK_*`,
`GEMINI_BASE_URL`, `GOOGLE_JWKS_URI`, `GOOGLE_TIMEOUT`, `TELEGRAM_BASE_URL`,
`TELEGRAM_TIMEOUT`…)
usa el default de `application.yaml`.

### Rotar un secreto

Cloud Run resuelve `latest` al arrancar cada instancia, así que rotar es agregar una versión y
forzar una revisión nueva. El orden importa: la versión anterior se deshabilita **después** de
comprobar que la nueva funciona, para poder volver atrás.

```powershell
# 1. Versión nueva. El valor va a un archivo temporal sin salto de línea: un "\n" final
#    terminaría dentro del secreto (y en la contraseña o la clave).
$tmp = New-TemporaryFile
Set-Content -Path $tmp -Value '<valor nuevo>' -NoNewline
gcloud secrets versions add <secreto> --data-file=$tmp
Remove-Item $tmp

# 2. Revisión nueva para que las instancias tomen la versión nueva.
gcloud run services update financeapp-bk-git --region europe-west1 --update-labels=rotado=<AAAAMMDD>

# 3. Verificar como en «Desplegar» > «Verificar tras cada despliegue»: 200 y status UP.

# 4. Deshabilitar la versión anterior (se puede volver a habilitar; destroy no).
gcloud secrets versions list <secreto>
gcloud secrets versions disable <n> --secret=<secreto>
```

Con escala a 0, una instancia que arranque entre el paso 1 y el 2 ya toma la versión nueva: no
agregues una versión que todavía no quieras usar.

Lo propio de cada uno:

- **`jwt-secret`**: invalida todos los tokens emitidos; cada usuario vuelve a hacer login. Valor
  nuevo al azar de 32 bytes o más, por ejemplo `openssl rand -base64 48`. Nunca el de local.
- **`basic-password`** (y `BASIC_USERNAME`, si cambia también): actualizar después el entorno
  `prod` de la app de Bruno (`basicUser` / `basicPass`) y cualquier cliente que la use. Sin la Basic
  nadie puede registrarse ni hacer login.
  En el paso 3, `Get-Credential` se responde con la Basic nueva.
- **`db-password`**: se cambia **primero en Neon** (Roles → reset password), después se agrega la
  versión y se fuerza la revisión enseguida: entre los dos pasos la app no puede abrir conexiones
  nuevas. Actualizar también `application-prod.yaml` en local.
- **`DB_HOST`, `DB_PORT`, `DB_NAME`, `DB_USERNAME`**: no son secretos; solo cambian si se mueve la
  base de proyecto o de rol en Neon, con `gcloud run services update --update-env-vars`.
- **`gemini-api-key`**: la key nueva se genera en Google AI Studio. Hoy producción y local comparten
  la misma (FA-100): comparten cuota, el uso no se distingue y revocarla corta las dos, así que al
  rotarla se actualizan también `application-local.yaml` y `application-prod.yaml`. La vieja se borra
  en AI Studio después del paso 3, comprobando además un `POST /api/assistant/messages` real:
  deshabilitar la versión del secreto no revoca la key.
- **`telegram-bot-token`**: el token nuevo se pide a @BotFather con `/revoke`, que invalida el viejo en
  el acto: el bot no puede responder entre ese momento y el paso 2. El webhook registrado sigue
  valiendo con el token nuevo. En el paso 3 se comprueba con `getWebhookInfo` (ver *Webhook de
  Telegram*) y mandándole un mensaje al bot.
- **`telegram-webhook-secret`**: hay que volver a registrar el webhook con el secreto nuevo **justo
  después del paso 2**: entre los dos, Telegram sigue mandando el viejo y cada update recibe 401.
  Telegram los reintenta, así que no se pierden si el registro se hace enseguida.

### Webhook de Telegram

Telegram entrega los mensajes del bot en `POST /api/telegram/webhook` (FIN-89). El webhook se
registra a mano una vez, después del primer despliegue con FIN-89; la app no lo registra al arrancar.
Los secretos y el webhook se crearon en FIN-134 (17-10-2026); esta sección queda para recrearlos.

Crear los dos secretos y enlazarlos al servicio, **antes** de desplegar FIN-89. En PowerShell 7
(`pwsh`): Windows PowerShell 5 no tiene `ToHexString`, y su `Set-Content` escribe con otra
codificación. **El formato del secreto lo valida la app al arrancar**: en FIN-134 el primer valor no
lo cumplía y la revisión del merge no arrancó (el log dice «telegram.webhook-secret tiene que tener
entre 32 y 256 caracteres…»). El tráfico se quedó en la revisión anterior; se corrigió agregando una
versión nueva del secreto y reintentando el build (`gcloud builds retry <id> --region europe-west1`).

```powershell
# El token lo entrega @BotFather (/newbot). El secreto se genera al azar: 64 caracteres hexadecimales,
# dentro del alfabeto que Telegram acepta.
$tmp = New-TemporaryFile
Set-Content -Path $tmp -Value (Read-Host -MaskInput 'Token del bot') -NoNewline
gcloud secrets create telegram-bot-token --data-file=$tmp
Set-Content -Path $tmp -Value ([Convert]::ToHexString([Security.Cryptography.RandomNumberGenerator]::GetBytes(32)).ToLower()) -NoNewline
gcloud secrets create telegram-webhook-secret --data-file=$tmp
Remove-Item $tmp

gcloud run services update financeapp-bk-git --region europe-west1 `
    --update-secrets=TELEGRAM_BOT_TOKEN=telegram-bot-token:latest,TELEGRAM_WEBHOOK_SECRET=telegram-webhook-secret:latest
```

Registrar el webhook y comprobarlo. Los valores se leen de Secret Manager a variables de la sesión,
para que ni el token ni el secreto queden en el historial de la terminal:

```powershell
$token = gcloud secrets versions access latest --secret=telegram-bot-token
$secreto = gcloud secrets versions access latest --secret=telegram-webhook-secret
$servicio = gcloud run services describe financeapp-bk-git --region europe-west1 --format='value(status.url)'

$registro = @{ url = "$servicio/api/telegram/webhook"; secret_token = $secreto } | ConvertTo-Json
Invoke-RestMethod -Method Post -Uri "https://api.telegram.org/bot$token/setWebhook" `
    -ContentType 'application/json' -Body $registro

# url tiene que ser la del servicio; pending_update_count y last_error_message dicen si los updates
# fallan (un 401 aqui es un secreto que no coincide con el del servicio).
Invoke-RestMethod -Uri "https://api.telegram.org/bot$token/getWebhookInfo" | Select-Object -ExpandProperty result

Remove-Variable token, secreto, registro
```

Mandarle un mensaje al bot desde Telegram: tiene que responder que el chat no está vinculado.

Para quitar el webhook (al revertir FIN-89, por ejemplo, la ruta queda respondiendo 401 y Telegram
reintentaría cada update):

```powershell
$token = gcloud secrets versions access latest --secret=telegram-bot-token
Invoke-RestMethod -Method Post -Uri "https://api.telegram.org/bot$token/deleteWebhook"
Remove-Variable token
```

### Cuenta de servicio

El servicio corre con `financeapp@<proyecto>.iam.gserviceaccount.com`, con
`roles/secretmanager.secretAccessor`, `roles/run.admin` y `roles/iam.serviceAccountUser` sobre todo
el proyecto. Es una decisión (FA-48, 04-10-2026): una sola cuenta para todo, administrada por el
usuario.

El precio: si la app se compromete, quien la controle puede leer **cualquier** secreto del proyecto
y redesplegar servicios, no solo leer sus nueve credenciales. La alternativa descartada era una cuenta
de ejecución con `secretAccessor` solo sobre esos secretos y otra de despliegue con los roles
de Run.

### Escalado

De 0 a 1 instancia, fijado tanto en el servicio como en la revisión. Cloud Run aplica el menor de
los dos, así que si alguna vez difieren, manda el más bajo. El pool R2DBC abre hasta 10 conexiones
por instancia: 1 × 10 frente a las 901 de `max_connections` de Neon. Si sube el máximo de
instancias, rehacer esa cuenta aquí y en `application.yaml`.

El pool espera una conexión libre como mucho 5 s (`DB_POOL_MAX_ACQUIRE_TIME`) y la base corta cada
sentencia a los 30 s (`DB_STATEMENT_TIMEOUT`); los dos valores llevan unidad (`5s`, `30s`), porque
un número solo se lee como milisegundos (`30` corta a los 30 ms). Las dos fallan con el 500 de siempre y el log nombra
el motivo: `sin conexion libre del pool en max-acquire-time` o `sentencia cortada por
statement_timeout`. Se cambian en el servicio sin redesplegar. `0` en `DB_STATEMENT_TIMEOUT` apaga el
corte y un negativo impide arrancar (Postgres lo rechaza al abrir la conexión); un negativo en
`DB_POOL_MAX_ACQUIRE_TIME` deja la espera sin tope. El pool no reintenta la adquisición
(`acquire-retry: 0`), así que ese tope es la espera entera. Si un Neon que tarda más de 3 s en
despertar empieza a dar 500 en la primera petición, `SPRING_R2DBC_POOL_ACQUIRE_RETRY=1` en el
servicio devuelve el reintento sin redesplegar.

El límite de intentos del login cuenta **por instancia** y en memoria: con más de una instancia el
tope se multiplica, y un reinicio, un despliegue o un arranque en frío borra el conteo. Si sube el
máximo de instancias, hay que decidir si ese límite sigue valiendo o necesita un almacén compartido.
La IP con que cuenta es el **último** valor de `X-Forwarded-For`, el que agrega Cloud Run; eso vale
mientras el servicio se alcance directo por su URL. Con un balanceador delante, el último valor sería
el del balanceador, todos los clientes compartirían IP y el límite quedaría solo por correo.

Con mínimo 0, el primer request tras unos minutos sin uso paga el arranque en frío de la JVM y,
si Neon también se suspendió, el de la base. El caché AOT de la imagen acorta el de la JVM: ver
[La imagen](#la-imagen).
