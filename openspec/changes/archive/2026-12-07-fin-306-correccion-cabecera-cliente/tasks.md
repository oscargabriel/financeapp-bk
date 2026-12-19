# Tareas: fin-306-correccion-cabecera-cliente

## 1. Identificación del cliente con X-Financeapp-Cliente (Skills: ninguna)

- [x] 1.1 (RED → GREEN) En `src/test/java/com/oscargabriel/financeapp/core/infrastructure/adapter/in/web/IpDelClienteTest.java` y `src/main/java/com/oscargabriel/financeapp/core/infrastructure/adapter/in/web/IpDelCliente.java`: escribir tests que fallen cuando llega `X-Financeapp-Cliente` válida (43 caracteres `[A-Za-z0-9_-]`) con la misma IP en `X-Forwarded-For` y cuando llega mal formada (vacía, longitud distinta de 43, caracteres fuera de base64url como `+`, `/`, `=`, espacios o cabecera repetida) cayendo a `X-Forwarded-For` / dirección remota; implementar en `IpDelCliente.de(ServerHttpRequest)` la lectura y validación de `X-Financeapp-Cliente` con precedencia sobre `X-Forwarded-For` y `remoteAddress`. Riesgo (seguridad — identificación del cliente del límite de login): cubierto por `IpDelClienteTest`.
- [x] 1.2 En `src/test/java/com/oscargabriel/financeapp/core/infrastructure/adapter/in/web/AuthControllerTest.java`: agregar tests que verifiquen que `POST /api/auth/login` traslada a `LoginCommand` el valor válido de `X-Financeapp-Cliente` por encima de `X-Forwarded-For`, y que si `X-Financeapp-Cliente` está mal formada traslada el último valor de `X-Forwarded-For`.

## 2. Colección Bruno y contrato del API (Skills: bruno-cli)

- [x] 2.1 En `bruno/auth-intentos/`: agregar `bruno/auth-intentos/separado-por-cabecera-cliente.yml` (`seq: 9`) que pruebe contra la app real: (a) 5 fallos de un correo con una IP sintética en `X-Forwarded-For` y un `X-Financeapp-Cliente` válido bloquean al 6.º intento de ese cliente (429), mientras el mismo correo con la misma `X-Forwarded-For` y otro `X-Financeapp-Cliente` válido recibe 401; (b) 5 fallos con otra IP sintética y `X-Financeapp-Cliente` mal formada cuentan sobre esa IP y un 6.º intento sin `X-Financeapp-Cliente` desde la misma IP recibe 429. Actualizar `bruno/auth-intentos/folder.yml` para documentar el request.
- [x] 2.2 En `docs/api/auth.md` (sección *El límite de intentos del login*): documentar la cabecera `X-Financeapp-Cliente` (HMAC-SHA256 en base64url sin relleno de 43 caracteres `A-Z`, `a-z`, `0-9`, `-`, `_`), su precedencia sobre la IP, y que si falta, viene repetida o está mal formada se ignora sin error y se usa la IP como hoy.

## 3. Verificación

- [x] 3.1 `.\gradlew.bat build` en verde (3167 pasados, 0 fallidos, 0 omitidos; línea 99.2 %, rama 94.1 %).
- [x] 3.2 `pwsh -NoProfile -File .claude/scripts/verificar-bruno.ps1 -RecargarDatos` en verde (1521/1521 requests, 990/990 tests, 2988/2988 aserciones).
