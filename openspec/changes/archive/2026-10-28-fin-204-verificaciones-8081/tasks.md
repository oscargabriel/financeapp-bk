# Tasks

Todas las tareas editan `docs/verificaciones-manuales.md`. Ningún grupo nombra skills de dominio.
Los comandos de `servidores.ps1` se escriben como
`pwsh -NoProfile -File .claude/scripts/servidores.ps1 -Levantar …` y `… -Detener`; su log queda en
`build/servidores/back.log`.

## 1. El arranque con `startup.db-check`

- [x] 1.1 *Camino 1* (`:25-43`): el bloque de `:30-32` pasa a `servidores.ps1 -Levantar`, la salida
  esperada (`:37`) dice `port 8081` y se lee en `build/servidores/back.log`, y el camino cierra con
  `-Detener`. Verificar corriendo el bloque tal como queda: el script sale con 0, el log tiene
  `Netty started on port 8081` y ninguna línea de `DatabaseStartupCheck`, y `-Detener` deja el puerto
  libre.
- [x] 1.2 *Camino 2* (`:45-82`): el bloque de `:52-56` pasa a
  `servidores.ps1 -Levantar SPRING_R2DBC_URL=r2dbc:postgresql://localhost:65535/financeapp`, sin el
  `Remove-Item`; se agrega que el script sale con código 3 y no anota nada, así que no hay
  `-Detener`; las comprobaciones de `:71-80` se leen en el log, y `:77` dice `port 8081`. Conservar
  la advertencia de `SPRING_R2DBC_URL` frente a `DB_PORT`. Verificar corriendo el bloque: código 3,
  cuatro `WARN` y el `ERROR` en el log, sin `Netty started`, y sin `build/servidores/estado.json`.

## 2. Los registros contra Gemini

- [x] 2.1 *La corrida* (`:127-135`): el bloque pasa a `servidores.ps1 -Levantar ASISTENTE_PROVEEDOR=gemini`
  (el texto «en un puerto libre» sale), y se agrega que la app se apaga con `-Detener` al terminar
  las corridas que la reutilizan y que «el log de la app» de esta sección y de las siguientes es
  `build/servidores/back.log`. La URL de `:141` pasa al 8081. Verificar con
  `grep -n "8082\|bootRun\|SERVER_PORT" docs/verificaciones-manuales.md` sobre el rango, y corriendo
  `-Levantar ASISTENTE_PROVEEDOR=gemini` y `-Detener` sin mandar mensajes: los dos salen con 0.
- [x] 2.2 Las URLs de *Varios archivos* (`:317`), *Recibos por producto* (`:397`) y *La respuesta a
  una aclaración* (`:447`) pasan al 8081, y «(puerto 8082, `ASISTENTE_PROVEEDOR=gemini`)» de `:442`,
  `:481` y `:512` dice 8081. En *Recibos por producto* (`:392`), `GEMINI_TIMEOUT=30s` se nombra como
  otra variable de `-Levantar`. Verificar con el mismo `grep`.
- [x] 2.3 *El primer mensaje contra Gemini* (`:549-558`): el jar se levanta con `SERVER_PORT=8081`
  (bloque de PowerShell con `$env:SPRING_PROFILES_ACTIVE`, `$env:SERVER_PORT` y
  `$env:ASISTENTE_PROVEEDOR` antes de `java -jar`); el paso 3 sale de la lista numerada como un
  bloque aparte, marcado para que lo corra el usuario, que cierra el proceso que escucha en el 8081
  con `Get-NetTCPConnection -LocalPort 8081 -State Listen`, sin `netstat` ni `taskkill`. Conservar la
  nota del lanzador de `javapath`. Verificar con
  `grep -n "netstat\|taskkill\|8082" docs/verificaciones-manuales.md`: sin resultados.

## 3. El bot de Telegram

- [x] 3.1 *Preparación* (`:596-611`): el paso 2 define `TELEGRAM_BOT_TOKEN` y
  `TELEGRAM_WEBHOOK_SECRET` con `$env:` y levanta con
  `servidores.ps1 -Levantar ASISTENTE_PROVEEDOR=gemini TELEGRAM_PROVEEDOR=telegram` (salen
  `SPRING_PROFILES_ACTIVE`, `SERVER_PORT` y «en un puerto libre»); el túnel de `:605-606` apunta al
  8081. *Al terminar* (`:648-652`) agrega `-Detener` y el log pasa a `build/servidores/back.log`.
  Verificar con `grep -n "8082\|bootRun\|SERVER_PORT" docs/verificaciones-manuales.md`: solo queda
  `SERVER_PORT` del jar de 2.3.

## 4. Verificación

- [x] 4.1 `grep -n "8082\|netstat\|taskkill\|bootRun" docs/verificaciones-manuales.md` sin
  resultados, y `AGENTS.md` sin cambios en `git diff --stat`.
- [x] 4.2 `gradlew build` y `bru run . -r --env local` (con `verificar`), con los conteos reales.

## Workflow follow-up

- Archivar el change en la rama y entregar con el paso 8 de `tareas-jira`.
