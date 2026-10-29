# Tasks

## 1. Contrato del asistente y de Telegram

Sin skills de dominio: solo documentación.

- [x] 1.1 `docs/api/generalidades.md`, sección *El idioma de `description`* (hoy línea 184): reemplazar
  «El `message` de las respuestas 200 del asistente no sigue esta regla: sigue en español.» por una
  viñeta que diga que el `message` de las respuestas 200 del asistente sale siempre en el idioma
  guardado del usuario (ni `Accept-Language` ni el idioma del mensaje lo cambian), con los montos en
  su formato, y enlace `asistente.md#post-apiassistantmessages`. Verificación:
  `Select-String -Path docs/api/*.md -Pattern 'sigue en español'` no devuelve nada.
- [x] 1.2 `docs/api/telegram.md`: agregar al final la sección `### Textos en inglés` con la tabla
  `| Español | Inglés |` copiada literal de *Los textos del bot en inglés* de
  `openspec/specs/telegram/spec.md` (líneas 718-746), con una frase que diga que en inglés el bot
  manda esos en lugar de los de las tablas de arriba. En el párrafo *Idioma de las respuestas*
  (líneas 52-53) cambiar «los ingleses están en la spec `telegram`» por un enlace a
  `#textos-en-inglés`. Verificación: `Select-String -Path docs/api/*.md -Pattern 'spec'` solo
  devuelve la línea 7 de `contrato-api.md`, y las filas de la tabla nueva coinciden con las de la
  spec.

## 2. Verificación

- [x] 2.1 `.\gradlew.bat build` en verde, con el conteo de tests.
- [x] 2.2 `pwsh -NoProfile -File .claude/scripts/verificar-bruno.ps1 -RecargarDatos` en verde, con el
  conteo de requests.
