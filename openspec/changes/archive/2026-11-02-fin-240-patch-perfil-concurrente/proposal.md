# Proposal

Origen: FIN-240, del epic FIN-232 (Preferencias del usuario). Apareció en la revisión de código de
FIN-233.

## Why

`PATCH /api/users/me` lee el perfil, le aplica el parche y reescribe todas las columnas desde esa
lectura. Si dos parches de campos distintos se solapan, el segundo devuelve al valor anterior el campo
que cambió el primero, sin error. Ya pasaba con todos los campos; `dateFormat` y `numberFormat`, que
Preferencias cambia por separado, lo hacen más probable.

## What Changes

- El parche guarda solo los campos que cambian respecto del perfil leído; el resto de las columnas no
  se escribe, y conservan lo que haya en la fila en ese momento.
- `lastName` y `phone` en blanco siguen borrando el valor, también si el parche se solapa con otro.
- No cambian las validaciones ni su orden, ni el contrato del API, ni los efectos de cambiar el idioma
  (renombrar las categorías de respaldo) o el celular (desvincular Telegram y avisar).
- Nueva sección en `docs/verificaciones-manuales.md`: fuerza el solape con un bloqueo de la fila, porque
  ni la suite (sin base) ni Bruno (secuencial) pueden producirlo.

Aplica la decisión del epic del 02-11-2026 de que los formatos se leen y se cambian por
`/api/users/me`, y la de que cambiar el idioma no cambia el formato: dos campos independientes tienen
que poder cambiarse por separado.

## Fuera de alcance

- Dos parches sobre **el mismo campo**: queda el último que se guarde, sin 409 ni control de versión.
- Otras escrituras de `finance.users` (contraseña, vincular Google, desvincular Telegram): ya son
  sentencias parciales.
- Otros endpoints `PATCH` del API que puedan leer antes de escribir: si alguno tiene el mismo problema,
  va en una tarea nueva.

## Capabilities

### New Capabilities

Ninguna.

### Modified Capabilities

- `usuarios`: requisito nuevo sobre parches simultáneos del perfil. Los escenarios de camino feliz, de
  validación y de 401 de `PATCH /api/users/me` ya están en esa spec y no cambian.

## Impact

- **Código:** `UserUseCase`, `UserRepositoryPort.updateProfile` (cambia de firma), `UserR2dbcAdapter`
  (`ACTUALIZAR_PERFIL`) y un record nuevo de dominio, `ProfileChanges`.
- **API:** sin cambios de forma; `docs/api/usuarios.md` deja escrito el comportamiento con solapes.
- **Base de datos:** sin cambios de esquema; no hay `update/` ni reinicio de datos.
- **Bruno:** sin requests nuevos: los de `bruno/users/` ya ejercen la sentencia nueva con cada campo.
