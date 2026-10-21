# Proposal

Origen: FIN-145, del epic FIN-11 (Asistente y Telegram). Salió de una prueba del bot el 18-10-2026:
«Gaste 20mil en la sex Shop con visa gold» respondió «Falta la categoria. Tus categorias de gasto:
…», y el usuario esperaba que cayera en «Otros gastos».

## Why

Hoy un gasto o un ingreso al que el modelo no le encuentra categoría termina en
`NEEDS_CLARIFICATION`: el usuario tiene que escribir otra vez solo para elegir entre la lista, y en
Telegram eso es un mensaje más por cada movimiento raro. FA-101 (08-10-2026) descartó la categoría
por defecto porque no había una garantizada; FIN-144 la dejó garantizada: todo usuario tiene viva
una «Otros gastos» y una «Otros ingresos» marcadas con `is_fallback`, que no se borran ni cambian
de tipo.

Decisiones del epic que aplica:

- Un gasto o un ingreso al que el asistente no le encuentra categoría queda pendiente en «Otros
  gastos» u «Otros ingresos», sin pedir aclaración. Reemplaza la de FA-101 (18-10-2026).
- Si caben varias categorías, el modelo elige la más probable; la omite solo cuando no encaja
  ninguna (18-10-2026).
- «Otros gastos» y «Otros ingresos» son categorías de respaldo, para que todo usuario las tenga
  (18-10-2026), entregada en FIN-144.
- Cada producto de un recibo lleva su categoría; si no encaja ninguna, la del recibo (17-10-2026).

## What Changes

- Un gasto sin `categoria` se registra pendiente en la categoría de respaldo de gasto del usuario
  (la viva con `is_fallback` y tipo `EXPENSE`); un ingreso, en la de ingreso. Ya no responde «Falta
  la categoria». Aplica igual al chat web y al bot: los dos pasan por el mismo caso de uso.
- Un producto de recibo sin `categoria` toma su `categoria_recibo`; sin ninguna de las dos, la de
  respaldo. El «Otros» de la diferencia con el total, cuando ni el recibo ni su primera llamada
  traen categoría, también va a la de respaldo.
- Una categoría que el modelo nombra y el usuario no tiene, o que coincide con varias, sigue en
  `NEEDS_CLARIFICATION` con la lista, como hoy.
- La instrucción y la descripción de `categoria` en `crear_movimiento` piden elegir la más probable
  cuando caben varias, y omitirla solo cuando no encaja ninguna.
- `bruno/assistant/gasto-sin-categoria.yml` pasa a comprobar el registro en las de respaldo, y el
  grupo se descarta al final de la carpeta.
- `docs/api/asistente.md` describe la regla; `docs/verificaciones-manuales.md` registra la corrida
  contra Gemini real con el mensaje del issue.

## Capabilities

### New Capabilities

Ninguna.

### Modified Capabilities

- `asistente`: *Categoría que el usuario no nombra* cambia de pedir aclaración a usar la de
  respaldo, con la regla nueva de la instrucción; *Lo que falta para el total del recibo* gana el
  caso del «Otros» sin ninguna categoría.

## Impact

- `ia/`: `UserCategory` lleva la marca de respaldo, `AsistenteNombresR2dbcAdapter` la lee de
  `finance.categories.is_fallback`, y `AssistantUseCase` resuelve la categoría ausente.
- `src/main/resources/asistente/instrucciones.txt` y `funciones.json`.
- Sin cambios de esquema, de endpoint ni de contrato JSON: el front no tiene que hacer nada.
  `bruno-personal/` no cambia porque ninguna ruta ni cuerpo cambia.

## Fuera de alcance

- Que el front marque las de respaldo en Mis Categorías: es FIN-146.
- Preguntar la categoría después de registrar, o sugerir otra al confirmar: no lo pide el issue ni
  el epic.
- Las consultas (`consultar_movimientos`): sin categoría siguen sin filtrar por categoría, como hoy.
