# Proposal

Origen: FIN-255, del epic FIN-232 (Preferencias del usuario: tema, idioma y formatos).

## Why

La moneda base pasa a la ventana de Preferencias del front, junto al idioma y los formatos, y cada una se
guarda sola al elegirla. Hoy las cuatro viajan por el mismo `PATCH /api/users/me` que el perfil. El
usuario pidió agrupar los endpoints de configuración en su propio controller, para encontrarlos con
facilidad, como los otros controllers que agrupan las funciones de una pantalla.

Decisiones del epic que este change aplica:

- La moneda base se cambia en Preferencias, solo con sesión, y se guarda sola al elegirla (03-11-2026).
- Idioma, formatos y moneda base se guardan con `PATCH /api/users/me/preferences`, en su propio
  controller, y `GET /api/users/me` los sigue trayendo. Reemplaza en parte la del 02-11-2026 («Se lee y
  se cambia por `/api/users/me`») (03-11-2026).
- `PATCH /api/users/me` deja de aceptar esos cuatro campos, sin periodo de transición, porque la app
  está en fase de prueba. FIN-255 y FIN-256 se promueven juntas a `main` (03-11-2026).
- Cambiar el idioma no cambia los formatos, y la BD guarda solo las referencias en `users`
  (02-11-2026): siguen igual.

## What Changes

- **Ruta nueva** `PATCH /api/users/me/preferences`, con Bearer, en `PreferenceController` con un solo port
  de entrada. Campos opcionales `language`, `dateFormat`, `numberFormat` y `baseCurrencyCode`, con las
  reglas y los valores de hoy; ausente o `null` es «no cambia». Responde 200 con el perfil completo, con
  la forma de `GET /api/users/me`.
- Errores de la ruta nueva: 400 `VALIDATION_ERROR` en el campo si el formato es inválido o la moneda no
  existe o está inactiva; 400 en `body` si no trae ningún campo; 401 `UNAUTHENTICATED`; 502
  `EXTERNAL_SERVICE_ERROR` en `server` si la moneda nueva no tiene tasa y el proveedor no responde. Orden:
  formato, parche vacío, moneda, tasa. Ningún error aplica nada.
- **BREAKING** `PATCH /api/users/me` deja de aceptar esos cuatro campos: se ignoran como cualquier campo
  desconocido, y un parche que solo trae esos es 400 en `body`.
- Cambiar el idioma y la moneda se comporta como hoy: el renombre de las categorías de respaldo en la misma
  transacción, y los parches con el valor actual, que responden 200 sin efecto. Dos `PATCH` simultáneos de campos
  distintos, en cualquiera de las dos rutas, no pierden ningún cambio.
- `GET /api/users/me` y las respuestas de `PATCH` y de `DELETE /telegram` no cambian: siguen trayendo los
  cuatro campos.
- `docs/api/usuarios.md`, su fila en `contrato-api.md` y la colección de `bruno/` se actualizan, sin los
  casos de parches mixtos que ya no aplican.

## Capabilities

### New Capabilities

Ninguna: las preferencias siguen siendo datos del usuario.

### Modified Capabilities

- `usuarios`: la ruta nueva, el parche del perfil sin los cuatro campos, el orden de cada ruta y los
  parches simultáneos en las dos.
- `telegram`: el cambio de idioma y de formato se hace por la ruta nueva, y el aviso de desvinculación ya
  no se cruza con un cambio de idioma en el mismo parche.
- `asistente`: el cambio de formato se hace por la ruta nueva.
- `reportes`: el cambio de moneda base y de formato se hace por la ruta nueva.
- `errores`: el cambio de idioma se hace por la ruta nueva.

## Impact

- **Código:** `PreferenceController`, `PreferencePort`, `PreferenceUseCase`, `UpdatePreferencesRequest` y
  `UpdatePreferencesCommand` nuevos. `UserController`, `UserUseCase`, `UpdateUserProfileRequest` y
  `UpdateUserProfileCommand` pierden los cuatro campos. `UserR2dbcAdapter` y `ProfileChanges` no cambian.
- **API:** el front consume `PATCH /api/users/me` con estos campos. Lo adapta FIN-256, que depende de
  esta. Mientras FIN-256 no llegue a `dev`, guardar una preferencia desde el front responde 400; en `main`
  entran juntas.
- **Base de datos:** sin cambios, ni `update/` ni reinicio de datos locales.
- **Pruebas:** unos 26 requests de `bruno/`, los tests de usuario y `docs/verificaciones-manuales.md`.
- **Riesgo** (de la tarea): ítem 3, porque quita campos de un contrato que consume el front; ítem 4, por el
  renombre en la transacción y los dos parches simultáneos.

## Fuera de alcance

- Mover la lectura a un `GET /api/users/me/preferences`: se descartó en el epic porque obliga al front a
  una segunda carga al entrar.
- Lo que el epic deja fuera: sugerencias, reporte de problemas y contacto.
- El tema: sigue guardándose solo en el navegador.
- Los cambios del front y la copia de su contrato: FIN-256.
