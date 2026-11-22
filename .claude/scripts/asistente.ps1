# Uso: asistente.ps1 [-Mensaje '<texto>'] [-Archivo <ruta> ...] [-Rechazar <grupo> ...] [-Limpiar]
#                    [-LogCompleto] [-Tope <n>]
# Habla con el asistente como dev@financeapp.local contra la app de los agentes (el 8081 de
# servidores.ps1), para las verificaciones manuales del probador con el modelo real. En este orden:
# - -Rechazar descarta grupos de pendientes con POST /api/transactions/groups/{id}/reject;
# - -Limpiar borra la aclaracion y el grupo recordado de dev@ en el chat web
#   (finance.assistant_conversations y finance.assistant_pending_groups, canal WEB_CHAT), con psql -w;
# - -Mensaje y -Archivo van en un POST a /api/assistant/messages: JSON si es solo texto, multipart
#   si hay archivos. Imprime el estado, el tiempo, un resumen de la respuesta y las lineas que la
#   app escribio en build\servidores\back.log durante la peticion.
# La conversacion es una por usuario y canal: no hay id que pasar, cada mensaje sigue la anterior
# hasta que se limpia. Entre mensajes seguidos contra Gemini conviene esperar unos 4 s (cuota por minuto).
# Codigos: 0 hubo respuesta HTTP (cualquier estado), 2 validacion, 3 token, app o psql fallaron.
[CmdletBinding()]
param(
    [string]$Mensaje,
    [string[]]$Archivo,
    [guid[]]$Rechazar,
    [switch]$Limpiar,
    [switch]$LogCompleto,
    [int]$Tope = 1500
)
$ErrorActionPreference = 'Stop'
[Console]::OutputEncoding = [Text.UTF8Encoding]::new($false)

# Fijos, los de servidores.ps1: el token de dev@ no debe ir a la app del usuario (8080) ni a la del
# probador del front (8082).
$puerto = 8081
$repo = (Resolve-Path (Join-Path $PSScriptRoot '..\..')).Path
$log = Join-Path $repo 'build\servidores\back.log'
$api = "http://localhost:$puerto/api"

$tipos = @{
    '.jpg' = 'image/jpeg'; '.jpeg' = 'image/jpeg'; '.png' = 'image/png'; '.webp' = 'image/webp'
    '.heic' = 'image/heic'; '.heif' = 'image/heif'; '.ogg' = 'audio/ogg'; '.mp3' = 'audio/mpeg'
    '.wav' = 'audio/wav'; '.aac' = 'audio/aac'; '.flac' = 'audio/flac'; '.webm' = 'audio/webm'
    '.m4a' = 'audio/mp4'; '.mp4' = 'audio/mp4'
}

function Salir([int]$codigo, [string]$mensaje) {
    Write-Host "asistente: $mensaje" -ForegroundColor Red
    exit $codigo
}

function Recortar([string]$texto, [int]$largo) {
    if ($texto.Length -le $largo) { $texto } else { $texto.Substring(0, $largo) + " ... ($($texto.Length) caracteres)" }
}

function LineasDelLog {
    if (Test-Path $log) { @(Get-Content $log -Encoding UTF8) } else { @() }
}

if (-not $Mensaje -and -not $Archivo -and -not $Rechazar -and -not $Limpiar) {
    Salir 2 'nada que hacer: pasa -Mensaje, -Archivo, -Rechazar o -Limpiar.'
}
foreach ($ruta in $Archivo) {
    if (-not (Test-Path $ruta -PathType Leaf)) { Salir 2 "no existe el archivo $ruta." }
    if (-not $tipos[[IO.Path]::GetExtension($ruta).ToLower()]) {
        Salir 2 "$ruta no tiene una extension que el asistente admita ($(($tipos.Keys | Sort-Object) -join ' '))."
    }
}

if ($Rechazar -or $Mensaje -or $Archivo) {
    $token = & pwsh -NoProfile -File (Join-Path $PSScriptRoot 'token-dev.ps1')
    if ($LASTEXITCODE) { exit $LASTEXITCODE }
    $cabeceras = @{ Authorization = "Bearer $token" }
}

