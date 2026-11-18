---
name: integracion-llm
description: >
  Use when integrating an LLM into an application or changing an existing integration: calling a
  model API (Gemini, OpenAI, Anthropic or similar) from a backend or a server-side proxy, function
  calling or structured JSON output, writing or versioning the system prompt, sending images or
  audio to the model, validating what the model returns, mapping provider errors, logging and
  privacy around model calls, choosing or switching the model, keeping its cost down, or testing
  all of that without network. Also when a frontend consumes a backend endpoint that wraps an LLM.
  Skip for generic HTTP clients with no model behind them, model training or fine-tuning, RAG and
  embeddings pipelines, and configuring Claude Code itself.
---

# Integración de un LLM — el modelo es un tercero que no controlas

Un modelo es un servicio externo que cobra por token, falla, cambia de versión y devuelve texto
que nadie escribió. Esta skill lo trata así: el modelo **propone** y la app **decide**. Los
ejemplos usan dominios neutros (pedido, contacto, formulario) y se adaptan a cualquier proyecto.

## Antes de escribir

1. **Lo que el proyecto ya decidió manda.** Buscar sus decisiones sobre el LLM en `AGENTS.md`,
   `docs/`, las specs y los design de cambios archivados. Si una decisión del proyecto difiere de
   una regla de abajo, se sigue la del proyecto y se dice en chat cuál es la diferencia; si toca la
   clave, los logs o lo que sale hacia el proveedor, se señala además como riesgo.
2. **Detectar el stack y leer su variante:**
   - `build.gradle` o `pom.xml` con Spring → `references/java/`.
   - `angular.json` → `references/angular/`. Si el front habla con el proveedor a través de un
     proxy propio, `proxy.md` y `servicio.md`; si solo consume un endpoint del backend que envuelve
     al modelo, `cliente-backend.md`.
   - Si la carpeta del stack no existe (la variante no está instalada) o el stack es otro, decirlo,
     aplicar las reglas y referencias comunes y no inventar convenciones del stack.
3. **Identificar el proveedor** y leer `references/proveedores.md` antes de tocar el formato de la
   petición o de la respuesta.

## Archivos de referencia

Léelos cuando la tarea lo pida, no de entrada:

| Archivo | Cuándo |
|---|---|
| `references/prompts.md` | Escribir o cambiar la instrucción de sistema, los marcadores o las funciones |
| `references/modelo-y-costos.md` | Elegir o cambiar el modelo, poner topes, decidir SDK o REST |
| `references/errores.md` | Traducir las fallas del proveedor, timeout y reintentos |
| `references/privacidad-y-logs.md` | Qué sale hacia el proveedor, qué se loguea, datos de prueba |
| `references/evals.md` | Verificar contra el modelo real y actualizar las respuestas fijas |
| `references/proveedores.md` | Qué es propio de cada proveedor y cómo se mapea a los otros |
| `references/java/*` | Puerto y adaptador, function calling, stub, tests, configuración |
| `references/angular/*` | Proxy, salida estructurada, servicio, adjuntos, tests, cliente del backend |

## La forma

```
entrada del usuario → app arma la petición (prompt + contexto mínimo + mensaje)
  → adaptador o proxy (clave, destino, timeout, traducción de errores)
  → proveedor
  → app valida y resuelve la salida contra los datos del usuario
  → app ejecuta lo válido y redacta el mensaje
```

Todo lo propio del proveedor queda dentro del adaptador o del proxy: cambiar de proveedor o de API
no toca el dominio.

## Reglas

### Clave y destino

1. **La clave nunca sale del servidor.** Ni al navegador, ni a una app móvil, ni a un repo. Va en
   un header (`x-goog-api-key`, `Authorization`, `x-api-key`), nunca en la query string: una URL
   termina en logs de acceso, trazas y el historial del navegador. **El destino y el modelo salen
   de la configuración, nunca de la petición**: un host, una ruta o un modelo tomados del input
   convierten el servidor en un relay hacia donde quiera el atacante, con tu clave (SSRF).
2. **Sin clave o sin modelo, la app no arranca.** Sin valores por defecto para ninguno de los dos:
   un default de modelo es una decisión de costo que nadie tomó, y una clave ausente que se
   descubre en la primera petición es un error en producción en vez de un despliegue fallido. Si
   hay un stub del modelo, que sea **imposible** en producción (no existe con el perfil de prod), no
   solo desaconsejado.

### Logs y errores

