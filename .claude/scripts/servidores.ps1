# Uso: servidores.ps1 -Levantar [-Ref <commit o rama>] [NOMBRE=valor ...] | -Detener
# Levanta la app de esta rama en el 8081 con el perfil local, para las verificaciones manuales del
# probador, y la detiene. Los puertos son fijos por quien levanta: 8080 del usuario (IDE o bootRun a
# mano), 8081 de los agentes de este repo, 8082 y 4201 del probador del front.
# Con -Ref levanta el lado de control de una comparacion: la app de ese commit, desde el worktree
# ..\financeapp-bk-control, separado en el commit y creado si no existe. El ref se resuelve en este
# repo, sin fetch. Si el worktree ya esta en ese commit no se toca, y conserva lo que se le haya
# copiado encima; si hay que moverlo y tiene cambios, no se pisan. -Detener no lo borra.
# La app hereda las variables de la terminal y cada NOMBRE=valor (ASISTENTE_PROVEEDOR=gemini y las
# demas que pida la verificacion), salvo SPRING_PROFILES_ACTIVE y SERVER_PORT, que fija el script.
# Las que la app exige sin default y nadie trae toman su valor de prueba de entorno-local.ps1.
# Anota el PID que escucha en build\servidores\estado.json, y -Detener cierra solo ese, con su arbol:
# los agentes no tienen permiso para taskkill ni Stop-Process y este script no cierra procesos ajenos.
# Codigos: 0 bien, 2 validacion (puerto ocupado, ya levantada, nada anotado), 3 arranque o apagado.
[CmdletBinding()]
param(
    [Parameter(Mandatory, ParameterSetName = 'Levantar')][switch]$Levantar,
    [Parameter(Mandatory, ParameterSetName = 'Detener')][switch]$Detener,
    [Parameter(ParameterSetName = 'Levantar')][string]$Ref,
    [Parameter(ParameterSetName = 'Levantar')][int]$TiempoArranque = 180,
    [Parameter(ParameterSetName = 'Levantar', ValueFromRemainingArguments)][string[]]$Variables
)
$ErrorActionPreference = 'Stop'

$repo = (Resolve-Path (Join-Path $PSScriptRoot '..\..')).Path
$worktree = Join-Path (Split-Path $repo) 'financeapp-bk-control'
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
# Devuelve todos los duenos, porque puede haber mas de uno (0.0.0.0 y ::) y el orden de las filas no
# esta garantizado: quien llama decide que hacer con la lista.
function QuienEscucha([int]$puerto) {
    Get-NetTCPConnection -LocalPort $puerto -ErrorAction SilentlyContinue |
        Where-Object { $_.RemotePort -eq 0 -and $_.RemoteAddress -in '0.0.0.0', '::' -and $_.OwningProcess -ne 0 -and $_.State -ne 'Bound' } |
        Select-Object -ExpandProperty OwningProcess -Unique
}

# Los duenos del puerto que llevan la marca de esta corrida en su linea de comando. Una marca por
# corrida porque el java es hijo del daemon de Gradle, no del lanzador, y porque verificar-bruno.ps1
# lanza desde esta misma carpeta una linea de comando igual a la de este script: solo el GUID que se
# pasa a bootRun distingue al servidor que levanto este script de uno ajeno.
function Propio([int]$puerto) {
    QuienEscucha $puerto |
        Where-Object { (Get-CimInstance Win32_Process -Filter "ProcessId=$_").CommandLine -like "*--servidores.corrida=$corrida*" }
}

function Describir([int[]]$ids) {
    ($ids | ForEach-Object { "PID $_ ($((Get-Process -Id $_ -ErrorAction SilentlyContinue).ProcessName))" }) -join ', '
}

# En una consola oculta y con la salida a $log: un proceso que heredara los handles de esta terminal
# dejaria a la herramienta que corre el script esperando a que el servidor termine.
function Lanzar([string]$directorio, [string]$orden, [string]$log) {
    Start-Process -FilePath $env:ComSpec -ArgumentList "/d /s /c `"$orden > `"$log`" 2>&1`"" `
        -WorkingDirectory $directorio -WindowStyle Hidden -PassThru
}

