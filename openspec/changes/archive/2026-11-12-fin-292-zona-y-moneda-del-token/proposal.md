# Proposal

Origen: FIN-292, del epic FIN-74 (Calidad y mantenimiento). Es el punto 3 de rendimiento de la
revisión de seguridad y rendimiento del back; el encargo del usuario, del 10-11-2026, fue:

> ejecuta todos excepto el punto 1 de rendimiento y 3 y 4 de seguridad

Depende de FIN-286, ya entregada: este change parte de la consulta del decoder como ella la dejó.

## Why

En cada petición Bearer el decoder ya lee la fila del usuario en `finance.users` para validar la
sesión y traer el idioma. Después los casos de uso vuelven a leer esa misma fila para la zona horaria
(`ZonaDelUsuario.de`, ocho usos) y para la moneda base (`findBaseCurrency` del reporte): uno o dos
viajes más a la base por petición, a Neon, por dos columnas que la primera consulta puede traer.

## What Changes

- La consulta del decoder trae, además del idioma, la zona horaria y la moneda base del usuario.
- En una petición Bearer, los casos de uso del core toman la zona y la moneda base de lo que leyó el
  decoder, sin otra consulta a `finance.users` para esos dos datos.
- Fuera de una petición Bearer (el webhook de Telegram, las lecturas propias del asistente), y cuando
  el caso de uso trabaja para un usuario que no es el del token, la zona y la moneda se leen como hoy.
- Ninguna respuesta del API cambia: ni rutas, ni campos, ni códigos. Un cambio de zona o de moneda
  base sigue valiendo desde la petición siguiente, porque el decoder lee la base en cada una.
- `SesionDelTokenPort` cambia de nombre de operación: deja de llamarse por el idioma, que ya era solo
  uno de los datos que devuelve (observación de `code-review` en FIN-286).

Es un cambio sin comportamiento nuevo: lleva `skip_specs: true`.

Decisiones del epic FIN-74: ninguna acota este cambio. Se respeta la regla de `AGENTS.md` que el
issue nombra: el plan efectivo queda fuera, lo resuelve solo `ResolvePlanPort`.

## Capabilities

### New Capabilities

Ninguna.

### Modified Capabilities

Ninguna: ningún requisito cambia.

## Impact

- `compartido`: `SesionDelTokenPort` y un record para lo que devuelve, `JwtConfig` (dos claims más en
  el `Jwt` que entrega el decoder), un filtro nuevo de la cadena JWT y el record que la petición lleva
  en el contexto de Reactor.
- `core`: `SesionDelTokenR2dbcAdapter` (la sentencia), `ZonaDelUsuario`, un equivalente para la
  moneda base y `TransactionReportUseCase`.
- `ia`, `telegram`, `reportes` y `puente`: sin cambios.
- Tests: `SesionSiempreAbierta` y los mocks del puerto siguen la firma nueva.
- `docs/arquitectura.md`: el párrafo del decoder.

## Fuera de alcance

- El plan efectivo: lo resuelve solo `ResolvePlanPort` (`AGENTS.md`, *Módulos*).
- Las lecturas propias de `ia` (`ReportQueryPort.findBaseCurrency`) y de `puente`
  (`DatosDelResumenAdapter`): el issue pide que el asistente y el bot sigan leyendo como hoy.
- Las consultas que usan `u.timezone` o la moneda base dentro de su propio SQL (el rango de días del
  reporte, `finance.in_currency`): no son una consulta aparte a `finance.users`.
- `PreferenceUseCase` y `UserUseCase`, que leen el perfil entero para modificarlo.
- Cachear la lectura del decoder entre peticiones: sigue siendo una consulta por petición.