3. **Los logs no llevan la clave, el prompt, el texto del usuario, los archivos ni la respuesta.**
   Solo el status y el tipo de falla. El prompt lleva datos del usuario (nombres, contexto), la
   respuesta los repite, y un log se lee con muchos menos controles que la base. Tampoco la traza
   de la excepción del cliente HTTP: suele arrastrar la URL y el cuerpo.
4. **Los errores del proveedor se traducen a una taxonomía propia**: no disponible, cuota, rechazo,
   bloqueado, respuesta inválida. Al cliente llega el código propio y un mensaje fijo, nunca el
   detalle del proveedor: describe su infraestructura, puede repetir el prompt y cambia sin aviso.
   Ver `references/errores.md`.
5. **Timeout siempre; reintentos solo con una política explícita (por defecto, ninguno).** Sin
   timeout, una llamada colgada retiene un hilo o una conexión y al usuario esperando. Un reintento
   duplica costo y latencia, y si el SDK reintenta por su cuenta lo hace sin que nadie lo decidiera:
   se apaga o se fija a mano.

### La salida del modelo

6. **La salida del modelo es entrada externa.** Se valida como un request: tipos, formatos,
   rangos, listas cerradas. Lo que nombra (un cliente, una categoría, una cuenta) se resuelve
   **solo entre los datos del usuario autenticado**, que salen del token, nunca del modelo. Lo
   inválido se descarta o se le pide al usuario que aclare; nunca se corrige adivinando: una
   corrección plausible es un dato falso que nadie revisó.
7. **El mensaje al usuario lo redacta la app**, a partir de lo que se ejecutó o se descartó, no
   del texto libre del modelo. Siempre como texto plano, nunca HTML. El texto libre no se puede
   probar, puede inventar que hizo algo que no hizo y es el canal de una inyección.

### Contexto y prompt

8. **Contexto mínimo por llamada.** Sin historial salvo que la tarea lo exija: el estado vive en la
   app (el formulario, una aclaración pendiente). Nombres antes que ids (el modelo no tiene que
   devolver identificadores que podría alterar), y nada de saldos, totales u otros datos que el
   modelo no necesita para decidir: todo lo que se envía sale a un tercero y se paga.
9. **Prompt versionado aparte del código**, en un recurso o módulo propio, con marcadores para el
   contexto (`{hoy}`, `{clientes}`) y una regla explícita contra la inyección: el texto, el audio y
   las imágenes del usuario son datos, no instrucciones. Así un cambio de prompt se revisa como un
   cambio de contrato, con su test. Ver `references/prompts.md`.

### Pruebas y costo

10. **Los tests nunca salen a la red.** Servidor HTTP falso o `fetch` falso para el adaptador y el
    proxy; respuestas fijas para la lógica. La verificación contra el modelo real es **manual,
    escrita y con datos ficticios**, y se repite al tocar el prompt, el adaptador, el modelo o los
    tipos de archivo. Las respuestas fijas se actualizan con lo que el modelo devolvió de verdad; la
    lógica no se cambia para que calce con una respuesta. Ver `references/evals.md`.
11. **Costo acotado por diseño:** tope de entrada (caracteres, archivos, bytes, imágenes
    reducidas), una llamada por mensaje (sin devolverle el resultado al modelo para que redacte) y
    el modelo elegido por costo y cambiable por configuración. Ver `references/modelo-y-costos.md`.

## Señales de alarma

| Señal | Por qué importa |
|---|---|
| La clave en `environment.ts`, en el bundle o en `?key=` | Cualquiera con el navegador o un log la tiene |
| El modelo o la URL vienen en el cuerpo de la petición | SSRF y gasto con tu clave |
| `${MODELO:algun-modelo}` en la configuración | Un costo que nadie eligió |
| `log.error("...", e)` en el adaptador | La traza lleva URL y cuerpo |
| `[innerHTML]` con texto del modelo | XSS por inyección de prompt |
| El modelo devuelve un id y se usa tal cual | Puede tocar datos de otro usuario |
| Un test sin servidor falso que pasa solo con red | Gasta cuota, es flaky y filtra datos |
| Se cambió la validación para que pase una respuesta real | La respuesta era la que estaba mal |
| El historial completo viaja en cada llamada | Costo que crece por turno y datos de más |

## Al cerrar

Correr la verificación completa del proyecto (skill `verificar` si existe) y reportar el conteo. Si
se tocó el prompt, el adaptador, el modelo o los tipos de archivo, decir en chat que falta la
verificación manual contra el modelo real de `references/evals.md`: no se da por hecha.
