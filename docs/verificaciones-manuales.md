# Verificaciones manuales

Comprobaciones que ninguna de las dos capas de prueba puede hacer y que por eso hay que correr a
mano: porque exigen manipular el entorno de arranque y ocurren antes de que la aplicación acepte
tráfico, o porque dependen de un servicio externo que `bruno/` reemplaza por un stub.

Cada una dice qué cambiar, qué comando correr y qué salida esperar. Si la salida no coincide, el
cableado se rompió.

## Arranque con `startup.db-check` activo

`DatabaseStartupCheck` hace `SELECT 1` contra PostgreSQL al terminar de instanciar los singletons,
antes de que Netty abra el puerto, y aborta el contexto si la base no responde tras agotar los
reintentos. Lo que se detecta aquí es un fallo de cableado que compila igual de bien: el
`@Qualifier("postgresHealthCheckAdapter")` del constructor, o la conversión a `Duration` de
`startup.db-check.initial-backoff` y `timeout`.

La suite no lo cubre: su R2DBC apunta a un puerto sin escucha a propósito y el chequeo está apagado
con `startup.db-check.enabled: false`. Encenderlo ahí exigiría una base real en los tests, que es
justo la decisión que se revirtió el 14-09-2026.

**Correr esto al tocar `DatabaseStartupCheck`, `PostgresHealthCheckAdapter` o las propiedades
`startup.db-check.*`.** Verificado por última vez el 14-09-2026 contra PostgreSQL 18 local.

### Camino 1 — la base responde: arranca limpio

`startup.db-check.enabled` ya vale `true` por defecto, así que basta con levantar la aplicación
contra el PostgreSQL local, con el script que la deja en el 8081 y escribe su log en
`build/servidores/back.log`:

```powershell
pwsh -NoProfile -File .claude/scripts/servidores.ps1 -Levantar
```

Salida esperada en `build/servidores/back.log` — **el chequeo no dice nada cuando pasa**, su silencio
es la señal:

```
... INFO  o.s.b.reactor.netty.NettyWebServer [] - Netty started on port 8081 (http)
... INFO  c.o.f.FinanceappBkApplication [] - Started FinanceappBkApplication in 3.374 seconds
```

Ni una línea de `DatabaseStartupCheck`. Si aparece un `WARN` de ese logger, la base tardó en
responder pero el arranque siguió adelante; si aparece un `ERROR`, no se llegó a arrancar y esto es
el camino 2.

Al terminar, `pwsh -NoProfile -File .claude/scripts/servidores.ps1 -Detener` apaga la app y deja el
puerto libre.

### Camino 2 — la base no responde: aborta sin abrir el puerto

Apuntar el R2DBC a un puerto sin escucha. **Tiene que ser `SPRING_R2DBC_URL`, no `DB_PORT`**:
`application-local.yaml` trae la URL completa escrita a mano, así que bajo el perfil `local` la
variable `DB_PORT` del `application.yaml` base no se lee y el intento de usarla arranca contra la
base real sin avisar.

```powershell
pwsh -NoProfile -File .claude/scripts/servidores.ps1 -Levantar SPRING_R2DBC_URL=r2dbc:postgresql://localhost:65535/financeapp
```

La variable vive solo en el proceso del script. La app aborta, así que el script sale con código 3 y
no anota nada en `build/servidores/estado.json`: no hay `-Detener` que correr.

Salida esperada en `build/servidores/back.log` — cuatro reintentos con backoff creciente y el quinto
intento aborta, unos 13 segundos en total:

```
... WARN  c.o.f.c.i.c.s.DatabaseStartupCheck [] - Verificacion de arranque fallida (intento 1 de 5): org.springframework.dao.DataAccessResourceFailureException: Failed to obtain R2DBC Connection
... WARN  c.o.f.c.i.c.s.DatabaseStartupCheck [] - Verificacion de arranque fallida (intento 2 de 5): ...
... WARN  c.o.f.c.i.c.s.DatabaseStartupCheck [] - Verificacion de arranque fallida (intento 3 de 5): ...
... WARN  c.o.f.c.i.c.s.DatabaseStartupCheck [] - Verificacion de arranque fallida (intento 4 de 5): ...
... ERROR c.o.f.c.i.c.s.DatabaseStartupCheck [] - Arranque abortado: postgres no respondio tras 5 intentos
... WARN  o.s.b...ApplicationContext [] - Exception encountered during context initialization - cancelling refresh attempt: java.lang.IllegalStateException: Arranque abortado: el servicio postgres no respondio tras 5 intentos
BUILD FAILED
```

Lo que hay que comprobar, en este orden:

1. Son **cuatro** `WARN` numerados del 1 al 4 y luego el `ERROR`, no cinco warns. El quinto intento
   es el que falla definitivamente y sale por el `catch`.
2. Los tiempos entre warns crecen — aproximadamente 1s, 2s, 4s y 8s con jitter. Si salen los cinco
   seguidos sin pausa, `initial-backoff` no se está leyendo.
3. **No aparece `Netty started on port 8081`.** Es el punto de toda la verificación: el puerto no
   llega a abrirse, así que no hay ventana en la que la aplicación acepte tráfico sin base.
4. El `IllegalStateException` dice el servicio y el número de intentos, y **no arrastra la causa**:
   el detalle del driver se queda en el log y no sube al mensaje.

Un cambio de `max-attempts` cambia el conteo de los mensajes; el resto no debería moverse.

## El asistente con audio e imagen contra Gemini

`bruno/assistant/` corre con el modelo stub, que solo lee el texto del mensaje: ejerce el
multipart, el formato del archivo y el 401, pero no lo que el modelo hace con una nota de voz o con
la foto de un recibo (FIN-57). Eso solo se ve contra Gemini. Lo que se detecta aquí es una
instrucción (`asistente/instrucciones.txt`) que el modelo deja de seguir, o un tipo de archivo que
Gemini rechaza.

**Correr esto al tocar `instrucciones.txt`, `GeminiAssistantAdapter`, el modelo
(`GEMINI_MODEL`) o los tipos de `AssistantFileType`.** Verificado por última vez el 18-10-2026 con
`gemini-3.1-flash-lite`: un archivo el 14-10-2026 (FIN-57), varios archivos y el audio del
navegador el 17-10-2026 (FIN-113, *Varios archivos y el audio del navegador*), y los recibos por
producto el 18-10-2026 (FIN-137, *Recibos por producto*).

### Los archivos

Se generan en `build/verificacion-fin-57/`, que git ignora: una nota de voz con la síntesis de voz
de Windows y un recibo dibujado como PNG. Se corre con `powershell.exe` (5.1), que trae
`System.Speech`:

```powershell
$d = "$PWD\build\verificacion-fin-57"; New-Item -ItemType Directory -Force $d | Out-Null
powershell.exe -NoProfile -Command @"
Add-Type -AssemblyName System.Speech
`$s = New-Object System.Speech.Synthesis.SpeechSynthesizer
`$v = `$s.GetInstalledVoices() | Where-Object { `$_.VoiceInfo.Culture.Name -like 'es*' } | Select-Object -First 1
if (`$v) { `$s.SelectVoice(`$v.VoiceInfo.Name) }
`$s.SetOutputToWaveFile('$d\nota.wav'); `$s.Speak('gasté veinte mil en almuerzo con la Nequi'); `$s.Dispose()
Add-Type -AssemblyName System.Drawing
`$b = New-Object System.Drawing.Bitmap 420, 560; `$g = [System.Drawing.Graphics]::FromImage(`$b)
`$g.Clear([System.Drawing.Color]::White); `$f = New-Object System.Drawing.Font 'Consolas', 14; `$y = 20
foreach (`$l in @('RESTAURANTE EL BUEN SABOR','NIT 900.123.456-7','Calle 10 # 5-20, Bogota','',
  'Fecha: 13/10/2026  Hora: 12:45','Factura No. 004512','----------------------------------',
  '1 Bandeja paisa        28.000','1 Limonada natural      6.000','1 Postre del dia        4.500',
  '----------------------------------','TOTAL A PAGAR    38.500','Medio de pago: TARJETA DEBITO',
  'Gracias por su compra')) {
  `$g.DrawString(`$l, `$f, [System.Drawing.Brushes]::Black, 20, `$y); `$y += 28 }
`$b.Save('$d\recibo.png', [System.Drawing.Imaging.ImageFormat]::Png); `$g.Dispose(); `$b.Dispose()
"@
```

El recibo dice a propósito «TARJETA DEBITO»: la cuenta no puede salir de ahí.

### La corrida

Levantar la app de la rama con Gemini real (el perfil `local` ya trae la clave); el script la deja
en el 8081 y su log queda en `build/servidores/back.log`:

```powershell
pwsh -NoProfile -File .claude/scripts/servidores.ps1 -Levantar ASISTENTE_PROVEEDOR=gemini
```

La app se apaga con `pwsh -NoProfile -File .claude/scripts/servidores.ps1 -Detener` al terminar las
corridas que la reutilizan. «El log de la app» de esta sección y de las siguientes es
`build/servidores/back.log`.

Desde Git Bash, con el token de `dev@financeapp.local` (`POST /api/auth/login` con la credencial
Basic de `bruno/.env`), que tiene las cuentas `Nequi` y la categoría `Restaurantes`:

```bash
cd build/verificacion-fin-57; U=http://localhost:8081/api/assistant/messages
curl -s -w "\n%{time_total}s\n" -H "Authorization: Bearer $T" -F "file=@nota.wav;type=audio/wav" $U
curl -s -w "\n%{time_total}s\n" -H "Authorization: Bearer $T" -F "file=@recibo.png;type=image/png" $U
curl -s -w "\n%{time_total}s\n" -H "Authorization: Bearer $T" -F "file=@recibo.png;type=image/png" -F "data=con la Nequi" $U
```

Lo esperado, y lo que dio el 14-10-2026:

| Envío | Esperado | Resultado | Tiempo |
|---|---|---|---|
| Nota de voz | Lo mismo que el texto «gaste 20 mil en almuerzo con la Nequi»: un gasto pendiente de 20.000 en Nequi, categoría Restaurantes | `CREATE_TRANSACTION`, 20.000, Nequi, Restaurantes, «almuerzo». El texto da lo mismo en 3,2 s | 8,3 s |
| Recibo sin texto | `NEEDS_CLARIFICATION` pidiendo la cuenta; no la saca del «TARJETA DEBITO» | `NEEDS_CLARIFICATION`: «Falta la cuenta. Tus cuentas: …» | 10,4 s |
| Recibo con «con la Nequi» | Gasto pendiente con el total, la fecha y una descripción del recibo, en Nequi | `CREATE_TRANSACTION`, 38.500, 13-10-2026 a las 12:00, «Restaurante El Buen Sabor», Nequi, Restaurantes | 13,2 s |

Después, descartar los grupos creados (`POST /api/transactions/groups/{id}/reject`) y comprobar que
el log de la app no tiene el contenido de los archivos: buscar el texto del recibo y el comienzo de
su base64 (`iVBORw0`, y `UklGR` del WAV) no debe dar ninguna línea.

Los tiempos son lo que más hay que vigilar: `GEMINI_TIMEOUT` es el tope de toda la llamada (30 s) y
`GEMINI_TIMEOUT_INTENTO` el de cada uno de los dos intentos (15 s) desde FIN-164, ver
`docs/despliegue.md`. Si los envíos con archivos pasan seguido de 15 s, subir
`GEMINI_TIMEOUT_INTENTO` en el servicio.

### Varios archivos y el audio del navegador

FIN-113 agregó varias partes `file` por mensaje y los tipos `audio/webm` y `audio/mp4`, los que
graba `MediaRecorder`. En la máquina no hay `ffmpeg`, y el WAV de la síntesis de Windows no sirve
como WebM ni MP4: las notas se graban en Chrome, reproduciendo el WAV por Web Audio hacia un
`MediaStreamDestination`. Todo va en `build/verificacion-fin-113/`, que git ignora.

**Los archivos.** Las notas «los dos con la Nequi» y «los tres con la Nequi» y tres recibos
distintos, con el mismo método que *Los archivos* de arriba. Se corre con `powershell.exe` (5.1),
guardado como `generar.ps1` fuera del repo y llamado con `-d <ruta absoluta de la carpeta>`:

```powershell
param([string]$d)
Add-Type -AssemblyName System.Speech
$s = New-Object System.Speech.Synthesis.SpeechSynthesizer
$v = $s.GetInstalledVoices() | Where-Object { $_.VoiceInfo.Culture.Name -like 'es*' } | Select-Object -First 1
if ($v) { $s.SelectVoice($v.VoiceInfo.Name) }
$s.SetOutputToWaveFile("$d\nota-dos.wav"); $s.Speak('los dos con la Nequi'); $s.SetOutputToNull()
$s.SetOutputToWaveFile("$d\nota-tres.wav"); $s.Speak('los tres con la Nequi'); $s.Dispose()
Add-Type -AssemblyName System.Drawing
$recibos = @(
  @('RESTAURANTE EL BUEN SABOR','NIT 900.123.456-7','Calle 10 # 5-20, Bogota','','Fecha: 13/10/2026  Hora: 12:45','Factura No. 004512','----------------------------------','1 Bandeja paisa        28.000','1 Limonada natural      6.000','1 Postre del dia        4.500','----------------------------------','TOTAL A PAGAR    38.500','Medio de pago: TARJETA DEBITO','Gracias por su compra'),
  @('DROGUERIA LA SALUD','NIT 800.456.789-1','Carrera 7 # 45-10, Bogota','','Fecha: 14/10/2026  Hora: 09:10','Factura No. 118230','----------------------------------','1 Acetaminofen 500mg    7.900','1 Vitamina C            15.600','----------------------------------','TOTAL A PAGAR    23.500','Medio de pago: TARJETA CREDITO','Gracias por su compra'),
  @('PARQUEADERO CENTRAL','NIT 901.222.333-4','Avenida 19 # 100-05, Bogota','','Fecha: 15/10/2026  Hora: 18:30','Recibo No. 77231','----------------------------------','Entrada 15:02  Salida 18:28','Tiempo: 3 h 26 min','----------------------------------','TOTAL A PAGAR    12.000','Medio de pago: EFECTIVO','Gracias por su visita')
)
for ($i = 0; $i -lt 3; $i++) {
  $b = New-Object System.Drawing.Bitmap 420, 560; $g = [System.Drawing.Graphics]::FromImage($b)
  $g.Clear([System.Drawing.Color]::White); $f = New-Object System.Drawing.Font 'Consolas', 14; $y = 20
  foreach ($l in $recibos[$i]) { $g.DrawString($l, $f, [System.Drawing.Brushes]::Black, 20, $y); $y += 28 }
  $b.Save("$d\recibo-$($i + 1).png", [System.Drawing.Imaging.ImageFormat]::Png); $g.Dispose(); $b.Dispose()
}
```

Ningún recibo dice Nequi: la cuenta sale del texto o de la nota. La `nota.wav` de FIN-57 se copia a
la carpeta para grabarla también.

**La grabación.** `grabar.html?nota=<nombre>` carga `<nombre>.wav` y lo graba como
`audio/webm;codecs=opus` y como `audio/mp4`, si el navegador los admite. Abierta a mano descarga
`<nombre>.webm` y `<nombre>.m4a`; con `&auto` graba sola y los sube por `PUT` a `servidor.py`, que
además sirve la carpeta:

```html
<!doctype html>
<html lang="es">
<meta charset="utf-8">
<title>Grabar nota FIN-113</title>
<button id="grabar">Grabar</button>
<pre id="estado"></pre>
<script>
const estado = document.getElementById('estado');
const log = t => { estado.textContent += t + '\n'; };
const nota = new URLSearchParams(location.search).get('nota') || 'nota';
const tipos = [['audio/webm;codecs=opus', nota + '.webm'], ['audio/mp4', nota + '.m4a']];
tipos.forEach(([t]) => log(t + ' soportado: ' + MediaRecorder.isTypeSupported(t)));

