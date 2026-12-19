---
trigger: model_decision
description: "Base de datos. Leer antes de leer o editar: docs/database/**, src/main/java/**/adapter/out/persistence/**, bruno/**."
---
<!-- Espejo de .claude/rules/base-de-datos.md: al editar la regla en el repo, actualiza también esta copia en el mismo commit (sync.ps1 estado marca si difieren). -->

# Base de datos

No hay Flyway ni `schema.sql` en el arranque: el esquema se crea a mano desde `docs/database/`.
**Es una decisión, no una pendiente** ([por qué](../../docs/database/modelo-datos.md#por-qué-no-hay-flyway)).
Su precio es el doble apunte: cada cambio va en `schema.sql` **y** como update en
`docs/database/update/`, que empieza en el archivo de línea base (`*_linea_base.sql`, FIN-312), y
después se corre la comparación de esquemas de ese documento. **Un cambio
en `schema.sql` o `seed.sql` no rompe la suite: rompe `bru run`.** El escenario de la colección es
`docs/database/test-data.sql`, con fechas relativas al mes en curso. Toda la base local se carga con:

```powershell
psql -U postgres -d financeapp -f docs/database/cargar-datos-local.sql
```

Front, back y desarrollador comparten la base local y se separan por usuario; cada script borra y
recrea solo lo suyo ([Datos locales](../../docs/database/modelo-datos.md#datos-locales)). **Nadie entra como
`prueba@` para probar a mano**: le cambiaría los totales a la colección. Para eso está `dev@`.

Las carpetas de `bruno/` que modifican datos sembrados (`pending/`, `auth/`, `telegram/`,
`affiliations/`, `shares/`, `affiliate-balances/`, `pending-batch/`, `pending-approve-batch/`,
`pending-installments/`, `shared-plan/`) **solo pasan con `test-data.sql` recién cargado**; `-RecargarDatos` lo hace. Las que
afilian o comparten entran con usuarios sembrados, no registran los suyos. El alta solo acepta los
correos de `registration_allowlist`: un request de alta nuevo en `bruno/` usa `@bruno.local`, o
recibe 403.

El front **por ahora solo lee**, así que recargar la demo está permitido; cuando empiece a crear o
modificar datos, la recarga se acuerda antes. **Un `update/` que modifique tablas reinicia los datos
locales**: se corre `cargar-datos-local.sql`, el encabezado del update lo dice y el PR lo destaca.
En Neon no aplica.

**En Neon no se carga el escenario de Bruno y la base no se recrea**: cada promoción aplica los
`update/` pendientes, con un snapshot antes, y sus datos se conservan. Por eso un `update/` se
escribe pensando en las filas que ya existen. Su encabezado dice si va antes o después del despliegue
de su app. La recreación del 24-11-2026 (FIN-312) fue una excepción del usuario y la regla sigue.
Procedimiento: [docs/despliegue.md](../../docs/despliegue.md#base-de-datos-neon).

En Bruno, las credenciales de `prod.yml` viven en el almacén cifrado de Bruno (nunca en `.env` ni
con `{{process.env}}`). **Contra producción nunca se corre la colección entera**: escribe en Neon.

Para Postgres local y Neon, usar `psql -w` con `%APPDATA%\postgresql\pgpass.conf` (no intentar leer
claves de `application-local.yaml`). Los scripts pensados para el editor SQL de Neon van en SQL
plano, sin metacomandos (`\set`, `\if`) ni bloques `DO $$`. En scripts de PowerShell que pasen la
salida de `pg_dump` o `psql` por pipe, forzar UTF-8 (`[Console]::OutputEncoding` y
`PGCLIENTENCODING=UTF8`).
