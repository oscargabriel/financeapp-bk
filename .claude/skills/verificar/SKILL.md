---
name: verificar
description: >
  Use when finishing any Java code change in financeapp-bk, when the user asks to verify the
  build ("/verificar", "verifica el build", "corre los tests"), or before declaring a task
  complete: runs the Gradle build (full suite plus the coverage threshold) and the Bruno
  collection, and reports real counts. Runs in the `verificador` subagent, which only reports: fixing a red
  result is the caller's job, after which it invokes this skill again. Skip when the user
  explicitly asks to skip verification.
context: fork
agent: verificador
background: false
metadata:
  ajustes: Gradle del proyecto, sin checkstyle (el proyecto no tiene linter), con Bruno; corre en el subagente verificador (Haiku) y solo reporta
---

# Verificar — build verde antes de terminar

Corre las dos capas de verificación del proyecto y reporta el resultado con conteos. Es la
evidencia que respalda dar una tarea por terminada. Las dos van juntas: Gradle no tiene base y solo
Bruno ejerce el SQL y la base real.

Esta skill corre en el subagente `verificador`, que no ve la conversación que la invocó. En Claude,
el frontmatter la lanza ahí sola. En Antigravity, la sesión que verifica lanza el subagente
`verificador` con el pedido de seguir `.claude/skills/verificar/SKILL.md` y devolver su reporte, y no
corre estos comandos por su cuenta. Tu trabajo es correr y reportar; no edites archivos ni intentes arreglar un
fallo.

## 1. Una orden

```powershell
pwsh -NoProfile -File .claude/scripts/verificar.ps1
```

Corre en serie Gradle, `conteo-tests.ps1` y Bruno (abajo, lo que hace cada uno) e imprime el reporte
del paso 3, una línea por herramienta, y de lo que falló sus líneas de error. La salida completa de
cada paso queda en `$env:TEMP\verificar-financeapp-bk\`. Con código cambiado tarda unos 13 minutos
(Gradle entero, 6 min 46 s, y Bruno, unos 6,5; el 26-11-2026), más que el tope de 10 minutos de una
orden en primer plano. Se espera una vez:

- En Claude, con `run_in_background` y esperando el aviso de que terminó, sin timeout ni consultas
  a su salida mientras corre.
- En Antigravity pasa sola a segundo plano y avisa al terminar. Sin `NotificationTimeoutSeconds`,
  que la despierta mientras sigue corriendo, y sin consultar mientras tanto.
- Sus pasos no se lanzan por separado ni en paralelo: cada orden larga despierta a quien la espera.

Código 0: todo en verde; 1: algo falló, y el reporte dice qué.

## 2. Qué corre

### Gradle

```powershell
.\gradlew.bat build
```

`build`, no `test`: el umbral de cobertura lo exige `jacocoTestCoverageVerification`, colgado de
`check`. No usar `-x test` ni banderas que omitan verificación. Este proyecto **no tiene checkstyle
ni linter**: no se reporta un paso de lint que no existe.

### Bruno

`verificar.ps1` llama al script que valida el entorno, levanta la app, corre la colección y la
apaga:

```powershell
pwsh -NoProfile -File .claude/scripts/verificar-bruno.ps1 -RecargarDatos
```

No levantes la app a mano ni corras `bru run` suelto para verificar: si en el puerto hay una app
apuntando a Neon, la colección y la recarga de `test-data.sql` escriben en producción (FA-61). El
script se detiene con código 2 antes de tocar nada si:

- **El puerto está ocupado.** Corrido por un agente, el script usa el 8081 (la tabla de *Puertos*
  de `AGENTS.md`): ahí la app de la rama levanta y `bru` recibe `host` y `baseUrl` con ese puerto.
  Nunca matar el proceso que lo ocupa: suele ser la app de otra sesión de este repo.
  `verificar.ps1` repite Bruno una vez en el 8083 y deja en el reporte el PID y el proceso del
  puerto ocupado, que se dicen. Si el 8083 también está ocupado, se corre `verificar.ps1 -Puerto <n>`
  con otro libre fuera de esa tabla (nunca el 8080, el 8082, el 4200 ni el 4201). No pases `host=`
  ni `baseUrl=`: el puerto ya los fija y el script se detiene con código 2.
- **La base resuelta no es `localhost/financeapp`.** Mira `application-local.yaml` junto con las
  variables `DB_*` y `SPRING_R2DBC_URL` de la terminal. Reporta cuál variable o línea apunta a
  otra parte; no las limpies ni edites el archivo.

`-RecargarDatos` carga el escenario de `test-data.sql` antes de correr. Fuera de `verificar`,
`verificar-bruno.ps1` se corre suelto: `-Objetivo transactions` corre una sola carpeta, y cada
argumento `nombre=valor` llega a `bru` como `--env-var`.

Código 3: la app no arrancó, arrancó en otro puerto que el validado o no se pudo apagar, y el
script muestra el final del log o el puerto en que quedó. Los códigos 4, 5 y 6 solo salen con `bru`
en verde: 4, cuentas con el saldo descuadrado (`check-saldos.sql`); 5, `bru` omitió requests, casi
siempre un archivo de `bruno/` que no pudo leer, y el script los nombra con su error (FIN-85). El 5
también sale si `bru` no dejó su reporte JSON. 6, la limpieza de refresh tokens no hizo lo esperado
(`check-refresh-tokens.sql`, FIN-51), que solo corre con `-RecargarDatos` y sin `-Objetivo`. Un request omitido es un escenario sin verificar:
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

`verificar.ps1` imprime esas líneas. Las tres primeras salen de `conteo-tests.ps1`, después del
build: suma los XML de `build/test-results/test/` y lee la cobertura del XML de JaCoCo, con las
mismas clases que mide el umbral. Si Gradle falló antes de los tests, dice que no hay resultados de
esta corrida en vez de contar los XML de otra. La de Bruno sale de la tabla resumen de
`verificar-bruno.ps1`. No se cuenta con otro script, ni con `node -e`, `pwsh -Command` o una tubería
sobre los XML.

## 4. Si falla

Igual se reporta en el formato del paso 3, con lo que haya corrido, y además lo que
`verificar.ps1` muestra debajo del reporte para cada paso que falló:

- Los tests fallidos, con su clase, método y la primera línea del mensaje, como los lista
  `conteo-tests.ps1`; el stacktrace, si hace falta, del XML de su clase en `build/test-results/test/`.
- Los requests de Bruno que fallaron, con la aserción.
- El código de salida de `verificar-bruno.ps1` y, para 3, 4, 5 o 6, lo que el script mostró: el
  final del log, las cuentas descuadradas, los archivos omitidos con su error o las filas de
  `refresh_tokens` de más o de menos.
- Si la cobertura quedó bajo el umbral, el contador (`lines` o `branches`), el ratio real y el
  mínimo.

No arregles ni vuelvas a correr para ver si pasa: quien te invocó arregla y vuelve a invocar
`verificar`. Mientras siga en rojo la tarea no está terminada; el reporte lo dice así.

## Escaneo de dependencias

Opcional, solo si se pide: `references/escaneo-dependencias.md`.
