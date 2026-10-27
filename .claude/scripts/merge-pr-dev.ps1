param([Parameter(Mandatory)][int]$Pr)

# Solo mergea PRs cuya base sea dev: main es produccion y su merge es del usuario.
$ErrorActionPreference = 'Stop'

$info = gh pr view $Pr --json baseRefName,state | ConvertFrom-Json
if ($info.baseRefName -ne 'dev') {
    Write-Error "El PR #$Pr apunta a '$($info.baseRefName)', no a dev. No se mergea."
    exit 1
}
if ($info.state -ne 'OPEN') {
    Write-Error "El PR #$Pr esta en estado $($info.state)."
    exit 1
}

# Solo se mergea en verde. El tope deja la llamada por debajo de los 10 min que admite el shell del
# agente; al agotarse, el PR sigue abierto y se retoma corriendo de nuevo este script.
$limite = (Get-Date).AddMinutes(8)
function Detener([string]$motivo) {
    Write-Error "$motivo No se mergea. Se retoma con .claude/scripts/merge-pr-dev.ps1 $Pr."
    exit 1
}

# Recien creado el PR (o tras un push), el check tarda en registrarse y gh responde "no checks
# reported" con salida 1, la misma de un check fallido; --watch tambien sale ahi. Se espera a que
# aparezca: salida en JSON, sea cual sea el codigo (8 mientras esta pendiente).
while ($true) {
    $salida = gh pr checks $Pr --json bucket 2>&1
    if ("$salida".TrimStart().StartsWith('[')) { break }
    if ("$salida" -notmatch 'no checks reported') { Detener "gh pr checks fallo: $salida." }
    if ((Get-Date) -ge $limite) { Detener "El PR #$Pr no registro ningun check en 8 min." }
    Start-Sleep -Seconds 10
}

$restante = [int]($limite - (Get-Date)).TotalMilliseconds
$watch = Start-Process gh -ArgumentList 'pr', 'checks', $Pr, '--watch', '--fail-fast', '--interval', '20' -NoNewWindow -PassThru
if (-not $watch.WaitForExit([Math]::Max($restante, 0))) {
    $watch.Kill()
    Detener "Los checks del PR #$Pr no terminaron en 8 min."
}

# El veredicto sale de los buckets y no del codigo de --watch: un check cancelado o que quedo
# pendiente tampoco es verde.
$noVerdes = @(gh pr checks $Pr --json name,bucket | ConvertFrom-Json | Where-Object bucket -notin 'pass', 'skipping')
if ($noVerdes) {
    Detener "Checks del PR #$Pr sin pasar: $(($noVerdes | ForEach-Object { "$($_.name)=$($_.bucket)" }) -join ', ')."
}

gh pr merge $Pr --merge
if ($LASTEXITCODE -ne 0) { exit $LASTEXITCODE }

# Cambios locales ajenos a la entrega pueden impedir el checkout: se apartan y se reponen.
$sucio = git status --porcelain --untracked-files=no
if ($sucio) { git stash push -m "merge-pr-dev-$Pr" | Out-Null }
git checkout dev
git pull --ff-only
if ($sucio) { git stash pop }
git log --oneline -1

# Las feature/* que ya llegaron a main estan entregadas: se borran en el remoto y en local.
git fetch --prune origin
git branch -r --merged origin/main --format='%(refname:short)' |
    Where-Object { $_ -like 'origin/feature/*' } |
    ForEach-Object { git push origin --delete ($_ -replace '^origin/', '') }
git branch --merged origin/main --format='%(refname:short)' |
    Where-Object { $_ -like 'feature/*' } |
    ForEach-Object { git branch -d $_ }
