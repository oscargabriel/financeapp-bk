# Design

## Contexto

El issue pedía medir antes de corregir: la tasa con grupo y sin él, en `dev` y antes de FIN-269. Se midió
el 07-11-2026 con `gemini-3.5-flash-lite`, `dev@financeapp.local` y `POST /api/assistant/messages`, con la
app en el 8081 levantada con `servidores.ps1`. Entre 75a9499 (antes de FIN-269), a825da8 (FIN-269) y
`dev`, sin grupo, el adapter arma el mismo cuerpo, y con grupo solo cambian los archivos de
`src/main/resources/asistente/`. Por eso cada versión se emuló poniendo sus archivos sobre `dev`. Un log
temporal de las `parts` crudas de Gemini, ya retirado, mostró qué llamadas llegaron.

Mensaje A: «almuerzo 20 mil y taxi 15 mil, los dos en efectivo». Mensaje B: «almuerzo 20 mil, taxi 15 mil
y mercado 50 mil, todos en efectivo». «Con grupo»: antes de cada envío había un grupo recordado, el del
registro anterior. Cada envío arrancó sin aclaración pendiente.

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

Con esa última configuración, «el 2 en Mercado y descarta el 1» dio 6 de 6 `UPDATE_TRANSACTIONS` («Corregí
el movimiento 2. Descarté el movimiento 1. Siguen pendientes: 2.», el 2 en Mercado).

## La causa

Son dos fallas, y las dos vienen de FIN-270. Ninguna existía en FIN-269 ni antes.

1. **«Falta el tipo».** En las respuestas que fallan, las tres llamadas a `crear_movimiento` llegan sin
   `tipo` y con el resto de sus campos (`cuenta`, `cuenta_dicha`, `categoria`, `monto`, `descripcion`).
   `tipo` está en `required`, pero con `functionCallingConfig.mode: AUTO` Gemini no hace cumplir el
   esquema, y `AssistantUseCase.tipo(…, true)` lo convierte en la aclaración. Lo desencadenan las dos
   declaraciones que agregó FIN-270 (`confirmar_movimientos` y `descartar_movimientos`, sin campos
   obligatorios): con solo esas declaraciones y los textos de FIN-269 falla 9 de 20.
2. **La categoría mal escrita.** El movimiento 1 llega con `categoria` «Restraurantes» o «Resturantes»,
   que no resuelve ninguna categoría. La provoca la viñeta de `grupo-recordado.txt` de «una corrección y
   una confirmación o un descarte en el mismo mensaje»: con `VALIDATED`, la sección de FIN-270 completa
   falla 4 de 20 y sin esa viñeta, 0 de 20. La regla 1 de FIN-270 sola no la provoca. No se encontró un
   porqué dentro del modelo; la evidencia es la medición.

El mensaje A no falló en 20 corridas: con dos gastos la tasa es más baja, y el probador de FIN-270 la vio
con los dos mensajes.

## Decisiones

### 1. `functionCallingConfig.mode: VALIDATED`

Con `VALIDATED`, Gemini decodifica restringido al esquema cuando llama una función, y puede seguir
respondiendo con texto, que el back lee como «sin función». Ataca la causa de la falla 1: el esquema ya
dice que `tipo` es obligatorio, y el modo es lo que no lo hacía cumplir.

Descartadas:

- **Deducir el tipo en el back** (de la categoría o de que sea un gasto): tapa solo `tipo`, no los demás
  campos obligatorios, y una categoría `BOTH` no decide el tipo.
- **`mode: ANY`**: obliga a llamar siempre una función, y un mensaje fuera de lo que sabe hacer dejaría de
  ser `UNSUPPORTED` (regla 1).
- **Reescribir la instrucción o las declaraciones nuevas**: no cambia que `AUTO` deje pasar llamadas
  incompletas. Con cualquier declaración futura, la falla podría volver.

Efecto medido: con `VALIDATED` el modelo manda `fecha` con el día de hoy aunque el usuario no la diga (la
regla 7 pide no enviarla). `AssistantUseCase.instante()` trata hoy igual que sin fecha, así que el
registro no cambia. Si un modelo nuevo no aceptara `VALIDATED`, Gemini respondería 400 y el back 502:
lo detecta la verificación manual que se corre al cambiar `GEMINI_MODEL`.

### 2. Quitar la viñeta de corrección y confirmación en el mismo mensaje

La viñeta solo enseñaba con un ejemplo («el 2 en Mercado y guarda todos») algo que el modelo ya hace: sin
ella, «el 2 en Mercado y descarta el 1» salió bien 6 de 6, y `FuncionesDelAsistente.decision` ya junta
las correcciones, los descartes y las confirmaciones de una misma respuesta (FIN-270). La spec gana la
regla de que la sección del grupo no trae ejemplos con nombres de categoría.

Descartadas:

- **Reescribir el ejemplo sin categoría**: no se midió, y quitarla sí. Sería otra variable más que medir
  en cada cambio del prompt.
- **Tolerar en el back los nombres con un error de tipeo**: cambia la resolución de nombres para todo lo
  que dice el usuario, y queda fuera de alcance (proposal).

Riesgo: «el 2 en Mercado y confirma todos» (escenario de FIN-270) solo se midió con un descarte. La
verificación manual de *Confirmar y descartar el grupo contra Gemini* lo vuelve a correr.

## Transiciones

El change no agrega ni cambia transiciones: no aplica la revisión de los cuatro casos borde.
