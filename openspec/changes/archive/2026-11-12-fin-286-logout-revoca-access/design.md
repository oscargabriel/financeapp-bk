# Design

## Context

Una sesión es una familia de filas de `finance.refresh_tokens` con el mismo `family_id`: el login
crea la primera y cada refresco marca la suya con `used_at` y crea la siguiente. El logout y el reuso
de un refresh ponen `revoked_at` en **todas** las filas de la familia que no lo tenían
(`SesionR2dbcAdapter.REVOCAR_SESION`). El access no sabe de la familia: lleva `sub` y `sv`, y el
decoder (`JwtConfig.conSesionAbierta`) solo pregunta a `SesionDelTokenPort` si el usuario sigue activo
con esa versión, en una lectura por clave primaria que además trae su idioma.

## Goals / Non-Goals

**Goals:**

- Que el access de una sesión revocada deje de servir en la petición siguiente a la revocación.
- Una sola sentencia por petición Bearer, como hoy.

**Non-Goals:**

- Cambiar el esquema, el cuerpo de ninguna respuesta o la vida del access.
- Atar la vida del access al `expires_at` de su sesión.

## Decisions

### 1. El access lleva la sesión en el claim `sid`

`sid` es el `family_id` de la familia de refresh con la que se emitió, como texto UUID. Lo pone
`JwtTokenIssuerAdapter`, que recibe la sesión por `TokenIssuerPort.issueFor(userId, tokenVersion,
sesion)`. `AperturaDeSesion` ya genera el `family_id` antes de guardar la fila; el refresco lo recibe
de `ROTAR`, que pasa a devolver `family_id` en `RotatedSession`.

Se descartó usar `jti` como identificador de la sesión: cada access tiene el suyo y habría que
guardarlos. Se descartó una lista de access revocados: es una tabla nueva y una limpieza nueva para
algo que `refresh_tokens` ya dice.

### 2. La sesión está abierta si le queda alguna fila sin revocar

La sentencia de `SesionDelTokenR2dbcAdapter` suma a su `WHERE` un
`EXISTS (… finance.refresh_tokens r WHERE r.family_id = :sesion AND r.user_id = u.id AND r.revoked_at IS NULL)`.
El `user_id` en el `EXISTS` impide que un token valga con la sesión de otro usuario, aunque la firma
ya lo impide. Sigue siendo una sentencia, y el `EXISTS` usa `ix_refresh_tokens_family`.

No se compara `used_at`: dentro de una familia abierta las filas usadas siguen sin `revoked_at`, y la
revocación las marca todas, así que «alguna sin revocar» equivale a «no revocada». Tampoco se compara
`expires_at`: el último access de una sesión puede vivir hasta una hora más que ella, como hoy
(proposal.md, *Fuera de alcance*). `AperturaDeSesion` borra las filas vencidas hace más de 7 días; un
access de esa sesión venció mucho antes.

Se descartó subir `users.token_version` en el logout (lo descarta el `## Contrato` del issue): cierra
todas las sesiones del usuario.

### 3. Un access sin `sid` es un 401, sin consultar la base

El decoder rechaza con `BadJwtException` el token que no trae `sid` o lo trae sin forma de UUID,
antes de llamar al puerto, igual que hace con `sv`. Es lo que el contrato pide para los access
emitidos antes del cambio. Se descartó aceptarlos hasta que venzan comprobando solo `sv`: dejaría una
hora en la que el logout no revoca, y el contrato cuenta con que el front renueva con el refresh.

### 4. El puerto cambia de firma, no gana un método

`SesionDelTokenPort.idiomaDeLaSesion(UUID userId, long version, UUID sesion)`. Un segundo método
sería una segunda consulta o una forma de saltarse la comprobación.

### Casos borde de la revocación

- Escritura concurrente sobre la misma fila: un logout y una petición Bearer a la vez. La petición lee
  un estado confirmado: o pasa antes del logout o recibe 401 después. `ROTAR` es una sola sentencia,
  así que ninguna lectura ve una familia sin fila viva a mitad de un refresco.
- Fecha comparada en la zona del usuario: no aplica, no se compara ninguna fecha.
- Referencia que se desactiva entre el guardado y la transición: el usuario desactivado o borrado ya
  lo filtra la misma sentencia; `ON DELETE CASCADE` borra sus filas de sesión.
- Lote que falla a medias: no aplica, la revocación es un `UPDATE`.

## Risks / Trade-offs

- [Al desplegar, todos los access vivos responden 401] → su refresh sigue sirviendo y el access que
  entrega ya trae `sid`. Que el front renueve ante ese 401 no se comprobó desde este repo: es la
  *Validación del usuario* del issue de después del pase. Un cliente que no refresque (Bruno a mano
  con un token viejo) vuelve a hacer login.
- [La consulta del decoder toca una segunda tabla en cada petición] → es un `EXISTS` por índice sobre
  una familia de pocas filas (una por refresco, 24 horas como mucho). No se cachea, por la misma razón
  que la lectura actual: una cache volvería a dejar pasar el token.
- [Una fila de sesión borrada a mano deja sin servir sus access] → es el comportamiento buscado: sin
  fila, la sesión no existe.

## Migration Plan

Sin cambios de base. Revertir es revertir el commit: los access emitidos con `sid` siguen sirviendo
con el decoder anterior, que ignora el claim.
