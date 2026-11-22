# Proposal

## Why

Issue FIN-291, del epic FIN-6 (Identidad y sesiones). Sale de la revisión de seguridad y rendimiento
del 10-11-2026, que el usuario pidió ejecutar («ejecuta todos excepto el punto 1 de rendimiento y 3 y 4
de seguridad»; este es su punto 1 de seguridad, en la parte del login). Depende de FIN-285, ya
entregada.

`POST /api/auth/login` no limita los intentos: quien tenga la credencial Basic, que es visible en el
front, puede probar contraseñas contra un correo sin tope. La regla la eligió el usuario el
10-11-2026: cinco fallos en quince minutos para el mismo correo y la misma IP, con el conteo en la
memoria de la instancia y sin tabla nueva.

## What Changes

- El login responde **429** `TOO_MANY_REQUESTS` en `credentials`, con la cabecera `Retry-After`, cuando
  el par correo normalizado e IP del cliente ya acumuló cinco fallos en quince minutos. Lo hace antes
  de verificar la contraseña, aunque sea la correcta, y el bloqueo dura quince minutos desde el último
  fallo contado.
- Un login correcto borra los fallos de su par. Un correo que no existe cuenta igual que uno que existe.
- Solo cuenta el login con contraseña: el login con Google, el registro, el refresco y el logout ni
  cuentan ni se bloquean, y un cuerpo inválido (400) o un error del servidor tampoco cuentan.
- `TOO_MANY_REQUESTS` es un código nuevo de `ErrorCodes`, con una categoría nueva que sale como 429 y
  una excepción que lleva el tiempo de espera. FIN-293 (la cuota del asistente) va a reusar las tres.
- El número de fallos, la ventana y el tope de entradas del contador salen de configuración, con 5,
  15 minutos y 10 000 por defecto, y se validan al arrancar.
- El contrato del issue (`## Contrato`) se aplica sin cambios.

Decisiones del epic FIN-6 que aplica: ninguna de sus dos decisiones (duración del access y del refresh,
y la contraseña en el cuerpo por HTTPS, las dos del 12-10-2026) toca este cambio, y ninguna choca con
él.

## Capabilities

### New Capabilities

Ninguna.

### Modified Capabilities

- `auth`: requisitos nuevos sobre el límite de intentos del login: cuándo bloquea, qué cuenta, cuándo
  se borra y vence, de quién es la IP y el tope de memoria.
- `arranque`: requisito nuevo, la configuración del límite se valida al arrancar.
- `errores`: requisito nuevo, el 429 y su cabecera `Retry-After`.
- `cors`: requisito nuevo, la política expone `Retry-After` para que un cliente de navegador la lea.

## Impact

- `compartido`: `ErrorCodes`, `ErrorCategory`, excepción nueva, `WebExceptionHandler` y los dos
  `messages*.properties`.
- `core`: `LoginCommand` gana la IP del cliente; `AuthController`, `AuthUseCase`, un componente nuevo
  con el contador y su record de configuración.
- Contrato: `docs/api/auth.md` y `docs/api/generalidades.md`. El front lo recibe en FIN-294, que ya
  existe y depende de este issue.
- Configuración: tres claves nuevas con default en `application.yaml`, replicadas en el de test y en
  *Configuración local*. Ninguna es un secreto ni necesita `-D` en el `Dockerfile`.
- `bruno/`: carpeta nueva con los cinco fallos, el bloqueo y el correo que no queda bloqueado.
- Despliegue: el conteo es por instancia. Hoy hay una; `docs/despliegue.md` lo deja escrito.

## Fuera de alcance

- La cuota del asistente: es FIN-293.
- Mostrar el 429 en el front: es FIN-294.
- Guardar el conteo en la base o en un almacén compartido: el usuario eligió la memoria de la
  instancia. Con más de una instancia el límite se multiplica; se revisa si sube el escalado.
- Un tope por IP sin importar el correo. La regla por correo e IP no frena una ráfaga de correos
  distintos desde una misma IP. Ampliaría el contrato del issue, así que queda aparte: es FIN-306, en
  `pendiente`.
- Limitar el registro, el refresco o el login con Google.
