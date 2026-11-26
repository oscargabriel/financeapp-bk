# Uso: verificar-bruno.ps1 [-Objetivo carpeta] [-RecargarDatos] [-Puerto n] [nombre=valor ...]
# Cada nombre=valor se pasa a bru como --env-var, por ejemplo para sobrescribir una variable del entorno.
# -Puerto levanta la app en otro puerto que el de local.yml, para convivir con otra app en ese (FA-99).
# Corrido por un agente de Claude Code (CLAUDECODE=1) o de Antigravity (ANTIGRAVITY_AGENT=1), el puerto por defecto es 8081: el 8080 es del usuario.
[CmdletBinding(PositionalBinding = $false)]
param(
    [string]$Objetivo = '.',
    [switch]$RecargarDatos,
    [ValidateRange(1, 65535)][int]$Puerto,
    [int]$TiempoArranque = 120,
    [Parameter(ValueFromRemainingArguments)][string[]]$Variables
)

# Corre bruno/ contra la app de esta rama y la base local de pruebas, nunca contra otra (FA-61).
# Valida antes de tocar nada: puerto libre y conexion R2DBC del perfil local apuntando a localhost
# y a financeapp, resuelta con las variables de la terminal. Levanta la app sin esas variables, corre
# bru, comprueba que no haya omitido requests (FIN-85) y que los saldos cuadren (FA-29), y la apaga
# siempre. Codigos: 0 verde, 2 validacion, 3 arranque, 4 saldos descuadrados con bru en verde,
# 5 requests omitidos (o sin reporte de bru para saberlo) con bru en verde, 6 limpieza de refresh
# tokens fallida con bru en verde (FIN-51, solo con -RecargarDatos y -Objetivo .), otro = el de bru.
$ErrorActionPreference = 'Stop'
# La salida de bru se lee para resumirla: sin UTF-8 sus ✓ y ✕ llegan rotos y no se reconocen los fallos.
[Console]::OutputEncoding = [Text.UTF8Encoding]::new($false)

$repo = (Resolve-Path (Join-Path $PSScriptRoot '..\..')).Path
$hostsLocales = @('localhost', '127.0.0.1', '::1')
$baseDePruebas = 'financeapp'

function Detener([int]$codigo, [string]$mensaje) {
    Write-Host "VERIFICACION DETENIDA: $mensaje" -ForegroundColor Red
    exit $codigo
}

# ${VAR:default} con las variables del entorno, o solo con los defaults si $conEntorno es falso.
function Resolver([string]$texto, [bool]$conEntorno) {
    [regex]::Replace($texto, '\$\{([A-Za-z0-9_]+)(?::([^}]*))?\}', {
        param($m)
        $valor = if ($conEntorno) { [Environment]::GetEnvironmentVariable($m.Groups[1].Value) } else { $null }
        if ($valor) { return $valor }
        if ($m.Groups[2].Success) { return $m.Groups[2].Value }
        throw "La variable $($m.Groups[1].Value) no tiene valor ni default."
    })
}

function Destino([string]$url) {
    if ($url -notmatch '^r2dbc:postgresql://(\[[^\]]+\]|[^:/?]+)(?::(\d+))?/([^?]+)') {
        Detener 2 "no se entiende la URL R2DBC '$url'."
    }
    [pscustomobject]@{ Host = $Matches[1].Trim('[', ']'); Puerto = $Matches[2]; Base = $Matches[3] }
}

# Con netstat: Get-NetTCPConnection da "Access denied" dentro del sandbox de Codex, y el script no veia
# la app que acababa de arrancar. Escucha quien tiene el extremo remoto vacio y un dueno real; el estado
# no se mira, porque hay builds de Windows que no le dan Listen al socket que escucha. netstat no lista
# los sockets Bound, que solo reservan el puerto.
function QuienEscucha([int]$puerto) {
    netstat -ano | ForEach-Object {
        if ($_ -match "^\s*TCP\s+\S+:$puerto\s+(0\.0\.0\.0|\[::\]):0\s+\S+\s+(\d+)\s*$" -and $Matches[2] -ne '0') { [int]$Matches[2] }
    } | Select-Object -First 1
}

function VariableBruno([string]$entorno, [string]$nombre) {
    if ($entorno -notmatch "name:\s*$nombre\s*\r?\n\s*value:\s*(\S+)") {
        Detener 2 "no se encontro la variable $nombre en bruno/environments/local.yml."
    }
    $Matches[1]
}

