# Tasks

Criterios del issue (reacotados en `proposal.md`) y dónde se cubren:

- `.gitattributes` con `* text=auto eol=lf`, `*.bat` CRLF y `*.jar` binario: 1.1.
- Renormalización en commit propio con su sha en `.git-blame-ignore-revs`: 1.3 (esperada vacía).
- Clon nuevo con `core.autocrlf=true` en LF y `git status` limpio: 2.1.
- `gradlew build` y `bru run` en verde: 2.2.

## 1. Fines de línea

Sin skills de dominio.

- [x] 1.1 `.gitattributes`: reemplazar su contenido por `* text=auto eol=lf`, `*.bat text eol=crlf` y una línea `binary` para cada una de `*.jar`, `*.png`, `*.pdf`, `*.mp4`, `*.webm`, `*.ogg`, `*.m4a`. Sale la línea `/gradlew text eol=lf`. Verifica `git check-attr text eol -- gradlew gradlew.bat src/main/resources/application.yaml bruno/assistant/archivos/documento.pdf`: `gradlew` y el yaml con `eol: lf`, el `.bat` con `crlf`, el PDF con `text: unset`.
- [ ] 1.2 Refrescar el working tree: confirmar con `git status --porcelain` que no hay cambios versionados salvo `.gitattributes` y el change, commitearlos (`FIN-93 .gitattributes fija LF para todo el texto`), y después `git rm --cached -r -q .` y `git reset --hard -q`. Verifica `git ls-files --eol`: ningún `w/crlf` salvo `gradlew.bat`, y `documento.pdf` con 15 bytes.
- [ ] 1.3 `git add --renormalize .` y `git status --porcelain`. Si sale vacío, no hay commit ni `.git-blame-ignore-revs` (lo esperado, ver `proposal.md`). Si cambia algún archivo: commit solo con esos cambios (`FIN-93 Renormaliza fines de línea`), y `.git-blame-ignore-revs` con su sha completo y un comentario `# FIN-93 renormalización a LF`, en un commit aparte. Verifica `git show --stat` del commit de renormalización con `git diff --ignore-cr-at-eol` vacío, o el status vacío.

## 2. Verificación

- [ ] 2.1 Clon nuevo: `git clone -q -c core.autocrlf=true --branch feature/fin-93-gitattributes-lf <ruta del repo> <carpeta temporal>`; en él, `git ls-files --eol | grep w/crlf` devuelve solo `gradlew.bat` y `git status --porcelain` sale vacío. Borrar la carpeta temporal.
- [ ] 2.2 `gradlew build` y `bru run . -r --env local` (con `verificar-bruno.ps1 -RecargarDatos`), con los conteos reales.
