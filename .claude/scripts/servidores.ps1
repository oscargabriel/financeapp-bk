# Uso: servidores.ps1 -Levantar [NOMBRE=valor ...] | -Detener
# Levanta la app de esta rama en el 8081 con el perfil local, para las verificaciones manuales del
# probador, y la detiene. Los puertos son fijos por quien levanta: 8080 del usuario (IDE o bootRun a
# mano), 8081 de los agentes de este repo, 8082 y 4201 del probador del front.
# La app hereda las variables de la terminal y cada NOMBRE=valor (ASISTENTE_PROVEEDOR=gemini y las
# demas que pida la verificacion), salvo SPRING_PROFILES_ACTIVE y SERVER_PORT, que fija el script.
# Anota el PID que escucha en build\servidores\estado.json, y -Detener cierra solo ese, con su arbol:
# los agentes no tienen permiso para taskkill ni Stop-Process y este script no cierra procesos ajenos.
# Codigos: 0 bien, 2 validacion (puerto ocupado, ya levantada, nada anotado), 3 arranque o apagado.
[CmdletBinding()]
param(
    [Parameter(Mandatory, ParameterSetName = 'Levantar')][switch]$Levantar,
    [Parameter(Mandatory, ParameterSetName = 'Detener')][switch]$Detener,
    [Parameter(ParameterSetName = 'Levantar')][int]$TiempoArranque = 180,
    [Parameter(ParameterSetName = 'Levantar', ValueFromRemainingArguments)][string[]]$Variables
)
$ErrorActionPreference = 'Stop'

$repo = (Resolve-Path (Join-Path $PSScriptRoot '..\..')).Path
$puerto = 8081
$carpeta = Join-Path $repo 'build\servidores'
$estado = Join-Path $carpeta 'estado.json'

function Salir([int]$codigo, [string]$mensaje) {
    Write-Host $mensaje -ForegroundColor Red
    exit $codigo
}

# Sin -State Listen: hay builds de Windows que dan otro estado al socket que escucha (0 o 6 en la
# 26300) y etiquetan Listen conexiones cerradas. Lo distinguen el extremo remoto vacio y un dueno real;
# Bound tiene los dos, pero ese socket solo reservo el puerto.
function QuienEscucha([int]$puerto) {
    Get-NetTCPConnection -LocalPort $puerto -ErrorAction SilentlyContinue |
        Where-Object { $_.RemotePort -eq 0 -and $_.RemoteAddress -in '0.0.0.0', '::' -and $_.OwningProcess -ne 0 -and $_.State -ne 'Bound' } |
        Select-Object -First 1 -ExpandProperty OwningProcess
}

# En una consola oculta y con la salida a $log: un proceso que heredara los handles de esta terminal
# dejaria a la herramienta que corre el script esperando a que el servidor termine.
function Lanzar([string]$directorio, [string]$orden, [string]$log) {
    Start-Process -FilePath $env:ComSpec -ArgumentList "/d /s /c `"$orden > `"$log`" 2>&1`"" `
        -WorkingDirectory $directorio -WindowStyle Hidden -PassThru
}

# El PID que escucha en el puerto cuando ya responde por HTTP, o $null si el lanzador termino, el log
# trae $falla o se acabo el tiempo.
function Esperar([int]$puerto, $lanzador, [string]$log, [string]$falla, [int]$segundos) {
    $limite = (Get-Date).AddSeconds($segundos)
    while ((Get-Date) -lt $limite -and -not $lanzador.HasExited) {
        if ((Get-Content $log -Raw -ErrorAction SilentlyContinue) -match $falla) { return $null }
        $id = QuienEscucha $puerto
        if ($id) {
            try {
                Invoke-WebRequest "http://localhost:$puerto/" -SkipHttpErrorCheck -TimeoutSec 5 | Out-Null
                return $id
            } catch { }
        }
        Start-Sleep -Seconds 1
    }
    $null
}

function Cerrar([int[]]$ids) {
    foreach ($id in $ids | Where-Object { $_ }) { & taskkill /PID $id /T /F 2>$null | Out-Null }
}

function Liberado([int]$puerto) {
    $hasta = (Get-Date).AddSeconds(15)
    while ((QuienEscucha $puerto) -and (Get-Date) -lt $hasta) { Start-Sleep -Milliseconds 500 }
    -not (QuienEscucha $puerto)
}

if ($Detener) {
    if (-not (Test-Path $estado)) { Salir 2 "No hay nada anotado en ${estado}: este script no levanto nada." }
    $codigo = 0
    foreach ($s in @(Get-Content $estado -Raw | ConvertFrom-Json)) {
        # Solo si el PID anotado sigue escuchando en su puerto: un PID reciclado seria de otro proceso.
        if ((QuienEscucha $s.puerto) -eq $s.pid) { Cerrar $s.pid }
        $ocupante = if (Liberado $s.puerto) { $null } else { QuienEscucha $s.puerto }
        if ($ocupante -eq $s.pid) {
            Write-Host "$($s.servidor)  $($s.puerto)  PID $($s.pid)  sigue arriba" -ForegroundColor Red
            $codigo = 3
        } elseif ($ocupante) {
            Write-Host "$($s.servidor)  $($s.puerto)  PID $($s.pid)  detenido; el puerto lo ocupa otro proceso (PID $ocupante)" -ForegroundColor Yellow
        } else {
            Write-Host "$($s.servidor)  $($s.puerto)  PID $($s.pid)  detenido, puerto libre"
        }
    }
    if ($codigo -eq 0) { Remove-Item $estado }
    exit $codigo
}

if (Test-Path $estado) { Salir 2 "Ya hay una app anotada en ${estado}: corre -Detener antes." }
foreach ($v in $Variables) {
    if ($v -notmatch '^([A-Za-z_][A-Za-z0-9_]*)=(.*)$') { Salir 2 "'$v' no es NOMBRE=valor." }
    if ($Matches[1] -in 'SPRING_PROFILES_ACTIVE', 'SERVER_PORT') { Salir 2 "$($Matches[1]) la fija el script." }
    [Environment]::SetEnvironmentVariable($Matches[1], $Matches[2])
}
$ocupante = QuienEscucha $puerto
if ($ocupante) {
    $proceso = Get-Process -Id $ocupante -ErrorAction SilentlyContinue
    Salir 2 "El puerto $puerto esta ocupado por PID $ocupante ($($proceso.ProcessName)). Este script no cierra procesos ajenos."
}

New-Item -ItemType Directory -Force $carpeta | Out-Null
$log = Join-Path $carpeta 'back.log'
Remove-Item $log -ErrorAction SilentlyContinue
$env:SPRING_PROFILES_ACTIVE = 'local'
$env:SERVER_PORT = $puerto
$lanzador = Lanzar $repo "`"$(Join-Path $repo 'gradlew.bat')`" bootRun --console=plain" $log

# El java de la app es hijo del daemon de Gradle, no del lanzador: se anota el que escucha.
$app = Esperar $puerto $lanzador $log 'APPLICATION FAILED TO START|BUILD FAILED' $TiempoArranque
if (-not $app) {
    Get-Content $log -Tail 30 -ErrorAction SilentlyContinue
    Cerrar @((QuienEscucha $puerto), $lanzador.Id)
    Salir 3 "La app no arranco en el $puerto (log en $log)."
}
ConvertTo-Json -InputObject @([ordered]@{ servidor = 'back'; puerto = $puerto; pid = $app }) |
    Set-Content $estado
Write-Host "back  $puerto  PID $app  arriba (log en $log)"