function ConPuerto([string]$url, [int]$puerto) {
    $uri = [UriBuilder]$url
    $uri.Port = $puerto
    $uri.Uri.AbsoluteUri.TrimEnd('/')
}

# 1. Puerto: -Puerto, el 8081 si lo corre un agente, o el de host en el entorno local de Bruno.
$entornoBruno = Get-Content (Join-Path $repo 'bruno\environments\local.yml') -Raw
$hostBruno = VariableBruno $entornoBruno 'host'
$variablesPuerto = @()
$conPuerto = $PSBoundParameters.ContainsKey('Puerto')
if (-not $conPuerto -and ($env:CLAUDECODE -eq '1' -or $env:ANTIGRAVITY_AGENT -eq '1')) {
    $Puerto = 8081
    $conPuerto = $true
}
if ($conPuerto) {
    # Con dos --env-var del mismo nombre no se sabe cual gana: bru podria ir a otro puerto que la app.
    $choque = @($Variables | Where-Object { $_ -match '^(host|baseUrl)=' })
    if ($choque) {
        Detener 2 "el puerto $Puerto (de -Puerto o el de agente) ya fija host y baseUrl; quita $($choque -join ', ')."
    }
    $puerto = $Puerto
    $variablesPuerto = @("host=$(ConPuerto $hostBruno $puerto)",
        "baseUrl=$(ConPuerto (VariableBruno $entornoBruno 'baseUrl') $puerto)")
} else {
    $puerto = ([uri]$hostBruno).Port
}

$ocupante = QuienEscucha $puerto
if ($ocupante) {
    $proceso = Get-Process -Id $ocupante -ErrorAction SilentlyContinue
    Detener 2 ("el puerto $puerto esta ocupado por PID $ocupante ($($proceso.ProcessName)). Puede ser una app " +
        "apuntando a otra base: detenla tu, o corre con -Puerto y otro puerto si quieres dejarla arriba. " +
        "Este script no mata procesos ajenos.")
}

# 2. Base: la URL del perfil local tal como la veria la app arrancada desde esta terminal.
$yamlLocal = Get-Content (Join-Path $repo 'src\main\resources\application-local.yaml') -Raw
if ($yamlLocal -notmatch '(?ms)^\s*r2dbc:\s*\r?\n\s*url:\s*(\S+)\s*\r?\n\s*username:\s*(\S+)\s*\r?\n\s*password:\s*(\S+)') {
    Detener 2 'no se encontro spring.r2dbc (url, username, password) en application-local.yaml.'
}
$plantilla = @{ Url = $Matches[1]; Usuario = $Matches[2].Trim('"'); Clave = $Matches[3].Trim('"') }

$urlConEntorno = if ($env:SPRING_R2DBC_URL) { $env:SPRING_R2DBC_URL } else { Resolver $plantilla.Url $true }
$destino = Destino $urlConEntorno
if ($destino.Host -notin $hostsLocales -or $destino.Base -ne $baseDePruebas) {
    $origen = if ($env:SPRING_R2DBC_URL) { 'SPRING_R2DBC_URL' } else { 'application-local.yaml con las variables DB_* de esta terminal' }
    Detener 2 ("la base resuelta es $($destino.Host)/$($destino.Base) (desde $origen), no localhost/$baseDePruebas. " +
        'Limpia esas variables o corrige el archivo antes de verificar.')
}
if ($env:SPRING_PROFILES_ACTIVE -and $env:SPRING_PROFILES_ACTIVE -ne 'local') {
    Write-Host "Aviso: la terminal tiene SPRING_PROFILES_ACTIVE=$($env:SPRING_PROFILES_ACTIVE); la app se levanta con local."
}
Write-Host "Puerto $puerto libre. Base: $($destino.Host)/$($destino.Base)."

# A partir de aqui, solo los valores del archivo: el proceso hijo no hereda las variables.
$limpia = Destino (Resolver $plantilla.Url $false)
Get-ChildItem env: | Where-Object { $_.Name -like 'DB_*' -or $_.Name -like 'SPRING_R2DBC_*' } |
    ForEach-Object { Remove-Item "env:$($_.Name)" }