# El PID propio (con la marca de la corrida) que escucha en el puerto cuando ya responde por HTTP, o
# $null si el lanzador termino, el log trae $falla o se acabo el tiempo.
function Esperar([int]$puerto, $lanzador, [string]$log, [string]$falla, [int]$segundos) {
    $limite = (Get-Date).AddSeconds($segundos)
    while ((Get-Date) -lt $limite -and -not $lanzador.HasExited) {
        if ((Get-Content $log -Raw -ErrorAction SilentlyContinue) -match $falla) { return $null }
        $id = Propio $puerto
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

# Espera al PID y no al puerto: un ajeno que siga escuchando no debe agotar la espera.
function Soltado([int]$puerto, [int]$id) {
    $hasta = (Get-Date).AddSeconds(15)
    while ($id -in @(QuienEscucha $puerto) -and (Get-Date) -lt $hasta) { Start-Sleep -Milliseconds 500 }
}

# No se llama Git: PowerShell resolveria el `git` de adentro a la funcion misma.
function EnGit([string]$directorio) {
    & git --no-pager -C $directorio @args
    if ($LASTEXITCODE) { Salir 3 "git -C $directorio $($args -join ' ') fallo." }
}

if ($Detener) {
    if (-not (Test-Path $estado)) { Salir 2 "No hay nada anotado en ${estado}: este script no levanto nada." }
    $codigo = 0
    foreach ($s in @(Get-Content $estado -Raw | ConvertFrom-Json)) {
        # Solo si el PID anotado sigue escuchando en su puerto: un PID reciclado seria de otro proceso.
        if ($s.pid -in @(QuienEscucha $s.puerto)) { Cerrar $s.pid }
        Soltado $s.puerto $s.pid
        $ocupantes = @(QuienEscucha $s.puerto)
        if ($s.pid -in $ocupantes) {
            Write-Host "$($s.servidor)  $($s.puerto)  PID $($s.pid)  sigue arriba" -ForegroundColor Red
            $codigo = 3
        } elseif ($ocupantes) {
            Write-Host "$($s.servidor)  $($s.puerto)  PID $($s.pid)  detenido; el puerto lo ocupa otro proceso ($(Describir $ocupantes))" -ForegroundColor Yellow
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
$ocupantes = QuienEscucha $puerto
if ($ocupantes) {
    Salir 2 "El puerto $puerto esta ocupado por $(Describir $ocupantes). Este script no cierra procesos ajenos."
}

$directorio = $repo
if ($Ref) {
    if ($Ref -notmatch '^\w[\w./@~^-]*$') { Salir 2 "'$Ref' no parece un commit ni una rama." }
    $commit = & git --no-pager -C $repo rev-parse --verify --quiet "$Ref^{commit}"
    if (-not $commit) { Salir 2 "'$Ref' no es un commit de este repo." }
    # application-local.yaml no se versiona: el worktree lo toma de este repo cada vez, para usar la misma base.
    $yaml = 'src\main\resources\application-local.yaml'
    if (-not (Test-Path (Join-Path $repo $yaml))) { Salir 2 "Falta $repo\$yaml, que la app necesita con el perfil local." }
    # Separado (--detach) porque git no deja una rama en dos worktrees, y este repo puede tenerla.
    if (-not (Test-Path (Join-Path $worktree '.git'))) {
        if (Test-Path $worktree) { Salir 2 "$worktree existe y no es un worktree de git: revisalo a mano." }
        EnGit $repo worktree add --quiet --detach $worktree $commit
    } elseif ((EnGit $worktree rev-parse HEAD) -ne $commit) {
        if (EnGit $worktree status --porcelain --untracked-files=no) {
            Salir 2 "El worktree $worktree tiene cambios: no se pisan. Revisalo a mano."
        }
        EnGit $worktree switch --quiet --detach $commit
    }
    Copy-Item (Join-Path $repo $yaml) (Join-Path $worktree $yaml) -Force
    $directorio = $worktree
}

New-Item -ItemType Directory -Force $carpeta | Out-Null
$log = Join-Path $carpeta 'back.log'
Remove-Item $log -ErrorAction SilentlyContinue
$env:SPRING_PROFILES_ACTIVE = 'local'
$env:SERVER_PORT = $puerto
# Las variables que la app exige sin default y la terminal no trae. Con -Ref tambien las de esta
# rama: a un commit anterior le sobran, no le estorban.
& (Join-Path $PSScriptRoot 'entorno-local.ps1')
$corrida = [guid]::NewGuid().ToString('N')
$lanzador = Lanzar $directorio "`"$(Join-Path $directorio 'gradlew.bat')`" bootRun --console=plain `"--args=--servidores.corrida=$corrida`"" $log

# El java de la app es hijo del daemon de Gradle, no del lanzador: se anota el que escucha y lleva la marca.
$app = Esperar $puerto $lanzador $log 'APPLICATION FAILED TO START|BUILD FAILED' $TiempoArranque
if (-not $app) {
    Get-Content $log -Tail 30 -ErrorAction SilentlyContinue
    # Antes de Cerrar: despues, el servidor recien cerrado aun puede salir en la lista de duenos.
    $propios = @(Propio $puerto)
    $ajenos = @(QuienEscucha $puerto | Where-Object { $_ -notin $propios })
    $fallo = "La app no arranco en el $puerto (log en $log)."
    if ($ajenos) { $fallo += " El puerto $puerto lo ocupa $(Describir $ajenos), que no es de este script y no se cierra." }
    Cerrar ($propios + $lanzador.Id)
    Salir 3 $fallo
}
ConvertTo-Json -InputObject @([ordered]@{ servidor = 'back'; puerto = $puerto; pid = $app }) |
    Set-Content $estado
$origen = if ($Ref) { "worktree $worktree en $Ref $($commit.Substring(0, 7)), " }
Write-Host "back  $puerto  PID $app  arriba (${origen}log en $log)"
