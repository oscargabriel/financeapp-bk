# Design

## Context

Ver `proposal.md` para la motivación.

En `bruno/opencollection.yml`, la colección declara `auth: bearer` con `token: "{{accessToken}}"` heredado por defecto. El único request que produce `accessToken` para el usuario del escenario (`prueba@financeapp.local`) es `bruno/auth/login.yml` mediante `bru.setVar("accessToken", res.getBody().accessToken)`. Ninguna carpeta fuera de `bruno/auth/` consume `refreshToken` ni `refreshLogin` de `auth/`.

Actualmente `.claude/scripts/verificar-bruno.ps1` invoca:

```powershell
& $bru.Source run $Objetivo -r --env local --reporter-json $reporte --reporter-skip-all-headers `
    --reporter-skip-body @extra
```

Bru CLI (`bru run [paths...]`) acepta múltiples rutas en la misma corrida —por ejemplo un archivo de request seguido de una carpeta (`bru run auth/login.yml monthly-spending -r --env local`)— y conserva las variables de runtime (`bru.setVar`) entre ellas.

## Goals / Non-Goals

**Goals:**
- Permitir que `verificar-bruno.ps1 -Objetivo <carpeta>` (y `-Objetivo <carpeta/request.yml>`) pase en verde para cualquier carpeta o request que requiera `{{accessToken}}`, sin modificar ningún archivo de `bruno/`.
- Mantener sin cambios el comportamiento de la colección entera (`-Objetivo .` o sin `-Objetivo`) y de `-Objetivo auth` (sin duplicar `auth/login.yml`).

**Non-Goals:**
- Resolver dependencias entre requests individuales dentro de una misma carpeta cuando se pasa un único `.yml` que depende de un request previo de su propia carpeta.
- Ejecutar `check-refresh-tokens.sql` en corridas parciales.

## Decisions

### 1. Anteponer `auth/login.yml` en la misma llamada a `bru run`

Normalizar `$Objetivo` eliminando prefijos `./` o `.\` repetidos y barras finales `/` o `\`:

```powershell
$objetivoNormalizado = ($Objetivo -replace '^(\.[\\/])+', '') -replace '[\\/]+$', ''
$esColeccionEntera = $objetivoNormalizado -eq '.' -or $objetivoNormalizado -eq ''
$objetivos = if ($esColeccionEntera -or $objetivoNormalizado -match '^auth([\\/]|$)') {
    @($Objetivo)
} else {
    @('auth/login.yml', $Objetivo)
}
```

Y pasar `@objetivos` a `& $bru.Source run @objetivos -r --env local ...`.

**Alternativas descartadas:**
- *Hacer `POST /api/auth/login` desde PowerShell (`Invoke-RestMethod`) y pasar `--env-var accessToken=<jwt>`*: duplicaría el parseo de `bruno/.env` y `bruno/environments/local.yml` en el script, expondría el JWT en la línea de comandos del proceso y se desincronizaría si cambia el login.
- *Rechazar `-Objetivo` para carpetas que piden JWT (segunda opción del issue)*: dejaría sin resolver la necesidad de verificar una carpeta puntual durante el desarrollo y obligaría a correr toda la colección en cada cambio.
- *Detectar por `folder.yml` qué carpetas heredan Bearer*: sería frágil e incompleto porque carpetas con Basic o secreto de webhook (`system/`, `telegram/`) también tienen requests que usan `{{accessToken}}` explícitamente (`status-con-bearer.yml`, `webhook-con-bearer.yml`). Correr `auth/login.yml` antes de cualquier objetivo fuera de `.` y `auth/` suma un solo request (~20 ms) y no interfiere con carpetas que no usan el token (`auth-google/` crea usuarios nuevos y `auth-intentos/` usa IPs sintéticas y correos propios).

### 2. Reutilizar `$esColeccionEntera` en `check-refresh-tokens.sql`

El chequeo 6 (`docs/database/check-refresh-tokens.sql`) sigue corriendo únicamente con `-RecargarDatos` y la colección entera, usando `$esColeccionEntera` en lugar de `($Objetivo -replace '[\\/]+$', '') -eq '.'`, para tratar `./` y `.\` de forma consistente.

### 3. Documentación en `docs/verificacion.md`

Documentar `-Objetivo <carpeta>` en `docs/verificacion.md` (tanto el login previo automático de `verificar-bruno.ps1` como el equivalente `bru run auth/login.yml <carpeta> -r --env local` en la sección de `bru` suelto). No contradice ni modifica reglas de `AGENTS.md`.

## Risks / Trade-offs

- [Dependencia de ruta `auth/login.yml`] Si `bruno/auth/login.yml` se renombrara o moviera, las corridas con `-Objetivo` fallarían al instante → el error sale directo en `bru` con código distinto de 0 y la ruta es el punto de entrada estable documentado en `bruno/opencollection.yml`.
- [1 request extra en carpetas sin JWT] Carpetas como `auth-google` o `auth-intentos` ejecutan `auth/login.yml` antes → coste despreciable (~20 ms) y sin conflicto con sus datos ni aserciones.
