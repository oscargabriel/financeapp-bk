# Propuesta: fin-306-correccion-cabecera-cliente

## Origen y reporte

Corrección de **FIN-306** (epic **FIN-6**, *Identidad y sesiones*) sobre el contrato acordado en **FIN-313** (*Contrato que consume*).

Reporte tal como llegó:

> corrige FIN-306: con el proxy de Vercel todos los clientes llegan al API con la misma IP de salida, así que el límite por IP bloquearía el login de todos y el de correo e IP cuenta en la práctica solo por correo. El back debe identificar al cliente por la cabecera X-Financeapp-Cliente que describe FIN-313 en «Contrato que consume», y usar la IP como hoy cuando la cabecera no llega o está mal formada.

Aplica la decisión de FIN-6 (30-11-2026) recogida en FIN-313: el proxy no envía la IP en claro sino un identificador opaco (`X-Financeapp-Cliente`), y el back lo usa como identificador del cliente para ambos límites de intentos del login.

## Causa raíz

`AuthController.login` obtiene el identificador del cliente con `IpDelCliente.de(ServerHttpRequest)`, que solo lee el último valor de `X-Forwarded-For` o la dirección remota de la conexión. Como el proxy de Vercel reenvía todas las peticiones desde la misma IP de salida hacia Cloud Run, todos los usuarios comparten el mismo identificador en `IntentosDeLogin`: el límite global por IP (30 fallos en 15 minutos) bloquea a todos los usuarios a la vez, y el límite por par correo e IP (5 fallos en 15 minutos) cuenta en la práctica solo por correo.

## Qué cambia

- `IpDelCliente.de(ServerHttpRequest)` lee primero la cabecera `X-Financeapp-Cliente`. Si viene una sola vez y su valor cumple exactamente el formato base64url sin relleno de 43 caracteres (`[A-Za-z0-9_-]{43}`), usa ese valor como identificador del cliente para el conteo de intentos (tanto por par como global).
- Si `X-Financeapp-Cliente` no llega, llega repetida o no cumple ese formato, se ignora sin devolver error y se usa la IP como hoy (último valor de `X-Forwarded-For`, o la dirección remota de la conexión, o `"desconocida"`).
- Se actualiza la especificación `auth`, `docs/api/auth.md` (sección *El límite de intentos del login*) y la colección `bruno/auth-intentos/` para cubrir la separación por `X-Financeapp-Cliente` y la caída a IP cuando falta o está mal formada.

## Fuera de alcance

- Cambios en el proxy de Vercel (`financeapp-fr`), que corresponden a FIN-313.
- Validar criptográficamente el HMAC en el back: el secreto `FINANCEAPP_CLIENTE_CLAVE` solo vive en Vercel; el back únicamente valida el formato de la cabecera.
- Cambiar la configuración CORS: `X-Financeapp-Cliente` la envía el proxy servidor-a-servidor, nunca el navegador.
- Replicar `bruno/auth-intentos/` en `bruno-personal/`: el endpoint `POST /api/auth/login` no cambia ruta, cuerpo ni autenticación, y `bruno-personal/` no contiene pruebas automatizadas de fuerza bruta.
