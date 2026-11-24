# Uso: conteo-tests.ps1
# Los numeros de tests y cobertura de la ultima corrida de Gradle, para el reporte de verificar. Suma
# los atributos tests, failures, errors y skipped de build\test-results\test\TEST-*.xml (JUnit) y lee
# los contadores LINE y BRANCH de la raiz de build\reports\jacoco\test\jacocoTestReport.xml, que miden
# las mismas clases que jacocoTestCoverageVerification. Lista los tests fallidos con la primera linea
# de su mensaje; el stacktrace completo queda en el XML de su clase.
# Codigos: 0 leido (aunque haya fallidos), 2 no hay XML de tests.
$ErrorActionPreference = 'Stop'
[Console]::OutputEncoding = [Text.UTF8Encoding]::new($false)

$repo = (Resolve-Path (Join-Path $PSScriptRoot '..\..')).Path
$resultados = Join-Path $repo 'build\test-results\test'
$jacoco = Join-Path $repo 'build\reports\jacoco\test\jacocoTestReport.xml'

$xmls = @(Get-ChildItem $resultados -Filter 'TEST-*.xml' -File -ErrorAction SilentlyContinue)
if (-not $xmls) {
    Write-Host "No hay XML de tests en ${resultados}: corre gradlew build antes." -ForegroundColor Red
    exit 2
}

$total = 0; $malos = 0; $omitidos = 0
$fallidos = [System.Collections.Generic.List[string]]::new()
foreach ($x in $xmls) {
    $suite = ([xml](Get-Content -LiteralPath $x.FullName -Raw)).testsuite
    $total += [int]$suite.tests; $malos += [int]$suite.failures + [int]$suite.errors; $omitidos += [int]$suite.skipped
    foreach ($c in @($suite.testcase) | Where-Object { $_.failure -or $_.error }) {
        $f = @($c.failure) + @($c.error) | Where-Object { $_ } | Select-Object -First 1
        # Un elemento sin atributos llega como texto.
        $texto = if ($f -is [string]) { $f } elseif ($f.message) { $f.message } else { $f.InnerText }
        $fallidos.Add("  $($c.classname).$($c.name): $((("$texto" -split '\r?\n') | Where-Object { $_.Trim() } | Select-Object -First 1).Trim())")
    }
}
$corrida = ($xmls | Measure-Object LastWriteTime -Maximum).Maximum
"Tests: $($total - $malos - $omitidos) pasados, $malos fallidos, $omitidos omitidos (total $total)"

# Truncado a un decimal, no redondeado: 84,96 % no puede mostrarse como 85,0 %.
function Porcentaje($contador) {
    $cubiertos = [double]$contador.covered; $todos = $cubiertos + [double]$contador.missed
    if (-not $todos) { return 'sin datos' }
    '{0:0.0} %' -f ([math]::Floor($cubiertos / $todos * 1000) / 10)
}
if (Test-Path -LiteralPath $jacoco) {
    $contadores = @(([xml](Get-Content -LiteralPath $jacoco -Raw)).report.counter)
    "Cobertura de línea: $(Porcentaje ($contadores | Where-Object type -eq 'LINE'))"
    "Cobertura de rama: $(Porcentaje ($contadores | Where-Object type -eq 'BRANCH'))"
} else {
    "Cobertura: no hay $jacoco"
}
"(XML de tests escritos hasta el $($corrida.ToString('dd-MM-yyyy HH:mm')); $($xmls.Count) clases)"
if ($fallidos.Count) {
    'Fallidos:'
    $fallidos
}
