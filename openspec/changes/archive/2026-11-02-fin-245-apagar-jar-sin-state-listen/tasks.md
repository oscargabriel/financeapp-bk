# Tasks

Cambio de documentación sin cambio de comportamiento (`skip_specs: true`). Todo el trabajo cae en
`docs/verificaciones-manuales.md`, sección *El primer mensaje contra Gemini*, paso 3. Sin `design.md`:
el criterio lo fija la tarea, no hay alternativas que decidir.

## 1. El bloque que apaga el jar

Sin skills de dominio.

- [x] 1.1 En `docs/verificaciones-manuales.md`, reemplazar el bloque del paso 3 por el de abajo, con el
  criterio de `QuienEscucha` de `.claude/scripts/servidores.ps1`. Conservar el texto que dice que este
  paso lo corre el usuario y agregar una frase con el porqué: hay builds de Windows que dan otro estado
  al socket que escucha, por eso no se filtra por `-State Listen`. Verificación: `grep -n "State Listen"
  docs/verificaciones-manuales.md` no devuelve nada y el bloque sigue teniendo `Stop-Process`.

  ```powershell
  Get-NetTCPConnection -LocalPort 8081 -ErrorAction SilentlyContinue |
      Where-Object { $_.RemotePort -eq 0 -and $_.RemoteAddress -in '0.0.0.0', '::' -and $_.OwningProcess -ne 0 -and $_.State -ne 'Bound' } |
      Select-Object -First 1 -ExpandProperty OwningProcess |
      ForEach-Object { Stop-Process -Id $_ -Force }
  ```

- [x] 1.2 Comprobar el filtro contra una app real, sin cerrar nada a mano: `pwsh -NoProfile -File
  .claude/scripts/servidores.ps1 -Levantar`, correr el bloque de 1.1 **sin** su última línea (la del
  `Stop-Process`, que un agente no corre) y sin el `|` que la precede, y comparar el PID que devuelve
  con el `pid` de `build/servidores/estado.json`. Tienen que coincidir. Apagar con `servidores.ps1
  -Detener`. Si el 8081 está ocupado, el script sale con código 2: no se cierra lo ajeno, se reporta.

Tras `code-review`, el bloque del documento lleva además `-PassThru` en el `Stop-Process`: sin salida,
no cerró nada, y el fallo deja de ser silencioso. Esa opción no se ejecutó, porque un agente no cierra
procesos.

## 2. Verificación

- [x] 2.1 `gradlew build` y `bru run . -r --env local` (con la skill `verificar`), con los conteos
  reales. Cubre el segundo criterio de la tarea; el cambio no toca una capa con tests, ver
  `proposal.md`.

## Workflow follow-up

- Archivar el change en la misma rama antes de abrir el PR.
