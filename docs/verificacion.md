# Verificación contra la app real

Cómo se verifica una etapa contra la app y la base reales: el script `verificar-bruno.ps1`, sus
stubs, sus códigos de salida y cómo correr `bru` suelto. La regla —que toda etapa cierra con Gradle y
Bruno en verde— está en [`AGENTS.md`](../AGENTS.md#comandos).

La estrategia es de dos capas: JUnit con mocks e integración desde Bruno contra la app y la base
reales. El SQL de las vistas, el cálculo de las metas y el corte de mes por zona horaria no los
verifica nada más, así que una etapa que cierre solo con Gradle en verde no está verificada.

## Qué hace el script

```powershell
pwsh -NoProfile -File .claude/scripts/verificar-bruno.ps1 -RecargarDatos
pwsh -NoProfile -File .claude/scripts/verificar-bruno.ps1 -RecargarDatos -Objetivo monthly-spending
```

El script se detiene si el puerto está ocupado o si la base resuelta, con las variables `DB_*` y
`SPRING_R2DBC_URL` de la terminal, no es `localhost/financeapp`. Si pasa, levanta la app de la rama
con el perfil `local`, recarga `test-data.sql`, corre la colección, comprueba los saldos y apaga la
app (FA-61).

Con `-Objetivo <carpeta>` (o `<carpeta/request.yml>`), si el objetivo es distinto de `.` y no
pertenece a `auth/`, el script antepone `auth/login.yml` en la misma llamada a `bru run` para
poblar `accessToken` antes de ejecutar el objetivo. Con la colección entera (`.` o sin `-Objetivo`)
y con `auth/` no lo antepone.

## Otro puerto

```powershell
pwsh -NoProfile -File .claude/scripts/verificar-bruno.ps1 -RecargarDatos -Puerto 8081
```

El puerto por defecto es el de `host` en `bruno/environments/local.yml` (8080). Con otra app en ese
puerto —la que usa el front, por ejemplo— no hace falta apagarla: `-Puerto` levanta la de la rama en
otro y le pasa a `bru` `host` y `baseUrl` con ese puerto (FA-99). Las dos apps comparten la base, y
`-RecargarDatos` solo recrea los usuarios del back.

El script le fija a la app `SERVER_PORT`, que es la variable que lee el perfil `local`, y falla si no
termina escuchando en el puerto validado.

## Los stubs

El script arranca la app con cuatro proveedores en `stub`, para que la colección no dependa de
servicios externos. Contra una app levantada a mano sin esas variables, la carpeta de Bruno que
corresponde falla.

| Variable | Carpeta de `bruno/` | Qué entrega el stub |
|---|---|---|
| `ASISTENTE_PROVEEDOR=stub` (FA-77) | `assistant/` | Un modelo de mentira que entiende `<funcion> <json>`, nunca Gemini |
| `TASAS_PROVEEDOR=stub` (FA-120) | `exchange-rates/` | Tasas fijas en vez de las de ExchangeRate-API |
| `GOOGLE_PROVEEDOR=stub` (FIN-52) | `auth-google/` | Tokens `stub\|<sub>\|<email>\|…` en lugar de ID tokens de Google |
| `TELEGRAM_PROVEEDOR=stub` (FIN-89) | `telegram/` | Las respuestas del bot quedan en el log en vez de mandarse a Telegram; solo entrega dos archivos, `stub-jpeg` y `stub-ogg`, con la cabecera de un JPEG y de un Ogg (FIN-61) |

Ninguno de los cuatro stubs existe con el perfil `prod`.

El verificador fija en 200 los topes de mensajes del asistente por minuto y por 24 horas. Así
`assistant/` conserva sus ráfagas y `assistant-cupo/` prueba que el mensaje 201 se rechaza aunque
transcurra más de un minuto durante la preparación. La misma carpeta usa un segundo usuario, con
un chat vinculado que se carga con `-RecargarDatos`, para comprobar el cupo compartido entre web
y Telegram. Un arranque local normal conserva los valores configurados para la app, que por
defecto son 10 y 200.

## Códigos de salida

El script sale con un código distinto de 0 cuando algo falla aunque Bruno haya pasado.

| Código | Causa | Por qué |
|---|---|---|
| 4 | `docs/database/check-saldos.sql` lista alguna cuenta descuadrada | Compara el `current_balance` de **todas** las cuentas con el que sale de sus movimientos confirmados. El trigger que lo mantiene no tiene cobertura en Gradle, y el alta en lote lo dispara N veces en una misma transacción (FA-29) |
| 5 | `bru` omitió algún request, o el reporte no apareció | `bru` sale en 0 aunque descarte un archivo de la colección que no puede leer, y lo cuenta solo como «Skipped». Así dos requests de `bruno/assistant/` dejaron de correr sin aviso desde FIN-58. El script lee el reporte JSON de `bru` (`build/verificar-bruno/bru-resultados.json`, sin cabeceras ni cuerpos) y nombra cada archivo omitido con su error (FIN-85) |
| 6 | `docs/database/check-refresh-tokens.sql` encuentra una fila vencida que debía haberse borrado, o falta una de las que `test-data.sql` siembra para que queden | Cada login borra las filas de `refresh_tokens` vencidas hace más de 7 días, y eso no se ve desde el API (FIN-51) |

Detalles de cada uno:

- **Código 5.** `bru` carga la colección entera, así que un archivo roto en cualquier carpeta hace
  fallar también una corrida con `-Objetivo`.
- **Código 4.** El script lista solo las cuentas descuadradas. Para correrlo a mano, tras un lote o
  un cambio de datos:
  `psql -U postgres -d financeapp -v ON_ERROR_STOP=1 -f docs/database/check-saldos.sql`.
- **Código 6.** Solo corre con la colección entera (sin `-Objetivo`) y con `-RecargarDatos`. Con una
  sola carpeta no corre: sin login no hay limpieza, y la fila vencida sembrada daría un falso rojo.
  Sin recargar tampoco: sin la fila sembrada no habría nada que borrar, y con una carga de hace días
  las que deben quedar ya vencieron de verdad.

## `bru` suelto

Para depurar un request suelto, desde `bruno/` y con una app que hayas levantado tú contra la base
local:

```powershell
bru run . -r --env local
bru run auth/login.yml monthly-spending -r --env local
bru run system -r --env local --env-var baseUrl=http://localhost:8081/api --env-var host=http://localhost:8081
```

Para correr una carpeta o request que requiere `{{accessToken}}` fuera de `auth/`, antepón
`auth/login.yml` en la misma llamada (`bru run auth/login.yml <carpeta> -r --env local`): `bru`
conserva las variables de runtime entre rutas. El entorno `local` apunta al 8080. Contra la app en
otro puerto hay que sobrescribir **las dos** variables, `baseUrl` y `host`: los requests que prueban
el base-path usan `host`, no `baseUrl`.

`bruno-personal/` es una segunda colección, **ignorada por git**, para el uso real de la app con
datos propios contra Neon (app local con `SPRING_PROFILES_ACTIVE=prod`). No tiene tests y no se
corre con `bru run`. Como no está versionada, el PR no muestra si un cambio de endpoint se replicó
ahí: nadie más lo va a notar.
