# Privacidad y logs

## Qué sale hacia el proveedor

Todo lo que va en la petición lo procesa un tercero, con sus propios términos de retención y uso.
Antes de agregar un dato al contexto:

1. ¿El modelo lo necesita para decidir? Si no, no va (`SKILL.md`, regla 8).
2. ¿Hay una forma más pobre que alcanza? Nombres en vez de ids; «tiene saldo» en vez del saldo; el
   paso visible en vez de toda la navegación.
3. Lo que sí va se escribe en el design o en la doc del proyecto como aceptado, con quién lo aceptó:
   «los nombres de las categorías del usuario salen hacia el proveedor; los montos no».

Archivos:

- **En la misma petición (base64 inline)**, no por la API de archivos del proveedor cuando esta los
  guarda del otro lado. La inline se olvida con la petición; la otra deja una copia que hay que
  borrar.
- Las imágenes se reencodan antes de enviar: además de reducir el costo, quita los metadatos EXIF
  (ubicación GPS, modelo del teléfono).
- Términos del plan: una capa gratuita puede permitir que el proveedor use lo enviado para mejorar
  sus productos. Con esa clave, solo datos ficticios.

## Datos de prueba

En el repo, en los tests, en las respuestas fijas, en los ensayos y en los mensajes de commit:
**solo datos ficticios** (nombres inventados, documentos de muestra con la marca «MUESTRA»,
identificadores imposibles). Una foto real de un documento de identidad no entra al repo ni a una
verificación manual, aunque sea del propio desarrollador.

## Qué se loguea

| Sí | No |
|---|---|
| Status HTTP del proveedor | La clave, ni enmascarada a medias |
| Tipo de la excepción (`getClass().getSimpleName()`, `e.name`) | La instrucción de sistema o el prompt armado |
| Tipo propio de la falla | El texto del usuario |
| Duración, número de archivos, tamaño total | Archivos o su base64, ni un fragmento |
| Id de correlación propio de la petición | El cuerpo de la respuesta del proveedor |
| Modelo configurado, si ayuda | El mensaje de error del proveedor |
| | La URL completa si lleva query |
| | La traza de la excepción del cliente HTTP |

Por qué la traza tampoco: la excepción del cliente HTTP suele guardar la URL, los headers de la
petición o el cuerpo de la respuesta, y un manejador global de errores que loguea `error(msg, e)` la
imprime completa. El adaptador loguea su línea y lanza la excepción propia **sin causa**, o el
manejador global no loguea la causa de ese tipo.

Servidores de desarrollo y proxies genéricos: algunos imprimen en consola la traza con la URL de
destino cuando el reenvío falla. Por eso el proxy atiende la petición entero y maneja sus errores
(ver `references/angular/proxy.md` si está instalado), en vez de delegar en el reenvío automático.

Los logs de depuración del SDK o del cliente HTTP (wiretap, `DEBUG` de la librería) quedan apagados
en todos los perfiles versionados.

## Lo que se responde al cliente

El código propio y el mensaje fijo (`errores.md`). Ni el status del proveedor si revela algo que el
cliente no necesita, ni su mensaje, ni el modelo usado.

## Tests de privacidad

- **Log de una falla:** provocar un 500 cuyo cuerpo trae un texto reconocible («detalle interno del
  proveedor»), capturar los eventos del logger del adaptador y afirmar que ninguno contiene la clave,
  el texto del usuario, un nombre del contexto, una frase del prompt ni ese detalle; y que ninguno
  lleva la excepción adjunta.
- **Falla con archivo:** lo mismo con un archivo; afirmar que ningún evento contiene un fragmento de
  su base64 ni de su contenido.
- **Respuesta al cliente:** el cuerpo de error no contiene el detalle del proveedor.
- **Clave en el header:** la petición capturada lleva la clave en el header y la URL no tiene query.