foreach ($grupo in $Rechazar) {
    try {
        $r = Invoke-WebRequest -Method Post -Uri "$api/transactions/groups/$grupo/reject" -Headers $cabeceras `
            -SkipHttpErrorCheck -TimeoutSec 30
    } catch { Salir 3 "la app no responde en el $puerto." }
    "rechazo $grupo -> HTTP $($r.StatusCode)$(if ($r.StatusCode -ge 400) { ' ' + (Recortar $r.Content 300) })"
}

if ($Limpiar) {
    # Valores fijos: dev@ y el canal del chat web. Las filas de otros usuarios son de otras sesiones.
    $sql = "with dev as (select id from finance.users where email = 'dev@financeapp.local'), " +
        "a as (delete from finance.assistant_conversations where channel = 'WEB_CHAT' and user_id = (select id from dev) returning 1), " +
        "g as (delete from finance.assistant_pending_groups where channel = 'WEB_CHAT' and user_id = (select id from dev) returning 1) " +
        "select (select count(*) from a) || ' ' || (select count(*) from g)"
    $borradas = & psql -w -U postgres -d financeapp -At -v ON_ERROR_STOP=1 -c $sql 2>&1
    if ($LASTEXITCODE) { Salir 3 "psql fallo: $borradas" }
    $a, $g = "$borradas".Split(' ')
    "limpieza de dev@ (WEB_CHAT): $a aclaracion, $g grupo recordado"
}

if (-not $Mensaje -and -not $Archivo) { exit 0 }

if ($Archivo) {
    $cuerpo = [Net.Http.MultipartFormDataContent]::new()
    if ($Mensaje) {
        $texto = [Net.Http.StringContent]::new($Mensaje, [Text.Encoding]::UTF8)
        $texto.Headers.ContentType = $null
        $cuerpo.Add($texto, 'data')
    }
    foreach ($ruta in $Archivo) {
        $parte = [Net.Http.ByteArrayContent]::new([IO.File]::ReadAllBytes((Resolve-Path $ruta).Path))
        $parte.Headers.ContentType = $tipos[[IO.Path]::GetExtension($ruta).ToLower()]
        $cuerpo.Add($parte, 'file', [IO.Path]::GetFileName($ruta))
    }
    $peticion = @{ Body = $cuerpo }
} else {
    $peticion = @{
        Body        = [Text.Encoding]::UTF8.GetBytes((@{ data = $Mensaje } | ConvertTo-Json -Compress))
        ContentType = 'application/json; charset=utf-8'
    }
}

$desde = (LineasDelLog).Count
$reloj = [Diagnostics.Stopwatch]::StartNew()
try {
    $r = Invoke-WebRequest -Method Post -Uri "$api/assistant/messages" -Headers $cabeceras @peticion `
        -SkipHttpErrorCheck -TimeoutSec 120
} catch { Salir 3 "la app no responde en el $puerto ($($_.Exception.Message))." }
$reloj.Stop()
# La app escribe el log despues de responder.
Start-Sleep -Milliseconds 300

"HTTP $($r.StatusCode)  $($reloj.ElapsedMilliseconds) ms"
$j = try { $r.Content | ConvertFrom-Json } catch { $null }
if ($j.intent) {
    "intent   $($j.intent)"
    "message  $($j.message)"
    if ($j.group) {
        "grupo    $($j.group.id)"
        foreach ($t in $j.group.transactions) {
            $campos = "$($t.number)", $t.type, "$($t.amount) $($t.currencyCode)", "«$($t.description)»", "cuenta=$($t.account)"
            if ($t.destinationAccount) { $campos += "destino=$($t.destinationAccount)" }
            $campos += "categoria=$($t.category)"
            if ($t.plannedInstallmentCount) { $campos += "cuotas=$($t.plannedInstallmentCount)" }
            $campos += $t.status, $t.occurredAt
            "  " + ($campos -join '  ')
        }
    }
    foreach ($extra in 'report', 'balance') {
        if ($j.$extra) { "$extra  $(Recortar ($j.$extra | ConvertTo-Json -Compress -Depth 10) $Tope)" }
    }
} else {
    Recortar "$($r.Content)" $Tope
}

$nuevas = @(LineasDelLog | Select-Object -Skip $desde)
if (-not $LogCompleto) {
    # El perfil local deja org.springframework en DEBUG: cada peticion suma decenas de lineas suyas.
    $nuevas = @($nuevas | Where-Object { $_ -notmatch '^\S+ \S+ \[[^\]]*\] DEBUG\s+(o\.s\.|org\.springframework)' })
}
"--- back.log: $($nuevas.Count) lineas nuevas$(if (-not $LogCompleto) { ' (sin el DEBUG de Spring; -LogCompleto las trae)' })"
$nuevas | ForEach-Object { Recortar $_ 400 }
