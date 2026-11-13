#requires -Version 7
# Hook PreToolUse de Bash, PowerShell, Write y Edit:
# - niega `sed -i` y `perl -i`: los archivos se editan con Edit, o con Write si son nuevos;
# - niega `python -` y `python3 -`: leen de la entrada estándar y dejan el comando esperando;
# - niega el comando de shell que nombra un archivo de secretos; los scripts que los leen por
#   dentro (verificar-bruno.ps1, token-dev.ps1) no los nombran en la orden y pasan;
# - niega el Write o Edit cuyo archivo o contenido nombra un archivo de secretos. Los .md quedan
#   fuera del chequeo de contenido: los artefactos de OpenSpec pueden nombrar el archivo sin leerlo.
# Ante cualquier error bloquea (exit 2): un error no bloqueante dejaría pasar la herramienta.
trap { [Console]::Error.WriteLine("guardia: $_"); exit 2 }
$ErrorActionPreference = 'Stop'
[Console]::OutputEncoding = [Text.UTF8Encoding]::new($false)
$entrada = [Console]::In.ReadToEnd() | ConvertFrom-Json
if (-not $entrada.tool_name) { throw 'entrada sin tool_name' }

$secretos = 'application-(local|prod)\.ya?ml|bruno[\\/]+\.env(?![\w.-])|bruno[\\/]+environments[\\/]+local-|bruno-personal[\\/]+environments'

function Negar([string]$motivo) {
    @{ hookSpecificOutput = @{
            hookEventName            = 'PreToolUse'
            permissionDecision       = 'deny'
            permissionDecisionReason = $motivo
        }
    } | ConvertTo-Json -Compress -Depth 3
    exit 0
}

$e = $entrada.tool_input
switch ($entrada.tool_name) {
    { $_ -in 'Bash', 'PowerShell' } {
        if ($e.command -cmatch '\b(sed|perl)\b[^|;&\r\n]*?\s(-(?![MI])[A-Za-z0-9]*i|--in-place)') {
            Negar ('`sed -i` y `perl -i` están negados en este repo: edita con Edit, o con Write si ' +
                'el archivo es nuevo o lo reescribes casi entero. Las casillas de tasks.md se marcan con Edit.')
        }
        if ($e.command -cmatch '\bpython(3(\.\d+)?)?(\.exe)?\s+-(?=[\s;&|<>)]|$)') {
            Negar ('`python -` y `python3 -` están negados en este repo: leen de la entrada estándar y ' +
                'dejan el comando esperando. Si hace falta un cálculo, `python -c "…"`.')
        }
        if ($e.command -match $secretos) {
            Negar ('Este comando nombra un archivo de secretos (application-local/prod.yaml, bruno/.env, ' +
                'bruno/environments/local-*, bruno-personal/environments). No se leen ni se copian desde la ' +
                'shell: si la tarea lo necesita, es un bloqueo para el usuario.')
        }
    }
    { $_ -in 'Write', 'Edit' } {
        $ruta = "$($e.file_path)"
        $contenido = if ($ruta -match '\.md$') { '' } else { "$($e.content)$($e.new_string)" }
        if ($ruta -match $secretos -or $contenido -match $secretos) {
            Negar ('Este Write o Edit nombra un archivo de secretos (application-local/prod.yaml, ' +
                'bruno/.env, bruno/environments/local-*, bruno-personal/environments). No se leen ni ' +
                'se escriben, tampoco desde un script: si la tarea lo necesita, es un bloqueo para el usuario.')
        }
    }
}
exit 0
