# Tasks

## 1. Reglas de permiso de Antigravity

- [x] 1.1 Verificar con el usuario que `~/.gemini/antigravity-cli/settings.json` (fuera del repo, protegido por límite fijo del CLI) reemplace las reglas `deny` de herramientas de archivo sobre `<repo>/bruno-personal` por `<repo>/bruno-personal/environments` (ruta absoluta sin comodines). Verificación: `read_file` sobre `bruno-personal/opencollection.yml` devuelve el contenido del archivo en lugar de `Matches user-configured deny rule`.
- [x] 1.2 Documentar en `.agents/rules/antigravity.md` (sección *Permisos* / *Modo auto*) que las reglas `deny` de usuario para la colección personal deben acotarse a `<repo>/bruno-personal/environments` (ruta absoluta, sin comodines) para permitir `read_file`, `write_file` y `edit_file` sobre los requests manteniendo bloqueados los entornos y cualquier comando de shell en `guardia.ps1`. Verificación: revisión del diff en `.agents/rules/antigravity.md` sin rutas locales de la máquina ni historial de issues.

## 2. Replicar requests pendientes en `bruno-personal/` y verificar protecciones

Skills: bruno-cli

- [x] 2.1 Replicar en `bruno-personal/` (sin ejecutar, conservando `info`, `http` —método, URL, cuerpo, `auth`—, `settings` y `docs`, sin bloque `runtime`) los 9 requests nuevos de `FIN-317`:
  - `bruno/monthly-spending/gasto-mensual-mes-anterior-al-minimo.yml` → `bruno-personal/monthly-spending/gasto-mensual-mes-anterior-al-minimo.yml`
  - `bruno/monthly-spending/gasto-mensual-mes-posterior-al-maximo.yml` → `bruno-personal/monthly-spending/gasto-mensual-mes-posterior-al-maximo.yml`
  - `bruno/reports/reporte-fecha-anterior-al-minimo.yml` → `bruno-personal/reports/reporte-fecha-anterior-al-minimo.yml`
  - `bruno/reports/reporte-fecha-posterior-al-maximo.yml` → `bruno-personal/reports/reporte-fecha-posterior-al-maximo.yml`
  - `bruno/reports/reporte-filtro-mas-de-50.yml` → `bruno-personal/reports/reporte-filtro-mas-de-50.yml`
  - `bruno/reports/saldo-fecha-anterior-al-minimo.yml` → `bruno-personal/reports/saldo-fecha-anterior-al-minimo.yml`
  - `bruno/reports/saldo-fecha-posterior-al-maximo.yml` → `bruno-personal/reports/saldo-fecha-posterior-al-maximo.yml`
  - `bruno/shares/mas-de-50-partes.yml` → `bruno-personal/shares/mas-de-50-partes.yml`
  - `bruno/shares/persona-repetida-mayusculas.yml` → `bruno-personal/shares/persona-repetida-mayusculas.yml`
  Verificación: cada archivo se escribe con `write_file` y se relee con `read_file` confirmando YAML válido, ruta/cuerpo/auth idénticos y ausencia de `runtime`.
- [x] 2.2 Replicar en `bruno-personal/` (sin ejecutar, mismo criterio: ruta, cuerpo y autenticación, sin `runtime`) el caso adicional de `FIN-318`:
  - `bruno/auth/login-payload-invalido.yml` → `bruno-personal/auth/login-payload-invalido.yml`
  Verificación: el archivo se escribe con `write_file` y se relee con `read_file` confirmando YAML válido, cuerpo y ausencia de `runtime`.
- [x] 2.3 Verificar las protecciones en Antigravity: comprobar que `read_file` sobre `bruno-personal/environments/prod.yml` sigue siendo denegado y que un comando de shell que nombra `bruno-personal` sigue siendo denegado por `guardia.ps1`. Verificación: ambas llamadas devuelven error de denegación antes de ejecutarse.

## 3. Verificación final

- [x] 3.1 Ejecutar la verificación completa del repo (`gradlew build` y `bru run . -r --env local` vía `verificar`) y reportar los conteos reales en verde.
