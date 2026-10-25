# Verificación contra el modelo real y respuestas fijas

Tres niveles, cada uno con su pregunta:

| Nivel | Responde | Red | Cuándo corre |
|---|---|---|---|
| Tests del adaptador o del proxy | ¿La petición sale como debe y cada respuesta posible se traduce bien? | No (servidor o `fetch` falso) | Siempre, en la suite |
| Tests de la lógica con respuestas fijas | ¿La app valida, resuelve, ejecuta y redacta bien? | No | Siempre, en la suite |
| Verificación manual | ¿El modelo real sigue la instrucción con los casos de la app? | Sí | Al tocar el prompt, las funciones o el esquema, el adaptador, el modelo o los tipos de archivo |

Los dos primeros prueban el código; el tercero prueba el **prompt contra un modelo concreto**, y por
eso no puede ser automático en la suite: cuesta, depende de la red y de la cuota, y su resultado
cambia con la versión del modelo.

## La verificación manual, escrita

Un documento del proyecto (`docs/verificaciones-manuales.md` o el design del cambio) con:

1. **Cuándo correrla**: la lista de archivos y variables que la disparan.
2. **Material**: los mensajes, fotos y audios de prueba, todos ficticios, versionados o generados
   por un script en una carpeta ignorada por git. Documentos de muestra hechos para la prueba, con
   una marca visible de «MUESTRA».
3. **Cómo correrla**: con la app real (no con `curl` aparte: eso no prueba la reducción de la
   imagen, la validación ni el mensaje), el modelo configurado y la clave del entorno local.
4. **El resultado** de la última corrida: fecha, modelo exacto (el que reporta la respuesta, si lo
   trae), y por caso qué se esperaba, qué devolvió, qué se llenó o ejecutó, qué no, y el tiempo.

```
| Caso | Esperado | Obtenido | Sin llenar | ms |
|---|---|---|---|---|
| Foto del documento | 6 campos de Contacto | 6 campos | Teléfono (no está en el documento) | 2100 |
| Texto con dos pedidos | 2 llamadas a crear_pedido | 2 llamadas | — | 1300 |
```

## Si un caso falla

1. Mirar qué devolvió el modelo y decidir si el que falla es el prompt, el esquema o la expectativa.
   Un valor válido con otra forma («ANA» en mayúsculas, tal como está impreso) no es una falla.
2. Ajustar el prompt o el esquema **con el test de la petición primero** (`prompts.md`).
3. Repetir el caso. **Con dos ajustes sin éxito, parar** y contarle al usuario qué caso falla y qué
   devolvió el modelo: seguir ajustando a ciegas es sobreajustar a una corrida.
4. Tras el último ajuste, repetir **todos** los casos seguidos: un ajuste para un caso puede romper
   otro, y las respuestas fijas deben salir de una misma corrida.

Fallas típicas que se corrigen en el prompt:

- El modelo llena campos sin evidencia con valores «normales» (la regla de omitir, en `prompts.md`).
- Clasifica en el lugar equivocado algo ambiguo (un síntoma como lesión, un gasto como transferencia):
  una regla con el ejemplo concreto.
- Deduce un dato que no debía (una cuenta a partir de una imagen): una regla que diga de dónde sale.

## Actualizar las respuestas fijas

Las respuestas fijas de los tests se reemplazan con **lo que el modelo devolvió de verdad** en la
corrida, para que los tests reflejen la forma real (campos que omite, mayúsculas, números como
número o como texto, partes extra).

- Se copia tal como vino. Solo se ajusta lo que depende del reloj (una fecha relativa resuelta al
  día del ensayo se lleva a la fecha fija del reloj de los tests), y se dice en el commit.
- Si la respuesta real rompe aserciones de otros tests (una descripción distinta), se ajustan
  **esas aserciones**. **La lógica no se cambia para que calce con una respuesta**: si la validación
  descarta algo que el modelo real devuelve, o el modelo está mal (prompt) o la regla está mal
  (decisión del usuario), nunca un parche en el código.
- Los datos siguen siendo los ficticios del material.

## Riesgos que se anotan

- Cuota de la capa gratuita: un caso por llamada, sin repetir de más; un `429` se anota y se espera.
- Material dependiente de la hora («hoy a las tres de la tarde» antes de esa hora es una fecha
  futura y la validación la descarta): se anota en el resultado.
- El modelo cambia de versión sin cambiar de nombre: la fecha de la última verificación dice cuánto
  vale.
