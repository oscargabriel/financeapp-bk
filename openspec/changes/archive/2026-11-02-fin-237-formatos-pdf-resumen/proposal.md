# Proposal

Origen: FIN-237, del epic FIN-232 (Preferencias del usuario: tema, idioma y formatos).

## Why

El usuario ya elige `dateFormat` y `numberFormat` en `/api/users/me` (FIN-233), y el bot y el `message`
del asistente los usan (FIN-236). El PDF de resumen sigue decidiendo todo con el idioma: un usuario en
inglés que eligió `dmy` y `dot-comma` ve un PDF en otro formato que el resto de la app.

## What Changes

- Las fechas del detalle y del rango salen en el `date_format` del usuario. El rango deja de usar la
  fecha larga localizada.
- Los montos, los porcentajes, la cantidad de movimientos y el eje Y de la gráfica usan su
  `number_format`.
- Los rótulos cortos de día de la gráfica son `MM/dd` con `mdy` y `dd/MM` con los demás; los de mes
  siguen al idioma.
- Los textos y el nombre del archivo siguen al idioma, como hoy.
- Los formatos se leen del perfil en cada petición: un cambio se ve en el siguiente PDF sin renovar el
  token.
- La columna de fecha del detalle se ensancha para que `dmy-text` no parta la fecha.
- `GET /api/reports/summary/pdf` no cambia: mismos parámetros, errores y cabeceras.

Decisiones del epic que aplica:

- El formato solo se aplica al mostrar; el API sigue igual (02-11-2026).
- Telegram, el `message` del asistente y el PDF usan las mismas referencias (02-11-2026).
- Reemplaza las de FIN-187 del 26-10-2026 («El formato de números sigue al idioma») y del 29-10-2026
  («Las fechas salen en `dd/mm/aaaa` en los dos idiomas») (02-11-2026).

## Capabilities

### New Capabilities

Ninguna.

### Modified Capabilities

- `reportes`: el PDF de resumen general usa los formatos del usuario en fechas, montos y rótulos; el
  idioma queda para los textos, el nombre del archivo y los rótulos de mes.

## Fuera de alcance

- Otros formatos en el PDF, como un número de decimales propio: los montos siguen con hasta 2 y los
  porcentajes con 1.
- La copia del contrato en el front: es FIN-239.
- Sugerencias, reporte de problemas y contacto: fuera de alcance del epic.
- El request de Bruno: el endpoint no cambia y Bruno no lee el contenido de un PDF.

## Impact

- `compartido`: `NumberFormat` gana un método para los patrones del PDF.
- `reportes`: `DatosDelResumen`, `VistaDelResumen.Grafica`, `TextosDelResumen`, `ReportePdfUseCase`,
  `GraficaDelResumen` y la plantilla `resumen-general.jrxml`.
- `puente`: `DatosDelResumenAdapter` lee los formatos del perfil que ya pedía.
- Documentación: `docs/api/reportes.md`, `docs/arquitectura.md` y `docs/verificaciones-manuales.md`.
- Sin cambios de base de datos ni de contrato JSON.
- Un usuario en inglés cuyo `date_format` es `dmy` pasa de ver `10/31/2026` a `31/10/2026`: es lo que
  decidió el epic.