$env:SPRING_PROFILES_ACTIVE = 'local'
# bruno/assistant/ habla con el modelo stub, nunca con Gemini (FA-77).
$env:ASISTENTE_PROVEEDOR = 'stub'
if ($Variables -match '^asistenteCupo=') {
    Detener 2 'el verificador fija asistenteCupo al mismo valor que usa la app.'
}
$topeAsistente = 200
$env:ASISTENTE_MENSAJES_POR_MINUTO = $topeAsistente
$env:ASISTENTE_MENSAJES_POR_24_HORAS = $topeAsistente
# bruno/exchange-rates/ usa las tasas fijas del stub, nunca ExchangeRate-API (FA-120).
$env:TASAS_PROVEEDOR = 'stub'
# bruno/auth-google/ presenta tokens del stub, nunca ID tokens reales de Google (FIN-52).
$env:GOOGLE_PROVEEDOR = 'stub'
# bruno/telegram/ responde con el bot stub, que solo escribe en el log, nunca con Telegram (FIN-89).
$env:TELEGRAM_PROVEEDOR = 'stub'
# Las variables que la app exige sin default y la terminal no trae (el usuario del bot del enlace de
# bruno/telegram/, FIN-206): sus valores de prueba, los mismos que usa servidores.ps1.
& (Join-Path $PSScriptRoot 'entorno-local.ps1')
# El perfil local lee el puerto de SERVER_PORT (PORT solo lo usa Cloud Run): uno heredado de la
# terminal sacaria a la app del puerto validado.
$env:SERVER_PORT = $puerto

$bru = Get-Command bru -ErrorAction SilentlyContinue
if (-not $bru) { Detener 2 'bru no esta en el PATH (FA-39).' }

