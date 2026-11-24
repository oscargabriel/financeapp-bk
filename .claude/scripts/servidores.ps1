# Uso: servidores.ps1 -Levantar [-Ref <commit o rama>] [-Quedarse] [NOMBRE=valor ...] | -Esperar | -Detener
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
# Con -Quedarse, despues de levantar sigue vivo hasta que -Detener borra el estado. Es para Antigravity,
# cuyo run_command cierra al terminar los procesos que lanzo: ahi se corre como tarea (IsDaemon), y
# -Esperar, en otra llamada, sale cuando la app responde (0) o cuando el -Quedarse termino sin
# levantarla, con su codigo y su mensaje. Cerrar la tarea con manage_task tambien cierra la app y deja
# el estado anotado: -Detener lo limpia.
# Codigos: 0 bien, 2 validacion (puerto ocupado, ya levantada, nada anotado), 3 arranque o apagado.
[CmdletBinding()]
param(
    [Parameter(Mandatory, ParameterSetName = 'Levantar')][switch]$Levantar,
    [Parameter(Mandatory, ParameterSetName = 'Esperar')][switch]$Esperar,
    [Parameter(Mandatory, ParameterSetName = 'Detener')][switch]$Detener,
    [Parameter(ParameterSetName = 'Levantar')][switch]$Quedarse,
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
# El PID del -Levantar -Quedarse mientras corre, o el codigo y el mensaje con que salio: lo lee -Esperar.
$vigilante = Join-Path $carpeta 'quedarse.json'

function Salir([int]$codigo, [string]$mensaje) {
    Write-Host $mensaje -ForegroundColor Red
    if ($Quedarse) { ConvertTo-Json @{ codigo = $codigo; mensaje = $mensaje } | Set-Content $vigilante }
    exit $codigo
}

# Con netstat: Get-NetTCPConnection da "Access denied" dentro del sandbox de Codex. Escucha quien tiene
# el extremo remoto vacio y un dueno real; el estado no se mira, porque hay builds de Windows que no le
# dan Listen al socket que escucha. netstat no lista los sockets Bound, que solo reservan el puerto.
# Devuelve todos los duenos, porque puede haber mas de uno (0.0.0.0 y ::) y el orden de las filas no
# esta garantizado: quien llama decide que hacer con la lista.
function QuienEscucha([int]$puerto) {
    netstat -ano | ForEach-Object {
        if ($_ -match "^\s*TCP\s+\S+:$puerto\s+(0\.0\.0\.0|\[::\]):0\s+\S+\s+(\d+)\s*$" -and $Matches[2] -ne '0') { [int]$Matches[2] }
    } | Select-Object -Unique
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

if ($Esperar) {
    # Unos segundos de gracia: el -Quedarse recien lanzado puede no haber escrito aun su PID.
    $gracia = (Get-Date).AddSeconds(30)
    while ($true) {
        if (-not (Test-Path $vigilante)) {
            if ((Get-Date) -gt $gracia) { Salir 2 "No hay un -Levantar -Quedarse en marcha: falta $vigilante." }
            Start-Sleep -Seconds 1
            continue
        }
        # Si lo lee mientras el -Quedarse lo escribe, vuelve a leerlo.
        $v = try { Get-Content $vigilante -Raw | ConvertFrom-Json } catch { $null }
        if ($null -ne $v.codigo) {
            Remove-Item $vigilante
            Salir $v.codigo "El -Levantar -Quedarse salio con $($v.codigo): $($v.mensaje)"
        }
        if ($v.pid) {
            if (-not (Get-Process -Id $v.pid -ErrorAction SilentlyContinue)) {
                Salir 3 "El -Levantar -Quedarse (PID $($v.pid)) termino sin anotar la app ni dejar su codigo: lo cerraron desde fuera o fallo sin aviso."
            }
            if (Test-Path $estado) {
                foreach ($s in @(Get-Content $estado -Raw | ConvertFrom-Json)) { Write-Host "$($s.servidor)  $($s.puerto)  PID $($s.pid)  arriba" }
                exit 0
            }
        }
        Start-Sleep -Seconds 1
    }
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
    # Sin el estado, un -Quedarse vivo termina solo; el archivo de uno cerrado con manage_task se limpia.
    if ($codigo -eq 0) { Remove-Item $estado, $vigilante -ErrorAction SilentlyContinue }
    exit $codigo
}

# Lo primero, para que -Esperar, lanzado justo despues, no lo de por ausente.
if ($Quedarse) {
    New-Item -ItemType Directory -Force $carpeta | Out-Null
    ConvertTo-Json @{ pid = $PID } | Set-Content $vigilante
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
if ($Quedarse) {
    while (Test-Path $estado) { Start-Sleep -Seconds 2 }
    Remove-Item $vigilante -ErrorAction SilentlyContinue
    Write-Host '-Detener borro el estado: termina el -Quedarse.'
}
