# Uso: verificar.ps1 [-Puerto n]
# La verificación de financeapp-bk en una orden, en serie: gradlew build, conteo-tests.ps1 y
# verificar-bruno.ps1 -RecargarDatos. Imprime el reporte de la skill verificar, una línea por
# herramienta, y de lo que falló sus líneas de error. En serie y en un solo comando para que quien lo
# lanza espere una vez: en Antigravity cada orden larga en segundo plano despierta a la sesión por
# separado. La salida completa de cada paso queda en $env:TEMP\verificar-financeapp-bk\<paso>.log.
# Si el puerto de Bruno está ocupado y no se pasó -Puerto, repite Bruno una vez en el 8083, sin
# tocar el proceso que lo ocupa. -Puerto va a verificar-bruno.ps1.
# Códigos: 0 todo verde, 1 algo falló.
param([ValidateRange(1, 65535)][int]$Puerto)
$ErrorActionPreference = 'Stop'
[Console]::OutputEncoding = [Text.UTF8Encoding]::new($false)

$repo = (Resolve-Path (Join-Path $PSScriptRoot '..\..')).Path
Set-Location $repo
$logs = Join-Path ([IO.Path]::GetTempPath()) 'verificar-financeapp-bk'
New-Item -ItemType Directory -Force $logs | Out-Null

function Correr([string]$paso, [string[]]$orden) {
    $log = Join-Path $logs "$paso.log"
    $resto = @($orden | Select-Object -Skip 1)
    & $orden[0] @resto 2>&1 | ForEach-Object { "$_" -replace '\x1b\[[0-9;]*m', '' } | Set-Content -LiteralPath $log -Encoding utf8
    [pscustomobject]@{ Codigo = $LASTEXITCODE; Lineas = @(Get-Content -LiteralPath $log -Encoding utf8); Log = $log }
}

$reporte = [System.Collections.Generic.List[string]]::new()
$detalles = [System.Collections.Generic.List[string]]::new()
function Detalle([string]$paso, $r, [string[]]$lineas) {
    $detalles.Add("--- $paso (código $($r.Codigo); salida completa en $($r.Log))")
    @($lineas | Select-Object -First 40) | ForEach-Object { $detalles.Add($_) }
}

# 1. Gradle: la suite y el umbral de cobertura (jacocoTestCoverageVerification cuelga de check).
$inicio = Get-Date
$g = Correr 'gradle' @('.\gradlew.bat', 'build')
if ($g.Codigo -ne 0) {
    $errores = @($g.Lineas | Where-Object { $_ -match '^\* What went wrong|^> |error:|FAILED|Rule violated' })
    Detalle 'gradlew build' $g ($(if ($errores) { $errores } else { $g.Lineas | Select-Object -Last 30 }))
}

# 2. Conteo de tests y cobertura desde los XML que dejó Gradle.
$c = Correr 'conteo' @('pwsh', '-NoProfile', '-File', (Join-Path $PSScriptRoot 'conteo-tests.ps1'))
$conteo = @($c.Lineas | Where-Object { $_ -match '^(Tests|Cobertura)' } | ForEach-Object {
        if ($_ -match '^Cobertura de línea') { "$_ (umbral 85 %)" } elseif ($_ -match '^Cobertura de rama') { "$_ (umbral 90 %)" } else { $_ } })
# Si Gradle falló antes de los tests, los XML son de otra corrida: sus números no valen para esta.
$xml = Get-ChildItem 'build\test-results\test' -Filter 'TEST-*.xml' -File -ErrorAction Ignore | Sort-Object LastWriteTime | Select-Object -Last 1
if ($g.Codigo -ne 0 -and (-not $xml -or $xml.LastWriteTime -lt $inicio)) {
    $reporte.Add('Tests: sin resultados de esta corrida (Gradle falló antes de los tests)')
} elseif ($conteo) {
    $conteo | ForEach-Object { $reporte.Add($_) }
} else {
    $reporte.Add("Tests: sin conteo (código $($c.Codigo))")
}
$i = [array]::IndexOf($c.Lineas, 'Fallidos:')
$fallidos = if ($i -ge 0) { @($c.Lineas | Select-Object -Skip ($i + 1)) } else { @() }
if ($fallidos -or $c.Codigo -ne 0) { Detalle 'tests fallidos (conteo-tests.ps1)' $c ($(if ($fallidos) { $fallidos } else { $c.Lineas })) }

# 3. Bruno: levanta la app, recarga test-data.sql, corre la colección y apaga la app.
$bruno = @('pwsh', '-NoProfile', '-File', (Join-Path $PSScriptRoot 'verificar-bruno.ps1'), '-RecargarDatos')
$b = Correr 'bruno' ($bruno + $(if ($Puerto) { '-Puerto', $Puerto }))
if ($b.Codigo -eq 2 -and -not $Puerto -and ($b.Lineas -match 'esta ocupado por PID')) {
    Detalle 'verificar-bruno.ps1, primer intento' $b @($b.Lineas -match 'VERIFICACION DETENIDA')
    $b = Correr 'bruno' ($bruno + '-Puerto', '8083')
}
$fila = { param($m) @($b.Lineas -match "│\s*$m\s*│")[-1] }
$req = & $fila 'Requests'; $tst = & $fila 'Tests'; $ase = & $fila 'Assertions'
if ($req -match '(\d+) \((\d+) Passed' -and $tst -match '(\d+/\d+)' -and $ase -match '(\d+/\d+)') {
    $total = ([regex]::Match($req, '(\d+) \(')).Groups[1].Value
    $pasados = ([regex]::Match($req, '\((\d+) Passed')).Groups[1].Value
    $reporte.Add("Bruno: $pasados/$total requests, $(([regex]::Match($tst, '\d+/\d+')).Value) tests, $(([regex]::Match($ase, '\d+/\d+')).Value) aserciones")
} else {
    $reporte.Add("Bruno: sin resumen (código $($b.Codigo))")
}
if ($b.Codigo -ne 0) {
    $sinTabla = @($b.Lineas | Where-Object { $_ -notmatch '^\s*[┌├└│]|Execution Summary' })
    Detalle "verificar-bruno.ps1" $b ($sinTabla | Select-Object -Last 40)
}

$reporte.Add($(if ($g.Codigo -eq 0) { 'Build: SUCCESS' } else { 'Build: FAILURE' }))
$reporte
if ($detalles.Count) { ''; $detalles }
exit ([int][bool](@($g.Codigo, $c.Codigo, $b.Codigo) | Where-Object { $_ -ne 0 }))
