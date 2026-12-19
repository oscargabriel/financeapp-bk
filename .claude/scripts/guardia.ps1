#requires -Version 7
# Hook PreToolUse de Claude Code (Bash, PowerShell, Write, Edit), de Antigravity (run_command,
# read_file, write_file, edit_file) y de Codex (Bash, apply_patch):
# - niega `sed -i` y `perl -i`: los archivos se editan con la herramienta de edición;
# - niega `python -` y `python3 -`: leen de la entrada estándar y dejan el comando esperando;
# - niega el comando de shell que nombra un archivo de secretos o `bruno-personal`; los scripts que
#   los leen por dentro (verificar-bruno.ps1, token-dev.ps1) no los nombran en la orden y pasan;
# - niega la edición cuyo archivo o contenido nombra un archivo de secretos. Los .md quedan fuera
#   del chequeo de contenido: los artefactos de OpenSpec pueden nombrar el archivo sin leerlo;
# - niega en psql lo que ejecuta comandos o toca archivos (`\!`, `COPY`, `pg_read_file`…), también
#   dentro de los `-f` y de lo que incluyen;
# - en Antigravity, niega además leer un archivo de secretos: allí no hay `deny` por patrón.
# En Antigravity la entrada llega en `toolCall` (`name` y `args`) y se lleva a los mismos campos. Para
# dejar pasar no se escribe nada: cualquier salida, incluso `{}`, la toma como respuesta.
# En Codex la edición llega como un patch en `tool_input.command`: las rutas salen de sus líneas
# `*** Add/Update/Delete File:` y `*** Move to:`, y el contenido de sus líneas `+`.
# Ante cualquier error bloquea (exit 2): un error no bloqueante dejaría pasar la herramienta.
trap { [Console]::Error.WriteLine("guardia: $_"); exit 2 }
$ErrorActionPreference = 'Stop'
[Console]::OutputEncoding = [Text.UTF8Encoding]::new($false)
[Console]::InputEncoding = [Text.UTF8Encoding]::new($false)
$entrada = [Console]::In.ReadToEnd() | ConvertFrom-Json
$agy = [bool]$entrada.toolCall
if ($agy) {
    $a = $entrada.toolCall.args
    $nombre = @{ run_command = 'Bash'; read_file = 'Read'; write_file = 'Write'; edit_file = 'Edit' }[$entrada.toolCall.name]
    if (-not $nombre) { exit 0 }
    $entrada = [pscustomobject]@{ tool_name = $nombre; tool_input = [pscustomobject]@{
            command = $a.CommandLine; file_path = $a.Path; content = $a.Content; new_string = $a.Replacement } }
}
if (-not $entrada.tool_name) { throw 'entrada sin tool_name' }

$secretos = 'application-(local|prod)\.ya?ml|bruno[\\/]+\.env(?![\w.-])|bruno[\\/]+environments[\\/]+local-|bruno-personal[\\/]+environments|\.credentials\.json|[\\/]\.codex[\\/]+auth\.json|credential-user-scope|mcp_oauth_tokens\.json'
$lista = 'application-local/prod.yaml, bruno/.env, bruno/environments/local-*, bruno-personal/environments, ' +
    'el .credentials.json de Claude, el auth.json de Codex, el credential-user-scope de Antigravity o ' +
    'el mcp_oauth_tokens.json de agy'

function Negar([string]$motivo) {
    if ($agy) { @{ decision = 'deny'; reason = $motivo } | ConvertTo-Json -Compress; exit 0 }
    @{ hookSpecificOutput = @{
            hookEventName            = 'PreToolUse'
            permissionDecision       = 'deny'
            permissionDecisionReason = $motivo
        }
    } | ConvertTo-Json -Compress -Depth 3
    exit 0
}

function Revisar-Edicion([string]$ruta, [string]$contenido) {
    if ($ruta -match '\.md$') { $contenido = '' }
    if ($ruta -match $secretos -or $contenido -match $secretos) {
        Negar ("Esta edición nombra un archivo de secretos ($lista). No se leen ni se escriben, " +
            'tampoco desde un script: si la tarea lo necesita, es un bloqueo para el usuario.')
    }
}

# psql corre como `postgres`, superusuario de la base local: un `\!`, un `COPY … PROGRAM` o un
# `pg_read_file` ejecutan comandos o leen cualquier archivo, fuera de la guardia y del permiso. Se
# revisan el comando y los `-f`, con los `\i` y `\ir` que incluyen, relativos a la raíz del repo.
$psqlPeligro = '(?i)\\(!|(o|out|w|write|copy|setenv)\b|gx?\s*\|)|\b(program|pg_read_file|pg_read_binary_file|pg_ls_dir|pg_stat_file|lo_import|lo_export|copy|dblink\w*)\b|\balter\s+system\b'

