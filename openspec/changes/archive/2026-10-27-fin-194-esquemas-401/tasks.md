# Tasks

## 1. El 401 en docs/arquitectura.md

Sin skills de dominio: solo documentación.

- [x] 1.1 En `docs/arquitectura.md`, sección *El 401* (líneas 53-57), cambiar «—`Basic` o `Bearer`
  según la cadena, sin `realm`—» por «—`Basic`, `Bearer` o `Telegram` según la cadena, sin
  `realm`—». Se verifica con `grep -n "Telegram" docs/arquitectura.md`, que muestra la línea, y
  comparando contra `SecurityConfig.java:134-145` (las tres instancias de `UnauthenticatedEntryPoint`)
  y `docs/api/generalidades.md:118`.

## 2. Verificación

- [x] 2.1 `.\gradlew.bat build` en verde, con el conteo de tests.
- [x] 2.2 `pwsh -NoProfile -File .claude/scripts/verificar-bruno.ps1 -RecargarDatos` (corre
  `bru run . -r --env local`) en verde, con el conteo de requests.
