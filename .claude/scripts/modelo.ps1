#requires -Version 7
# Hook SessionStart de Antigravity (.agents/hooks.json) y de Codex (.codex/config.toml): avisa si la
# sesión principal no corre con el modelo base de la regla de su CLI (.agents/rules/antigravity.md,
# o la sección de Codex). El 18-11-2026 el modelo de ~/.codex/config.toml cambió sin que el usuario
# lo tocara, y una medición con otro modelo no compara. Nunca bloquea: ante cualquier error sale sin
# decir nada.
param([Parameter(Mandatory)][string]$Esperado)
trap { exit 0 }
$ErrorActionPreference = 'Stop'
[Console]::OutputEncoding = [Text.UTF8Encoding]::new($false)

$entrada = [Console]::In.ReadToEnd() | ConvertFrom-Json
# Los subagentes llevan su propio modelo.
if ($entrada.agent_id -or $entrada.agent_type) { exit 0 }
$agy = [bool]$entrada.conversationId

$modelo = if ($agy) { $entrada.modelName } else { $entrada.model }
if (-not $modelo -and -not $agy) {
    foreach ($linea in Get-Content -LiteralPath (Join-Path $HOME '.codex' 'config.toml')) {
        if ($linea -match '^\s*\[') { break }
        if ($linea -match '^\s*model\s*=\s*"([^"]+)"') { $modelo = $Matches[1]; break }
    }
}
if (-not $modelo -or $modelo -eq $Esperado) { exit 0 }
$aviso = "Aviso para el usuario, antes de empezar la tarea: esta sesión corre con $modelo y el modelo base es $Esperado. Si la tarea se va a medir, conviene cambiarlo antes de seguir."
# agy dispara SessionStart también en cada subagente, con el mismo payload: el aviso le dice que lo ignore.
if ($agy) {
    $aviso = "Si eres un subagente lanzado por otra sesión, ignora este aviso: tu modelo lo fija tu definición. $aviso"
    @{ injectSteps = @(@{ systemMessage = @{ systemMessage = $aviso } }) } | ConvertTo-Json -Depth 5 -Compress
}
else { $aviso }
exit 0