function Revisar-Psql([string]$comando) {
    if ($comando -notmatch '(?i)\bpsql(\.exe)?\b') { return }
    $raiz = Split-Path (Split-Path $PSScriptRoot)
    $pendientes = [Collections.Generic.Queue[string]]::new()
    $textos = @($comando)
    foreach ($m in [regex]::Matches($comando, '(?:^|\s)(?:-f\s*|--file=)(["'']?)([^\s"'']+)\1')) {
        $pendientes.Enqueue([IO.Path]::GetFullPath($m.Groups[2].Value, $raiz))
    }
    $vistos = [Collections.Generic.HashSet[string]]::new([StringComparer]::OrdinalIgnoreCase)
    while ($pendientes.Count -gt 0 -and $vistos.Count -lt 50) {
        $archivo = $pendientes.Dequeue()
        if (-not $vistos.Add($archivo) -or -not (Test-Path -LiteralPath $archivo -PathType Leaf)) { continue }
        $texto = [IO.File]::ReadAllText($archivo)
        $textos += $texto
        foreach ($m in [regex]::Matches($texto, '(?im)^\s*\\(i|include|ir|include_relative)\s+(["'']?)([^\s"'']+)\2')) {
            $base = if ($m.Groups[1].Value -in 'ir', 'include_relative') { Split-Path $archivo } else { $raiz }
            $pendientes.Enqueue([IO.Path]::GetFullPath($m.Groups[3].Value, $base))
        }
    }
    foreach ($t in $textos) {
        if ($t -match $psqlPeligro) {
            Negar ("psql con ``$($Matches[0])``: en la base local corre como superusuario, y eso ejecuta comandos " +
                'o lee y escribe archivos fuera de la guardia (`\!`, `\o`, `\w`, `\copy`, `\g |`, `COPY`, ' +
                '`PROGRAM`, `pg_read_file`, `lo_import`, `ALTER SYSTEM`). Se consulta con SQL normal; si la ' +
                'tarea lo necesita, es un bloqueo para el usuario.')
        }
    }
}

$e = $entrada.tool_input
$comando = "$($e.command)"
if ($entrada.tool_name -eq 'apply_patch' -or $comando -match '^\s*\*\*\* Begin Patch') {
    $ruta = ''; $contenido = [Text.StringBuilder]::new()
    foreach ($l in $comando -split '\r?\n') {
        if ($l -match '^\*\*\* (Add|Update|Delete) File: (.+)$' -or $l -match '^\*\*\* (Move) to: (.+)$') {
            if ($ruta) { Revisar-Edicion $ruta $contenido.ToString() }
            $ruta = $Matches[2].Trim(); $contenido.Clear() | Out-Null
        }
        elseif ($l.StartsWith('+')) { $contenido.AppendLine($l.Substring(1)) | Out-Null }
    }
    if ($ruta) { Revisar-Edicion $ruta $contenido.ToString() }
    exit 0
}
switch ($entrada.tool_name) {
    { $_ -in 'Bash', 'PowerShell' } {
        if ($comando -cmatch '\b(sed|perl)\b[^|;&\r\n]*?\s(-(?![MI])[A-Za-z0-9]*i|--in-place)') {
            Negar ('`sed -i` y `perl -i` están negados en este repo: los archivos se editan con la ' +
                'herramienta de edición. Las casillas de tasks.md también.')
        }
        if ($comando -cmatch '\bpython(3(\.\d+)?)?(\.exe)?\s+-(?=[\s;&|<>)]|$)') {
            Negar ('`python -` y `python3 -` están negados en este repo: leen de la entrada estándar y ' +
                'dejan el comando esperando. Si hace falta un cálculo, `python -c "…"`.')
        }
        if ($comando -match $secretos) {
            Negar ("Este comando nombra un archivo de secretos ($lista). No se leen ni se copian desde " +
                'la shell: si la tarea lo necesita, es un bloqueo para el usuario.')
        }
        if ($comando -match 'bruno-personal') {
            Negar ('La shell no toca `bruno-personal/`: sus requests se leen y se editan con las ' +
                'herramientas de archivo, y `bru` no corre contra esa colección.')
        }
        Revisar-Psql $comando
    }
    { $_ -in 'Write', 'Edit' } { Revisar-Edicion "$($e.file_path)" "$($e.content)$($e.new_string)" }
    'Read' {
        if ("$($e.file_path)" -match $secretos) {
            Negar ("Este archivo tiene secretos ($lista). No se lee: si la tarea lo necesita, es un " +
                'bloqueo para el usuario.')
        }
    }
}
exit 0
