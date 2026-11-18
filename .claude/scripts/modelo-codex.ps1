#requires -Version 7
# Hook SessionStart de Codex (.codex/config.toml): avisa si la sesión principal no corre con el
# modelo base que fija la tabla de *Cómo se lanza cada pieza según el agente* de AGENTS.md. El
# 18-11-2026 el modelo de ~/.codex/config.toml cambió sin que el usuario lo tocara, y una medición
# con otro modelo no compara. Nunca bloquea: ante cualquier error sale sin decir nada.
param([Parameter(Mandatory)][string]$Esperado)
trap { exit 0 }
$ErrorActionPreference = 'Stop'
[Console]::OutputEncoding = [Text.UTF8Encoding]::new($false)

$entrada = [Console]::In.ReadToEnd() | ConvertFrom-Json
# Los subagentes llevan su propio modelo (.codex/agents/<x>.toml).
if ($entrada.agent_id -or $entrada.agent_type) { exit 0 }

$modelo = $entrada.model
if (-not $modelo) {
    foreach ($linea in Get-Content -LiteralPath (Join-Path $HOME '.codex' 'config.toml')) {
        if ($linea -match '^\s*\[') { break }
        if ($linea -match '^\s*model\s*=\s*"([^"]+)"') { $modelo = $Matches[1]; break }
    }
}
if ($modelo -and $modelo -ne $Esperado) {
    "Aviso para el usuario, antes de empezar la tarea: esta sesión corre con $modelo y el modelo base de Codex es $Esperado. Si la tarea se va a medir, conviene cambiarlo antes de seguir."
}
exit 0
