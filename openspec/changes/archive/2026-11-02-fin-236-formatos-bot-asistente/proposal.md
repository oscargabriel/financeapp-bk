# Proposal

Origen: FIN-236, del epic FIN-232 (Preferencias del usuario: tema, idioma y formatos).

## Why

FIN-233 ya guarda `date_format` y `number_format` en `users`, pero el bot de Telegram y el `message`
del asistente los ignoran: el bot fija `dd/MM/yyyy` y saca los separadores del idioma, y el asistente
hace lo mismo con los montos y escribe `from` y `to` en ISO. Un usuario que eligió otro formato lo ve
en la app y no en estos dos canales.

Decisiones de FIN-232 que aplica:

- 02-11-2026: «La BD guarda solo la referencia del formato (`dmy`, `dot-comma`) en `users`». Este
  change las lee; no agrega columnas.
- 02-11-2026: «Telegram, el `message` del asistente y el PDF usan las mismas referencias. Un chat sin
  vincular usa `dmy` y el separador según su idioma».
- 02-11-2026: «Reemplaza las de FIN-187 del 26-10-2026, 28-10-2026 y 29-10-2026»: el formato de
  números deja de seguir al idioma y las fechas dejan de ser `dd/mm/aaaa` para todos.
- 02-11-2026: «Después son independientes: cambiar el idioma no cambia el formato». Un usuario con
  idioma `en` y `dot-comma` recibe el texto en inglés y `20.000,5 COP`.
- 02-11-2026: «El API sigue enviando y recibiendo las fechas y los montos igual que hoy». `group`,
  `report` y `balance` no cambian; solo el texto de `message` y el del bot.

El epic trae `## Decisiones`, `## Fuera de alcance` y `## Flujo` y no lleva `por-refinar`.

## What Changes

- Las fechas y los rangos del bot salen en el `date_format` del usuario vinculado, leído en cada
  update, y sus montos en su `number_format`.
- Un chat sin vincular usa `dmy` y el separador de su idioma de Telegram. Hoy ningún texto de un chat
  sin vincular lleva fecha ni monto, así que esta regla es el valor por defecto de los textos del bot
  y se prueba sobre ellos: no cambia nada que ese chat reciba hoy.
- El `message` del asistente usa los dos formatos, en el chat web y en Telegram: sus montos, sus
  `from` y `to` y las fechas de la aclaración de rango invertido.
- Con `dmy-text`, el mes sale en el idioma del usuario y sin punto: `02/nov/2026` en `es`,
  `02/Nov/2026` en `en`, como ya lo escribe el front.
- `from` y `to` del `message` dejan de salir en ISO. **Cambio visible**: un usuario con `dmy` ve
  `Del 01/10/2026 al 31/10/2026` donde hoy ve `Del 2026-10-01 al 2026-10-31`. Es el ítem de riesgo del
  issue, porque el front muestra ese texto; la forma de la respuesta no cambia, y el `message` ya
  estaba documentado como texto que no se compara.
- Un usuario `en` con `dot-comma` deja de recibir los montos en `en-US`. Las altas en inglés arrancan
  en `comma-dot` desde FIN-233, así que solo lo nota quien lo eligió, o quien cambió el idioma a `en`
  después de registrarse.

No cambia ningún endpoint, ni sus validaciones, ni sus errores, ni su autenticación.

## Capabilities

### New Capabilities

Ninguna.

### Modified Capabilities

- `telegram`: las fechas y los montos del bot siguen los formatos del usuario vinculado; un chat sin
  vincular usa los de su idioma de Telegram.
- `asistente`: los montos y las fechas de `message` siguen los formatos del usuario.

## Fuera de alcance

- El PDF de resumen: es FIN-237, que reutiliza lo que este change deja en `compartido`.
- Los textos de error que arma el core (`error.saldo.insuficiente`, `error.compra.monto-minimo`,
  `error.reporte.fecha-inicial-posterior`) y cualquier `description` de un 4xx: siguen como están. El
  `Saldo insuficiente` no llega al `message` del asistente, que solo registra pendientes, ni al bot,
  que al confirmar responde con su texto fijo de no guardado.
- `asistente.dia.invalido`: repite el texto que no se pudo leer como fecha y pide `AAAA-MM-DD`, porque
  no hay una fecha que formatear. La fecha que el asistente le pasa al modelo tampoco cambia.
- La copia del contrato en el front: es FIN-239.
- Lo que el epic deja fuera: sugerencias, reporte de problemas y contacto.

## Impact

- **Código**: `telegram` (`TextosDelBot`, `AtenderUpdateUseCase`, `UsuarioDelBot`,
  `TelegramChatR2dbcAdapter`), `ia` (`AssistantUseCase`, el puerto y el adapter del idioma, que pasan a
  leer las tres preferencias) y `compartido`, adonde se mueven `DateFormat` y `NumberFormat` desde
  `core` con las imports de quienes los usan.
- **API**: la forma no cambia, solo el texto de `message`. `docs/api/telegram.md`,
  `docs/api/asistente.md` y `docs/api/generalidades.md`.
- **Base de datos**: sin cambios; solo se leen dos columnas más de `finance.users`.
- **Verificación**: `bruno/assistant/` gana requests; el texto del bot solo se ve en el log del stub, así
  que `docs/verificaciones-manuales.md` amplía *El bot en inglés con los stubs*.
