# Proposal

## Why

Issue FIN-285, del epic FIN-6 (Identidad y sesiones). Sale de la revisión de seguridad y rendimiento
del 10-11-2026, que el usuario pidió ejecutar («ejecuta todos excepto el punto 1 de rendimiento y 3 y 4
de seguridad»; este es su punto 6 de rendimiento). Depende de FIN-38, ya entregada, que dejó el login
pagando una verificación de hash en todos los caminos.

Dos costos de BCrypt están en el sitio equivocado:

- **El de las contraseñas corre en el hilo que entregó la fila.** `AuthUseCase` y `UserUseCase` llaman
  a `hasher.matches` y `hasher.hash` dentro de la cadena reactiva, así que cada login, alta, cambio de
  contraseña, primera contraseña y confirmación con la clave actual ocupa un hilo de Netty decenas de
  milisegundos de CPU. Mientras dura, ese hilo no atiende a nadie más. BlockHound no lo ve porque no
  es E/S, y desde FIN-38 también lo paga un intento con un correo desconocido.
- **El de la credencial Basic se paga en cada petición.** `SecurityConfig.basicUserDetailsService`
  guarda la clave compartida hasheada, y cada petición a `/auth/*` y a `/status` la verifica con BCrypt.
  Spring ya hace esa verificación fuera del event loop, así que aquí el precio no es un hilo detenido
  sino CPU y latencia: un login paga dos BCrypt. La credencial es un secreto aleatorio del entorno, no
  una contraseña elegida por una persona, y compararla en tiempo constante, como hace
  `AutenticacionDelWebhook` con el secreto de Telegram, protege lo mismo.

## What Changes

- `PasswordHasherPort.hash` y `matches` pasan a ser reactivos, y el adapter hace el cálculo en un hilo
  que admite bloqueo. Ningún caso de uso puede ya ejecutar BCrypt en su propio hilo.
- `AuthUseCase` (login y alta) y `UserUseCase` (cambio de contraseña, primera contraseña y confirmación
  con la clave actual) componen con el puerto reactivo, sin cambiar el orden de sus validaciones ni sus
  respuestas. El login conserva la forma de FIN-38: dos ramas, una verificación en cada una.
- La cadena Basic deja de usar un usuario en memoria con la clave hasheada: compara el usuario y la
  clave recibidos con los configurados, en tiempo constante.
- La aplicación no arranca con el usuario o la clave Basic vacíos. Hoy un usuario vacío ya lo impide,
  de rebote; con una clave vacía arranca, y la credencial compartida sería solo el nombre de usuario.
- No cambia ninguna respuesta: mismos status, códigos, textos y campos. No cambia ningún hash guardado:
  las contraseñas de los usuarios siguen en BCrypt, con el mismo `PasswordEncoder`.

Decisiones del epic FIN-6 que aplica: ninguna de sus dos decisiones (duración del access y del refresh,
y la contraseña en el cuerpo por HTTPS, las dos del 12-10-2026) toca este cambio, y ninguna choca con
él.

## Capabilities

### New Capabilities

Ninguna.

### Modified Capabilities

- `auth`: dos requisitos nuevos. Uno, que la cadena Basic acepta solo el usuario y la clave
  configurados, comparados en tiempo constante. Otro, que el hash de contraseñas no ocupa los hilos que
  atienden peticiones.
- `arranque`: requisito nuevo, la credencial Basic vacía impide el arranque.

## Impact

- `core`: `PasswordHasherPort`, `BCryptPasswordHasherAdapter`, `AuthUseCase`, `UserUseCase` y sus
  tests.
- `compartido`: `SecurityConfig` pierde el bean `basicUserDetailsService`; clase nueva
  `AutenticacionBasic` junto a `AutenticacionDelWebhook`. El bean `passwordEncoder` se queda: es el del
  hasher.
- Contrato: sin cambios. `docs/api/`, `bruno/` y `bruno-personal/` no se tocan.
- Configuración: sin claves nuevas. `BASIC_USERNAME` y `BASIC_PASSWORD` siguen siendo las mismas.
- Documentación: la tabla de cadenas de `docs/arquitectura.md` y una regla en `AGENTS.md`.

## Fuera de alcance

- Limitar los intentos del login: es FIN-291, que depende de este.
- Un grupo de hilos propio y acotado para el hash. El cálculo va al mismo grupo que ya usan los PDF
  (ver `design.md`, decisión 2); acotar cuánta CPU puede pedir una ráfaga de logins es de FIN-291.
- Cambiar el algoritmo o el costo de BCrypt, o rehashear contraseñas.
- Requests nuevos en `bruno/` para la credencial Basic equivocada: no pasa por la base, y `JwtSecurityIT`
  la prueba contra el servidor real de la suite.