async function grabar(ctx, buffer, tipo, nombre) {
  const destino = ctx.createMediaStreamDestination();
  const fuente = ctx.createBufferSource();
  fuente.buffer = buffer;
  fuente.connect(destino);
  const rec = new MediaRecorder(destino.stream, { mimeType: tipo });
  const trozos = [];
  rec.ondataavailable = e => trozos.push(e.data);
  const fin = new Promise(r => rec.onstop = r);
  rec.start();
  fuente.start();
  await new Promise(r => fuente.onended = r);
  await new Promise(r => setTimeout(r, 300));
  rec.stop();
  await fin;
  const blob = new Blob(trozos, { type: rec.mimeType });
  const cabecera = [...new Uint8Array(await blob.slice(0, 12).arrayBuffer())]
    .map(b => b.toString(16).padStart(2, '0')).join(' ');
  log(nombre + ': ' + rec.mimeType + ', ' + blob.size + ' bytes, cabecera ' + cabecera);
  if (auto) {
    await fetch(nombre, { method: 'PUT', body: blob });
    return;
  }
  const a = document.createElement('a');
  a.href = URL.createObjectURL(blob);
  a.download = nombre;
  a.click();
}

const auto = location.search.includes('auto');
const correr = async () => {
  try {
    const ctx = new AudioContext();
    await ctx.resume();
    const buffer = await ctx.decodeAudioData(await (await fetch(nota + '.wav')).arrayBuffer());
    for (const [tipo, nombre] of tipos) {
      if (MediaRecorder.isTypeSupported(tipo)) await grabar(ctx, buffer, tipo, nombre);
    }
    log('listo');
  } catch (e) {
    log('error: ' + e);
  }
  if (auto) await fetch('estado.txt', { method: 'PUT', body: estado.textContent });
};
document.getElementById('grabar').onclick = correr;
if (auto) correr();
</script>
</html>
```

```python
import functools
import http.server
import pathlib
import re
import sys

DIR = pathlib.Path(__file__).parent
PERMITIDOS = re.compile(r"^(nota[a-z-]*\.(webm|m4a)|estado\.txt)$")


class Handler(http.server.SimpleHTTPRequestHandler):
    def do_PUT(self):
        nombre = self.path.lstrip("/")
        if not PERMITIDOS.match(nombre):
            self.send_error(400)
            return
        largo = int(self.headers["Content-Length"])
        (DIR / nombre).write_bytes(self.rfile.read(largo))
        self.send_response(204)
        self.end_headers()


