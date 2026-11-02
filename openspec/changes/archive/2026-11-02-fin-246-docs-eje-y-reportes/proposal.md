# Proposal

Origen: FIN-246, del epic FIN-232 (Preferencias del usuario: tema, idioma y formatos). Surgió en la
revisión de FIN-239, al sincronizar la copia del contrato en el front.

## Why

`docs/api/reportes.md` da dos reglas para los montos del eje Y del PDF de resumen: la línea 435 dice
que salen en el formato del idioma del usuario y las líneas 448 a 452, que dejó FIN-237, que salen en
su `numberFormat`. Quien lee el contrato no puede saber cuál vale.

El código da la razón a la segunda: `TextosDelResumen.grafica` pasa a `Grafica` el `NumberFormat` del
perfil y `GraficaDelResumen.ejeY` arma con él el `DecimalFormat` del eje. La spec `reportes` ya lo dice
así, y aplica la decisión del epic del 02-11-2026: «Telegram, el `message` del asistente y el PDF usan
las mismas referencias».

## What Changes

- `docs/api/reportes.md`, línea 435: los montos del eje Y salen en el `numberFormat` del usuario.
- `docs/api/reportes.md`, línea 453: se envuelve el renglón largo que dejó FIN-237 en el mismo párrafo
  de la regla, sin cambiar lo que dice. El issue no lo nombra; es el mismo defecto que el de
  `telegram.md`.
- `docs/api/telegram.md`, línea 57: se envuelve el renglón largo, sin cambiar lo que dice.

Solo cambia documentación: ni código, ni specs, ni el comportamiento del API.

## Capabilities

### New Capabilities

Ninguna.

### Modified Capabilities

Ninguna: la spec `reportes` ya describe el eje Y con el formato de números del usuario. El change
lleva `skip_specs: true`.

## Fuera de alcance

- La copia de `docs/api/` en el front: la trae FIN-247, a la que este issue bloquea.
- Sugerencias, reporte de problemas y contacto, que el epic deja para una etapa futura.

## Impact

- `docs/api/reportes.md` y `docs/api/telegram.md`. Sin cambios en el índice `contrato-api.md`, porque
  ningún endpoint cambia.
