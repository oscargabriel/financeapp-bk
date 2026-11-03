# Tasks

Los `.ps1` de `.claude/scripts/` no tienen arnés de tests: los criterios se comprueban corriendo el script. El fallo previo está medido en `design.md`, así que no hace falta repetirlo. Ningún grupo nombra skills de dominio: no se toca nada de su tabla.

Reglas para las pruebas del grupo 2:

- El ajeno es siempre un **proceso aparte**, nunca la sesión del agente: `Start-Process pwsh -ArgumentList '-NoProfile','-File',<ruta absoluta de socket-ajeno.ps1>,'-Ip',<ip>,'-Puerto',<puerto>,'-Registro',<archivo>,'-Vida',<segundos>[,'-EsperarArchivo',<ruta absoluta de back.log>][,'-Http'] -WindowStyle Hidden -PassThru`.
- `socket-ajeno.ps1` está en `$env:TEMP\fin-254\`, fuera del repo. Si no está, se reescribe: espera a que exista `-EsperarArchivo`, abre un `TcpListener` en `-Ip` y `-Puerto`, escribe `escuchando <PID>` en `-Registro`, con `-Http` contesta `HTTP/1.1 200 OK` a cada conexión, y termina solo al cumplir `-Vida`. Los agentes no tienen permiso para cerrar procesos.
- `-EsperarArchivo` con `build\servidores\back.log` hace que el ajeno aparezca después de la comprobación inicial, sin ningún gancho en el script. Antes de esa corrida se borra el `back.log` que haya, o el ajeno se abre antes de tiempo y el script sale con código 2.
- La viveza se comprueba con `Get-Process -Id <pid> -ErrorAction SilentlyContinue`. Dar a `-Vida` más margen que la corrida (150 s) y esperar a que el puerto quede libre antes de la prueba siguiente.
- Cada corrida parte con el 8081 y el 8083 libres y sin `build\servidores\estado.json`. Si la base local no está disponible y la app no arranca, se reporta como bloqueo, sin dar el criterio por cumplido.

## 1. `.claude/scripts/servidores.ps1`

Los mensajes y comentarios del script van sin tildes, como el resto del archivo. Las líneas son las del archivo antes de este change.

- [x] 1.1 `QuienEscucha` (líneas 29-36): cambiar `Select-Object -First 1 -ExpandProperty OwningProcess` por `Select-Object -ExpandProperty OwningProcess -Unique`, y decir en el comentario que devuelve todos los dueños porque puede haber más de uno (`0.0.0.0` y `::`) y el orden de las filas no está garantizado. Justo debajo, agregar `Propio([int]$puerto)`, que filtra `QuienEscucha $puerto` por `(Get-CimInstance Win32_Process -Filter "ProcessId=$_").CommandLine -like "*--servidores.corrida=$corrida*"`, con un comentario que explique por qué una marca por corrida (el java es hijo del daemon de Gradle, y `verificar-bruno.ps1` lanza desde esta misma carpeta una línea de comando igual a la de este script), y `Describir([int[]]$ids)`, que devuelve `PID n (nombre)` unidos con `, `, con `Get-Process -ErrorAction SilentlyContinue`. Se verifica en 2.1 a 2.6.
- [x] 1.2 `Esperar` (líneas 45-61): `$id = Propio $puerto` en la línea 51 y el comentario de la línea 45 dice que devuelve el PID propio; el resto de la función no cambia. Se verifica en 2.2 y 2.5.
- [x] 1.3 `Liberado` (líneas 67-71) pasa a ser `Soltado([int]$puerto, [int]$id)`: espera hasta 15 s mientras `$id -in (QuienEscucha $puerto)`, con un comentario de que espera al PID y no al puerto porque un ajeno no debe agotar la espera, y no devuelve nada. Bloque `-Detener` (líneas 77-88): `if ($s.pid -in (QuienEscucha $s.puerto)) { Cerrar $s.pid }`, `Soltado $s.puerto $s.pid`, y `$ocupantes = @(QuienEscucha $s.puerto)`. Si `$s.pid -in $ocupantes`, `sigue arriba` en rojo y código 3, como hoy. Si hay otros, el aviso amarillo de hoy con `Describir $ocupantes`. Si no, `detenido, puerto libre`. La línea 89 no cambia. Se verifica en 2.4 y 2.5.
- [x] 1.4 Comprobación inicial de `-Levantar` (líneas 99-103): `$ocupantes = QuienEscucha $puerto`, y el mensaje de `Salir 2` usa `Describir $ocupantes`, conservando la frase de que el script no cierra procesos ajenos. Se quita la variable `$proceso`. Se verifica en 2.6.
- [x] 1.5 Lanzamiento (línea 110): antes de `Lanzar`, `$corrida = [guid]::NewGuid().ToString('N')`, y la orden queda `"`"$(Join-Path $repo 'gradlew.bat')`" bootRun --console=plain `"--args=--servidores.corrida=$corrida`""`. El comentario de la línea 112 agrega que se anota el que escucha y lleva la marca. Se verifica en 2.5.
- [x] 1.6 Ruta de fallo (líneas 114-118): con `Get-Content … -Tail 30` donde está, calcular `$propios = @(Propio $puerto)` y `$ajenos = @(QuienEscucha $puerto | Where-Object { $_ -notin $propios })` antes de `Cerrar`, con un comentario del porqué (después, el servidor recién cerrado aún puede salir en la lista). Armar `$fallo` con el mensaje de hoy y, si hay ajenos, agregar ` El puerto $puerto lo ocupa $(Describir $ajenos), que no es de este script y no se cierra.`. Cerrar con `Cerrar ($propios + $lanzador.Id)` y `Salir 3 $fallo`. Se verifica en 2.1 a 2.3.

