# Proposal

Origen: FIN-183, del epic FIN-74 (Calidad y mantenimiento). Salió de la auditoría de arquitectura
del back del 26-10-2026 (ítem 5 de riesgo: propiedades de los perfiles).

## Why

Cinco clases de `application/` leen una clave con `@Value`: `AperturaDeSesion`,
`CheckSystemStatusUseCase`, `ConsultasAlProveedor`, `ReglasDelAlta` y `AssistantUseCase`. Eso las
obliga a un constructor explícito, distinto del `@AllArgsConstructor` del resto, y deja la
validación de cada valor a cargo de quien la recuerde: solo `AssistantUseCase` rechaza un plazo en
cero, y lo hace a mano en su constructor. No hay ningún `@ConfigurationProperties` en el repo.

## What Changes

- Cinco records `@ConfigurationProperties` con `@Validated`, uno por clave, en un paquete nuevo
  `application/config/` de su módulo: cuatro en `core` y uno en `ia`.
- Las cinco clases reciben su record, pierden el `@Value` y vuelven a `@AllArgsConstructor`.
- La validación pasa al record: una clave que falta, que no se puede convertir o que está fuera de
  rango hace fallar el arranque con un error que la nombra. Hoy un `status.check-timeout` o un
  `spring.security.jwt.refresh-expiration` en cero arrancan; con el change, no.
- `@ConfigurationPropertiesScan` en `FinanceappBkApplication` registra los records.
- Las claves de los `application*.yaml`, sus valores y las variables de entorno no cambian.
- `AGENTS.md` deja la regla: la configuración que lee `application/` llega por record, y `@Value`
  queda para `infrastructure/`.

Decisiones del epic que aplica: los nombres del back usan vocabulario de negocio en español y el
rol técnico en inglés con sufijo (26-10-2026), por eso `SesionProperties`, `TasasProperties`…; y
`AGENTS.md` guarda la regla sin historia (14-10-2026).

## Capabilities

### New Capabilities

### Modified Capabilities
- `arranque`: requisito nuevo, la configuración que leen los casos de uso se valida al arrancar y
  el error nombra la clave.

## Fuera de alcance

- Los `@Value` de `infrastructure/` (`JwtConfig`, `JwtTokenIssuerAdapter`, los adapters de Gemini,
  de tasas, de Telegram…): el criterio es solo `application/`. Pasarlos a records sería otra tarea.
- Cambiar una clave, un default o el nombre de una variable de entorno.
- Que ArchUnit prohíba `@Value` en `application/`: lo puede sumar FIN-185.

## Impact

- `core/application/usecase/`: `AperturaDeSesion`, `CheckSystemStatusUseCase`,
  `ConsultasAlProveedor`, `ReglasDelAlta`. `ia/application/usecase/AssistantUseCase`.
- Paquetes nuevos `core/application/config/` e `ia/application/config/`.
- `FinanceappBkApplication` (fuera de la cobertura).
- Tests: los de las cinco clases cambian cómo las construyen; tests nuevos por record;
  `CloudRunConfigTest` suma `status.check-timeout`.
- Sin cambios en el API, la base ni `bruno/`.
