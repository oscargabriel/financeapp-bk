# Modelo y costos

## Elegir el modelo

- **El más barato que pasa la verificación manual** (`evals.md`) con los casos reales de la app.
  Elegir una función y extraer sus argumentos, o llenar un esquema desde una foto, rara vez necesita
  el modelo más grande del proveedor; la familia «ligera» o «rápida» suele alcanzar. Los nombres
  concretos (un *flash-lite* de Gemini, un *mini* de OpenAI, un Haiku de Anthropic) cambian cada
  pocos meses: se consultan en la documentación del proveedor al decidir, no se copian de un
  ejemplo.
- Requisitos que filtran antes del costo: entrada de imagen o audio, function calling, salida
  estructurada, latencia aceptable para el caso.
- **La decisión se escribe** donde el proyecto documenta su despliegue: modelo, fecha, por qué y
  qué se descartó por costo. Al cambiarlo, se repite la verificación manual.

## Siempre por configuración

- Variable de entorno sin default (`LLM_MODELO`, `GEMINI_MODEL`...). El despliegue lo elige a
  sabiendas; cambiarlo no requiere compilar ni desplegar código nuevo.
- Se valida al arrancar con un patrón de caracteres admitidos (`^[A-Za-z0-9._-]+$`): suele ir dentro
  de la ruta de la URL, y un `/` o un `?` cambiarían el destino.
- Local y producción pueden usar modelos distintos (por cuota o costo), pero la diferencia se
  escribe: una verificación manual vale para el modelo con que se hizo.

## Topes de entrada

Cada token de entrada se paga y alarga la respuesta. Se fijan en el borde, antes de llamar:

| Qué | Cómo |
|---|---|
| Texto | Longitud máxima validada en el request (p. ej. 1000 caracteres para un mensaje de chat) |
| Archivos | Número máximo por mensaje, tipos admitidos (lista cerrada) y bytes por archivo y en total |
| Imágenes | Reducidas antes de enviar (lado mayor de 1024-1600 px, JPEG): una foto de celular sin reducir multiplica el costo sin mejorar la lectura |
| Audio | Duración máxima de grabación y bitrate bajo (voz) |
| Contexto | Solo lo que el modelo necesita (`SKILL.md`, regla 8) |

Los límites viven en un solo lugar. Si el backend los define, el front los consulta en un endpoint
en vez de duplicarlos.

## Una llamada por mensaje

- La app ejecuta lo que el modelo decidió y redacta la respuesta con plantillas. **Descartado:
  devolverle el resultado al modelo** (`functionResponse`, `tool_result`) para que escriba la
  respuesta: duplica costo y latencia, manda al tercero los datos consultados (saldos, listados) y
  deja una respuesta que no se puede comprobar en un test.
- Sin historial: cada mensaje es una llamada independiente con el estado actual (el formulario, lo
  pendiente). Corregir conversando («la fecha era ayer») no vuelve a pagar las imágenes anteriores.
- Varias acciones en un mensaje → varias llamadas de función **en la misma respuesta**, no varias
  peticiones.

## Timeout

Se fija por configuración y se **mide**: correr los casos de la verificación manual, anotar los
tiempos y poner el timeout por encima del peor caso razonable. Un mensaje con varios archivos tarda
bastante más que uno de texto; si se admiten, el timeout se mide con ellos. Cambiarlo no debería
requerir desplegar código.

## SDK o REST

| Criterio | REST con el cliente HTTP del stack | SDK del proveedor |
|---|---|---|
| Modelo de concurrencia | El del stack (reactivo, `fetch`) | A veces bloqueante: en una app reactiva obliga a aislarlo en otro scheduler |
| Versión | Ninguna dependencia nueva | Fuera del BOM o del lockfile habitual; hay que vigilar sus CVE |
| Reintentos y timeout | Los que se escriban | Traen defaults propios (reintentos incluidos): fijarlos a mano |
| Esfuerzo | Mapear JSON a mano | Tipos listos |
| Cambio de API del proveedor | Queda en el adaptador | Queda en el adaptador, más la actualización del SDK |

Con pocas funciones y una sola llamada por mensaje, REST suele alcanzar y deja todo lo que viaja a
la vista en un test. Si se usa SDK: timeout explícito, reintentos explícitos y los logs del SDK
apagados o revisados (algunos loguean la petición en `DEBUG`).

## Cuotas y capas gratuitas

- La capa gratuita de un proveedor suele tener cuota por minuto y por día, y sus términos pueden
  permitirle usar lo enviado para entrenar: con esa clave, **solo datos ficticios**. Datos reales
  exigen un plan de pago con los términos revisados por quien corresponde.
- Un `429` en un ensayo se anota y se espera; no se reintenta en bucle.
