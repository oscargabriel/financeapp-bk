# Design

## Decisiones

### El arranque con `startup.db-check` también pasa a `servidores.ps1`

FIN-204 nombra los registros del 8082, pero su criterio pide que todo registro que levante con
`bootRun` use `servidores.ps1`, y el del arranque levanta en el 8080, que es del usuario. Con el
script, el camino 1 se lee en `build/servidores/back.log` (`Netty started on port 8081`) y se apaga
con `-Detener`. El camino 2 pasa `SPRING_R2DBC_URL` como `NOMBRE=valor`: la variable vive solo en el
proceso del script, así que desaparece el `Remove-Item Env:\SPRING_R2DBC_URL`, y la app que aborta
hace salir al script con código 3 sin anotar nada en `estado.json`, de modo que no hay `-Detener`.
Las comprobaciones de los cuatro `WARN` y del `ERROR` se hacen sobre el log.

Descartado: dejarlo con `bootRun` a mano en el 8080. Seguiría siendo el único registro que un agente
no puede correr sin tomar el puerto del usuario.

### El jar de *El primer mensaje* se apaga desde un bloque del usuario

`servidores.ps1` levanta con `bootRun`, y ese registro mide el arranque en frío del jar
(`java -jar`), que tarda distinto. Se conserva el jar con `SERVER_PORT=8081`. Su apagado no puede
ser `taskkill` ni `Stop-Process` de un agente, así que el paso da un bloque de PowerShell aparte,
para que lo corra el usuario, que cierra el proceso que escucha en el 8081
(`Get-NetTCPConnection -LocalPort 8081 -State Listen`).

Descartado: agregar a `servidores.ps1` un modo jar. Es configuración de agentes, que se mantiene
desde la raíz, y la tarea no lo pide.

### Los secretos del bot van como variables de la terminal

`servidores.ps1` acepta `NOMBRE=valor` y hereda las variables de la terminal. El token y el secreto
del webhook se definen con `$env:` antes de llamarlo, y solo `ASISTENTE_PROVEEDOR` y
`TELEGRAM_PROVEEDOR` van como argumentos: un argumento queda en la línea de comandos del proceso y
en el historial del agente.
