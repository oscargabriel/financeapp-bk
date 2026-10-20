## 1. Verificación sobre el commit que se promueve

Sin skills de dominio: no toca código. La rama `feature/fin-142-promover-dev-a-main` sale de `d4f93fa` y, hasta el grupo 5, solo tiene este change sin commitear.

- [x] 1.1 `gradlew build --rerun-tasks` sobre `d4f93fa` (`git log origin/dev -1` lo confirma; si `dev` avanzó, se para y se pregunta). Se verifica con el conteo real de tests (0 fallos, 0 errores) y la cobertura de línea y rama
- [x] 1.2 `pwsh -NoProfile -File .claude/scripts/verificar-bruno.ps1 -RecargarDatos` sobre el mismo commit. Se verifica con requests, tests y assertions en verde, ningún omitido (código 5) y las cuentas cuadradas de `check-saldos.sql`

## 2. Scripts de Neon, ensayados

Se escriben en `%TEMP%\fin142\`, partiendo de los de FIN-134 en `%TEMP%\fin134\` si siguen ahí (`conexion.ps1`, `1-esquema.ps1`, `2-demo.ps1`, `3-comparar.ps1`, `generar-plano.ps1`, `ensayar-plano.ps1`, `6-produccion.ps1`); si no, desde los bloques de `docs/despliegue.md` (*Conectarse*, *Crear la base desde cero*, *La demo en Neon*, *Comparar Neon con el esquema esperado*). Leen los archivos del repo en `d4f93fa`.

- [x] 2.1 `conexion.ps1` (Secret Manager o, con `-Ensayo <base>`, una base local), `1-recrear.ps1` (confirmación `RECREAR`, `DROP SCHEMA finance CASCADE`, `schema.sql`, `seed.sql`, la tasa USD→COP de ExchangeRate-API, `demo-data.sql`, la consulta de datos de prueba de *Crear la base desde cero* y `check-saldos.sql`, todo con `ON_ERROR_STOP`) y `2-comparar.ps1` (el bloque de comparación con `$hasta = '20261018_01'`, contra el PostgreSQL 18 local si Docker no corre). Ensayo de `1-recrear.ps1` contra una base local desechable `fin142-ensayo`, desde Bash con `pwsh -File`. Se verifica con la salida sin errores: 9 monedas, 22 categorías semilla, una tasa, `de_prueba` en 0, `demo@` con sus cuentas y movimientos, ninguna cuenta descuadrada y `finance.assistant_conversations` presente
- [x] 2.2 Versión para el editor SQL de Neon, por si el usuario la usa como en FIN-134: `demo-data.sql` pasado a SQL plano con `psql -e -o NUL` sobre una base desechable y sin el `SELECT … AS dominio` del `\gset` (`generar-plano.ps1`), y la consulta de saldos sin el `DO`. Ensayo del SQL plano sobre una base con solo esquema, semilla y tasa. Se verifica con los mismos conteos del 2.1; después se borran las bases de ensayo
- [x] 2.3 `3-produccion.ps1`: con la Basic de Secret Manager sin imprimirla, `GET /api/status`; login de `demo@` (`claveDePrueba123`), `GET /api/reports/home` y `GET /api/reports/transactions?from=<hoy menos 12 meses>&to=<hoy>` (la demo tiene movimientos en USD repartidos en esos meses), mostrando solo el status, las claves del cuerpo y si los movimientos convertidos traen `originalAmount` y `originalCurrencyCode`. Se verifica leyéndolo contra la app local de `d4f93fa` con `-Base http://localhost:8080` (usuario `dev@`): status 200 y las claves esperadas

## 3. Neon recreado antes del merge (usuario)

La sesión da los comandos; el usuario los corre. Ningún valor se escribe en el chat ni en el repo.

- [x] 3.1 El usuario toma el snapshot en la consola de Neon (*Backup & Restore → Create snapshot*) y corre `1-recrear.ps1` contra Neon, o el SQL del 2.2 en el editor. Se verifica con la salida sin errores: los conteos del 2.1 y 0 cuentas descuadradas. Si omite el snapshot, se anota
- [x] 3.2 `2-comparar.ps1` con `$hasta = '20261018_01'`. Se verifica con `sin diferencias` y el número de líneas de cada lado

## 4. Merge, despliegue y pruebas contra producción

- [x] 4.1 `gh pr create --base main --head dev` con las tareas que entran (FIN-139, FIN-136, FIN-137, FIN-98, FIN-64 y el registro de FIN-134), Neon recreado y sin cambios de configuración del servicio. Se verifica con la URL del PR. No se mergea
- [x] 4.2 El usuario mergea. Se verifica con `gcloud builds list --region europe-west1 --limit 1` en `SUCCESS` y `gcloud run revisions list --service financeapp-bk-git --region europe-west1` con la revisión activa en el `commit-sha` del merge y el 100 % del tráfico
- [x] 4.3 El usuario corre `3-produccion.ps1` contra el servicio. Se verifica con `/api/status` 200 `{"status":"UP",…}`, `/reports/home` 200 y `/reports/transactions` 200 con `originalAmount` y `originalCurrencyCode` en los movimientos convertidos de `demo@`

## 5. Repositorio y entrega

Sin skills de dominio: solo documentación. Rama `feature/fin-142-promover-dev-a-main`, la misma del change.

- [x] 5.1 `docs/despliegue.md`: «Estado al» (líneas 6 a 11) con el PR, el commit del merge, el build y la revisión, y Neon recreado con `schema.sql` de `d4f93fa` hasta `20261018_01`; la fila del registro (línea 232) reemplazada por la recreación de FIN-142 (commit, tasa, demo antes del merge, snapshot o su ausencia, conteos y comparación), y el párrafo de debajo (líneas 235 a 238) con el registro de FIN-134 entre los que quedaron sin efecto; `$hasta = '20261018_01'` en la línea 139 y en la 238. Se verifica con `git diff docs/despliegue.md` y `grep -n "20261017_02" docs/despliegue.md`, que solo queda en la mención de FIN-134
- [x] 5.2 Verificación del PR final: `gradlew build` y `verificar-bruno.ps1 -RecargarDatos` en verde. Se verifica con los conteos reales (`bru run . -r --env local` dentro del script)

## Workflow follow-up

- Archivar el change en `feature/fin-142-promover-dev-a-main` antes del PR del 5.2, y entregar con `entregar.md`.
