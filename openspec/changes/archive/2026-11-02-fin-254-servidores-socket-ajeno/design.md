# Design

## Context

Medido en la build 10.0.26300 con el script actual y un proceso de sacrificio que escucha en el puerto y termina solo.

| Prueba | Resultado con el script actual |
|---|---|
| Ajeno mudo en `0.0.0.0:8081`, abierto al crearse `back.log` | La app falla con `Port 8081 was already in use`, `-Levantar` sale con código 3 y **el ajeno muere** |
| Ajeno mudo en `::1:8081`, igual | Lo mismo: **el ajeno muere** |
| Ajeno que responde HTTP en `0.0.0.0:8081`, igual | `-Levantar` sale con **código 0** y anota **el PID del ajeno** en `estado.json`, con la app caída. Después, `-Detener` lo cierra y dice `detenido, puerto libre` |
| `estado.json` fabricado con un «servidor» en `0.0.0.0:8083` y un ajeno en `:::8083` | `-Detener` no lo cierra, avisa `el puerto lo ocupa otro proceso`, sale con código 0 tras agotar los 15 s y **borra `estado.json` con el servidor vivo** |

Otras mediciones que limitan la solución:

| Hecho | Medición |
|---|---|
| La app no convive con nadie | Con el java escuchando en `::`, enlazar `::1` o `127.0.0.1` del 8081 da error de permisos. Un ajeno que llegó antes, en `0.0.0.0` o en `::1`, hace fallar a la app. **Con la app real no se llega a dos dueños en el 8081**: el caso solo se da con el `estado.json` fabricado |
| Parentesco | El java de la app es hijo del daemon de Gradle, no del lanzador |
| Línea de comando del java | `java.exe … -cp <repo>\build\classes\java\main;… …FinanceappBkApplication`, 21 749 caracteres |
| Marca por argumento | Con `gradlew bootRun "--args=--servidores.corrida=<id>"` por el mismo `cmd` de `Lanzar`, la app arranca y la línea de comando del java termina en `--servidores.corrida=<id>` |
| El orden de las filas | FIN-248 midió que cambia entre dueños y no está documentado |

## Goals / Non-Goals

**Goals:** que el script nunca cierre un proceso que no levantó, que no anote un PID ajeno, y que no borre `estado.json` con su servidor arriba.

**Non-Goals:** distinguir sockets por estado, o tocar `verificar-bruno.ps1`.

## Decisions

**El servidor propio se reconoce por una marca única de la corrida en su línea de comando.** `-Levantar` genera un GUID, lo pasa a `bootRun` como `--args=--servidores.corrida=<id>`, y `Propio` deja, entre los dueños del puerto, los que llevan esa marca en su línea de comando. Exigir el dueño del puerto evita tomar al `cmd` lanzador y al cliente de Gradle, que también la llevan.

Es una diferencia con FIN-248, que reconoce al back por `<worktree>\build\`. Allá el 8082 solo lo levanta el `probador`, desde un worktree propio. Aquí esa marca no alcanza: el 8081 también lo levanta `verificar-bruno.ps1`, desde esta misma carpeta y con el mismo `gradlew bootRun`, así que su java tendría la misma línea de comando y pasaría por propio. Lo mismo un `bootRun` de otra sesión en este repo. El criterio pide no cerrar nada que no sea «el servidor que levantó el script», y solo la marca por corrida lo distingue.

- Descartado `<repo>\build\` en la línea de comando: por lo anterior.
- Descartado subir por `ParentProcessId` hasta el lanzador: el java no desciende de él.
- Descartado filtrar por nombre de proceso: un `java` ajeno pasaría.
- Descartado comparar `StartTime` con el arranque del script: un proceso ajeno lanzado después pasaría.
- Descartado marcar con una variable de entorno: Windows no expone el entorno de otro proceso desde PowerShell, y el daemon de Gradle ya en marcha no la heredaría.
- Descartado cerrar solo el lanzador en la ruta de fallo: un java que escucha pero no responde por HTTP quedaría huérfano, y no resuelve qué PID anotar.

La propiedad `servidores.corrida` no se declara ni se lee en la app, por eso no se replica en `application.yaml` de test: Spring la admite como cualquier argumento `--clave=valor` sin consumidor.

**`QuienEscucha` devuelve todos los dueños y deja de elegir uno.** Cada llamada decide qué hacer con la lista. En PowerShell, varios PIDs se comparan con `-in`, no con `-eq`.

**`-Detener` sigue confiando en el PID anotado, no en `Propio`.** Ese PID ya pasó por `Propio` al anotarse, la marca de la corrida no se guarda porque no agrega nada, y la condición de que escuche en su puerto ya cubre un PID reciclado. Además, así se puede probar con un `estado.json` fabricado.

**`Liberado` pasa a esperar al PID, no al puerto.** Se llama `Soltado($puerto, $id)` y termina cuando el PID deja de estar entre los dueños. Con la función actual, un ajeno en el puerto obliga a agotar los 15 s aunque el servidor ya se haya cerrado.

**El ajeno se nombra antes de cerrar.** En la ruta de fallo, los dueños se calculan antes de `Cerrar`: después, el servidor recién cerrado todavía puede salir en la lista.

## Risks / Trade-offs

- **Si una versión de Gradle pasa los argumentos a un archivo, el java deja de llevar la marca.** Hoy la línea mide 21 749 caracteres y Windows limita a 32 767. → Falla de forma visible: `Esperar` agota el tiempo, y el mensaje nombra al java como ajeno sin cerrarlo.
- **Un java propio que escucha pero nunca responde por HTTP se cierra por `Propio`, y esa rama no tiene prueba directa**: la app no se puede dejar en ese estado sin tocarla, y el `-TiempoArranque` corto corta antes de que escuche. → La función es la misma que anota el PID en el camino normal (tarea 2.5), y la prueba de la marca ajena (2.1) cubre el lado que importa, el de no cerrar lo que no es propio.
- **La rama `sigue arriba` de `-Detener` tampoco se puede forzar**: exigiría un proceso que `taskkill /F` no pueda cerrar. → Conserva la lógica de hoy, que no borra `estado.json` y sale con código 3; se revisa leyendo el código.
- **Con la app real no se llega a dos dueños en el 8081** (*Context*), así que la prueba de `-Levantar` del criterio 2 es la de su segunda rama: el script falla, dice qué encontró y no anota nada. La de `-Detener` con dos dueños va con `estado.json` fabricado.
