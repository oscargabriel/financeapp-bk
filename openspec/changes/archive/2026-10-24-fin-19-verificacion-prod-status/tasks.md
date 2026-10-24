# Tasks

Sin código Java ni requests nuevos: la verificación de cada tarea es leer el archivo resultante y,
al final, la colección en `local` y el comando contra producción. El comando es el de la sección
*Decisions* de `design.md`, copiado tal cual.

## 1. Ambiente `prod` de Bruno

Skills: `bruno-cli`.

- [x] 1.1 `bruno/environments/prod.yml`: quitar `userId` (con su comentario de FA-15) y
  `testUserEmail`/`testUserPassword` (con su comentario de login en prod). Ajustar el comentario de
  `basicUser`/`basicPass` (hoy dice «auth/ y system/») a que solo los usa `system/status.yml`, y el
  de cabecera para que diga que `prod` solo corre ese request. Verificación: el archivo declara solo
  `host`, `baseUrl`, `basicUser` y `basicPass`, y `bru run system/status.yml --env prod --env-var
  host=http://localhost:9 --env-var basicUser=x --env-var basicPass=y` desde `bruno/` sigue
  ejecutando 1 request (falla por conexión, como en la comprobación de `design.md`).
- [x] 1.2 `bruno/opencollection.yml`, sección `## Ambientes` (líneas 31-51 de `docs`): en `prod`,
  decir que contra producción solo se corre `system/status.yml` —sin login ni datos de `demo@`, para
  que no falle cuando se quite la demo y no gaste peticiones del plan gratuito de Cloud Run (FIN-13,
  18-10-2026)— en vez de «`system/` es de solo lectura». El párrafo de secretos de `prod` nombra solo
  `host`, `basicUser` y `basicPass`, y el bloque de código pasa a ser el comando de `design.md`
  (reemplaza `bru run system -r --env prod …`). La viñeta de `local` con perfil `prod` no cambia.
  Verificación: el comando del archivo coincide carácter a carácter con el de `design.md`.

## 2. `docs/despliegue.md`

Sin skills de dominio.

- [x] 2.1 «Desplegar» (línea 379): agregar, después del bloque de `gcloud builds submit`, el paso
  «Verificar tras cada despliegue» (también tras un merge a `main`, cuando el build termina) con el
  comando de `design.md`, qué exige (200, `status: UP`, `services.postgres: UP`) y por qué es solo
  ese request (la decisión de FIN-13). Verificación: el comando coincide con el de
  `bruno/opencollection.yml`.
- [x] 2.2 «Rotar un secreto», paso 3 (línea 511): reemplazar el comentario por una remisión a
  «Verificar tras cada despliegue» de «Desplegar», sin copiar el comando. En la viñeta de
  `basic-password` (línea 525), agregar que en el paso 3 `Get-Credential` se responde con la Basic
  nueva. Verificación: `grep -n "bru run" docs/despliegue.md` da una sola línea.

## 3. Verificación

- [x] 3.1 `pwsh -NoProfile -File .claude/scripts/verificar-bruno.ps1 -RecargarDatos` en verde, con
  los conteos reales: ningún request cambia de comportamiento en `local`.
- [x] 3.2 `.\gradlew.bat build` en verde con el conteo de tests (no cambia código; se corre porque
  cierra toda etapa).
- [x] 3.3 El comando no se corre contra producción en este change (decisión del usuario,
  24-10-2026): basta lo validado en local. Cubren `system/status.yml` en verde dentro de la
  colección de 3.1 y la comprobación de 1.1, en la que `--env prod` carga y ejecuta 1 request.

## Workflow follow-up

- Archivar el change en la rama y entregar (pasos 7 a 9 de `tareas-jira`).
