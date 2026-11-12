# Proposal

Origen: FIN-286, del epic FIN-6 (Identidad y sesiones). Es el punto 5 de seguridad de la revisión de
seguridad y rendimiento del back; el encargo del usuario, del 10-11-2026, fue:

> ejecuta todos excepto el punto 1 de rendimiento y 3 y 4 de seguridad

## Why

`POST /api/auth/logout` revoca el refresh de la sesión, pero el access de esa sesión sigue sirviendo
hasta vencer, hasta una hora: quien lo tenga copiado sigue entrando después de que el usuario cerró
sesión. El decoder solo compara la versión de sesión del usuario (`sv`), que el logout no cambia. Como
el decoder ya consulta la base en cada petición Bearer, comprobar ahí que la sesión del token sigue
abierta no agrega un viaje.

## What Changes

- El access dice a qué sesión pertenece: el login, el registro y el login con Google, y cada refresco,
  lo emiten con la sesión del refresh que lo acompaña.
- **BREAKING** Toda ruta Bearer responde 401 `UNAUTHENTICATED` en `authorization` a un access cuya
  sesión fue cerrada con logout o revocada por reuso de un refresh, y a un access que no dice a qué
  sesión pertenece (los emitidos antes de este cambio). El cuerpo es el de cualquier otro 401.
- Las otras sesiones del mismo usuario siguen sirviendo: no se toca `token_version`.
- Ningún campo, código ni ruta nuevos, ni cambio de esquema. En `docs/api/auth.md` cambia el texto
  del logout; `docs/api/generalidades.md` deja de listar la revocación del access como algo que el
  API no tiene.
- La validación del token sigue costando una sola consulta por petición: la comprobación de la sesión
  entra en la misma sentencia que ya lee al usuario. No es comportamiento observable y no va a la
  spec: lo cubre un test del decoder (el puerto se consulta una vez) y la sentencia única del adapter,
  que verifica `bruno/`.

Decisiones del epic FIN-6 que aplica:

- «Access de 1 hora y refresh de 24 horas con tope fijo desde el login. […] La sesión se cierra cuando
  vence o se rechaza el refresh, al cerrar sesión y al cambiar la contraseña» (12-10-2026): cerrar
  sesión pasa a cerrar también el access. El 401 de los access emitidos antes del despliegue lo
  absorbe el front renovando con su refresh, como dice el `## Contrato` del issue; ese comportamiento
  del front no se comprobó desde este repo y es la *Validación del usuario* de después del pase.

El `## Contrato` del issue se aplica sin cambios, incluido lo que descartó: subir `token_version` en
el logout cerraría todas las sesiones del usuario y no solo esa.

## Capabilities

### New Capabilities

Ninguna.

### Modified Capabilities

- `auth`: «Cerrar sesión» deja de decir que el access sigue sirviendo, y «Un access solo sirve
  mientras su sesión siga abierta» suma la sesión cerrada con logout, la revocada por reuso y el
  access que no dice a qué sesión pertenece.

## Impact

- `compartido`: `JwtConfig` (el decoder exige el claim de la sesión) y `SesionDelTokenPort`.
- `core`: `TokenIssuerPort` y `JwtTokenIssuerAdapter` (el claim), `AperturaDeSesion` y
  `AuthUseCase.refresh` (pasan la sesión al emisor), `RotatedSession` y `SesionR2dbcAdapter` (el
  refresco devuelve la sesión) y `SesionDelTokenR2dbcAdapter` (la sentencia del decoder).
- Tests: `TokenMother` firma con una sesión, y `SesionSiempreAbierta` y los mocks del puerto cambian
  de firma.
- `bruno/auth/`: requests nuevos que piden una ruta Bearer con el access de una sesión cerrada.
- `docs/api/auth.md`, `docs/api/generalidades.md`, `docs/arquitectura.md` y la línea de `AGENTS.md`
  que nombra el claim del decoder.
- Front: ningún cambio de contrato. Al desplegar, los access vivos responden 401 una vez; el refresh
  de esas sesiones sigue sirviendo, así que la sesión no se pierde si el front renueva ante ese 401.

## Fuera de alcance

- Que el access muera cuando vence su sesión (las 24 horas del refresh): el último access de una
  sesión sigue pudiendo vivir hasta una hora más que ella, como hoy. El contrato del issue solo habla
  del logout y del reuso.
- Cerrar todas las sesiones de un usuario desde un endpoint («cerrar sesión en todos los
  dispositivos»).
- Los índices de `refresh_tokens` por `expires_at` y `user_id`: son FIN-287. La consulta del decoder
  usa el índice por `family_id` que ya existe.
- Leer la zona horaria y la moneda base en la misma consulta: es FIN-292.
