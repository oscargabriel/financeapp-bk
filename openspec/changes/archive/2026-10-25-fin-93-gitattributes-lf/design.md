# Design

## Binarios explícitos además de `text=auto`

`text=auto` decide por contenido si un archivo es texto. Los binarios del repo hoy salen bien
detectados (`-text`), salvo `bruno/assistant/archivos/documento.pdf`: es un PDF falso de 15 bytes
solo con texto (`%PDF-1.4\n%%EOF\n`), así que git lo trata como texto y `autocrlf` lo deja en 17
bytes en el working tree. Con `eol=lf` volvería a 15, pero un PDF real con texto plano al principio
podría caer igual en la detección, y en un PDF un cambio de bytes corre los offsets de su `xref`.

- **Elegido:** `binary` explícito para las extensiones binarias que el repo ya tiene (`png`, `pdf`,
  `mp4`, `webm`, `ogg`, `m4a`, además de `jar`). No dependen de la heurística.
- **Descartado:** solo `* text=auto eol=lf`. Funciona hoy salvo el PDF, y deja a la heurística los
  archivos de prueba del asistente que se agreguen después.
- **Descartado:** una lista larga de binarios genéricos (`jpg`, `gif`, `zip`…) que el repo no tiene:
  nada los mantendría, y `text=auto` ya los detecta.

Al pasar `*.pdf` a binario, el working tree del PDF tiene los 17 bytes de `autocrlf`. Si se
renormaliza sin refrescarlo, `--renormalize` tomaría esos bytes como el blob nuevo. Por eso la tarea
1.2 refresca el working tree **antes** de renormalizar.

## Refresco del working tree

El atributo nuevo no reescribe los archivos ya extraídos: hasta un checkout siguen en CRLF.

- **Elegido:** con el working tree sin cambios versionados, `git rm --cached -r -q .` seguido de
  `git reset --hard -q`. Los no versionados y los ignorados (`application-local.yaml`,
  `application-prod.yaml`, `bruno/.env`, `bruno-personal/`) no se tocan.
- **Descartado:** borrar los archivos y `git checkout .`: borra a mano lo que el reset ya resuelve.

Cada clon existente (el de la otra máquina, si la hay) necesita el mismo refresco una vez; un clon
nuevo ya sale en LF. Va en el cuerpo del PR.