## 2. El script contra la app real

- [x] 2.1 **Criterio 1, ajeno que parece propio.** Ajeno mudo en `0.0.0.0:8081` con `-EsperarArchivo` en `back.log` y `-Registro` dentro de `build\servidores\`, para que su línea de comando lleve `<repo>\build\`, y `-Levantar`. Se verifica: código 3, el ajeno sigue vivo, el mensaje nombra su PID y no existe `estado.json`.
- [x] 2.2 **Criterio 1 y 2, ajeno que responde HTTP (la prueba que anotaba al ajeno).** Ajeno con `-Http` en `0.0.0.0:8081` con `-EsperarArchivo`, y `-Levantar`. Se verifica: código 3 (hoy, 0), el ajeno sigue vivo, el mensaje nombra su PID y no existe `estado.json`.
- [x] 2.3 **Criterio 1, otra dirección.** Ajeno mudo en `::1:8081` con `-EsperarArchivo`, y `-Levantar`. Se verifica: código 3, el ajeno sigue vivo, el mensaje nombra su PID y no existe `estado.json`.
- [x] 2.4 **Criterio 2, `-Detener` con dos dueños (la prueba que falló antes).** Un «servidor» en `0.0.0.0:8083` y un ajeno en `:::8083`, ambos sin `-EsperarArchivo` y con `-Vida 90`. Escribir `build\servidores\estado.json` con `ConvertTo-Json -InputObject @([ordered]@{ servidor='back'; puerto=8083; pid=<servidor> })`, y correr `-Detener`. Se verifica: el «servidor» ya no vive, el ajeno sigue vivo, el aviso nombra al ajeno, no existe `estado.json`, código 0, y termina sin agotar los 15 s de espera.
- [x] 2.5 **Criterio 3, camino normal.** `-Levantar ASISTENTE_PROVEEDOR=stub`: código 0, `estado.json` anota el PID que da `Get-NetTCPConnection` en el 8081, ese proceso es el `java` con la marca en su línea de comando, y la app responde en `http://localhost:8081/`. `-Detener`: código 0, `detenido, puerto libre`, no existe `estado.json` y ningún dueño en el 8081.
- [x] 2.6 **Comprobación inicial.** Ajeno mudo en `0.0.0.0:8081` sin `-EsperarArchivo`, y `-Levantar` cuando ya esté escuchando. Se verifica: código 2, el mensaje nombra su PID y su proceso, y el ajeno sigue vivo.

## 3. Verificación

- [x] 3.1 Skill `verificar`: `gradlew build` y la colección Bruno en verde, con los conteos reales (criterio 4).

## Workflow follow-up

- Archivar el change en la misma rama, antes del PR.
