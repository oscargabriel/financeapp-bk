# Proposal

Origen: FIN-39, del epic FIN-13 (*Despliegue y operación*). Migrada de Notion (FA-52); surgió en
FA-47, el 26-09-2026.

## Why

`SecurityConfig.corsConfigurationSource()` combina el patrón de origen `*` con
`setAllowCredentials(true)`: con el `CORS_ALLOWED_ORIGINS=*` del servicio, cualquier origen puede
pedirle al navegador que envíe credenciales al API. El API no las necesita: autentica con la cabecera
`Authorization` (Bearer o Basic) y no emite cookies, y el front no llama al API desde el navegador,
sino desde su proxy de Vercel, servidor a servidor, donde CORS no interviene.

## What Changes

- La política CORS deja de permitir credenciales, tanto con `*` como con una lista explícita de
  orígenes: ninguna respuesta lleva `Access-Control-Allow-Credentials`.
- Con `*`, el origen permitido pasa a ser el comodín literal (`Access-Control-Allow-Origin: *`) en
  vez del patrón que devolvía el origen de la petición: el patrón solo existía porque Spring no
  admite `*` literal junto con credenciales.
- `docs/api/generalidades.md` (sección *CORS*) deja de decir que el API permite credenciales.

Criterio del issue sobre la lista explícita: **se decidió que tampoco hace falta `true`**, por las
dos razones del *Why*; queda escrito en `design.md`.

## Capabilities

### New Capabilities
- `cors`: la política CORS del API, común a las tres cadenas de seguridad: orígenes y credenciales.

### Modified Capabilities

## Impact

- `src/main/java/com/oscargabriel/financeapp/compartido/infrastructure/config/SecurityConfig.java`
  (`corsConfigurationSource`).
- Tests: un `SecurityConfigTest` nuevo y un caso más en `TransactionsIT` (el preflight que ya existe).
- `docs/api/generalidades.md`. No cambia ningún endpoint, cuerpo ni código de error, así que
  `contrato-api.md` no se toca.
- Sin efecto sobre el front: su proxy llama al API sin pasar por CORS.

## Fuera de alcance

- Cambiar `CORS_ALLOWED_ORIGINS` del servicio a orígenes explícitos, y actualizar la fila de
  `docs/despliegue.md` y la frase «Mientras no exista frontend está en `*`» de
  `generalidades.md`: es FIN-40.
- Mover el requisito *PATCH permitido por CORS* de la spec `transacciones` a `cors`: no cambia
  comportamiento, y nada lo pide.
