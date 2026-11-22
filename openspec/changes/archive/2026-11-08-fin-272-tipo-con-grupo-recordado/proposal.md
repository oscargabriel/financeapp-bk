# Proposal

Origen: FIN-272, del epic FIN-11 (Asistente y Telegram). Salió de la verificación manual de FIN-270 contra
Gemini: con un grupo recordado, «almuerzo 20 mil y taxi 15 mil, los dos en efectivo» y su variante de
tres gastos respondieron «Movimiento 1: Falta el tipo de movimiento…» en unas 5 de ~20 corridas, y el
«confirma…» siguiente se tomó como respuesta a esa aclaración y creó un grupo nuevo.

## Why

Con un grupo recordado, registrar gastos que dicen monto y cuenta falla en una de cada cuatro veces
(9 de 35 con tres gastos, `gemini-3.5-flash-lite`) y deja una aclaración que se come el mensaje
siguiente. Sin grupo, en FIN-269 y antes de FIN-269 falla 0 de 20: lo trajo FIN-270. La medición y la
causa están en `design.md`.

La medición encontró dos fallas, y el usuario eligió resolver las dos aquí (07-11-2026):

- **«Falta el tipo»**: el modelo omite `tipo`, que es obligatorio en `crear_movimiento`. La provocan las
  declaraciones de `confirmar_movimientos` y `descartar_movimientos`, y pasa porque con
  `functionCallingConfig.mode: AUTO` Gemini no hace cumplir el esquema de la función.
- **La categoría mal escrita** («No encontré la categoría «Restraurantes»»), que el issue no nombra y
  deja la misma cascada. La provoca la viñeta de `grupo-recordado.txt` que FIN-270 agregó para «una
  corrección y una confirmación en el mismo mensaje».

Aplica las decisiones del epic del 06-11-2026: el grupo recordado después de registrar, y confirmar o
descartar una parte del grupo por número. No cambia ninguna.

## What Changes

- La petición a Gemini pide `functionCallingConfig.mode: VALIDATED`: si el modelo llama una función, la
  llamada cumple su declaración (los campos de `required`, los `enum`, los tipos). Sigue pudiendo no
  llamar ninguna, como hoy con `AUTO`.
- `asistente/grupo-recordado.txt` pierde la viñeta de «una corrección y una confirmación o un descarte en
  el mismo mensaje» (la del ejemplo «el 2 en Mercado y guarda todos»). Sin ella, «el 2 en Mercado y
  descarta el 1» siguió saliendo bien (6 de 6): el back ya junta las llamadas de un mismo mensaje.
- `docs/verificaciones-manuales.md` anota la medición y el escenario nuevo de registrar con un grupo
  recordado, repetido 20 veces.

## Capabilities

### New Capabilities

Ninguna.

### Modified Capabilities

- `asistente`: dos requisitos nuevos. Las llamadas del modelo cumplen su declaración, y registrar con un
  grupo recordado se entiende igual que sin grupo (sin pedir el tipo ni alterar la categoría).

## Fuera de alcance

- Tolerar en el back una categoría mal escrita (por distancia de edición): cambia cómo se resuelven los
  nombres que dice el usuario y no hace falta con la viñeta quitada.
- Restringir `categoria` o `cuenta` a un `enum` con los nombres del usuario: la regla 3 pide copiar tal
  cual un nombre que no está en la lista, para que el sistema pida aclarar.
- Reescribir otras secciones de la instrucción o cambiar de modelo.

## Impact

- `GeminiAssistantAdapter.cuerpo()` y su test. El stub no cambia.
- `src/main/resources/asistente/grupo-recordado.txt`.
- Contrato del API: sin cambios. Base de datos: sin cambios. `bruno/`: sin cambios (corre con el stub).
- Verificación manual contra Gemini: el modo afecta toda llamada, así que se corren de nuevo las secciones
  que dependen del adapter (recibos, aclaración, corregir y confirmar el grupo) más la medición nueva.
