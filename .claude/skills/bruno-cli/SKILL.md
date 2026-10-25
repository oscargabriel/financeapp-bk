---
name: bruno-cli
description: >
  Use when creating, editing, or running Bruno API collections — in the YAML format
  (opencollection.yml, folder.yml, request and environment .yml) or in the older .bru format
  (meta, method, headers, query, body, auth, vars, assert, tests, scripts) — or when using the
  `bru` CLI (`bru run` with env, reporters, tags, tests, data-driven runs). Skip for
  Postman/Insomnia collections or other API clients.
---

# Bruno CLI Skill

Editar y ejecutar colecciones de Bruno. Las colecciones son archivos de texto plano en disco;
Claude los lee/edita directamente. El CLI `bru` corre los requests.

## Contexto

- CLI `bru` **4.1.0** (npm global bajo `C:\nvm4w\nodejs`, en PATH) y app de escritorio **4.1.0**.
  Shell = PowerShell 7. La app y el CLI comparten los mismos archivos: editar y refrescar en la app.
- **Hub ACME**: `~\trabajo\ACME\COLECCIONES\api-collections\` — 39
  colecciones en formato `.bru` (Emisión Flotillas, Pricing, Multirramo, catálogos…). Cada
  subcarpeta con `bruno.json` es una colección propia. **No** usa carpeta `environments/`: separa
  por carpetas anidadas de ambiente/producto.
- **Colecciones en YAML** (referencia del esquema real, escrito por la app):
  `Desktop\importante\final\academic-report-system-back\bruno\` y
  `Desktop\importante\newsletter-generator-una\bruno\`.
- **financeapp-bk**: `proyectos\1-finanzas\financeapp-bk\bruno\` — YAML, con
  `environments/local.yml` y `prod.yml`.

## El MCP oficial

Todavía no se usa en este proyecto. Qué ofrece y cuándo valdría la pena: `references/mcp.md`.

## Dos formatos

Desde Bruno **v3.1** el formato por defecto es **OpenCollection YAML**. El `.bru` sigue soportado
con paridad de features y no está deprecado.

| Rol | YAML (default) | `.bru` (legado) |
|---|---|---|
| Raíz de colección | `opencollection.yml` (lleva también la config) | `bruno.json` + `collection.bru` |
| Carpeta | `folder.yml` | `folder.bru` |
| Request | `<request>.yml` | `<request>.bru` |
| Environment | `environments/<env>.yml` | `environments/<env>.bru` |

**Regla de decisión:** colección existente → seguir el formato que ya tiene, sin mezclar. Colección
nueva → YAML. **No hay comando de migración** `.bru` → `.yml` en el CLI: es reescritura manual
(`bru import` solo trae specs OpenAPI/WSDL).

## Sintaxis YAML (esencial)

**Request** (`system/status.yml`) — `auth` es el escalar `inherit` o `none`; las aserciones van en
`runtime.assertions` como lista, y los valores numéricos entre comillas:
```yaml
info:
  name: Status
  type: http
  seq: 1

http:
  method: GET
  url: "{{baseUrl}}/status"
  auth: inherit

runtime:
  assertions:
    - expression: res.status
      operator: eq
      value: "200"

docs: |
  Markdown libre. A nivel request es string plano.
```

**Raíz** (`opencollection.yml`) — el auth heredado va en `request.auth`, no en `http.auth`:
```yaml
opencollection: 1.0.0

info:
  name: mi-coleccion

request:
  auth:
    type: basic
    username: "{{user}}"
    password: "{{pass}}"

extensions:
  bruno:
    ignore:
      - node_modules
      - .git
```

**Environment** — las variables son una **lista**, nunca un mapa `clave: valor`:
```yaml
name: local
variables:
  - name: baseUrl
    value: http://localhost:8080
    enabled: true
    secret: false
    type: text
