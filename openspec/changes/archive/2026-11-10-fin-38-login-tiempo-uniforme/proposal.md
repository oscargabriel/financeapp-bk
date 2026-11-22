# Proposal

## Why

Issue FIN-38, del epic FIN-6 (Identidad y sesiones). Viene de FA-42 y volvió a salir en la revisión de
seguridad del 10-11-2026, que el usuario pidió ejecutar («ejecuta todos excepto el punto 1 de
rendimiento y 3 y 4 de seguridad»; este es su punto 2 de seguridad).

`POST /api/auth/login` responde el mismo 401, con el mismo cuerpo, a un correo desconocido, a un
usuario inactivo o borrado, a uno sin contraseña y a una contraseña incorrecta. El tiempo no es el
mismo: solo el último caso pasa por BCrypt, que cuesta decenas de milisegundos. Esa diferencia se mide
desde fuera y dice qué correos están registrados, justo lo que el texto único intenta ocultar.

## What Changes

- El login verifica la contraseña recibida contra un hash en todos los caminos. Cuando no hay usuario
  que pueda autenticarse, o el usuario no tiene contraseña, la verifica contra un hash señuelo del
  mismo algoritmo y costo, y descarta el resultado.
- El señuelo lo entrega el puerto del hasher: el caso de uso no conoce el algoritmo.
- El camino feliz sigue pagando una sola verificación, contra el hash guardado.
- No cambia ninguna respuesta: mismos status, códigos, textos y campos.

Decisiones del epic FIN-6 que aplica: ninguna de sus dos decisiones (duración del access y del refresh,
y la contraseña en el cuerpo por HTTPS, las dos del 12-10-2026) toca este cambio, y ninguna choca con
él.

## Capabilities

### New Capabilities

Ninguna.

### Modified Capabilities

- `auth`: requisito nuevo sobre el login fallido, que paga la verificación de la contraseña en todos los
  caminos. Los requisitos existentes del login no cambian.

## Impact

- `core`: `PasswordHasherPort` (operación nueva para el señuelo), `BCryptPasswordHasherAdapter` y
  `AuthUseCase.login`, con sus tests.
- Contrato: sin cambios. `docs/api/auth.md` y `bruno/` no se tocan; los requests de `bruno/auth/` que
  ya comparan los 401 siguen siendo la verificación contra la app real.
- Arranque: el adapter calcula el señuelo una vez al construirse, un BCrypt más en el arranque.

## Fuera de alcance

- Sacar BCrypt del event loop y comparar la credencial Basic sin BCrypt: es FIN-285, que depende de
  este.
- Limitar los intentos del login: es FIN-291.
- Igualar el tiempo de `PUT /api/users/me/password` y de las otras rutas que verifican la clave
  actual: van con Bearer, sobre un usuario ya autenticado, y no delatan correos.
- Medir el tiempo de respuesta en `bruno/`: una aserción de milisegundos contra la app local sería
  inestable. Lo que se prueba es que la verificación ocurre.
