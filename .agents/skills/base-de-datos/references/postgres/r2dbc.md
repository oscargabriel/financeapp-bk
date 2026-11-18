# PostgreSQL desde Spring con R2DBC

Para proyectos Spring WebFlux que acceden a PostgreSQL con `r2dbc-postgresql`.

## Conexión

```yaml
spring:
  r2dbc:
    url: r2dbc:postgresql://${DB_HOST:localhost}:${DB_PORT:5432}/${DB_NAME}?sslMode=${DB_SSL_MODE:require}
    username: ${DB_USERNAME}
    password: ${DB_PASSWORD}
    pool:
      enabled: true
      initial-size: 1
      max-size: 10
```

- Credenciales y host solo desde variables de entorno; el `application.yaml` versionado lleva los
  placeholders.
- `sslMode=require` por defecto: los hostings gestionados suelen rechazar conexiones sin TLS. En
  local se baja con la variable, no cambiando el default.
- **Tamaño del pool**: `max-size` × número máximo de instancias de la app tiene que caber, con
  margen, en el `max_connections` del plan. Con R2DBC pocas conexiones atienden muchas peticiones
  concurrentes. Si sube el máximo de instancias, rehacer la cuenta y dejarla escrita junto al
  valor.
- `initial-size` bajo si la plataforma escala a cero: el arranque en frío no abre conexiones de
  más.

## `search_path` por bean, no por URL

Con un esquema propio (no `public`), el `search_path` se fija en un bean, no con `?schema=` en la
URL. Algunos hostings (p. ej. Neon) descartan el parámetro de arranque `search_path` que el driver
envía por `?schema=`, pero respetan `options=-c search_path=...`, como `PGOPTIONS` en `psql`. La
URL no puede llevar ese valor: el driver parte las opciones por `=` y el valor contiene uno.

```java
@Configuration
public class R2dbcSearchPathConfig {

    private static final Option<Map<String, String>> OPTIONS = Option.valueOf("options");

    @Bean
    public ConnectionFactoryOptionsBuilderCustomizer searchPath() {
        Map<String, String> opciones = new LinkedHashMap<>();
        opciones.put("options", "-c search_path=<esquema>");
        return builder -> builder.option(OPTIONS, opciones);
    }
}
```

`ConnectionFactoryOptionsBuilderCustomizer` está en `org.springframework.boot.r2dbc.autoconfigure`
en Spring Boot 4 y en `org.springframework.boot.autoconfigure.r2dbc` en Boot 3. El driver
reemplaza su mapa de opciones con el del bean, así que un `?schema=` en la URL queda sin efecto:
el bean es el único lugar que decide el esquema, y conviene un test unitario que lo fije.

Alternativa si el rol es exclusivo de la aplicación: `ALTER ROLE <rol_app> SET search_path =
<esquema>;`. Queda en la base y no en el código, y hay que repetirlo en cada ambiente.

## Tipos en Java

| PostgreSQL | Java |
|---|---|
| `UUID` | `java.util.UUID` |
| `NUMERIC(p,s)` | `BigDecimal` |
| `TIMESTAMPTZ` | `OffsetDateTime` o `Instant` |
| `DATE` | `LocalDate` |
| `VARCHAR` + `CHECK` | `String`, o un `enum` de Java que Spring Data R2DBC escribe por su nombre |

Por eso los enums van como `VARCHAR` + `CHECK` (`convenciones.md`): un `ENUM` nativo exige
registrar un códec en el driver.

**Constraint reconocido por nombre**: si el adaptador traduce una violación concreta (único de
email → 409), la identifica por el nombre del constraint que trae el error del driver. Ese nombre
queda comentado en el DDL (`naming.md`) y el adaptador tiene un test que lo fija.

## Tests de persistencia: decisión del proyecto

Hay dos caminos válidos. Lo que diga el `AGENTS.md` del proyecto manda; si ya eligió uno, no se
introduce el otro sin cambiar esa decisión. Si no eligió, se pregunta.

**A. Testcontainers en la suite.** `@DataR2dbcTest` con un `PostgreSQLContainer` (`@Container` y,
desde Boot 3.1, `@ServiceConnection`). El contenedor carga **el mismo DDL del proyecto**
(`withInitScript`, o un `ConnectionFactoryInitializer` que ejecute `schema.sql`), no una copia
paralela que derive. Gana: la consulta se prueba en cada build. Cuesta: Docker en cada máquina y
en CI, y builds más lentos.

**B. Verificación fuera de la suite.** Ningún test necesita base ni Docker: la configuración de
test apunta R2DBC a un puerto inalcanzable (`localhost:65535`) para que cualquier test que intente
hablar con la base falle por diseño. Los adaptadores se verifican con una colección de API (Bruno,
Postman) contra PostgreSQL real, con un escenario de datos que se carga con `psql` y es
re-ejecutable. Gana: suite rápida y sin infraestructura. Cuesta: **un cambio de esquema no rompe
la suite, rompe la colección**, y solo si alguien la corre; así que se corre tras cada cambio de
esquema.

En B, si el `application.yaml` de test reemplaza por completo al de `main` en el classpath, toda
propiedad nueva que un bean exija con `@Value` se replica ahí o el contexto no levanta.

Con cualquiera de los dos, la lógica de negocio se prueba en dominio y aplicación sin base, y la
estructura de los tests reactivos (StepVerifier, slices) es la de la skill de testing del
proyecto, si existe.