```

`folder.yml` lleva `info: {name, type: folder, seq}` y opcionalmente `request: {auth: inherit}`.

Todas las claves, operadores de `assertions`, `runtime.scripts`, `http.body` y tipos de `auth`:
`references/opencollection-yml.md`.

## Sintaxis `.bru`

Este proyecto usa el formato YAML. Para el formato `.bru`: `references/bru-esencial.md` y, en
detalle, `references/bru-lang.md`.

## Secretos

Convención oficial, igual para ambos formatos: un `.env` en la **raíz de la colección**, leído con
`{{process.env.MI_VAR}}` desde los environments o los requests. La carga no depende del formato.

- `.env` → **nunca** se versiona.
- `.env.sample` → plantilla versionada, sin valores reales.
- `.gitignore` **dentro de la colección** (es lo que genera la propia app), no una entrada en el
  `.gitignore` raíz del repo:
  ```
  # Secrets
  .env*
  !.env.sample

  # Dependencies
  node_modules
  ```
  La negación es necesaria: `.env*` a secas también tapa el `.env.sample`.

## Ejecutar con el CLI

`bru run [paths...]` corre un request, varios, o una carpeta. Correr desde la raíz de la colección
(donde vive `opencollection.yml` o `bruno.json`).

| Flag | Uso |
|---|---|
| `--env <name>` | Selecciona `environments/<name>.yml` (o `.bru`). |
| `--env-file <path>` | Archivo de env explícito (`.bru` o `.json`). |
| `--env-var k=v` | Sobrescribe una variable (repetible). |
| `-r` | Recursivo (carpetas anidadas). |
| `--reporter-json/-junit/-html <file>` | Genera reporte. |
| `--tests-only` | Solo requests con `tests` **o assertion activa**. |
| `--bail` | Detiene al primer fallo. |
| `--tags` / `--exclude-tags` | Filtra por tags (coma-separados). |
| `--delay <ms>` / `--iteration-count <n>` | Pausa entre requests / repeticiones. |
| `--csv-file-path` / `--json-file-path` | Ejecución data-driven. |
| `--sandbox safe\|developer` | `safe` por defecto (v3+); `developer` habilita fs/npm en scripts. |
| `--insecure` / `--verbose` | Ignora TLS / salida detallada. |

Ejemplos:
```powershell
bru run system/status.yml --env local
bru run . -r --env local
bru run "Issuance Service Dev" -r --env dev --reporter-html report.html
```

Todos los flags, recetas de reporters/CI y data-driven: `references/bru-cli.md`.

## Flujos de trabajo

1. **Nuevo request** en una colección existente: leer un archivo vecino para copiar la convención
   (formato, auth, `{{baseUrl}}`, `seq`) y crear el nuevo con la misma forma.
2. **Nuevo/editar environment**: `environments/<env>.yml` (o `.bru`); el nombre de archivo es el
   valor de `--env`.
3. **Correr y verificar**: `bru run <target> --env <env>`; para evidencia usar `--reporter-json`.
4. **Encadenar requests**: capturar valores con `bru.setVar(...)` en `runtime.scripts` de tipo
   `after-response` (o `script:post-response` en `.bru`) y consumirlos con `{{var}}` después
   (correr la carpeta con `-r` para preservar el orden).

## Precauciones (Red Flags)

- **Verificar `--env` antes de correr.** `bru run` hace HTTP real; las colecciones de **Emisión
  crean pólizas/recibos reales**. Preferir ambientes Dev/Qa; nunca correr Emisión contra prod sin
  confirmación explícita del usuario.
- `bru run` **no** está auto-permitido en `settings.json` (pide confirmación a propósito). No
  sortear ese prompt.
- No asumir `.bru`: mirar primero si la colección tiene `opencollection.yml`. Escribir un `.bru` en
  una colección YAML (o al revés) produce archivos que la app no muestra.
- `body:json` tolera comentarios `//` (JSONC), como en los payloads grandes de ACME — no romperlos
  al editar.
- No existe subcomando `environments`: el ambiente se elige con `bru run --env <name>`.

Decir que una colección "pasa" requiere la salida de `bru run` con 0 fallos: un archivo puede verse
correcto y fallar por un `{{var}}` sin resolver en el environment.

## Reference Files

- `references/opencollection-yml.md` — Referencia completa del formato YAML (default desde v3.1):
  claves de `opencollection.yml`, `folder.yml`, requests y environments, `runtime.assertions` y
  `runtime.scripts`, `http.body`, tipos de `auth`, `settings`. Leer antes de crear o editar una
  colección YAML.
- `references/bru-lang.md` — Referencia completa del lenguaje Bru (`.bru`, formato legado):
  todos los `body:*`, `auth:*`, vars, scripts, operadores de `assert` y `tests`.
- `references/bru-cli.md` — Referencia completa de `bru run` y `bru import`: todos los flags,
  recetas de reporters para CI, ejecución data-driven (CSV/JSON), tags y `--sandbox developer`.