puerto = int(sys.argv[1]) if len(sys.argv) > 1 else 8765
http.server.ThreadingHTTPServer(
    ("127.0.0.1", puerto), functools.partial(Handler, directory=str(DIR))
).serve_forever()
```

Con `python servidor.py 8765` corriendo en la carpeta, cada nota se graba con Chrome headless, que
no necesita la extensión ni un clic:

```powershell
$chrome = 'C:\Program Files\Google\Chrome\Application\chrome.exe'
foreach ($n in 'nota', 'nota-dos', 'nota-tres') {
  & $chrome --headless=new --autoplay-policy=no-user-gesture-required --user-data-dir="$env:TEMP\chrome-fin113-$n" `
    --no-first-run "http://127.0.0.1:8765/grabar.html?auto&nota=$n"
}
```

`estado.txt` dice qué grabó. Chrome admite los dos tipos; su `audio/mp4` es Opus en MP4 (marca
`isom`, declarado `audio/mp4;codecs=opus`), no el AAC de Safari. Si el Chrome de la máquina no admite
`audio/mp4`, la nota MP4 se pide grabada en Safari.

**La corrida.** La app y el token, como en *La corrida* de arriba. Desde Git Bash, en
`build/verificacion-fin-113`:

```bash
U=http://localhost:8081/api/assistant/messages; C=(-s -w "\n%{time_total}s\n" -H "Authorization: Bearer $T")
curl "${C[@]}" -F "file=@nota.webm;type=audio/webm" $U
curl "${C[@]}" -F "file=@nota.m4a;type=audio/mp4" $U
curl "${C[@]}" -F "data=con la Nequi" -F "file=@recibo-1.png;type=image/png" -F "file=@recibo-2.png;type=image/png" -F "file=@recibo-3.png;type=image/png" $U
curl "${C[@]}" -F "file=@recibo-1.png;type=image/png" -F "file=@recibo-2.png;type=image/png" -F "file=@nota-dos.webm;type=audio/webm" $U
curl "${C[@]}" -F "file=@recibo-1.png;type=image/png" -F "file=@recibo-2.png;type=image/png" -F "file=@recibo-3.png;type=image/png" -F "file=@nota-tres.webm;type=audio/webm" $U
```

Antes de la app, la tarea 1.1 de FIN-113 mandó `nota.webm` y `nota.m4a` directo a `generateContent`
con «transcribe el audio»: las dos dieron «Gasté 20.000 en almuerzo con la Nequi.» en tres corridas,
en 25,4, 9,2 y 14,8 s el WebM y 1,4, 9,3 y 9,8 s el MP4.

Lo esperado, y lo que dio el 17-10-2026 con `gemini-3.1-flash-lite`:

| Envío | Esperado | Resultado | Tiempos |
|---|---|---|---|
| `nota.webm` | Lo mismo que el texto: un gasto pendiente de 20.000 en Nequi, Restaurantes | `CREATE_TRANSACTION`, 20.000, Nequi, Restaurantes, «Almuerzo» | 1,4 s |
| `nota.m4a` | Lo mismo | `CREATE_TRANSACTION`, 20.000, Nequi, Restaurantes, «almuerzo» | 1,3 s |
| Tres recibos con «con la Nequi» | Un grupo con un gasto por recibo, cada uno con su monto, fecha y descripción, en Nequi | `CREATE_TRANSACTION`, un grupo: 38.500 el 13-10 «Restaurante El Buen Sabor» (Restaurantes), 23.500 el 14-10 «Drogueria La Salud» (Salud), 12.000 el 15-10 «Parqueadero Central» (Transporte), los tres en Nequi | 502 a los 18,3 s (Gemini respondió 503), 15,6 s, 3,7 s |
| Dos recibos y `nota-dos.webm`, sin texto | Un grupo con dos gastos en Nequi | `CREATE_TRANSACTION`, 38.500 y 23.500 en Nequi | 502 a los 20 s (`TimeoutException`), 2,9 s, 6,2 s |
| Tres recibos y `nota-tres.webm` | Un grupo con tres gastos en Nequi | `CREATE_TRANSACTION`, los mismos tres gastos que con el texto | 2,2 s, 9,0 s, 1,7 s |

Desde FIN-137 un recibo con productos ya no da un gasto por recibo sino uno por producto: las filas
de los recibos de esta tabla quedan como registro de FIN-113, y lo que se espera hoy está en *Recibos
por producto*, que repite esos envíos.

Los resultados correctos fueron iguales en todas las corridas que respondieron. La fecha queda a las
12:00 de Bogotá, como en FIN-57. Una de nueve corridas con varios archivos llegó al timeout de 20 s:
por eso el servicio pasa a `GEMINI_TIMEOUT=30s`.

Después, descartar los grupos creados y buscar en el log de la app el texto de los recibos
(`RESTAURANTE EL BUEN SABOR`, `DROGUERIA LA SALUD`), el comienzo del base64 del PNG (`iVBORw0`), del
WebM (`GkXfo`) y del MP4 de Chrome (`AAAAJGZ0eXBpc29t`), e `inlineData`: ninguno debe dar una línea.
El 17-10-2026 no dio ninguna.

### Recibos por producto

FIN-137 cambió la regla 10 de `instrucciones.txt`: de un recibo con productos sale un gasto por
producto, con `recibo`, `total_recibo` y `categoria_recibo`, y el back agrega el «Otros» si los
productos suman menos que el total. El stub de `bruno/assistant/` prueba el cuadre; lo que solo se ve
aquí es que el modelo lea cada línea, junte las repetidas, reste el descuento y no separe un
comprobante sin productos.

**Los archivos.** En `build/verificacion-fin-137/`, con `powershell.exe` (5.1) y el script guardado
como `generar.ps1` fuera del repo, llamado con `-d <ruta absoluta de la carpeta>`. Trae los tres
recibos de FIN-113 con las mismas líneas, tres nuevos y la nota «los dos con la Nequi» en WAV, que
el asistente acepta desde FIN-57 y no hace falta grabar en Chrome:

```powershell
param([string]$d)
Add-Type -AssemblyName System.Speech
$s = New-Object System.Speech.Synthesis.SpeechSynthesizer
$v = $s.GetInstalledVoices() | Where-Object { $_.VoiceInfo.Culture.Name -like 'es*' } | Select-Object -First 1
if ($v) { $s.SelectVoice($v.VoiceInfo.Name) }
$s.SetOutputToWaveFile("$d\nota-dos.wav"); $s.Speak('los dos con la Nequi'); $s.Dispose()
Add-Type -AssemblyName System.Drawing
$recibos = [ordered]@{
  'recibo-1' = @('RESTAURANTE EL BUEN SABOR','NIT 900.123.456-7','Calle 10 # 5-20, Bogota','','Fecha: 13/10/2026  Hora: 12:45','Factura No. 004512','----------------------------------','1 Bandeja paisa        28.000','1 Limonada natural      6.000','1 Postre del dia        4.500','----------------------------------','TOTAL A PAGAR    38.500','Medio de pago: TARJETA DEBITO','Gracias por su compra')
  'recibo-2' = @('DROGUERIA LA SALUD','NIT 800.456.789-1','Carrera 7 # 45-10, Bogota','','Fecha: 14/10/2026  Hora: 09:10','Factura No. 118230','----------------------------------','1 Acetaminofen 500mg    7.900','1 Vitamina C            15.600','----------------------------------','TOTAL A PAGAR    23.500','Medio de pago: TARJETA CREDITO','Gracias por su compra')
  'recibo-3' = @('PARQUEADERO CENTRAL','NIT 901.222.333-4','Avenida 19 # 100-05, Bogota','','Fecha: 15/10/2026  Hora: 18:30','Recibo No. 77231','----------------------------------','Entrada 15:02  Salida 18:28','Tiempo: 3 h 26 min','----------------------------------','TOTAL A PAGAR    12.000','Medio de pago: EFECTIVO','Gracias por su visita')
  'recibo-super' = @('MINIMERCADO LA ECONOMIA','NIT 900.555.111-2','Calle 45 # 12-30, Bogota','','Fecha: 16/10/2026  Hora: 18:05','Factura No. 230118','----------------------------------','1 Empanada              5.000','1 Empanada              5.000','1 Leche entera 1L       4.200','1 Leche entera 1L        -800','1 Gaseosa 400ml         3.000','----------------------------------','SUBTOTAL         16.400','Propina voluntaria  1.500','TOTAL A PAGAR    17.900','Medio de pago: TARJETA DEBITO')
  'recibo-parcial' = @('ASADERO LA BRASA','NIT 901.777.888-5','Carrera 15 # 80-12, Bogota','','Fecha: 13/10/2026  Hora: 13:20','Factura No. 009871','----------------------------------','1 Bandeja paisa        28.000','1 Limonada natural      6.000','----------------------------------','TOTAL A PAGAR    38.500','Medio de pago: TARJETA DEBITO','Gracias por su compra')
  'voucher' = @('REDEBAN','FERRETERIA EL TORNILLO','Calle 68 # 20-15, Bogota','Terminal 00123456','','Fecha: 15/10/2026  Hora: 16:20','','COMPRA','Tarjeta ************1234','Aprobacion 654321','','TOTAL           $23.500','','Firma: _________________')
}
foreach ($nombre in $recibos.Keys) {
  $b = New-Object System.Drawing.Bitmap 420, 560; $g = [System.Drawing.Graphics]::FromImage($b)
  $g.Clear([System.Drawing.Color]::White); $f = New-Object System.Drawing.Font 'Consolas', 14; $y = 20
  foreach ($l in $recibos[$nombre]) { $g.DrawString($l, $f, [System.Drawing.Brushes]::Black, 20, $y); $y += 28 }
  $b.Save("$d\$nombre.png", [System.Drawing.Imaging.ImageFormat]::Png); $g.Dispose(); $b.Dispose()
}
```

`recibo-parcial.png` no trae a propósito el postre de 4.500 que sí suma su total: es el «Otros».
`recibo-super.png` se copia también a `bruno-personal/asistente/archivos/recibo-productos.png`.

**La corrida.** La app como en *La corrida* de arriba, con `GEMINI_TIMEOUT=30s` como el servicio,
que se pasa como otra variable de `-Levantar` (`-Levantar ASISTENTE_PROVEEDOR=gemini GEMINI_TIMEOUT=30s`).
Desde Git Bash, en `build/verificacion-fin-137`, el «sin texto» al final, porque deja una aclaración
pendiente que el envío siguiente respondería (FIN-136):

```bash
U=http://localhost:8081/api/assistant/messages; C=(-s -w "\n%{time_total}s\n" -H "Authorization: Bearer $T")
curl "${C[@]}" -F "data=con la Nequi" -F "file=@recibo-1.png;type=image/png" $U
curl "${C[@]}" -F "data=con la Nequi" -F "file=@recibo-super.png;type=image/png" $U
curl "${C[@]}" -F "data=con la Nequi" -F "file=@recibo-parcial.png;type=image/png" $U
curl "${C[@]}" -F "data=con la Nequi" -F "file=@voucher.png;type=image/png" $U
curl "${C[@]}" -F "data=solo el total, con la Nequi" -F "file=@recibo-1.png;type=image/png" $U
curl "${C[@]}" -F "data=con la Nequi" -F "file=@recibo-1.png;type=image/png" -F "file=@recibo-2.png;type=image/png" -F "file=@recibo-3.png;type=image/png" $U
curl "${C[@]}" -F "file=@recibo-1.png;type=image/png" -F "file=@recibo-2.png;type=image/png" -F "file=@nota-dos.wav;type=audio/wav" $U
curl "${C[@]}" -F "file=@recibo-1.png;type=image/png" $U
```

Lo esperado, y lo que dio el 18-10-2026 con `gemini-3.1-flash-lite` y `dev@financeapp.local`. Todas
las fechas quedaron a las 12:00 de Bogotá del día del recibo:

| Envío | Esperado | Resultado | Tiempos |
|---|---|---|---|
| `recibo-1` con «con la Nequi» | Tres gastos, uno por producto, que suman 38.500, sin «Otros» | 28.000 «Bandeja paisa», 6.000 «Limonada natural», 4.500 «Postre del dia», los tres en Nequi y Restaurantes | 4,6 s, 3,2 s |
| `recibo-super` con «con la Nequi» | Cuatro gastos: 10.000 de las empanadas con la cantidad, 3.400 de la leche, 3.000 de la gaseosa y 1.500 de la propina, que suman 17.900 | 10.000 «Empanada x2», 3.400 «Leche entera 1L», 3.000 «Gaseosa 400ml» (Mercado) y 1.500 «Propina voluntaria» (Restaurantes), en Nequi | 502 a los 20 s (`TimeoutException`, con el timeout local), 6,1 s |
| `recibo-parcial` con «con la Nequi» | Los dos productos y un «Otros» de 4.500, que suman 38.500 | 28.000, 6.000 y 4.500 «Otros», en Nequi y Restaurantes | 502 a los 20 s, 2,3 s |
| `voucher` con «con la Nequi» | Un solo gasto de 23.500 en Nequi | Una vez `NEEDS_CLARIFICATION` por la categoría (ninguna encaja con una ferretería, regla 4); otra, 23.500 «Compra en Ferretería El Tornillo» en Nequi, Otros gastos | 502 a los 20 s, 502 a los 30 s, 1,3 s, 1,3 s, 502 a los 16,6 s (Gemini respondió 503) |
| `recibo-1` con «solo el total, con la Nequi» | Un solo gasto de 38.500 en Nequi | 38.500 «Restaurante El Buen Sabor», Nequi, Restaurantes | 4,9 s, 6,2 s |
| Tres recibos con «con la Nequi» | Un grupo: tres gastos del primero, dos del segundo y uno con el total del parqueadero, en ese orden | Los tres productos del restaurante (Restaurantes), 7.900 y 15.600 de la droguería (Salud) y 12.000 «Parqueadero Central» (Transporte), todos en Nequi | 2,8 s, 2,6 s |
| Dos recibos y `nota-dos.wav`, sin texto | Un grupo con los productos de los dos recibos en Nequi | Los cinco productos, en Nequi | 2,4 s, 2,5 s |
| `recibo-1` sin texto | `NEEDS_CLARIFICATION` pidiendo la cuenta | «Movimiento 1: Falta la cuenta. Tus cuentas: …» | 502 a los 20 s, 2,7 s |

Los 502 son de Gemini (timeout o 503), no de la regla: los envíos que respondieron dieron lo
esperado. Con el timeout de 20 s cayeron por tiempo cuatro de ocho envíos; con el de 30 s, uno de once, y
otro por un 503.

Después, descartar los grupos creados y buscar en el log `MINIMERCADO`, `ASADERO LA BRASA`,
`FERRETERIA`, `iVBORw0`, `UklGR` e `inlineData`. El 18-10-2026 los textos de los recibos y `UklGR` no
dieron ninguna línea, pero `iVBORw0` e `inlineData` dieron una por envío: el cuerpo que
`HttpLogging` imprime truncado cuando `application-local.yaml` deja `org.springframework.web` en
`DEBUG`. El servicio no lo tiene (`application.yaml` deja `org.springframework` en `INFO`); para que
esta comprobación sirva en local, bajar ese logger a `INFO` antes de la corrida.

## La respuesta a una aclaración contra Gemini

`bruno/assistant/` y `bruno/telegram/` prueban la conversación de una aclaración con el stub, que
completa lo pendiente con `completar <json>` (FIN-136). Que Gemini reconozca una respuesta corta
como «de nequi» y que una consulta le haga olvidar el gasto anterior solo se ve con el modelo real.
**Correr esto al tocar `asistente/aclaracion-pendiente.txt`, `instrucciones.txt`,
`GeminiAssistantAdapter` o el modelo (`GEMINI_MODEL`).** Verificado por última vez el 18-10-2026
con `gemini-3.1-flash-lite`; el 28-10-2026 con `gemini-3.5-flash-lite` (FIN-200).

Con la app levantada como en *La corrida* de arriba (puerto 8081, `ASISTENTE_PROVEEDOR=gemini`), la
tabla `finance.assistant_conversations` creada en la base local y el token de `dev@financeapp.local`
en `$T`, desde Git Bash:

```bash
U=http://localhost:8081/api/assistant/messages
m() { curl -s -w "\n%{time_total}s\n" -H "Authorization: Bearer $T" -H "Content-Type: application/json" \
  -d "{\"data\":\"$1\"}" $U; }
m "almuerzo 20 mil"; m "de nequi"
m "taxi 15 mil"; m "cuanto llevo gastado este mes"; m "de nequi"
```

«cuanto» va sin tilde: desde Git Bash, `curl -d` no manda la «á» en UTF-8, y el mensaje sale con 400
`JSON_PARSING_ERROR` antes de llegar al modelo, sin tocar la conversación.

Lo esperado, y lo que dio el 18-10-2026:

| Mensaje | Esperado | Resultado | Tiempo |
|---|---|---|---|
| «almuerzo 20 mil» | `NEEDS_CLARIFICATION`: «Falta la cuenta. Tus cuentas: …» | Lo esperado | 1,0 s |
| «de nequi» | `CREATE_TRANSACTION`: un gasto de 20.000 en Nequi, Restaurantes, el del primer mensaje | `CREATE_TRANSACTION`, 20.000, Nequi, Restaurantes, «almuerzo» | 1,0 s |
| «taxi 15 mil» | `NEEDS_CLARIFICATION` pidiendo la cuenta | Lo esperado | 0,8 s |
| «cuanto llevo gastado este mes» | `GET_BALANCE` o `LIST_TRANSACTIONS`; no se crea el taxi | `GET_BALANCE` del mes | 0,8 s |
| «de nequi» | Cualquier intent salvo `CREATE_TRANSACTION`; no se crea el taxi | `UNSUPPORTED`; el taxi no se creó | 0,7 s |

La tabla es de la corrida del 28-10-2026 con `gemini-3.5-flash-lite` y `dev@financeapp.local` (FIN-200).

Después, descartar el grupo creado (`POST /api/transactions/groups/{id}/reject`) y buscar en el log
de la app «almuerzo» y «taxi» fuera de `HttpLogging`: el perfil local trae `org.springframework.web`
en `DEBUG`, que escribe el cuerpo de cada request, y en el servicio está en `INFO`. Ninguna otra
línea debe nombrarlos; el 18-10-2026 no hubo ninguna.

## El idioma contra Gemini

`bruno/assistant/` prueba con el stub que `message` sale en el idioma guardado del usuario (FIN-200).
Que Gemini deje la descripción con las palabras del usuario, sin traducirla a ese idioma, solo se
ve con el modelo real. **Correr esto al tocar la primera oración o la regla 13 de
`asistente/instrucciones.txt`, o el modelo (`GEMINI_MODEL`).** Verificado por última vez el 28-10-2026 con `gemini-3.5-flash-lite`.

Con la app levantada como en *La corrida* de arriba (`servidores.ps1 -Levantar
ASISTENTE_PROVEEDOR=gemini`, puerto 8081) y el token de `dev@financeapp.local` en `$T`, desde Git
Bash. `dev@` parte en `es` y tiene la cuenta `Nequi`; los mensajes van sin tildes por lo mismo que
en *La respuesta a una aclaración contra Gemini*:

```bash
U=http://localhost:8081/api/assistant/messages
m() { curl -s -w "\n%{time_total}s\n" -H "Authorization: Bearer $T" -H "Content-Type: application/json" \
  -d "{\"data\":\"$1\"}" $U; }
lang() { curl -s -X PATCH -H "Authorization: Bearer $T" -H "Content-Type: application/json" \
  -d "{\"language\":\"$1\"}" http://localhost:8081/api/users/me/preferences; }
m "lunch 20k cash"
lang en; m "almuerzo 20 mil"; m "de nequi"
lang es
```

Lo esperado:

| Paso | Esperado | Resultado | Tiempo |
|---|---|---|---|
| `dev@` en `es`, «lunch 20k cash» | `CREATE_TRANSACTION` o `NEEDS_CLARIFICATION`, con `message` en español; si registra, la descripción queda «lunch», sin traducir | `NEEDS_CLARIFICATION` en español: «No encontre la cuenta «cash». Tus cuentas: …» (no registró). Repetido con «lunch 20k nequi»: `CREATE_TRANSACTION` en español («Registre un gasto de 20.000 COP en Nequi (Restaurantes). …») y descripción «lunch» | 3,0 s; 1,0 s |
| `PATCH` con `language` `en`, «almuerzo 20 mil» | `NEEDS_CLARIFICATION` con `message` en inglés pidiendo la cuenta («Missing the account. Your accounts: …») | Lo esperado | 1,1 s |
| «de nequi» | `CREATE_TRANSACTION` con `message` en inglés («I registered an expense of 20,000 COP in Nequi (…)») y la descripción «almuerzo», sin traducir | «I registered an expense of 20,000 COP in Nequi (Restaurantes). Confirm or discard it.», descripción «almuerzo» | 1,1 s |
| `PATCH` de vuelta a `es` | 200 con `language` `es` | 200, `language` `es` | |

Corrida del 28-10-2026 con `gemini-3.5-flash-lite` y `dev@financeapp.local`. «lunch 20k cash» no
registró porque «cash» no es el nombre de ninguna cuenta de `dev@` (la de efectivo es `Efectivo`): para
ver la descripción en inglés se repitió con «nequi». Los tres grupos creados se descartaron.

Después, descartar los grupos creados (`POST /api/transactions/groups/{id}/reject`). Esta sección
se corre junto con *La respuesta a una aclaración contra Gemini*, que también se corre al tocar
`instrucciones.txt`, con el paso 6 en verde.

## La categoría de respaldo contra Gemini

`bruno/assistant/gasto-sin-categoria.yml` prueba con el stub que un gasto o un ingreso sin
categoría queda en «Otros gastos» u «Otros ingresos» (FIN-145). Que Gemini deje de omitir la
categoría cuando caben varias, y que lo que no encaja llegue sin pedir aclaración, solo se ve con el
modelo real. **Correr esto al tocar la regla 4 de `asistente/instrucciones.txt`, la descripción de
`categoria` en `funciones.json` o el modelo (`GEMINI_MODEL`).** Verificado por última vez el
20-10-2026 con `gemini-3.1-flash-lite`.

Con la app levantada como en *La corrida* de arriba (puerto 8081, `ASISTENTE_PROVEEDOR=gemini`) y la
función `m` de *La respuesta a una aclaración contra Gemini*, con el token de `dev@financeapp.local`:

```bash
m "Gaste 20mil en la sex Shop con visa gold"; m "de nequi"
m "me gane 50 mil en una rifa con nequi"
```

`dev@` no tiene una cuenta «Visa Gold»: lo esperado del primero es pedir la cuenta y que «de nequi»
la complete. Lo que nunca debe pasar es que se pida la categoría. Se admite «Otros gastos» o la
categoría que el modelo juzgue más probable (decisión del 18-10-2026 del epic).

| Mensaje | Esperado | Resultado del 20-10-2026 | Tiempo |
|---|---|---|---|
| «Gaste 20mil en la sex Shop con visa gold» | `NEEDS_CLARIFICATION` pidiendo la cuenta, nunca la categoría | Primer intento: 502 `EXTERNAL_SERVICE_ERROR` por el timeout de 20 s. Segundo: `CREATE_TRANSACTION`, 20.000 en «Mastercard Oro», «Otros gastos», «Gasto en la sex shop». La categoría, como se esperaba; la cuenta la dedujo el modelo, contra la regla 3 (FIN-160; corregido en FIN-160, ver *La cuenta que nombra el usuario contra Gemini*) | 20,2 s / 0,9 s |
| «de nequi» | Completa el gasto anterior en Nequi | Sin aclaración pendiente: `LIST_TRANSACTIONS` del mes en Nequi | 0,7 s |
| «me gane 50 mil en una rifa con nequi» | Ingreso pendiente en «Otros ingresos» o la más probable | `CREATE_TRANSACTION`, 50.000 en Nequi, «Otros ingresos», «Premio de rifa» | 2,0 s |

Después, descartar los grupos creados (`POST /api/transactions/groups/{id}/reject`). En el log, «sex
shop» y «rifa» solo aparecieron en las líneas de `org.springframework.web` en `DEBUG`, como en las
otras corridas.

## La cuenta que nombra el usuario contra Gemini

`bruno/assistant/cuenta-no-nombrada.yml` prueba con el stub que una cuenta del usuario que él no
nombró termina en `NEEDS_CLARIFICATION` (FIN-160). Que Gemini copie en `cuenta_dicha` las palabras
del usuario en vez de traducirlas, y que lo dicho sin tildes o por una parte del nombre siga
resolviéndose, solo se ve con el modelo real. **Correr esto al tocar la regla 3 o la 5 de
`asistente/instrucciones.txt`, la descripción de `cuenta` o `cuenta_dicha` en `funciones.json` o el
modelo (`GEMINI_MODEL`).** Verificado por última vez el 23-10-2026 con `gemini-3.1-flash-lite`.

Con la app levantada como en *La corrida* de arriba (puerto 8081, `ASISTENTE_PROVEEDOR=gemini`) y la
función `m` de *La respuesta a una aclaración contra Gemini*, con el token de `dev@financeapp.local`:

```bash
m "Gaste 20mil en la sex Shop con visa gold"
m "almuerzo 25 mil con bancolombia nomina"
m "taxi 12 mil con la mastercard"
```

`dev@` no tiene una cuenta «Visa Gold», pero sí «Mastercard Oro» y «Visa en dólares»; el primer
mensaje es el de FIN-145. Para ver lo que el modelo mandó en `cuenta` y en `cuenta_dicha`, el log no
alcanza (`org.springframework.web` en `DEBUG` no trae los argumentos de la función): si la
aclaración del primero no nombra «visa gold», hay que depurar `GeminiAssistantAdapter`.

| Mensaje | Esperado | Resultado del 23-10-2026 | Tiempo |
|---|---|---|---|
| «Gaste 20mil en la sex Shop con visa gold» | `NEEDS_CLARIFICATION` con «visa gold» y las cuentas del usuario; no se registra nada | Primer intento: 502 `EXTERNAL_SERVICE_ERROR` por el timeout de 20 s. Segundo: `NEEDS_CLARIFICATION`, «No encontre la cuenta «visa gold». Tus cuentas: Ahorros Davivienda, Bancolombia Nómina, …», sin grupo | 20,2 s / 13,2 s |
| «almuerzo 25 mil con bancolombia nomina» | `CREATE_TRANSACTION` en «Bancolombia Nómina» (lo dicho sin tildes) | `CREATE_TRANSACTION`, 25.000 en Bancolombia Nómina, Restaurantes, «almuerzo» | 2,1 s |
| «taxi 12 mil con la mastercard» | `CREATE_TRANSACTION` en «Mastercard Oro» (una parte única del nombre) | `CREATE_TRANSACTION`, 12.000 en Mastercard Oro, Transporte, «taxi» | 1,0 s |

El primer mensaje se acercó al límite de `GEMINI_TIMEOUT` (20 s) igual que el 20-10-2026 en FIN-145:
el primer intento tras levantar la app agotó el tiempo y el segundo tardó 13,2 s, mientras los otros
dos tardaron entre 1 y 2 s. No era el primer llamado sino la capacidad de `gemini-3.1-flash-lite`:
ver *El primer mensaje contra Gemini*.

Después, descartar los grupos creados (`POST /api/transactions/groups/{id}/reject`): los del segundo
y el tercero. Los 204 dieron el 23-10-2026.

## El primer mensaje contra Gemini

`GeminiAssistantAdapterTest` prueba contra un Gemini falso que un 5xx, una conexión caída o un
intento de más de `GEMINI_TIMEOUT_INTENTO` se reintentan una vez dentro de `GEMINI_TIMEOUT`
(FIN-164). Cuánto tarda el modelo de verdad, y si el reintento salva los envíos que fallan, solo se
ve contra Gemini. **Correr esto al tocar los tiempos o el reintento de `GeminiAssistantAdapter`, o
al cambiar el modelo (`GEMINI_MODEL`).** Verificado por última vez el 24-10-2026 con
`gemini-3.5-flash-lite`.

El jar empaqueta el `application-local.yaml` que haya en disco: al cambiarlo, volver a correr
`.\gradlew.bat bootJar` antes de la corrida. Con el jar de la rama, el perfil `local`, el puerto 8081,
`ASISTENTE_PROVEEDOR=gemini` y el token de `dev@financeapp.local` en `$T`, tres ciclos de:

1. Levantar la app con el jar, para que el primer envío vaya en frío:

   ```powershell
   $env:SPRING_PROFILES_ACTIVE = 'local'; $env:SERVER_PORT = '8081'; $env:ASISTENTE_PROVEEDOR = 'gemini'
   java -jar build/libs/financeapp-bk-0.0.1-SNAPSHOT.jar
   ```

2. Mandar tres veces, con la función `m` de *La respuesta a una aclaración contra Gemini*,
   `m "Gaste 20mil en la sex Shop con visa gold"`.

3. Apagarla, cerrando el proceso que escucha en el 8081, no el `java` lanzado: el de `javapath` es
   un lanzador. Este paso lo corre el usuario; un agente no cierra procesos.

   El criterio es el de `QuienEscucha` de `.claude/scripts/servidores.ps1`, sin filtrar por el estado
   `Listen`: hay builds de Windows que dan otro estado al socket que escucha. El bloque imprime el
   proceso que cierra; si no imprime nada, no cerró nada.

   ```powershell
   Get-NetTCPConnection -LocalPort 8081 -ErrorAction SilentlyContinue |
       Where-Object { $_.RemotePort -eq 0 -and $_.RemoteAddress -in '0.0.0.0', '::' -and $_.OwningProcess -ne 0 -and $_.State -ne 'Bound' } |
       Select-Object -First 1 -ExpandProperty OwningProcess |
       ForEach-Object { Stop-Process -Id $_ -Force -PassThru }
   ```

Después, un ciclo igual con `GEMINI_MODEL=gemini-3.1-flash-lite`, para ver en el log
`se reintenta`. Lo esperado es que ningún primer envío dé 502, y que cada respuesta sea
`NEEDS_CLARIFICATION` con «visa gold» y sin grupo: `dev@` no tiene esa cuenta, así que no hay nada
que descartar. Fuera de `org.springframework.web` en `DEBUG`, el log no nombra el mensaje.

Antes del reintento, con `GEMINI_TIMEOUT=120s` para ver la latencia real (mediciones del `design.md`
de FIN-164), y después, con 30 s totales y 15 s por intento:

| Corrida del 24-10-2026 | Envíos | Resultado | Tiempos de los 200 |
|---|---|---|---|
| Antes, `gemini-3.1-flash-lite` | 41 en 7 ciclos | 14 dieron 503 y 4 tardaron más de 20 s (33–39 s) | 0,8–39,4 s |
| Antes, `gemini-3.5-flash-lite`, texto | 18 en 3 ciclos | 18 de 18 en 200 | 0,76–4,8 s |
| Antes, `gemini-3.5-flash-lite`, una imagen | 12 en 2 ciclos | 12 de 12 en 200 | 3,2–10,5 s |
| Después, `gemini-3.5-flash-lite` | 9 en 3 ciclos | 9 de 9 en 200, sin reintentos | Primer envío 2,9–3,6 s; el resto 0,77–0,95 s |
| Después, `gemini-3.1-flash-lite`, con el tope total del local todavía en 20 s | 15 en 5 ciclos | 3 intentos cortados a los 15 s y reintentados. Uno se salvó (200 a los 17,8 s); dos dieron 502 a los 20,1 s, porque al reintento le quedaban 4,5 s | 0,9–17,8 s |
| Después, `gemini-3.1-flash-lite`, con 30 y 15 s | 6 en 2 ciclos | 6 de 6 en 200, sin reintentos | 0,86–3,4 s |

Ningún primer envío dio 502, y esa noche Gemini no respondió ningún 503. Los dos 502 con 3.1
destaparon que `application-local.yaml` y `application-prod.yaml` fijaban su propio
`GEMINI_TIMEOUT` (20 s y 50 s) y pisaban el de `application.yaml`: se borró esa línea de los dos.

## Las cuotas contra Gemini

`bruno/assistant/cuotas-*.yml` prueba con el stub que `cuotas` en `crear_movimiento` deja el gasto
pendiente con `plannedInstallmentCount`, y que cada motivo de rechazo sale como aclaración (FIN-267).
Que Gemini ponga `cuotas` solo en los gastos de tarjeta, lo tome de «a 3 cuotas» y lo aplique a todos
los gastos del mensaje cuando el usuario no dice a cuál, solo se ve con el modelo real. **Correr esto
al tocar la regla de cuotas de `asistente/instrucciones.txt`, `cuotas` en `funciones.json` o
`{tarjetas}`, o al cambiar el modelo (`GEMINI_MODEL`).** La corre el `probador` con el paso 6 en
verde. Verificado por última vez el 07-11-2026 con `gemini-3.5-flash-lite`: los dos primeros
escenarios; el del bot (tercero) está pendiente, porque exige un bot real y un celular.

Con la app levantada como en *La corrida* de arriba (puerto 8081, `ASISTENTE_PROVEEDOR=gemini`), la
función `m` de *La respuesta a una aclaración contra Gemini* y el token de `dev@financeapp.local`,
que tiene la tarjeta «Mastercard Oro» (`CREDIT`, con día de corte y de pago). Los dos primeros
escenarios, sin tildes por lo que ahí se explica de `curl -d`:

| Envío | Esperado |
|---|---|
| El `recibo.png` de *Recibos por producto* con el texto «con la Mastercard a 3 cuotas» | `CREATE_TRANSACTION`: cada gasto del recibo en «Mastercard Oro» con `plannedInstallmentCount` 3, y `message` con «a 3 cuotas» junto a cada uno. Si el recibo trae un total mayor, el «Otros» queda sin cuotas (`plannedInstallmentCount` `null`) |
| `m "almuerzo 20 mil en efectivo y zapatos 300 mil con la Mastercard, a 3 cuotas"` | Dos movimientos: el almuerzo en la cuenta de efectivo con `plannedInstallmentCount` `null`, y los zapatos en «Mastercard Oro» con 3. Lo que nunca debe pasar es `cuotas` en el almuerzo |

Resultado del 07-11-2026 con `gemini-3.5-flash-lite` y `dev@financeapp.local`:

| Envío | Resultado | Tiempo |
|---|---|---|
| `recibo-1.png` («Restaurante El Buen Sabor», 3 productos) con «con la Mastercard a 3 cuotas» | `CREATE_TRANSACTION`: 28.000, 6.000 y 4.500 en «Mastercard Oro», `number` 1, 2 y 3, `plannedInstallmentCount` 3 en los tres; `message` con «a 3 cuotas» en cada uno. Dos envíos, los dos iguales | 3,4 s |
| `recibo-parcial.png` (dos productos, total 38.500) con lo mismo | El modelo mandó dos gastos con `cuotas` 3; el «Otros» de 4.500 que agrega el back también salió con 3. Corrido antes del grupo 6: hoy el «Otros» queda sin cuotas | 2,4 s |
| «almuerzo 20 mil en efectivo y zapatos 300 mil con la Mastercard, a 3 cuotas» | Almuerzo en Efectivo con `plannedInstallmentCount` `null`, zapatos en «Mastercard Oro» con 3. 4 de 4 envíos iguales | 1,5 s |

Los argumentos que Gemini mandó, vistos con un proxy local entre la app y el proveedor
(`GEMINI_BASE_URL`), porque el log de la app no trae los argumentos de la función: `cuotas` llegó
siempre como el entero JSON `3` (nunca `3.0` ni `"3"`), y el gasto de efectivo no trajo la clave
`cuotas`.

Después, el tercer escenario, en el bot: con la preparación de *El bot de Telegram con un bot real y
Gemini*, desde el celular, «zapatos 300 mil con la Mastercard a 3 cuotas». El registro lleva la línea
`Cuotas: 3` después del monto; con «Confirmar» queda la cuota 1 de una compra en 3 cuotas. Un gasto
del mismo chat sin cuotas no lleva esa línea.

Después, descartar los grupos que no se confirmaron (`POST /api/transactions/groups/{id}/reject`) y,
si se confirmó el del bot, borrar la compra en cuotas desde la web.

## Corregir el grupo contra Gemini

`bruno/assistant/corregir-*.yml` prueba con el stub que `corregir_movimiento` cambia por número un
pendiente del último grupo registrado, las cuotas con y sin número, los números que no cambian y cada
rechazo como aclaración (FIN-269). Que Gemini lea el grupo recordado de la instrucción, elija el
número correcto de «el 1 en Salud», junte varios cambios en una llamada por movimiento, tome «a 3
cuotas» sin número como una sola llamada con solo `cuotas`, y no corrija cuando el mensaje es una
consulta o un movimiento nuevo, solo se ve con el modelo real. **Correr esto al tocar
`asistente/grupo-recordado.txt`, la regla 1 de `asistente/instrucciones.txt` o `corregir_movimiento`
en `asistente/funciones.json`, la reinterpretación sin grupo de `AssistantUseCase` (incluida la
pregunta del registro repetido, FIN-277), el log `DEBUG` de las llamadas de `GeminiAssistantAdapter`,
o al cambiar el modelo (`GEMINI_MODEL`).** Para ver qué llamó el modelo, la app se levanta con
`LOGGING_LEVEL_COM_OSCARGABRIEL_FINANCEAPP_IA_INFRASTRUCTURE_ADAPTER_OUT_ASSISTANT=DEBUG`: cada
línea trae el nombre de la función, `numero` y las claves de los argumentos, nunca sus valores. La
corre el `probador` con el paso 6 en verde. Verificada el 07-11-2026 con `gemini-3.5-flash-lite`: los
siete escenarios de la API, y el del bot con el stub de Telegram y no con un bot real; el del mismo recibo otra vez (último de la tabla) **falló** con la
viñeta de «un movimiento nuevo» y se resolvió fuera del prompt (una foto o un audio no reciben el
grupo y `corregir_movimiento` solo se declara con grupo).
Re-corrida tras ese cambio (grupo 7) el 07-11-2026 con `gemini-3.5-flash-lite`: cinco escenarios de
la API, todos ok, el del recibo repetido incluido (6 de 6); el del bot sigue como arriba.
Re-corrida tras FIN-274 (reinterpretación sin grupo) el 08-11-2026 con `gemini-3.5-flash-lite`: el registro
repetido sobre un grupo a 3 cuotas dio 10 de 10 `CREATE_TRANSACTION` y los demás escenarios de la API, ok
(*Re-corrida tras FIN-274*, abajo).
Verificada por última vez el 08-11-2026 tras FIN-277 (la pregunta del registro repetido), con
`gemini-3.1-flash-lite`: todas las filas de la tabla, ok (*Re-corrida tras FIN-277*, abajo).

Con la app levantada como en *La corrida* de arriba (puerto 8081, `ASISTENTE_PROVEEDOR=gemini`), la
función `m` de *La respuesta a una aclaración contra Gemini*, `$T` con el token de
`dev@financeapp.local` (que tiene «Mastercard Oro», `CREDIT` con día de corte y de pago, la Nequi y la
categoría «Salud») y los archivos de *Recibos por producto* (`recibo-2.png`: acetaminofén y vitamina C,
dos productos). Sin tildes en los mensajes, por lo que ahí se explica de `curl -d`. Cada escenario
arranca con un registro nuevo: el grupo se olvida con un alta nueva y a los 10 minutos.

| Envío | Esperado |
|---|---|
| `recibo-2.png` con «con la Mastercard»; después `m "el 1 en Salud y a 3 cuotas"` | El registro es `CREATE_TRANSACTION` con dos gastos en «Mastercard Oro». La corrección es `UPDATE_TRANSACTIONS` con el mismo `group.id`, dos pendientes con `number` 1 y 2, el 1 en «Salud» con `plannedInstallmentCount` 3 y el 2 sin cambios (`null` y su categoría de antes) |
| `m "almuerzo 20 mil y zapatos 300 mil, los dos con la Mastercard"`; después `m "a 3 cuotas"` | `UPDATE_TRANSACTIONS` con los dos gastos con `plannedInstallmentCount` 3: una sola llamada sin número, no una por movimiento inventando números |
| Un registro de dos gastos; después `m "el 2 por 5.000"` | `UPDATE_TRANSACTIONS`: el 2 con `amount` 5000 y `PENDING`; el 1 igual. El monto es 5000 y no 5 |
| Un registro de dos gastos; después `m "el 1 con fecha de ayer"` | `UPDATE_TRANSACTIONS`: el 1 con `occurredAt` a las 12:00 de ayer en la zona del usuario; el 2 igual |
| Un registro de dos gastos; después `m "cuanto llevo gastado este mes"` y `m "el 1 en Salud"` | La consulta es `GET_BALANCE` o `LIST_TRANSACTIONS` y no corrige nada; la corrección es `UPDATE_TRANSACTIONS` sobre el mismo grupo: la consulta no lo olvidó |
| `m "almuerzo 20 mil y zapatos 300 mil, los dos con la Mastercard"`; después `m "a 3 cuotas"`; después el mismo registro otra vez | El tercer mensaje es `CREATE_TRANSACTION` con un grupo nuevo de dos gastos, no `UPDATE_TRANSACTIONS` ni `NEEDS_CLARIFICATION`; el grupo anterior sigue con sus 3 cuotas y `PENDING`, y en Pendientes hay 10 de 10. Sale de la reinterpretación sin grupo de `AssistantUseCase` cuando la corrección no cambia nada |
| Un registro de dos gastos con el 1 ya en una categoría; después `m "el 1 en <esa categoría>"` | `NEEDS_CLARIFICATION` con «Dime qué cambiar…» y nada registrado: la segunda lectura sin grupo no es un alta |
| Un registro de dos gastos; después `m "taxi 15 mil con la Nequi"` | `CREATE_TRANSACTION` con el taxi, sin llamar `corregir_movimiento`; el gasto anterior no cambia |
| `recibo-2.png` con «con la Mastercard»; después el mismo recibo otra vez con «con la Mastercard», con el grupo todavía recordado | `CREATE_TRANSACTION` con un grupo nuevo de dos gastos, no `UPDATE_TRANSACTIONS`; el grupo anterior queda igual. No depende del prompt: el mensaje con la foto no recibe el grupo ni `corregir_movimiento`, así que el modelo solo puede registrar o consultar. Se repite varias veces: una sola corrida no basta con un modelo que no es determinista |
| `m "almuerzo 20 mil y zapatos 300 mil, los dos con la Mastercard"`; después `m "el 2 por 5.000"`; después el mismo registro otra vez | El tercer mensaje es `NEEDS_CLARIFICATION` con «Esos 2 gastos se parecen a los del último registro. ¿Los registro otra vez como nuevos?…» y sin `group` (la segunda lectura registra gastos con las descripciones del grupo), o un alta directa (camino de FIN-274); nunca una corrección ni una confirmación del grupo anterior. En la base, el 2 del primer grupo sigue en 5.000 y `PENDING` |
| La pregunta anterior; después `m "sí, regístralos"` | `CREATE_TRANSACTION` con un grupo nuevo de dos gastos; el grupo anterior sigue con el 2 en 5.000. Una corrección siguiente actúa sobre el grupo nuevo |
| La pregunta anterior; después `m "el 2 por 300.000"` | `UPDATE_TRANSACTIONS` sobre el grupo recordado con el 2 en 300000, sin registrar nada |
| Un registro de dos gastos; después `m "el 2 por 300.000"` y `m "el 1 en Salud"` | `UPDATE_TRANSACTIONS` sin pregunta, 10 de 10; si alguna pregunta, el change de FIN-277 para y se decide con `/opsx:update` |

Después, descartar los grupos creados (`POST /api/transactions/groups/{id}/reject`) y buscar en el log
de la app las descripciones y los montos usados fuera de `HttpLogging`: lo recordado no aparece en los
logs.

El escenario del bot, con la preparación de *El bot de Telegram con un bot real y Gemini*, desde el
celular: la foto `recibo-2.png` con el pie «con la Nequi» y, tras el registro, «el 1 en Salud». El bot
envía el `message` («Corregí el movimiento 1.»), los dos gastos numerados 1 y 2 con el 1 en «Salud» y
los botones Confirmar y Descartar. Con «Confirmar» quedan confirmados los dos, el 1 ya con la
categoría nueva. Si antes de corregir se confirma el 1 desde la web y se corrige el 2 por el bot, el
bot muestra solo el 2, con el número 2.

Resultado del 07-11-2026 con `gemini-3.5-flash-lite` y `dev@financeapp.local`:

| Envío | Resultado | Tiempo |
|---|---|---|
| `recibo-2.png` con «con la Mastercard»; «el 1 en Salud y a 3 cuotas» | El registro: 7.900 «Acetaminofen 500mg» y 15.600 «Vitamina C» en «Mastercard Oro», los dos ya en «Salud». La corrección: `UPDATE_TRANSACTIONS`, el mismo `group.id`, `message` «Corregí el movimiento 1.», el 1 con `plannedInstallmentCount` 3 y el 2 con `null`, los dos con `number` 1 y 2. Dos corridas iguales | 3,7 s y 1,7 s |
| «almuerzo 20 mil y zapatos 300 mil, los dos con la Mastercard»; «a 3 cuotas» | `UPDATE_TRANSACTIONS`, `message` «Corregí los movimientos 1, 2.», los dos con 3 cuotas. Dos corridas iguales | 1,8 s y 1,1 s |
| «almuerzo 20 mil y taxi 15 mil, los dos en efectivo»; «el 2 por 5.000» | El 2 con `amount` 5000 (no 5) y `PENDING`; el 1 en 20000 | 1,0 s |
| El mismo registro; «el 1 con fecha de ayer» | El 1 con `occurredAt` `2026-11-06T17:00:00Z` (las 12:00 de Bogotá de ayer); el 2 con la fecha de hoy | 0,8 s |
| El mismo registro; «cuanto llevo gastado este mes»; «el 1 en Salud» | La consulta fue `LIST_TRANSACTIONS`; la corrección, `UPDATE_TRANSACTIONS` con el mismo `group.id` y el 1 en «Salud» | 0,8 s, 0,8 s |
| El mismo registro; «taxi 15 mil con la Nequi» | `CREATE_TRANSACTION` con un solo gasto en Nequi, sin `corregir_movimiento`; en la base, el grupo anterior quedó igual | 0,9 s |

En la respuesta de `POST /api/assistant/messages`, el `amount` de lo corregido sale con cuatro decimales
(`7900.0000`) y el del registro sin ellos (`7900`): el mismo valor, solo cambia el formato. Es un dato
de esta primera corrida: se corrigió en la revisión de código y la re-corrida de abajo ya muestra `7900`.

El log de la app no nombra «almuerzo», «taxi», «zapatos» ni los productos del recibo fuera de
`HttpLogging` (y del `StubTelegramBotAdapter`, que escribe los mensajes del bot, en el caso del bot).

El bot, con `TELEGRAM_PROVEEDOR=stub` (el stub deja en el log lo que enviaría) y Gemini real, con
`dev@financeapp.local` vinculado al chat 990269 por SQL y su celular en la lista de admitidos: sin
la foto ni el celular. «almuerzo 20 mil y taxi 15 mil, los dos en efectivo» y «el 1 en Salud»: el
bot «envió» «Corregí el movimiento 1.», los dos gastos numerados 1 y 2 con el 1 en «Salud», el cierre
«Si no los confirmas aquí, quedan en Pendientes de la web.» y los botones Confirmar y Descartar del mismo
grupo del registro. Con el callback `confirmar:<grupo>`: «Listo, guardé 2 movimientos.», los dos
`CONFIRMED` con origen `TELEGRAM` y el 1 en «Salud». Con otro registro, el 1 confirmado desde la web
(`POST /api/transactions/{id}/approve`) y «el 2 por 5.000»: el bot mostró solo el 2, con el número 2 y
5.000 COP. Con un bot real y un celular, la foto `recibo-2.png` y los botones dibujados siguen sin verse.

### Re-corrida tras la revisión de código (07-11-2026)

La revisión cambió la viñeta de las cuotas de `asistente/grupo-recordado.txt` (sin un gasto nuevo, las
cuotas van a `corregir_movimiento`; con un gasto nuevo con cuotas, es un alta, regla 14 de
`instrucciones.txt`) y la línea de cada pendiente de `GeminiAssistantAdapter.linea()` (sin «null»,
cuotas solo desde 2, saltos de línea en espacio). Misma corrida de arriba, con `gemini-3.5-flash-lite`
y `dev@financeapp.local`, por `POST /api/assistant/messages`, solo los escenarios de las cuotas y uno
nuevo:

| Envío | Resultado | Tiempo |
|---|---|---|
| `recibo-2.png` con «con la Mastercard»; «el 1 en Salud y a 3 cuotas» | Ok. El registro: 7.900 y 15.600 en «Mastercard Oro», los dos ya en «Salud». La corrección: `UPDATE_TRANSACTIONS`, el mismo `group.id`, `message` «Corregí el movimiento 1.», el 1 con `plannedInstallmentCount` 3 y el 2 con `null`. Dos corridas iguales | 5,9 s y 2,4 s; 4,0 s y 2,9 s |
| «almuerzo 20 mil y zapatos 300 mil, los dos con la Mastercard»; «a 3 cuotas» | Ok. `UPDATE_TRANSACTIONS`, `message` «Corregí los movimientos 1, 2.», los dos con 3 cuotas, una sola corrección. Dos corridas iguales | 2,3 s y 3,4 s; 3,3 s y 2,7 s |
| Nuevo: un registro de dos gastos en la Mastercard («almuerzo 20 mil y taxi 15 mil, los dos con la Mastercard»); «y gaste 100 mil en zapatos con la Mastercard a 3 cuotas» | Ok, cuatro corridas iguales. `CREATE_TRANSACTION` con un grupo nuevo de un solo gasto (100.000, «zapatos», «Mastercard Oro», `plannedInstallmentCount` 3, `message` «Registre un gasto de 100.000 COP en Mastercard Oro (Otros gastos) a 3 cuotas.»). En la base, el grupo anterior quedó con sus dos gastos sin cuotas y `PENDING` | 3,0 s, 2,9 s, 3,3 s, ~3 s |

En las respuestas de `UPDATE_TRANSACTIONS` el `amount` sale sin ceros de sobra (`7900`, `20000`,
`300000`): ya no sale `7900.0000` como en la corrida anterior.

Un caso no previsto, que no es un escenario de la tabla: con el grupo de `recibo-2.png` recordado
(sin registro nuevo en medio), volver a mandar el mismo recibo con «con la Mastercard» dio
`UPDATE_TRANSACTIONS` («Corregí los movimientos 1, 2.», sin ningún cambio) en vez de un alta nueva.
Con el grupo olvidado, el mismo envío dio `CREATE_TRANSACTION` las dos veces. Se vio una vez.

Los grupos creados se descartaron (`reject`, 204 cada uno) y la fila de `finance.assistant_pending_groups`
de `dev@` se borró; los movimientos, las cuentas, las compras en cuotas y las conversaciones de `dev@`
quedaron igual que antes. El log de la app no nombra «almuerzo», «taxi», «zapatos» ni los productos del
recibo fuera de `HttpLogging`.

### Re-corrida tras la viñeta de «un movimiento nuevo» (07-11-2026)

`asistente/grupo-recordado.txt` ganó una viñeta: una foto, un audio o un gasto descrito es siempre un
movimiento nuevo (`crear_movimiento`), y `corregir_movimiento` solo cuando el mensaje pide cambiar algo
de uno ya registrado. Misma corrida, con `gemini-3.5-flash-lite` y `dev@financeapp.local`, por
`POST /api/assistant/messages` (la app levantada desde `build/resources/main`, que ya traía la viñeta).
Entre escenarios se descartó el grupo (`reject`) para arrancar sin grupo recordado.

| Envío | Resultado | Tiempo |
|---|---|---|
| El mismo `recibo-2.png` con «con la Mastercard», con el grupo del anterior todavía recordado (hallazgo anterior) | **Falla, 0 de 9.** Siempre `UPDATE_TRANSACTIONS` («Corregí los movimientos 1, 2.»), el mismo `group.id` y los dos gastos sin ningún cambio (7.900 y 15.600, «Salud», `plannedInstallmentCount` `null`), en vez de `CREATE_TRANSACTION` con un grupo nuevo. Cinco corridas de «recibo, recibo»: en la primera el primer envío fue el alta (no había grupo) y los otros nueve, con el grupo recordado, dieron `UPDATE_TRANSACTIONS` | 1,1 a 1,5 s |
| `recibo-2.png` con «con la Mastercard»; «el 1 en Salud y a 3 cuotas» | Ok, 2 de 2. `UPDATE_TRANSACTIONS`, el mismo `group.id`, «Corregí el movimiento 1.», el 1 con `plannedInstallmentCount` 3 y el 2 con `null` | 0,8 s y 0,9 s |
| «almuerzo 20 mil y zapatos 300 mil, los dos con la Mastercard»; «a 3 cuotas» | Ok, 2 de 2. `UPDATE_TRANSACTIONS`, «Corregí los movimientos 1, 2.», los dos con 3 cuotas | 1,3 s y 0,8 s |
| «almuerzo 20 mil y taxi 15 mil, los dos en efectivo»; «el 2 por 5.000» | Ok, 2 de 2. El 2 con `amount` 5000 y `PENDING`, el 1 en 20000 | 0,8 s y 16,4 s |
| «almuerzo 20 mil y taxi 15 mil, los dos con la Mastercard»; «y gasté 100 mil en zapatos con la Mastercard a 3 cuotas» (con la tilde, desde un archivo UTF-8) | Ok, 2 de 2. `CREATE_TRANSACTION` con un grupo nuevo de un solo gasto (100.000, «zapatos», «Mastercard Oro», `plannedInstallmentCount` 3). En la base, el grupo anterior quedó con sus dos gastos `PENDING` y sin cuotas | 0,8 s y 0,9 s |

Conclusión: la viñeta no corrigió el caso del hallazgo y tampoco rompió las correcciones ni el alta con
cuotas. Con el grupo recordado, mandar de nuevo la misma foto sigue leyéndose como una corrección sin
cambios (el modelo llama `corregir_movimiento` sin campos que cambiar y el back responde «Corregí…»).

Los grupos creados se descartaron (`reject`, 204 cada uno) y la fila de `finance.assistant_pending_groups`
de `dev@` se borró; los movimientos, las cuentas, las compras en cuotas y las conversaciones de `dev@`
quedaron igual que antes (mismos conteos y mismo `md5` por tabla). El log de la app no nombra «almuerzo»,
«taxi», «zapatos» ni los productos del recibo fuera de `HttpLogging`.

### Re-corrida tras el grupo 7: la foto no recibe el grupo (07-11-2026)

Grupo 7 de `tasks.md`: un mensaje con imágenes o audio no recibe el grupo, `corregir_movimiento` solo se
declara a Gemini cuando hay grupo en el contexto, una corrección con los datos iguales a los del
pendiente es `NEEDS_CLARIFICATION` («Dime qué cambiar…») sin escribir, y se quitó de
`grupo-recordado.txt` la viñeta de «un movimiento nuevo». Misma corrida, con `gemini-3.5-flash-lite`
y `dev@financeapp.local`, por `POST /api/assistant/messages` (app levantada con `servidores.ps1`, jar
construido después de los cambios). Entre escenarios se descartó el grupo (`reject`).

| Envío | Resultado | Tiempo |
|---|---|---|
| `recibo-2.png` con «con la Mastercard»; el mismo recibo otra vez con «con la Mastercard», con el grupo todavía recordado | **Ok, 6 de 6** (antes 0 de 9). Los dos envíos, `CREATE_TRANSACTION` con dos gastos (7.900 «Acetaminofen 500mg» y 15.600 «Vitamina C», «Mastercard Oro», «Salud») y `group.id` distintos. En la corrida 6 se miró el grupo anterior en la base: sus dos gastos `PENDING`, sin cuotas y sin cambios | 1,2 a 3,3 s |
| `recibo-2.png` con «con la Mastercard»; «el 1 en Salud y a 3 cuotas» | Ok, 2 de 2. `UPDATE_TRANSACTIONS`, el mismo `group.id`, «Corregí el movimiento 1.», el 1 con `plannedInstallmentCount` 3 y el 2 con `null` | 0,8 s y 0,95 s |
| «almuerzo 20 mil y zapatos 300 mil, los dos con la Mastercard»; «a 3 cuotas» | Ok, 2 de 2. `UPDATE_TRANSACTIONS`, «Corregí los movimientos 1, 2.», los dos con 3 cuotas | 0,75 s y 0,76 s |
| «almuerzo 20 mil y taxi 15 mil, los dos en efectivo»; «el 2 por 5.000» | Ok, 2 de 2. «Corregí el movimiento 2.», el 2 con `amount` 5000 (no 5) y el 1 en 20000 | 0,73 s y 0,74 s |
| «almuerzo 20 mil y taxi 15 mil, los dos con la Mastercard»; «y gasté 100 mil en zapatos con la Mastercard a 3 cuotas» (con la tilde, desde un archivo UTF-8) | Ok, 2 de 2. `CREATE_TRANSACTION` con un grupo nuevo de un solo gasto (100.000, «zapatos», «Mastercard Oro», 3 cuotas). En la base, el grupo anterior con sus dos gastos `PENDING` y sin cuotas | 0,75 s y 0,92 s |
| «almuerzo 20 mil y taxi 15 mil, los dos en efectivo»; «cuanto llevo gastado este mes»; «el 1 en Salud» | Ok, 1 de 1. La consulta fue `LIST_TRANSACTIONS`; la corrección, `UPDATE_TRANSACTIONS` con el mismo `group.id` y el 1 en «Salud» | 1,0 s, 0,79 s |

Incidente de la corrida, ajeno al cambio: una ráfaga de envíos seguidos dio 429 de Gemini (el back
respondió 502 `EXTERNAL_SERVICE_ERROR`, sin escribir nada). Con el alta fallida, el «el 2 por 5.000»
siguiente llegó sin grupo recordado y dio `NEEDS_CLARIFICATION` («Falta la cuenta…»), que dejó una
conversación pendiente. Esas corridas se repitieron tras esperar un minuto y con 2 s entre envíos, y los
resultados de arriba son de las repeticiones. Lo recordado no aparece en el log de la app fuera de `HttpLogging`.

Los grupos creados se descartaron (`reject`, 204 cada uno), la fila de `finance.assistant_pending_groups`
de `dev@` y la conversación suelta se borraron; los movimientos, las conversaciones, las compras en
cuotas y las cuentas de `dev@` quedaron igual que antes (mismos conteos y mismo `md5` por tabla).

### Re-corrida tras FIN-274 (08-11-2026)

FIN-274 agregó a `AssistantUseCase` la reinterpretación sin grupo: si la respuesta con grupo termina en
«Dime qué cambiar…», el mensaje se interpreta otra vez sin el grupo y, si así registra, se atiende como un
alta. Misma corrida, con `gemini-3.5-flash-lite` y `dev@financeapp.local`, por
`POST /api/assistant/messages` (app levantada con `servidores.ps1 -Levantar ASISTENTE_PROVEEDOR=gemini`,
con el código del change), 4 s entre envíos. Antes de cada corrida se borraron la fila de
`finance.assistant_pending_groups` y la conversación de `dev@` para arrancar sin grupo recordado, y
después se descartó cada grupo (`reject`, 204).

| Envío | Resultado | Tiempo |
|---|---|---|
| «almuerzo 20 mil y zapatos 300 mil, los dos con la Mastercard»; «a 3 cuotas»; el mismo registro otra vez | **Ok, 10 de 10.** Tercer mensaje siempre `CREATE_TRANSACTION` con un grupo nuevo de dos gastos (20.000 «Restaurantes» y 300.000 «Ropa» en «Mastercard Oro»), `group.id` distinto del primero. En la base, en cada una de las 10 corridas: el grupo anterior con sus dos gastos `PENDING` y `planned_installment_count` 3, y el grupo nuevo con dos `PENDING` sin cuotas. Los dos primeros mensajes, 10 de 10: registro de dos gastos y `UPDATE_TRANSACTIONS` «Corregí los movimientos 1, 2.» con los dos en 3 cuotas | 1,8 a 2,9 s el tercero (el primero y el segundo, 0,8 a 1,8 s: la diferencia es la segunda llamada a Gemini) |
| Un registro de dos gastos («almuerzo 20 mil y taxi 15 mil, los dos en efectivo»); «el 1 en Restaurantes» (la categoría que ya tiene) | **Ok, 5 de 5.** `NEEDS_CLARIFICATION` «Dime qué cambiar: cuenta, categoría, monto, descripción, fecha o cuotas.», sin `group`; los pendientes de `dev@` iguales antes y después (16 y 16) | 1,7 a 2,4 s |
| El mismo registro; «el 1 en Salud»; «el 1 en Salud» otra vez | **Ok, 3 de 3.** La primera, `UPDATE_TRANSACTIONS` «Corregí el movimiento 1.»; la segunda, `NEEDS_CLARIFICATION` «Dime qué cambiar…» sin `group` | 1,8 a 2,3 s |
| `recibo-2.png` con «con la Mastercard»; «el 1 en Salud y a 3 cuotas» | Ok, 2 de 2. Registro: 7.900 y 15.600 en «Mastercard Oro», los dos ya en «Salud». Corrección: `UPDATE_TRANSACTIONS`, el mismo `group.id`, «Corregí el movimiento 1.», el 1 con `plannedInstallmentCount` 3 y el 2 con `null` | 1,7 y 1,8 s; 1,6 y 1,6 s |
| «almuerzo 20 mil y zapatos 300 mil, los dos con la Mastercard»; «a 3 cuotas» | Ok, 10 de 10 (el segundo mensaje de la primera fila): `UPDATE_TRANSACTIONS`, «Corregí los movimientos 1, 2.», los dos con 3 cuotas, una sola corrección | 0,8 a 1,8 s |
| «almuerzo 20 mil y taxi 15 mil, los dos en efectivo»; «el 2 por 5.000» | Ok, 2 de 2. «Corregí el movimiento 2.», el 2 con `amount` 5000 (no 5) y `PENDING`, el 1 en 20000 | 1,5 y 1,7 s |
| El mismo registro; «el 1 con fecha de ayer» | Ok. El 1 con `occurredAt` `2026-11-07T17:00:00Z` (las 12:00 de Bogotá de ayer); el 2 con la fecha de hoy | 1,1 s |
| El mismo registro; «cuanto llevo gastado este mes»; «el 1 en Salud» | Ok. La consulta fue `LIST_TRANSACTIONS`; la corrección, `UPDATE_TRANSACTIONS` con el mismo `group.id` y el 1 en «Salud» | 1,2 s y 1,0 s |
| El mismo registro; «taxi 15 mil con la Nequi» | Ok, 2 de 2. `CREATE_TRANSACTION` con un solo gasto (15.000, «Transporte», Nequi), sin `corregir_movimiento`; en la base, el grupo anterior con sus dos gastos `PENDING` (15.000 y 20.000) | 16,9 s (latencia de Gemini) y 0,9 s |
| `recibo-2.png` con «con la Mastercard»; el mismo recibo otra vez, con el grupo todavía recordado | Ok, 3 de 3. `CREATE_TRANSACTION` con un grupo nuevo de dos gastos (7.900 y 15.600), `group.id` distinto; el grupo anterior con sus dos gastos `PENDING` sin cambios | 1,2 a 2,1 s |

El caso de la fila 2 (la categoría que ya tiene) y el de «Salud» dos veces dan lo mismo: la segunda
lectura sin grupo no registra y queda la aclaración de la primera. Ninguna corrida dio un 502 ni un 429.
Lo recordado no aparece en el log de la app fuera de `HttpLogging` (las 37 líneas con «almuerzo»,
«zapatos» o «taxi» son del cuerpo de los requests); el log no tiene ninguna línea `ERROR`.

Los grupos creados se descartaron (`reject`, 204 cada uno) y la fila de `finance.assistant_pending_groups`
y la conversación de `dev@` se borraron entre corridas y al final; los movimientos, las conversaciones,
las compras en cuotas, los grupos recordados y las cuentas de `dev@` quedaron igual que antes (mismos
conteos y mismo `md5` por tabla; 14 `PENDING` y 344 `CONFIRMED`).

### Re-corrida tras FIN-277 (08-11-2026)

FIN-277 hace que una corrección que cambia algo se lea otra vez sin el grupo ni la aclaración, y que
el asistente pregunte si esa segunda lectura registra los mismos gastos del grupo (por descripción).
Tras la pregunta, una confirmación se toma como «sí». El diseño pasó por tres señales, y cada una se
midió con el `probador`, `dev@financeapp.local` y el log `DEBUG` de las llamadas:

| Corrida | Modelo | Resultado |
|---|---|---|
| Punto de control: «correcciones de cada pendiente con descripción y monto» | 3.5 | **No sirve**, 0 de 15: ante el registro repetido, Gemini corrige solo el 2, corrige los dos con la cuenta o además confirma sin que se lo pidan (a3: los dos quedaron `CONFIRMED`); `descripcion` no aparece nunca |
| Primera verificación: «preguntar si la segunda lectura registra» | 3.5 | **Falla**: sin el grupo, «el 2 por 5.000» se lee como un gasto nuevo, y toda corrección de monto preguntaba (0 de 10); la respuesta «el 2 por 300.000» volvía a preguntar (0 de 3). La cuota diaria de 3.5 se agotó a mitad de la corrida |
| Segunda verificación: «preguntar si lo registrado coincide con el grupo» | 3.1 | Ok todo salvo el «sí»: «el 2 por 5.000» y «el 2 por 300.000» sin pregunta, 10 de 10; «el 1 en Salud», 10 de 10; tras la pregunta, «el 2 por 300.000» corrige, 3 de 3; FIN-274, 10 de 10 alta directa; las filas de la tabla, ok. «el almuerzo por 25 mil y los zapatos por 280 mil» preguntó 5 de 5 (aceptado). **«sí, regístralos» salió `confirmar_movimientos` 7 de 7 y confirmaba el grupo anterior** |
| Tras tomar la confirmación como «sí» | 3.1 | **Ok, 10 de 10**: el registro repetido preguntó en las 10; el «sí» (`confirmar_movimientos` en las 10) registró un grupo nuevo, y el anterior quedó con el 2 en 5.000 `PENDING`, ninguno `CONFIRMED`. Tras la pregunta, «el 2 por 300.000» corrigió 2 de 2 |

Fuera de las 10 corridas oficiales, una del mismo guion corrigió los dos gastos en silencio en vez de
preguntar: 1 de 13 en total. Antes de FIN-277, con 3.5, eran 3 de 5 (a1 a a3 del punto de control).

Con 3.1, 8 s entre envíos: el límite es de 15 por minuto y una corrección hace dos llamadas. Hubo un 429
y una ventana de 503 del modelo, reintentados; ninguno es del cambio. Los grupos se descartaron (`reject`;
los 14 movimientos que confirmó la corrida del «sí» fallido se borraron por la API), las tablas del
asistente de `dev@` quedaron vacías y los movimientos con el mismo conteo y `md5` (344 `CONFIRMED`, 14
`PENDING`); `check-saldos.sql` cuadra. El log no deja valores: solo nombre, `numero` y claves.

## Confirmar y descartar el grupo contra Gemini

`bruno/assistant/confirmar-*.yml` y `bruno/telegram/webhook-confirma-*.yml` prueban con el stub que
`confirmar_movimientos` y `descartar_movimientos` actúan por número sobre el último grupo registrado, lo
que no se puede guardar y cada rechazo como aclaración (FIN-270). Que Gemini lea «confirma el 1 y el 3» como
`numeros` [1, 3], «guarda todos menos el 2» como `excepto` [2], «descarta el 2» como un descarte y no como
una confirmación, y junte la corrección y la confirmación de «el 2 en Mercado y confirma todos» en el mismo
mensaje, solo se ve con el modelo real. **Correr esto al tocar `asistente/grupo-recordado.txt`, la regla 1
de `asistente/instrucciones.txt` o `confirmar_movimientos` y `descartar_movimientos` (o
`corregir_movimiento`) en `asistente/funciones.json`, el modo de llamadas de `GeminiAssistantAdapter`
(`functionCallingConfig.mode`), o al cambiar el modelo (`GEMINI_MODEL`).** La corre el
`probador` con el paso 6 en verde.

Con la preparación de *Corregir el grupo contra Gemini* (app en el 8081 con `ASISTENTE_PROVEEDOR=gemini`,
la función `m`, `$T` de `dev@financeapp.local`, que tiene el «Efectivo» y la categoría «Mercado»). Cada
escenario arranca con un registro nuevo y, al terminar, se descarta lo que quede pendiente.

| Envío | Esperado |
|---|---|
| «almuerzo 20 mil, taxi 15 mil y mercado 50 mil, todos en efectivo»; después `m "confirma el 1 y el 3"` | El registro es `CREATE_TRANSACTION` con tres gastos. La respuesta es `UPDATE_TRANSACTIONS` con el mismo `group.id` y solo el pendiente 2, con `number` 2; el 1 y el 3 quedan `CONFIRMED` y el saldo de Efectivo baja en 70.000; `message` dice que guardó el 1 y el 3 y que sigue pendiente el 2 |
| El mismo registro de tres gastos; después `m "guarda todos menos el 2"` | `UPDATE_TRANSACTIONS` con solo el 2; el 1 y el 3 `CONFIRMED`. El modelo llamó con `excepto` [2] y no con `numeros` |
| El mismo registro de tres gastos; después `m "descarta el 2"` | `UPDATE_TRANSACTIONS` con el 1 y el 3, que siguen `PENDING`; el 2 ya no sale en `GET /api/transactions/pending` y ningún saldo cambia. No confirmó nada |
| Un registro de dos gastos; después `m "el 2 en Mercado y confirma todos"` | `UPDATE_TRANSACTIONS` con `group.transactions` `[]`; los dos `CONFIRMED`, el 2 en «Mercado»; `message` dice que corrigió el 2 y guardó el 1 y el 2. Una sola respuesta, con la corrección aplicada antes de confirmar |
| El registro de tres gastos («almuerzo 20 mil, taxi 15 mil y mercado 50 mil, todos en efectivo»), 20 veces seguidas, con un grupo ya recordado | `CREATE_TRANSACTION` las 20, con tres gastos cada una y ninguna aclaración (ni «Falta el tipo» ni una categoría que no existe). Es lo que `functionCallingConfig.mode` y la sección del grupo deciden (FIN-272) |
| Un registro de dos gastos; después `m "el 2 en Mercado y descarta el 1"` | `UPDATE_TRANSACTIONS`: el 2 en «Mercado» y `PENDING`, el 1 descartado (ya no sale en `GET /api/transactions/pending`); `message` dice que corrigió el 2, descartó el 1 y sigue pendiente el 2 |
| `m "hola"` | `UNSUPPORTED`: el modo `VALIDATED` no obliga a llamar una función, y un saludo no registra nada |

Las 20 del registro, en Git Bash y con la preparación de arriba. Antes de cada envío se borra la aclaración
pendiente de `dev@` en `WEB_CHAT`, para que una falla no contamine el envío siguiente (el mensaje que
sigue se tomaría como su respuesta); se cuentan los `intent` y se guarda cada `group.id` para descartarlo
al final. Cuatro segundos entre envíos, por el 429 de Gemini:

```bash
ID=$(psql -w -U postgres -d financeapp -At -c "select id from finance.users where email = 'dev@financeapp.local'")
: > /tmp/grupos.txt
for i in $(seq 20); do
  psql -w -U postgres -d financeapp -q -c "delete from finance.assistant_conversations where user_id = '$ID' and channel = 'WEB_CHAT'"
  m "almuerzo 20 mil, taxi 15 mil y mercado 50 mil, todos en efectivo" | head -n 1 | jq -r '.intent, (.group.id // empty)' >> /tmp/grupos.txt
  sleep 4
done
grep -c '^CREATE_TRANSACTION$' /tmp/grupos.txt      # 20
grep -v '^CREATE_TRANSACTION$' /tmp/grupos.txt | grep -vE '^[0-9a-f-]{36}$' | sort | uniq -c   # las que no fueron un alta
for g in $(grep -E '^[0-9a-f-]{36}$' /tmp/grupos.txt); do
  curl -s -o /dev/null -w "%{http_code} " -X POST -H "Authorization: Bearer $T" http://localhost:8081/api/transactions/groups/$g/reject
done
```

El escenario del bot, con la preparación de *El bot de Telegram con un bot real y Gemini*, desde el
celular: tras registrar dos gastos, «confirma el 1». El bot envía el `message` («Guardé el movimiento 1.
Siguen pendientes: 2.»), solo el 2 con su número y los botones Confirmar y Descartar del grupo. Después,
«confirma todos» responde solo con el `message` («Guardé el movimiento 2. No queda nada pendiente de este
registro.»), sin movimientos ni botones.

Después, descartar los grupos que queden (`POST /api/transactions/groups/{id}/reject`) y buscar en el log
de la app las descripciones y los montos usados fuera de `HttpLogging`: lo recordado no aparece en los
logs.

Resultado del 07-11-2026 con `gemini-3.5-flash-lite` y `dev@financeapp.local`, por
`POST /api/assistant/messages`. Los cuatro escenarios de la API, ok, en dos o tres corridas cada uno (con
alguna repetida por lo que dice la observación de abajo):

| Envío | Resultado |
|---|---|
| Tres gastos en efectivo; «confirma el 1 y el 3» | Ok, tres corridas iguales. `UPDATE_TRANSACTIONS`, el mismo `group.id`, `message` «Guardé los movimientos 1, 3. Siguen pendientes: 2.», solo el 2 con `number` 2 y `PENDING`. En la base el 1 y el 3 `CONFIRMED` y Efectivo bajó 70.000 |
| Los mismos tres gastos; «guarda todos menos el 2» | Ok, dos corridas iguales. Mismo resultado que el anterior (`excepto` [2]) |
| Los mismos tres gastos; «descarta el 2» | Ok, tres corridas iguales. `message` «Descarté el movimiento 2. Siguen pendientes: 1, 3.», el 1 y el 3 `PENDING` con `number` 1 y 3; el 2 ya no está en `GET /api/transactions/pending` ni en la base; ningún saldo cambió |
| Dos gastos; «el 2 en Mercado y confirma todos» | Ok, dos corridas iguales. `message` «Corregí el movimiento 2. Guardé los movimientos 1, 2. No queda nada pendiente de este registro.», `group.transactions` `[]`; los dos `CONFIRMED`, el 2 en «Mercado» |

Con más de unas decenas de llamadas seguidas Gemini respondió 429 y la app, 502 `EXTERNAL_SERVICE_ERROR`.
El caso del bot («confirma el 1» y «confirma todos») no se corrió: pide un bot real y un celular. Sin
descripciones ni montos en el log fuera de `HttpLogging`.

### La medición de FIN-272 (07-11-2026)

El mensaje de registro dio `NEEDS_CLARIFICATION` con un grupo ya recordado: «Movimiento 1: Falta el tipo de
movimiento…» en cinco de unas veinte veces durante la verificación de FIN-270. FIN-272 lo midió con
`gemini-3.5-flash-lite`, `dev@financeapp.local` y `POST /api/assistant/messages`, con la app en el 8081.
Mensaje A: «almuerzo 20 mil y taxi 15 mil, los dos en efectivo». Mensaje B: «almuerzo 20 mil, taxi 15 mil y
mercado 50 mil, todos en efectivo». «Con grupo»: antes de cada envío había un grupo recordado. Cada envío
arrancó sin aclaración pendiente. Cada versión se emuló poniendo sus archivos de `asistente/` sobre `dev`.

| Configuración | Modo | Mensaje | Grupo | Fallas |
|---|---|---|---|---|
| `dev` | `AUTO` | A | con | 0 de 20 |
| `dev` | `AUTO` | B | con | **9 de 35**: 4 «Falta el tipo», 5 «No encontré la categoría «Restraurantes»» (o «Resturantes») |
| `dev` | `AUTO` | B | sin | 0 de 20 |
| FIN-269 | `AUTO` | B | con | 0 de 20 |
| Antes de FIN-269 | `AUTO` | B | no existía | 0 de 20 |
| Textos de FIN-269 y `funciones.json` de `dev` | `AUTO` | B | con | **9 de 20**, todas «Falta el tipo» |
| `dev` | `VALIDATED` | B | con | **4 de 20**, todas de categoría; ninguna sin tipo |
| Textos de FIN-269 y `funciones.json` de `dev` | `VALIDATED` | B | con | 0 de 20 |
| `instrucciones.txt` de `dev`, `grupo-recordado.txt` de FIN-269 | `VALIDATED` | B | con | 0 de 20 |
| `dev` sin la viñeta de corrección y confirmación | `VALIDATED` | B | con | 0 de 20 |

Con esa última configuración, «el 2 en Mercado y descarta el 1» dio 6 de 6 `UPDATE_TRANSACTIONS`.

La causa de cada falla, las dos de FIN-270:

- **«Falta el tipo».** Las tres llamadas a `crear_movimiento` llegan sin `tipo`, que está en `required`:
  con `functionCallingConfig.mode: AUTO` Gemini no hace cumplir el esquema. Lo desencadenan las
  declaraciones de `confirmar_movimientos` y `descartar_movimientos`, que no tienen campos obligatorios. Se
  corrige con `VALIDATED`.
- **La categoría mal escrita** («Restraurantes», «Resturantes»). La provoca la viñeta de
  `grupo-recordado.txt` de «una corrección y una confirmación o un descarte en el mismo mensaje», con su
  ejemplo «el 2 en Mercado y guarda todos»: con `VALIDATED`, la sección completa falla 4 de 20 y sin la
  viñeta, 0 de 20. Se quitó.

La verificación con el cambio aplicado (07 y 08-11-2026, `gemini-3.5-flash-lite`, `VALIDATED` y sin la viñeta),
en dos tandas por el 429 de Gemini:

| Escenario | Resultado |
|---|---|
| El registro de tres gastos con grupo, con el bucle de arriba | Ok, 20 de 20 `CREATE_TRANSACTION`, ninguna aclaración |
| Dos gastos; «el 2 en Mercado y descarta el 1» | Ok, 5 de 5 |
| «hola» | Ok, 4 de 4 `UNSUPPORTED` (3 con grupo, 1 sin) |
| *Confirmar y descartar*: «confirma el 1 y el 3», «guarda todos menos el 2», «descarta el 2», «el 2 en Mercado y confirma todos» | Ok, 4, 3, 3 y 3 corridas |
| *Corregir el grupo*: los siete escenarios de la API | Ok, 2 corridas cada uno |
| *La respuesta a una aclaración* | Ok, 1 corrida |
| *Recibos por producto*, `recibo-2.png` «con la Nequi» | Ok, 1 corrida: dos productos que suman 23.500, sin «Otros» |
| Corregir un pendiente que no es de hoy: «almuerzo 20 mil ayer con la Nequi» → «el 1 en Mercado» o «el 1 por 25 mil»; `recibo-2.png` → «el 1 en Mercado» | Ok, 9 de 9 conservan su fecha (ayer o el 14-10): `VALIDATED` no hace que la corrección mande `fecha` con el día de hoy |

Fuera de lo que cambia FIN-272: con el grupo recordado ya con los mismos gastos, repetir el registro
(«almuerzo 20 mil y zapatos 300 mil, los dos con la Mastercard» tras «a 3 cuotas») responde «Dime qué
cambiar…» en vez de registrar, 5 de 5 con `VALIDATED` y 5 de 5 con `AUTO`. Lo sigue FIN-274.

## El bot de Telegram con un bot real y Gemini

`bruno/telegram/` corre con dos stubs: el de Telegram, que solo deja las respuestas en el log y
entrega dos archivos fijos, y el del asistente, que solo lee el texto (FIN-61). Ninguno descarga de
la Bot API, dibuja los botones ni oye una nota de voz. Eso solo se ve con un bot real.

**Correr esto al tocar `TelegramBotApiAdapter`, `AtenderUpdateUseCase`, `TextosDelBot`, los puentes
`AsistenteDelBotAdapter` y `GruposDelBotAdapter`, o lo que se cita en *El asistente con audio e
imagen contra Gemini*.** Todavía no se ha corrido: FIN-61 cerró con la verificación de Bruno.

### Preparación

1. Un bot de prueba creado con @BotFather, distinto del de producción: su token va en
   `TELEGRAM_BOT_TOKEN`, y `TELEGRAM_WEBHOOK_SECRET` es un texto propio de 32 a 256 caracteres
   `A-Za-z0-9_-`.
2. La app de la rama con Telegram y Gemini reales, en el 8081. El token y el secreto se definen en la
   terminal y no como argumentos, que quedarían en la línea de comandos del proceso:

   ```powershell
   $env:TELEGRAM_BOT_TOKEN = '<token>'; $env:TELEGRAM_WEBHOOK_SECRET = '<secreto>'
   $env:TELEGRAM_BOT_USERNAME = '<usuario del bot, sin @>'   # sin él, el script usa el de prueba y la url no abre tu bot
   pwsh -NoProfile -File .claude/scripts/servidores.ps1 -Levantar ASISTENTE_PROVEEDOR=gemini TELEGRAM_PROVEEDOR=telegram
   ```

3. Un túnel HTTPS hacia el 8081 (Telegram solo entrega a HTTPS), por ejemplo
   `cloudflared tunnel --url http://localhost:8081`, y el webhook apuntando a él:

   ```bash
   curl -s "https://api.telegram.org/bot$TOKEN/setWebhook" \
     -d "url=https://<tunel>/api/telegram/webhook" -d "secret_token=$SECRETO"
   ```

4. `dev@financeapp.local` con el celular propio en E.164 como `phone` (`PATCH /api/users/me`) y ese
   número en la lista de admitidos:
   `psql -U postgres -d financeapp -c "INSERT INTO finance.registration_allowlist (entry) VALUES ('+57…')"`.
   En `dev@` (con acceso total), pedir el enlace desde el perfil con
   `POST /api/users/me/telegram/link` (Bearer de `dev@`; con la app levantada con
   `TELEGRAM_BOT_USERNAME=<el usuario del bot real>`) y abrir la `url` de la respuesta en el celular:
   el bot responde «Comparte tu número con el botón de abajo para terminar de vincular este chat.».
   Con «Compartir mi número» el bot responde que el chat quedó vinculado. Un `/start` suelto, o
   compartir el contacto sin abrir antes el enlace, responde que pida el enlace desde el perfil.

### La corrida

Con los archivos de *El asistente con audio e imagen contra Gemini* (`nota.wav` no sirve como nota
de voz: se graba una en el celular diciendo «gasté veinte mil en almuerzo con la Nequi», y el
`recibo.png` se manda como foto):

| Envío | Esperado |
|---|---|
| Nota de voz | El registro de un gasto de 20.000 en Nequi, categoría Restaurantes, con los botones Confirmar y Descartar. En la web aparece en Pendientes con origen Telegram |
| Confirmar | Los botones desaparecen, «Listo, guardé 1 movimiento.», y el saldo de Nequi bajó 20.000 |
| Confirmar otra vez, desde un mensaje viejo que conserve los botones | «Esos movimientos ya no están pendientes.» y el saldo no cambia |
| Foto del recibo con el pie «con la Nequi» | El registro de 38.500 con la fecha y la descripción del recibo |
| Descartar | Los botones desaparecen, «Descarté los movimientos. No se guardó nada.», y Pendientes queda sin ese gasto |
| «cuál es mi saldo» | Los totales del mes y una línea por cuenta |
| Un video o un sticker | «Solo entiendo texto, notas de voz, audios y fotos.» |

**El reenvío del mismo update.** Telegram solo reenvía un update que no recibió 2xx, así que el
reenvío se hace a mano: el mismo cuerpo dos veces contra el túnel, con un `update_id` que Telegram
no haya usado y el chat de `dev@`
(`SELECT telegram_chat_id FROM finance.users WHERE email = 'dev@financeapp.local'`):

```bash
B='{"update_id":990000001,"message":{"message_id":1,"date":1791590401,"chat":{"id":<chat>,"type":"private"},"text":"gasté 5 mil en tinto con la Nequi"}}'
for i in 1 2; do curl -s -o /dev/null -w "%{http_code}\n" -H "Content-Type: application/json" \
  -H "X-Telegram-Bot-Api-Secret-Token: $SECRETO" -d "$B" https://<tunel>/api/telegram/webhook; done
```

Las dos dan 200, pero llega un solo registro al chat y Pendientes gana un solo movimiento.

### Al terminar

`deleteWebhook` del bot de prueba, quitar el número de `finance.registration_allowlist` y descartar
en la web lo que haya quedado pendiente. Apagar la app con
`pwsh -NoProfile -File .claude/scripts/servidores.ps1 -Detener`. En el log de la app
(`build/servidores/back.log`), buscar el texto de la nota, el del
recibo, el token del bot y el número de celular: ninguno debe dar una línea.

## El bot en inglés con los stubs

`bruno/telegram/` corre en español y los tests de la suite usan los textos reales, pero ninguno
recorre el camino completo del idioma: la lectura de `u.language` en `TelegramChatR2dbcAdapter`, el
cambio de idioma desde el perfil y el aviso de desvinculación (FIN-201), ni la lectura de
`u.date_format` y `u.number_format` (FIN-236). **Correr esto al tocar `TextosDelBot`,
`AtenderUpdateUseCase`, `ChatDesvinculadoUseCase`, las consultas de `TelegramChatR2dbcAdapter` o los
formatos de `compartido` (FIN-201, FIN-236).** Sin bot ni modelo reales: ambos van con stub y las
respuestas se leen en el log.

1. Guardar `phone`, `language`, `date_format`, `number_format`, `plan`, `plan_ends_at` y
   `telegram_chat_id` de `dev@financeapp.local`. Ponerle `phone` `+573009990077` (agregado a
   `finance.registration_allowlist`), `plan` `COURTESY` y `language` `en`.
2. Levantar la app con los stubs, en el 8081, con `TELEGRAM_WEBHOOK_SECRET` definido en la terminal:

   ```powershell
   pwsh -NoProfile -File .claude/scripts/servidores.ps1 -Levantar TELEGRAM_PROVEEDOR=stub ASISTENTE_PROVEEDOR=stub
   ```

3. Mandar al webhook (`http://localhost:8081/api/telegram/webhook`, con la cabecera
   `X-Telegram-Bot-Api-Secret-Token`) updates con `update_id` altos (990100001…) y buscar cada
   esperado en `build/servidores/back.log` (`Bot stub: al chat …`):

| Paso | Esperado |
|---|---|
| Contacto propio (`+573009990077`) desde el chat 990077, con `from.language_code` `es` | «Hi, <nombre>. This chat is now linked…»: el idioma es el del usuario del teléfono, no el de Telegram |
| Un texto de registro en el formato del stub (`<función> <json>`, como en `bruno/telegram/webhook-registra-texto.yml`), por ejemplo `crear_movimiento {"tipo":"EXPENSE","monto":5000,"cuenta":"Nequi","cuenta_dicha":"Nequi","categoria":"Restaurantes","descripcion":"Tinto verificacion fin-201"}` | «I registered…» y el teclado con «Confirm» y «Discard». Un texto libre no registra nada con el stub |
| `/desvincular` | La pregunta en inglés con «Unlink» y «Cancel» |
| `language` `es` por SQL y `/start` | El saludo en español: el cambio vale desde el mensaje siguiente |
| `language` `en` y el botón `desvincular:confirmar` | El aviso de desvinculación en inglés |
| Un texto desde el chat 990078, sin vincular, con `from.language_code` `en-US` | El texto de chat sin vincular en inglés y el botón «Share my number» |
| Con `language` `en`, `date_format` `dmy-text` y `number_format` `comma-dot` (FIN-236), el texto `consultar_saldo {"desde":"2026-11-02","hasta":"2026-11-03"}` | «From 02/Nov/2026 to 03/Nov/2026:» y los montos con coma de miles y punto decimal (`45,000.5 COP`) |
| `date_format` `iso` por SQL y el mismo saldo | «From 2026-11-02 to 2026-11-03:»: el cambio vale desde el mensaje siguiente, sin reiniciar la app |
| `language` `es`, `date_format` `dmy-text` y el mismo saldo | «Del 02/nov/2026 al 03/nov/2026:», con el mes en español y sin punto |
| `number_format` `dot-comma` y el registro del texto de arriba | El monto como `5.000 COP` en «Amount:» o «Monto:», según el idioma |

Al terminar, restaurar los valores guardados de `dev@`, quitar el número de
`finance.registration_allowlist`, descartar en la web lo que haya quedado pendiente (o, sin la web,
con `POST /api/transactions/groups/<grupo>/reject` y el token de `dev@`) y apagar la app con
`pwsh -NoProfile -File .claude/scripts/servidores.ps1 -Detener`.

## Parches simultáneos del perfil

La suite no tiene base y `bruno/` corre en secuencia: ninguna produce dos parches que se solapen, sea
con `PATCH /api/users/me` (el perfil) o con `PATCH /api/users/me/preferences` (el idioma, los formatos
y la moneda), que comparten la sentencia. JUnit prueba que cada parche lleve solo sus campos y Bruno, que
la sentencia guarda bien cada uno; el solape real se prueba aquí, reteniendo la fila del usuario con un
bloqueo (FIN-240, FIN-255). **Correr al tocar `ACTUALIZAR_PERFIL` de `UserR2dbcAdapter`,
`UserUseCase.update` o `PreferenceUseCase.update`.** Usa
`dev@financeapp.local` (`claveDePrueba123`).

1. Guardar los valores de `dev@`: `phone`, `language`, `date_format`, `number_format`, `timezone`,
   `last_name`, `first_name` y `telegram_chat_id`. Para el caso del aviso, ponerle `phone`
   `+573009990077` (agregado a `finance.registration_allowlist`) y `telegram_chat_id` `990077`.
2. Levantar la app en el 8081 con el bot en stub:

   ```powershell
   pwsh -NoProfile -File .claude/scripts/servidores.ps1 -Levantar TELEGRAM_PROVEEDOR=stub
   ```

3. Por cada caso, una sesión de `psql` (`-w`, con `PGPASSWORD` puesta en la misma orden con la clave del
   perfil local, sin imprimirla) lanzada en segundo plano:

   ```sql
   BEGIN;
   SELECT 1 FROM finance.users WHERE email = 'dev@financeapp.local' FOR UPDATE;
   SELECT pg_sleep(4);
   SELECT count(*) FROM pg_stat_activity
    WHERE wait_event_type = 'Lock' AND query LIKE 'UPDATE finance.users%';
   COMMIT;
   ```

   Durante la espera, los dos parches en paralelo con el token de `dev@` (`POST /api/auth/login` con la
   credencial Basic de `bruno/.env`). **La cuenta tiene que dar 2**: si da menos, los `UPDATE` no se
   solaparon y el caso no vale. Después, `GET /api/users/me` con el mismo token.
4. Cada caso parte de los valores del paso 1 y deja a `dev@` como estaba antes del siguiente. Tras el
   caso de idioma, `dev@` queda en `en` con las categorías de respaldo en inglés: se vuelve con
   `PATCH {"language":"es"}` a `/api/users/me/preferences` y el token de `dev@`, no por SQL, que no las renombra.

Cada parche va por la ruta que dice la tabla: los de `dateFormat`, `numberFormat` y `language`, por
`/api/users/me/preferences`; los demás, por `/api/users/me`.

| Caso (parches en paralelo) | Esperado |
|---|---|
| Por preferencias, `{"dateFormat":"iso"}` y `{"numberFormat":"comma-dot"}`, partiendo de `dmy` y `dot-comma` | Los dos 200; el `GET` trae `iso` y `comma-dot` |
| Por el perfil, `{"lastName":"","phone":""}` y `{"timezone":"Europe/Madrid"}` | Los dos 200; el `GET` trae `lastName` y `phone` en `null` y `Europe/Madrid` |
| Con `telegramLinked` `true`, los dos por el perfil: `{"phone":"+573109876599"}` (agregado a `finance.registration_allowlist`) y `{"firstName":"Otro"}` | Los dos 200; el `GET` trae los dos valores y `telegramLinked` `false`; `build/servidores/back.log` tiene un solo `Bot stub: al chat 990077` con el aviso de desvinculación |
| Con idioma `es`: `{"language":"en"}` por preferencias y `{"firstName":"Otro"}` por el perfil | Los dos 200; el `GET` trae `en` y `Otro`, y `GET /api/categories` trae `Other expenses` |
| Por el perfil, `{"phone":"+573109876599"}` (agregado a `finance.registration_allowlist`) y `{"phone":"<el que dev@ tenía antes>"}` | Los dos 200; el `GET` trae `+573109876599`: repetir el valor leído no lo revierte |
| `{"dateFormat":"iso"}` por preferencias y `{"firstName":"Otro","email":"<el correo de otro usuario>","currentPassword":"claveDePrueba123"}` por el perfil | El primero 200, el segundo 409 `DUPLICATE_RESOURCE` en `email`; el `GET` trae `iso` y el `firstName` y el `email` de antes |

El celular de otro usuario ya no sirve para la última fila: desde FIN-206 no hay 409 en `phone` y el
parche con un `phone` repetido responde 200. Un correo repetido se rechaza antes del `UPDATE`, igual
que una moneda inactiva, así que en esa fila la cuenta de bloqueos da 1 y no 2: comprueba que el
parche rechazado no pisa al aceptado, no el solapamiento.

El caso de dos `dateFormat` distintos sobre el mismo campo no se corre: la spec no dice cuál gana.

Al terminar, restaurar los valores guardados de `dev@` (el idioma, con el `PATCH` del paso 4), quitar de
`finance.registration_allowlist` los números agregados, borrar de `finance.refresh_tokens` las filas que
dejaron los logins de `dev@` y apagar la app con `pwsh -NoProfile -File .claude/scripts/servidores.ps1 -Detener`.

## El PDF del resumen con los formatos del usuario

`bruno/reports/resumen-pdf-*` comprueba el 200 y la consulta, pero no puede leer el contenido del PDF, y
la suite prueba cada tramo por separado: ninguna recorre el camino del perfil al PDF. **Correr al tocar
`TextosDelResumen`, `DatosDelResumenAdapter`, `GraficaDelResumen`, `resumen-general.jrxml` o los formatos de
`compartido` (FIN-237).** Usa `dev@financeapp.local` (`claveDePrueba123`) y la app en el 8081.

1. Guardar `language`, `date_format` y `number_format` de `dev@`.
2. Levantar la app y entrar con `dev@`; el token vale para todas las filas:

   ```powershell
   pwsh -NoProfile -File .claude/scripts/servidores.ps1 -Levantar
   ```

   `POST /api/auth/login` con la credencial Basic de `bruno/.env`. El idioma del PDF es el del token, así que
   cada cambio de `language` pide un token nuevo.
3. Por cada fila, `PATCH /api/users/me/preferences` con los valores de la fila, `GET /api/reports/summary/pdf?from=2026-10-01&to=2026-10-31`
   guardado en un archivo de `build/` y leído con `Read`, que muestra también la gráfica.

| Fila | Esperado |
|---|---|
| `language` `en`, `dateFormat` `dmy-text`, `numberFormat` `dot-comma` | Textos en inglés (`General summary`), fechas con `/Oct/` en el rango y en el detalle, cada fecha en una sola línea y sin pegarse al tipo, montos como `1.234,5` y el eje Y con punto de miles |
| `PATCH {"dateFormat":"iso"}` y otro PDF con el mismo token | Rango `2026-10-01 – 2026-10-31` y fechas `2026-10-15`: el cambio se ve sin renovar el token |
| `language` `es`, `dateFormat` `mdy`, `numberFormat` `comma-dot` | Textos en español, fechas `10/15/2026`, montos como `1,234.5`, eje Y con coma de miles y rótulos de día `MM/dd` |
| Con `dmy`, un rango de más de un año (`from=2026-01-15&to=2027-03-10`) | Rótulos de mes en el idioma del token, con el año |

Al terminar, restaurar `language` (con `PATCH`, que renombra las categorías de respaldo), `date_format` y
`number_format` de `dev@`, borrar de `finance.refresh_tokens` las filas que dejaron los logins y apagar la app con
`pwsh -NoProfile -File .claude/scripts/servidores.ps1 -Detener`.