# Corre un script de docs/database con psql, siempre contra localhost explicito. Devuelve el codigo de psql.
function PsqlLocal([string]$script) {
    $env:PGPASSWORD = Resolver $plantilla.Clave $false
    try {
        $puertoBase = if ($limpia.Puerto) { $limpia.Puerto } else { '5432' }
        & psql -h localhost -p $puertoBase -U (Resolver $plantilla.Usuario $false) -d $baseDePruebas `
            -X -v ON_ERROR_STOP=1 -q -f (Join-Path $repo "docs\database\$script") | Out-Host
        $LASTEXITCODE
    } finally {
        Remove-Item env:PGPASSWORD
    }
}

# Los resultados con skipped del reporte JSON de bru, o $null si no hay reporte que leer. bru sale en 0
# aunque descarte un archivo que no puede leer, y asi dos requests dejaron de correr sin aviso (FIN-85).
function Omitidos([string]$reporte) {
    if (-not (Test-Path $reporte)) { return $null }
    $iteraciones = @(Get-Content $reporte -Raw | ConvertFrom-Json)
    if (-not ($iteraciones | Where-Object { $_.PSObject.Properties['results'] })) { return $null }
    , @($iteraciones | ForEach-Object { $_.results } | Where-Object { $_.skipped })
}

# De la salida de bru, solo los requests fallidos y la tabla resumen; el resto queda en bru.log. Fuera
# queda tambien "toBrunoAuth failed: Unsupported auth type", que no es un fallo: bru lo imprime al
# cargar cada request con `auth: none` explicito, y ese request corre sin credencial igual.
function ResumenBru([string[]]$lineas, [int]$maxRequests = 30, [int]$maxDetalle = 6) {
    $lineas = $lineas -replace '\x1b\[[0-9;]*m', ''
    $requests = [System.Collections.Generic.List[object]]::new()
    $actual = $null
    $tabla = @()
    for ($i = 0; $i -lt $lineas.Count; $i++) {
        $linea = $lineas[$i]
        if ($linea -match 'Execution Summary') {
            $fin = $i
            while ($fin -lt $lineas.Count - 1 -and $lineas[$fin] -notmatch '^└') { $fin++ }
            $tabla = $lineas[$i..$fin]
            $i = $fin
            $actual = $null
            continue
        }
        # El error del script pre-request sale sin la linea del request, que no llega a mandarse.
        if ($linea -match '^\[([^\]]+)\] Pre-request script error:') {
            $actual = [pscustomobject]@{ Request = "$($Matches[1] -replace '\.(yml|bru)$', '') (error en el script pre-request)"
                Fallo = $true; Detalle = [System.Collections.Generic.List[string]]::new() }
            $requests.Add($actual)
            continue
        }
        # "carpeta\request (201 Created) - 12 ms", o sin duracion y con el error si no hubo respuesta.
        if ($linea -match '^([^\s>:()\[]+) \((.*)\)( - \d+ ms)?$') {
            $actual = [pscustomobject]@{ Request = $linea -replace ' - \d+ ms$', ''
                Fallo = -not $Matches[3] -or $Matches[2] -notmatch '^\d{3}\b'; Detalle = [System.Collections.Generic.List[string]]::new() }
            $requests.Add($actual)
            continue
        }
        if (-not $actual) { continue }
        if ($linea -match '^   ✕ |script error:') { $actual.Fallo = $true }
        if ($linea -match '^   ✕ |script error:|^      \S|^>\s*\d+ \||^[A-Za-z]*Error: ') { $actual.Detalle.Add($linea.Trim()) }
    }

    $fallidos = @($requests | Where-Object Fallo)
    if ($fallidos) {
        "bru: $($fallidos.Count) request(s) con fallos:"
        foreach ($request in $fallidos | Select-Object -First $maxRequests) {
            "  $($request.Request)"
            $request.Detalle | Select-Object -First $maxDetalle | ForEach-Object { "      $_" }
            if ($request.Detalle.Count -gt $maxDetalle) { "      ... $($request.Detalle.Count - $maxDetalle) linea(s) mas en bru.log" }
        }
        if ($fallidos.Count -gt $maxRequests) { "  ... y $($fallidos.Count - $maxRequests) request(s) mas con fallos en bru.log" }
    }
    if ($tabla) {
        $tabla
    } else {
        'bru no imprimio su tabla resumen; final de su salida:'
        $lineas | Select-Object -Last 15
    }
}

# 3. Datos.
if ($RecargarDatos) {
    if ((PsqlLocal 'test-data.sql') -ne 0) { Detener 3 'la recarga de test-data.sql fallo.' }
}

# 4. Arranque, corrida y apagado.
$carpetaLog = Join-Path $repo 'build\verificar-bruno'
New-Item -ItemType Directory -Force $carpetaLog | Out-Null
$log = Join-Path $carpetaLog 'bootrun.log'
$wrapper = $null
$app = $null
$bruLog = $null
$codigo = 0
try {
    $wrapper = Start-Process -FilePath (Join-Path $repo 'gradlew.bat') -ArgumentList 'bootRun', '--console=plain' `
        -WorkingDirectory $repo -RedirectStandardOutput $log -RedirectStandardError "$log.err" -NoNewWindow -PassThru

    $limite = (Get-Date).AddSeconds($TiempoArranque)
    while ($true) {
        $texto = Get-Content $log -Raw -ErrorAction SilentlyContinue
        if ($texto -match 'Started FinanceappBkApplication') { break }
        if ($texto -match 'APPLICATION FAILED TO START|BUILD FAILED' -or $wrapper.HasExited -or (Get-Date) -gt $limite) {
            Get-Content $log -Tail 30 -ErrorAction SilentlyContinue
            $codigo = 3
            throw 'La app no arranco.'
        }
        Start-Sleep -Milliseconds 500
    }
    # El java de la app es hijo del daemon de Gradle, no del wrapper: se guarda para apagarlo directo.
    $app = QuienEscucha $puerto
    if (-not $app) {
        # Una copia de application-local.yaml que no lea SERVER_PORT la deja en otro puerto: se busca
        # en el log para apagarla igual, porque el taskkill del wrapper no la alcanza.
        $real = if ($texto -match 'Netty started on port (\d+)') { [int]$Matches[1] } else { $null }
        if ($real) { $app = QuienEscucha $real }
        $codigo = 3
        if ($real -eq $puerto) {
            throw "El log dice que la app arranco en el $puerto, pero no se encontro quien escucha en ese puerto."
        }
        throw ("La app arranco en el puerto $real y no en el $puerto. Revisa que server.port de " +
            'application-local.yaml lea SERVER_PORT.')
    }
    Write-Host "App arriba (PID $app, log en $log)."

    # Sin cabeceras ni cuerpos: el reporte solo sirve para contar omitidos, y asi no guarda los JWT.
    $reporte = Join-Path $carpetaLog 'bru-resultados.json'
    Remove-Item $reporte -Force -ErrorAction SilentlyContinue
    $bruLog = Join-Path $carpetaLog 'bru.log'
    Write-Host 'Corriendo bru; en consola solo salen los requests fallidos y el resumen.'
    Push-Location (Join-Path $repo 'bruno')
    try {
        $extra = @(@($variablesPuerto) + @($Variables) + "asistenteCupo=$topeAsistente" |
            Where-Object { $_ } | ForEach-Object { '--env-var', $_ })
        $objetivoNormalizado = ($Objetivo -replace '^(\.[\\/])+', '') -replace '[\\/]+$', ''
        $esColeccionEntera = $objetivoNormalizado -eq '.' -or $objetivoNormalizado -eq ''
        [string[]]$objetivos = if ($esColeccionEntera -or $objetivoNormalizado -match '^auth([\\/]|$)') {
            @($Objetivo)
        } else {
            @('auth/login.yml', $Objetivo)
        }
        & $bru.Source run @objetivos -r --env local --reporter-json $reporte --reporter-skip-all-headers `
            --reporter-skip-body @extra 2>&1 | ForEach-Object { "$_" } | Set-Content -LiteralPath $bruLog
        $codigo = $LASTEXITCODE
    } finally {
        Pop-Location
    }
    ResumenBru (Get-Content -LiteralPath $bruLog) | Out-Host
    Write-Host "Codigo de salida de bru: $codigo."

    # Antes que los saldos: con omitidos bru no esta en verde, y el 4 es para saldos con bru en verde.
    $omitidos = Omitidos $reporte
    if ($null -eq $omitidos) {
        if ($codigo -eq 0) {
            Write-Host "No se pudo leer el reporte de bru ($reporte): no se sabe si omitio requests." -ForegroundColor Red
            $codigo = 5
        }
    } elseif ($omitidos.Count -gt 0) {
        Write-Host "bru omitio $($omitidos.Count) request(s), que no se verificaron:" -ForegroundColor Red
        foreach ($omitido in $omitidos) {
            $motivo = if ($omitido.error) { ($omitido.error -split '\r?\n')[0] } else { 'saltado por un script' }
            Write-Host "  $($omitido.path): $motivo" -ForegroundColor Red
        }
        if ($codigo -eq 0) { $codigo = 5 }
    }

    # 5. Saldos (FA-29): el trigger que los mantiene no tiene cobertura en Gradle. Corre aunque bru haya
    # fallado, para no esconder un descuadre detras de otro error; el codigo de bru tiene prioridad.
    if ((PsqlLocal 'check-saldos.sql') -ne 0) {
        Write-Host 'Hay cuentas con el saldo descuadrado (check-saldos.sql).' -ForegroundColor Red
        if ($codigo -eq 0) { $codigo = 4 }
    }

    # 6. Limpieza de refresh tokens (FIN-51): solo con la coleccion entera, porque la hacen los logins
    # y una carpeta sin login dejaria la fila vencida que siembra test-data.sql y daria un falso rojo.
    # Y solo con los datos recien cargados: sin la fila de 8 dias, un DELETE roto pasaria en verde, y
    # con una carga de hace dias las filas que deben quedar ya vencieron de verdad.
    if ($RecargarDatos -and $esColeccionEntera -and
            (PsqlLocal 'check-refresh-tokens.sql') -ne 0) {
        Write-Host 'La limpieza de refresh tokens no hizo lo esperado (check-refresh-tokens.sql).' -ForegroundColor Red
        if ($codigo -eq 0) { $codigo = 6 }
    }
} catch {
    if ($codigo -eq 0) { $codigo = 3 }
    Write-Host $_ -ForegroundColor Red
} finally {
    foreach ($id in @($app, $wrapper.Id) | Where-Object { $_ }) {
        & taskkill /PID $id /T /F 2>$null | Out-Null
    }
    $hasta = (Get-Date).AddSeconds(15)
    while ((QuienEscucha $puerto) -and (Get-Date) -lt $hasta) { Start-Sleep -Milliseconds 500 }
    $sigue = QuienEscucha $puerto
    if ($sigue) {
        Write-Host "Aviso: el puerto $puerto sigue ocupado por PID $sigue tras apagar la app." -ForegroundColor Yellow
        if ($codigo -eq 0) { $codigo = 3 }
    } else {
        Write-Host "App detenida, puerto $puerto libre."
    }
}
if ($bruLog) { Write-Host "Salida completa de bru: $bruLog" }
exit $codigo
