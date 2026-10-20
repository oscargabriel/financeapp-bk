---
name: verificar
description: >
  Use when finishing any Java code change in financeapp-bk, when the user asks to verify the
  build ("/verificar", "verifica el build", "corre los tests"), or before declaring a task
  complete: runs the Gradle build (full suite plus the coverage threshold) and the Bruno
  collection, and reports real counts. Runs in a Haiku subagent that only reports: fixing a red
  result is the caller's job, after which it invokes this skill again. Skip when the user
  explicitly asks to skip verification.
context: fork
agent: verificador
background: false
metadata:
  origen: skills-catalogo 2026-10-04
  ajustes: Gradle del proyecto, sin checkstyle (el proyecto no tiene linter), con Bruno; corre en el subagente verificador (Haiku) y solo reporta
---

# Verificar — build verde antes de terminar

Corre las dos capas de verificación del proyecto y reporta el resultado con conteos. Es la
evidencia que respalda dar una tarea por terminada. Las dos van juntas: Gradle no tiene base y solo
Bruno ejerce el SQL y la base real.

Corres en un subagente: no ves la conversación que te invocó. Tu trabajo es correr y reportar; no
edites archivos ni intentes arreglar un fallo.

## 1. Gradle

```powershell
.\gradlew.bat build
```

`build`, no `test`: el umbral de cobertura lo exige `jacocoTestCoverageVerification`, colgado de
`check`. No usar `-x test` ni banderas que omitan verificación. Este proyecto **no tiene checkstyle
ni linter**: no se reporta un paso de lint que no existe.

## 2. Bruno

Desde la raíz del repo, con el script que valida el entorno, levanta la app, corre la colección y
la apaga:

```powershell
pwsh -NoProfile -File .claude/scripts/verificar-bruno.ps1 -RecargarDatos
```

No levantes la app a mano ni corras `bru run` suelto para verificar: si en el puerto hay una app
apuntando a Neon, la colección y la recarga de `test-data.sql` escriben en producción (FA-61). El
script se detiene con código 2 antes de tocar nada si:

- **El puerto de `bruno/environments/local.yml` está ocupado.** Nunca matar el proceso que lo
  ocupa: suele ser la app que usa el front o la del IDE. Vuelve a correr una vez con
  `-Puerto 8081` (o con otro puerto libre): la app de la rama levanta ahí y `bru` recibe `host` y
  `baseUrl` con ese puerto. En el reporte, di el PID y el proceso del puerto ocupado. Con `-Puerto`
  no pases `host=` ni `baseUrl=`: el script se detiene con código 2.
- **La base resuelta no es `localhost/financeapp`.** Mira `application-local.yaml` junto con las
  variables `DB_*` y `SPRING_R2DBC_URL` de la terminal. Reporta cuál variable o línea apunta a
  otra parte; no las limpies ni edites el archivo.

`-RecargarDatos` carga el escenario de `test-data.sql` antes de correr; omítelo solo si el
escenario ya está recién cargado. `-Objetivo transactions` corre una sola carpeta, y cada argumento
`nombre=valor` llega a `bru` como `--env-var`.

Código 3: la app no arrancó, arrancó en otro puerto que el validado o no se pudo apagar, y el
script muestra el final del log o el puerto en que quedó. Los códigos 4 y 5 solo salen con `bru` en
verde: 4, cuentas con el saldo descuadrado (`check-saldos.sql`); 5, `bru` omitió requests, casi
siempre un archivo de `bruno/` que no pudo leer, y el script los nombra con su error (FIN-85). El 5
también sale si `bru` no dejó su reporte JSON. Un request omitido es un escenario sin verificar:
se corrige el archivo, no se reporta como verde. Cualquier otro código distinto de 0 es el de
`bru`. Si `bru` no está en el PATH (FA-39) o la app no levanta, es un bloqueo que se reporta, no un
paso que se omite.

## 3. Reportar

Siempre en este formato, con números tomados de la salida:

```
Tests: X pasados, Y fallidos, Z omitidos (total N)
Cobertura de línea: P % (umbral 85 %)
Cobertura de rama: Q % (umbral 90 %)
Bruno: R/R requests, T/T tests, A/A aserciones
Build: SUCCESS | FAILURE
```

Si la salida de Gradle no trae el conteo, leer `build/test-results/test/*.xml` (atributos `tests`,
`failures`, `errors`, `skipped`). La cobertura está en `build/reports/jacoco/test/`.

## 4. Si falla

Igual se reporta en el formato del paso 3, con lo que haya corrido, y además:

- Los tests fallidos, con su clase, método y aserción o stacktrace resumido (de
  `build/test-results/test/*.xml` si la salida no alcanza).
- Los requests de Bruno que fallaron, con la aserción.
- El código de salida de `verificar-bruno.ps1` y, para 3, 4 o 5, lo que el script mostró: el final
  del log, las cuentas descuadradas o los archivos omitidos con su error.
- Si la cobertura quedó bajo el umbral, el contador (`lines` o `branches`), el ratio real y el
  mínimo.

No arregles ni vuelvas a correr para ver si pasa: quien te invocó arregla y vuelve a invocar
`verificar`. Mientras siga en rojo la tarea no está terminada; el reporte lo dice así.

## Escaneo de dependencias (opcional — OWASP A06)

Correr SOLO cuando el usuario lo pida o al agregar dependencias nuevas, no en cada verificación (la
primera corrida descarga la base NVD y tarda varios minutos). Requiere el plugin
`org.owasp.dependencycheck` en `build.gradle`:

```
.\gradlew.bat dependencyCheckAnalyze
```

(umbral en el build script: `dependencyCheck { failBuildOnCVSS = 7 }`)

- Para corridas frecuentes, configurar una API key de NVD (`nvd.api.key`); sin ella el rate limit
  hace la actualización muy lenta.
- Reportar: dependencias con CVEs ≥ 7, versión afectada y versión corregida sugerida.
- Los falsos positivos se suprimen con un `suppression.xml` referenciado en la config del plugin.
