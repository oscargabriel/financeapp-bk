# Design

## Context

`bru run system -r --env prod` corre hoy las cuatro requests de `bruno/system/`: el 200 de
`status.yml` y tres 401 (sin credencial, con Bearer, fuera del base-path). La decisión del epic
FIN-13 (18-10-2026) deja solo `status.yml`. El CLI no ve el almacén cifrado de la app de Bruno, así
que todo valor de `prod` llega por `--env-var`. `docs/despliegue.md` ya lee la URL del servicio con
`gcloud run services describe … --format='value(status.url)'` en *Webhook de Telegram*. Comprobado
el 24-10-2026: `bru run system/status.yml --env prod --env-var …` desde `bruno/` ejecuta una sola
request.

## Goals / Non-Goals

**Goals:** un único comando, el mismo en `docs/despliegue.md` y en la colección, que haga una request
y no deje la Basic en el historial.

**Non-Goals:** automatizar la verificación en el pipeline; tocar los requests.

## Decisions

### El comando, documentado en dos lugares y no en un script

```powershell
$servicio = gcloud run services describe financeapp-bk-git --region europe-west1 --format='value(status.url)'
$c = Get-Credential -Message "Basic de prod"
Push-Location bruno
bru run system/status.yml --env prod --env-var "host=$servicio" --env-var "basicUser=$($c.UserName)" --env-var "basicPass=$($c.GetNetworkCredential().Password)"
Pop-Location
Remove-Variable c
```

Desde la raíz del repo, en PowerShell. `bru` sale distinto de 0 si la request falla o si alguna
aserción (200, `status: UP`, `services.postgres: UP`) no se cumple.

- Descartado: un script `verificar-prod.ps1`. Para cuatro líneas agrega un archivo que mantener, y
  los scripts de `.claude/scripts/` son herramientas de agentes, mientras que `docs/despliegue.md`
  lo sigue una persona.
- La copia de la colección (`opencollection.yml`) y la de `docs/despliegue.md` tienen que coincidir;
  «Rotar un secreto» no copia el comando, remite a «Desplegar».

### La URL desde `gcloud`, la Basic con `Get-Credential`

- La URL del servicio no se versiona (repo público) y teclearla es un error posible: `gcloud` la da
  exacta para la revisión activa, igual que en *Webhook de Telegram*.
- La Basic se pide con `Get-Credential`, como ya documentaba la colección: no queda en el historial
  y prueba la credencial que tienen los clientes.
- Descartado: leer `basic-password` de Secret Manager (`gcloud secrets versions access`). Evita
  teclear, pero `BASIC_USERNAME` es una variable en texto plano del servicio y no un secreto, así que
  harían falta dos lecturas distintas, y exige que la cuenta personal tenga acceso al secreto.

### Las tres variables salen solo de `prod`

`userId`, `testUserEmail` y `testUserPassword` siguen en `local.yml` (los usan `auth/`, `home/`,
`installments/`, `pending/`, `recurrences/`, `reports/` y `telegram/`). En `prod` sobran: sin ellas,
correr por error una carpeta que hace login contra producción manda el texto `{{testUserEmail}}` sin
resolver y recibe 401, en vez de entrar con una cuenta real.

## Risks / Trade-offs

- Las otras tres requests de `system/` dejan de correrse contra producción: las cadenas de seguridad
  ya las verifican `JwtSecurityIT` y la colección en `local`, con el mismo `SecurityConfig` que va a
  la imagen.
- La verificación contra la revisión activa la corre el usuario: `Get-Credential` necesita una
  consola interactiva de PowerShell y la Basic de producción no está al alcance del agente. En este
  change no se corrió contra producción (decisión del usuario, 24-10-2026): se validó en local, y la
  primera corrida real será la del siguiente despliegue.
