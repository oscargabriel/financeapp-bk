# Design

## Context

Las cinco clases y la clave que lee cada una:

| Clase | Clave | Default en `application.yaml` | Uso |
|---|---|---|---|
| `core/.../AperturaDeSesion` | `spring.security.jwt.refresh-expiration` | `${JWT_REFRESH_EXPIRATION:24h}` | Vencimiento de la familia de refresh tokens |
| `core/.../CheckSystemStatusUseCase` | `status.check-timeout` | `${STATUS_CHECK_TIMEOUT:2s}` | `timeout` de cada `HealthCheckPort.ping()` |
| `core/.../ConsultasAlProveedor` | `tasas.reintento-tras-fallo` | `${TASAS_REINTENTO_TRAS_FALLO:1h}` | Espera tras un fallo del proveedor de tasas |
| `core/.../ReglasDelAlta` | `registro.admitidos.enabled` | `${REGISTRO_ADMITIDOS_ENABLED:true}` | Si el alta exige la lista de admitidos |
| `ia/.../AssistantUseCase` | `asistente.conversacion.vence` | `${ASISTENTE_CONVERSACION_VENCE:10m}` | Vigencia de la aclaración pendiente |

Hoy solo `AssistantUseCase` valida su valor (lanza `IllegalStateException` si no es mayor que cero).
Las otras arrancan con cualquier duración, incluida cero. Las cinco claves tienen default, así que en
Cloud Run solo falta una si alguien la borra del yaml; según `docs/despliegue.md`, el servicio no
define ninguna de las cinco variables y usa los defaults.

## Goals / Non-Goals

**Goals:** que `application/` no tenga `@Value`, que cada valor se valide en un solo lugar al
arrancar, y que las cinco clases usen el constructor de Lombok.

**Non-Goals:** los `@Value` de `infrastructure/` y cualquier cambio de clave o de default (ver
*Fuera de alcance* de `proposal.md`).

## Decisions

### 1. Los records viven en `<modulo>/application/config/`

`application/` ya depende de Spring (`@Service`, `@Component`), y el record lo consume solo esa capa.

Descartadas:
- `infrastructure/config/`: `application/` importaría de `infrastructure/`, la dependencia al revés
  que ArchUnit va a prohibir en FIN-185.
- Un record sin anotaciones en `domain/` y un `@Bean` que lo arme en `infrastructure/config/`: el
  dominio queda sin Spring, pero son dos clases por clave y la validación tendría que ir a mano o
  con anotaciones de Jakarta en el dominio. No compra nada que el dominio necesite: el dominio no
  lee ninguna de estas claves.

### 2. Un record por clase que lo consume, con el prefijo donde vive la clave

| Record | Prefijo | Componente | Restricciones |
|---|---|---|---|
| `core.application.config.SesionProperties` | `spring.security.jwt` | `Duration refreshExpiration` | `@NotNull`, mayor que cero |
| `core.application.config.StatusProperties` | `status` | `Duration checkTimeout` | `@NotNull`, mayor que cero |
| `core.application.config.TasasProperties` | `tasas` | `Duration reintentoTrasFallo` | `@NotNull`, cero o más |
| `core.application.config.AdmitidosProperties` | `registro.admitidos` | `Boolean enabled` | `@NotNull` |
| `ia.application.config.ConversacionProperties` | `asistente.conversacion` | `Duration vence` | `@NotNull`, mayor que cero |

Cada clase recibe solo lo que lee. El binder ignora las demás claves del prefijo (`tasas.proveedor`,
`spring.security.jwt.secret`…), que siguen leyéndose donde se leen hoy.

Descartado: un record por módulo (`CoreProperties` con las cuatro claves de `core`). Juntaría
prefijos sin relación y le daría a cada caso de uso configuración que no usa.

Nombres: vocabulario de negocio en español y el rol técnico en inglés con sufijo (decisión del epic
FIN-74, 26-10-2026). `StatusProperties` sigue el nombre de la clave y de `StatusController`.

### 3. Bean Validation con `@Validated`, y `@DurationMin` de Hibernate Validator para el rango

`@NotNull` de Jakarta y `org.hibernate.validator.constraints.time.DurationMin`
(`nanos = 1` para mayor que cero, `nanos = 0` para cero o más). Hibernate Validator ya está en el
classpath por `spring-boot-starter-validation`, y es la implementación que usan los DTOs.

Descartado: validar en el constructor compacto del record, como hoy en `AssistantUseCase`. El
criterio pide `@Validated`, y con él el error lo arma Spring con la clave, el valor y el motivo.

`enabled` es `Boolean`: con `boolean`, una clave que falta llega como `false` sin error, y abriría
el registro a cualquiera, lo contrario de lo que pide el default.

`reintento-tras-fallo` admite cero: significa no esperar tras un fallo, un valor razonable en
desarrollo. Uno negativo produce el mismo efecto y se rechaza solo por no tener sentido.

### 4. `@ConfigurationPropertiesScan` en `FinanceappBkApplication`

Una línea registra los cinco y los que vengan, y los slices (`@WebFluxTest`) la heredan de la
`@SpringBootConfiguration`, con los valores de `src/test/resources/application.yaml`.

Descartado: `@EnableConfigurationProperties({...})` en una configuración por módulo. Es más
explícito, pero un record nuevo que alguien olvide listar falla recién al arrancar y obliga a una
clase de configuración por módulo solo para eso.

### 5. Las clases vuelven a `@AllArgsConstructor`

Cada clase guarda el record en un campo `private final` y lee su componente donde hoy lee el
`Duration` o el `boolean`. `CheckSystemStatusUseCase` pierde el `List.copyOf(healthChecks)`: Spring
le inyecta una lista propia, y la copia defensiva no protege nada que pueda pasar. `AssistantUseCase`
pierde la validación de `vence` de su constructor; su test pasa a `ConversacionPropertiesTest`.

### 6. `AGENTS.md`

La regla de constructores (sección *Capas dentro de cada módulo*) dice hoy que el constructor
explícito va «con un `@Value`». Con el change, `application/` lee la configuración por record en
`application/config/` y `@Value` queda para `infrastructure/`. También la regla del yaml de test
(«toda propiedad nueva con `@Value` se replica ahí») vale para los records. Sin historia ni clave
de la tarea.

## Risks / Trade-offs

- [Un servicio con un plazo en cero deja de arrancar] → `docs/despliegue.md` dice que Cloud Run no
  define ninguna de las cinco variables; revertir es revertir el commit en `main`.
- [El texto del error de validación lo arma Spring y puede escribir el componente en camelCase
  (`checkTimeout`) en vez de la clave con guiones] → los tests aceptan cualquiera de las dos formas
  junto con el prefijo; lo que se exige es que el error permita ubicar la clave.
- [La imagen entrena el caché AOT arrancando la app] → los cinco records se resuelven de los
  defaults del yaml, sin conexión a nada; el `docker build` no necesita `-D` nuevos.
