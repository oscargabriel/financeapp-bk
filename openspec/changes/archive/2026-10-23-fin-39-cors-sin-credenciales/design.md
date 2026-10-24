# Design

## Decisión 1: sin credenciales también con una lista explícita

El issue deja abierto si, con orígenes explícitos, hace falta `allowCredentials(true)`. No hace
falta, y queda en `false` en los dos casos.

- `Access-Control-Allow-Credentials` solo importa cuando el navegador manda credenciales que él
  mismo administra: cookies, autenticación HTTP que el navegador recuerda, certificados de cliente.
  El API no emite cookies, y una cabecera `Authorization` que el cliente pone a mano solo necesita
  estar en `Access-Control-Allow-Headers`, que ya vale `*`.
- El front no llama al API desde el navegador: la URL base es `/api` en su propio origen, y su
  proxy de Vercel (`api/proxy.mjs`) reenvía al servicio con la credencial de cada ruta. Las cookies
  `HttpOnly` de la sesión son del origen del front, y el API nunca las ve.

**Descartado: `true` con lista explícita y `false` con `*`.** Mantiene una rama que ningún cliente
ejerce, y un cliente futuro que de verdad necesite cookies en el API pediría además cambiar la
autenticación: la decisión se tomaría entonces, con ese caso delante.

## Decisión 2: `*` como origen literal, sin rama aparte

`corsConfigurationSource()` usaba `addAllowedOriginPattern("*")` para `*` y `addAllowedOrigin` para
la lista porque Spring rechaza `allowedOrigins("*")` junto con `allowCredentials(true)`. Sin
credenciales, `*` se trata como un origen más: el `split(",")` de la lista produce `["*"]` y
`addAllowedOrigin("*")` lo acepta. El `if` desaparece y la respuesta pasa a traer
`Access-Control-Allow-Origin: *` en vez de repetir el origen de la petición.

**Descartado: conservar el patrón.** Funciona igual para el navegador, pero deja una rama cuyo único
motivo ya no existe.
