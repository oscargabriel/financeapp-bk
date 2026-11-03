Origen: FIN-254, del epic FIN-74 (Calidad y mantenimiento). Surgió en FIN-248, que corrigió el mismo patrón en el `servidores.ps1` de `financeapp-fr`.

## Why

`.claude/scripts/servidores.ps1` identifica a su servidor solo por el puerto. Si otro proceso toma el 8081 después de la comprobación inicial de `-Levantar`, la ruta de fallo le aplica `taskkill /T /F`, o `Esperar` lo anota como si fuera la app, cuando la decisión del epic del 28-10-2026 dice que los agentes no cierran procesos ajenos. Además, `QuienEscucha` devuelve solo la primera fila: con dos dueños en el puerto, `-Detener` no cierra el servidor y borra `estado.json` con él arriba. Los tres casos están medidos en `design.md`.

## What Changes

- `QuienEscucha` devuelve todos los dueños del puerto, sin repetir.
- `-Levantar` lanza la app con una marca única por corrida en su línea de comando, y una función nueva, `Propio`, se queda con los dueños que la llevan.
- `Esperar` solo anota un PID que `Propio` reconozca.
- La ruta de fallo de `-Levantar` cierra el lanzador y lo que `Propio` reconozca, y el mensaje de fallo nombra a los ajenos que siguen en el puerto.
- `-Detener` cierra el PID anotado si está entre los dueños del puerto y espera a que ese PID lo suelte, no a que el puerto quede libre. Solo borra `estado.json` si el PID anotado ya no escucha.
- Los mensajes de puerto ocupado nombran a todos los dueños.

## Capabilities

### New Capabilities

Ninguna.

### Modified Capabilities

Ninguna: es una herramienta de los agentes y la app no cambia de comportamiento, por eso el change lleva `skip_specs: true`.

## Fuera de alcance

- `verificar-bruno.ps1`, que tiene la misma `QuienEscucha` de una fila. No tiene este fallo: su `taskkill` solo actúa sobre el PID leído después de `Started FinanceappBkApplication`, y con el java arriba nadie más puede enlazar el puerto (medido en `design.md`).
- Excluir sockets por número de estado: la regla del filtro actual no cambia.
- Dos `-Levantar` simultáneos: `estado.json` y la comprobación inicial siguen siendo el bloqueo. La marca por corrida evita que uno cierre al otro, pero no se agrega coordinación entre ellos.
- Agregar un arnés de tests para los `.ps1` de `.claude/scripts/`: este se comprueba corriéndolo.
- El `servidores.ps1` de `financeapp-fr`, ya corregido en FIN-248, y llevarle la marca por corrida.

## Impact

- `.claude/scripts/servidores.ps1`: `QuienEscucha`, `Esperar`, `Liberado`, `-Detener`, la comprobación inicial, el lanzamiento y la ruta de fallo de `-Levantar`, más dos funciones nuevas.
- La app recibe un argumento más al levantarse con este script, `--servidores.corrida=<id>`, que ninguna clase lee.
- Ningún cambio en `src/`, `AGENTS.md`, `docs/`, `bruno/` ni en el contrato del API.
