# Tasks

## 1. Soporte de `-Objetivo` con JWT en `verificar-bruno.ps1` y documentación

Skills: ninguna.

- [x] 1.1 Editar `.claude/scripts/verificar-bruno.ps1` (bloque de invocación a `bru` en líneas 278-290 y chequeo 6 en línea 319): normalizar `$Objetivo` en `$objetivoNormalizado`, calcular `$esColeccionEntera`, armar `@objetivos` anteponiendo `'auth/login.yml'` cuando no sea colección entera ni `^auth([\\/]|$)`, pasar `@objetivos` a `& $bru.Source run`, y usar `$esColeccionEntera` en la condición de `check-refresh-tokens.sql`. Verificar corriendo `pwsh -NoProfile -File .claude/scripts/verificar-bruno.ps1 -RecargarDatos -Objetivo monthly-spending` (cubre el primer criterio de FIN-308: pasa en verde sin cambiar aserciones de `bruno/monthly-spending/`) y `pwsh -NoProfile -File .claude/scripts/verificar-bruno.ps1 -RecargarDatos -Objetivo auth` (comprueba que `auth` no duplica `auth/login.yml` y pasa en verde).
- [x] 1.2 Actualizar `docs/verificacion.md` (secciones `## Qué hace el script` y `## bru suelto`) para documentar que `-Objetivo <carpeta>` antepone `auth/login.yml` salvo en `.` y `auth/` y que en `bru` suelto se puede pasar `bru run auth/login.yml <carpeta> -r --env local`. Verificar leyendo las secciones editadas y comprobando que los comandos documentados coinciden con `.claude/scripts/verificar-bruno.ps1`.

## 2. Verificación completa

Skills: ninguna.

- [x] 2.1 Ejecutar `.\gradlew.bat build` y `pwsh -NoProfile -File .claude/scripts/verificar-bruno.ps1 -RecargarDatos` (colección entera) y registrar los conteos reales en verde (cubre el criterio de verificación de FIN-308).
