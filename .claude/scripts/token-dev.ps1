# Uso: token-dev.ps1
# Escribe en stdout solo el JWT de dev@financeapp.local contra la app local en el 8081, el de los
# agentes, para las verificaciones manuales del probador: T=$(pwsh -NoProfile -File
# .claude/scripts/token-dev.ps1). La credencial Basic y la clave salen de bruno/.env, que los
# agentes no pueden leer; ninguna se escribe en la salida. La clave de dev@ es TEST_USER_PASSWORD:
# demo-data.sql y test-data.sql le ponen a todas sus cuentas el mismo hash.
# Codigos: 0 bien, 2 bruno/.env ausente o incompleto, 3 login fallido.
[CmdletBinding()]
param()
$ErrorActionPreference = 'Stop'

# Fijo y sin parametro: el permiso corre sin pregunta, y en el 8080 (del usuario) o el 8082 (del
# probador del front) la credencial y la clave irian a una app ajena.
$puerto = 8081
$repo = (Resolve-Path (Join-Path $PSScriptRoot '..\..')).Path

# A stderr: stdout es solo el token, para que $(...) no capture otra cosa.
function Salir([int]$codigo, [string]$mensaje) {
    [Console]::Error.WriteLine("token-dev: $mensaje")
    exit $codigo
}

$archivo = Join-Path $repo 'bruno\.env'
if (-not (Test-Path $archivo)) { Salir 2 'no existe bruno/.env (se copia de bruno/.env.sample).' }
# Con las reglas de dotenv.parse (16.x), que es como bru lee este archivo: si no, el token saldria
# con otra clave que la de la coleccion. Entre comillas el valor va tal cual; sin ellas, se corta
# en el primer # y se recortan los espacios.
$lineaDotenv = '(?m)^\s*(?:export\s+)?([\w.-]+)(?:\s*=\s*?|:\s+?)(\s*''(?:\\''|[^''])*''|\s*"(?:\\"|[^"])*"|\s*`(?:\\`|[^`])*`|[^#\r\n]+)?\s*(?:#.*)?$'
$contenido = (Get-Content $archivo -Raw) -replace '\r\n?', "`n"
$valores = @{}
foreach ($m in [regex]::Matches($contenido, $lineaDotenv)) {
    $valor = $m.Groups[2].Value.Trim()
    $comilla = if ($valor) { $valor[0] }
    $valor = $valor -replace '(?m)^([''"`])([\s\S]*)\1$', '$2'
    if ($comilla -eq '"') { $valor = $valor.Replace('\n', "`n").Replace('\r', "`r") }
    $valores[$m.Groups[1].Value] = $valor
}
$faltan = @('BASIC_USERNAME', 'BASIC_PASSWORD', 'TEST_USER_PASSWORD') | Where-Object { -not $valores[$_] }
if ($faltan) { Salir 2 "bruno/.env no tiene valor para $($faltan -join ', ')." }

$basic = [Convert]::ToBase64String([Text.Encoding]::UTF8.GetBytes(
    "$($valores.BASIC_USERNAME):$($valores.BASIC_PASSWORD)"))
$cuerpo = @{ email = 'dev@financeapp.local'; password = $valores.TEST_USER_PASSWORD } | ConvertTo-Json -Compress

# Sin el mensaje de la excepcion ni el cuerpo de la respuesta: solo el estado HTTP.
try {
    $respuesta = Invoke-RestMethod -Method Post -Uri "http://localhost:$puerto/api/auth/login" `
        -Headers @{ Authorization = "Basic $basic" } -ContentType 'application/json' -Body $cuerpo -TimeoutSec 15
} catch {
    $estado = [int]$_.Exception.Response.StatusCode
    if (-not $estado) { Salir 3 "la app no responde en el $puerto." }
    if ($estado -eq 401) {
        Salir 3 ("el login respondio 401: revisar BASIC_* y TEST_USER_PASSWORD de bruno/.env y que " +
            'dev@ este cargado (demo-data.sql con u = 1).')
    }
    Salir 3 "el login respondio $estado."
}

$token = $respuesta.accessToken
if (-not $token -or $token.Split('.').Count -ne 3) { Salir 3 'el login respondio sin un JWT en accessToken.' }
$token
