# Proposal

Origen: FIN-93, del epic FIN-74 (Calidad y mantenimiento). Aplica la decisión del epic *Los dos repos
fijan fin de línea LF con `.gitattributes`* (14-10-2026). La del front es FIN-92 y va en su repo.

## Why

`.gitattributes` solo fija `gradlew` en LF, `*.bat` en CRLF y `*.jar` como binario. El resto sigue
`core.autocrlf=true` de la máquina y sale en CRLF en el working tree, así que las sesiones que editan
con `sed -i` o PowerShell tienen que lidiar con dos fines de línea según por dónde escriban.

**Lo que dice el repo hoy (`git ls-files --eol`, 25-10-2026).** El índice ya está en LF: 2541
archivos `i/lf w/crlf`, 4 `i/lf w/lf`, 7 binarios (`-text`) y un `.gitkeep` vacío. Ningún blob
versionado tiene CRLF. El CRLF existe solo en el working tree, por la conversión de `autocrlf` al
hacer checkout. Eso cambia dos criterios del issue:

- *La renormalización va en un commit que solo cambia fines de línea, con su sha en
  `.git-blame-ignore-revs`*: `git add --renormalize .` corre igual, pero con el índice ya en LF no
  cambia ningún blob, así que no hay commit de renormalización ni sha que ignorar. No se crea
  `.git-blame-ignore-revs`: un archivo vacío no ignora nada. Si la renormalización sí cambiara algún
  archivo, va en su commit propio y su sha al archivo, como pide el issue (tarea 1.3).
- *Con `core.autocrlf=true`, un clon nuevo deja los archivos de texto en LF y `git status` limpio*:
  se cumple porque `eol=lf` en `.gitattributes` tiene precedencia sobre `core.autocrlf`.

## What Changes

- `.gitattributes` con `* text=auto eol=lf` como regla general. Se conservan `*.bat text eol=crlf`
  y `*.jar binary`, y se quita la línea de `gradlew`, que la regla general ya cubre.
- Binarios explícitos para los tipos que el repo ya versiona: `*.png`, `*.pdf`, `*.mp4`, `*.webm`,
  `*.ogg`, `*.m4a`. El porqué, en `design.md`.
- Renormalización con `git add --renormalize .`, esperada vacía.
- Refresco del working tree de este clon para que pase de CRLF a LF.

Sin cambios de comportamiento del sistema: `skip_specs: true`.

## Fuera de alcance

- `financeapp-fr` (FIN-92) y la raíz `1-finanzas`, que no es este repo.
- El `core.autocrlf` de cada máquina: no hace falta cambiarlo, el atributo manda.
- Las reglas de `openspec/config.yaml` y de los skills que advierten sobre `sed` y los fines de línea:
  se mantienen desde la raíz (decisión del epic del 14-10-2026).
