# financeapp-bk

Backend de una app de finanzas personales: cuentas, gastos, ingresos y transferencias, compras a
cuotas, gastos recurrentes, gastos compartidos entre personas, varias monedas y reportes en PDF. Suma
un asistente con IA que registra movimientos desde texto, una nota de voz o la foto de un recibo, y un
bot de Telegram. API reactiva desplegada en Cloud Run contra PostgreSQL en Neon.

## Stack

| | |
|---|---|
| Lenguaje y framework | Java 25, Spring Boot 4.1 (WebFlux), Gradle con wrapper |
| Datos | R2DBC sobre PostgreSQL 18 (Neon en producción) |
| Seguridad | Spring Security: JWT con refresh tokens, login con Google, Basic para el alta y el login |
| Integraciones | Gemini (asistente), Telegram Bot API, JasperReports (PDF) |
| Pruebas | JUnit 5, `WebTestClient`, `StepVerifier`, ArchUnit, BlockHound, JaCoCo, Bruno |
| Entrega | Docker, GitHub Actions, Cloud Build, Artifact Registry, Cloud Run |

## Arquitectura

Hexagonal dentro de cada módulo. Los módulos son paquetes de un mismo proyecto de Gradle, y **ninguno
de negocio importa a otro**: lo que necesita lo declara como puerto de salida propio, y el adaptador
que lo cumple vive en `puente/`.

```mermaid
flowchart LR
    core["core<br/>finanzas"]
    ia["ia<br/>asistente"]
    telegram["telegram<br/>bot"]
    reportes["reportes<br/>PDF"]
    puente["puente<br/>adaptadores entre módulos"]
    compartido["compartido<br/>seguridad, errores, trazabilidad"]

    puente --> core & ia & telegram & reportes
    core & ia & telegram & reportes --> compartido
```

| Módulo | Qué tiene |
|---|---|
| `core` | Finanzas: todo lo que atiende al front |
| `ia` | El asistente: modelo de lenguaje, sus lecturas y su endpoint |
| `telegram` | El webhook y el cliente de la Bot API |
| `reportes` | Plantillas de JasperReports y sus endpoints |
| `compartido` | Errores, las tres cadenas de seguridad, trazabilidad, `Clock`, conexión R2DBC |
| `puente` | Adaptadores entre `ia`, `telegram`, `reportes` y `core`; solo traducen |

Dentro de cada módulo:

```
domain/          model, port/in, port/out, exceptions   ← sin Spring
application/     casos de uso                           ← implementan port/in, usan port/out
infrastructure/  adapter/in/web, adapter/out/persistence, config
```

Cada controlador depende de un solo puerto de entrada, nunca del caso de uso. **Estas reglas las hace
cumplir `ArquitecturaTest` (ArchUnit) en la suite**: un import entre módulos, Spring en `domain/` o
un controlador con dos puertos rompen el build.

Otras decisiones:

- **Seguridad en tres cadenas** sin rutas públicas: Basic compartido para `/auth/*` y `/status`, un
  secreto en cabecera para el webhook de Telegram y JWT para el resto. El decoder valida en cada
  request que la sesión siga abierta, así que el logout y el cambio de contraseña cortan los tokens
  ya emitidos. El login tiene límite de intentos por correo e IP.
- **Trazabilidad reactiva**: un `requestId` viaja en el contexto de Reactor y se copia al MDC en cada
  evento, porque en WebFlux el MDC no cruza hilos.
- **Errores con forma común** e idioma por petición.

Detalle y porqué: [docs/arquitectura.md](docs/arquitectura.md).

## Calidad

- **TDD**: el test se escribe primero y falla por la razón correcta.
- **Cobertura exigida**: JaCoCo pide 85 % de línea y 90 % de rama; `gradlew build` falla por debajo.
- **BlockHound** en toda la suite: una llamada bloqueante en un hilo de Reactor hace fallar el test.
- **Dos capas de pruebas**: la suite de JUnit no necesita base ni Docker, y una colección
  [Bruno](https://www.usebruno.com/) de unos 1500 requests corre contra la app y un PostgreSQL
  reales. Bruno cubre lo que los mocks no ven: el SQL de las vistas, los adapters R2DBC y el corte de
  mes por zona horaria. Al final comprueba que ninguna cuenta quede con el saldo descuadrado.
- **CI en cada PR**: GitHub Actions corre `./gradlew build` en cada PR a `dev` o `main` y en cada
  push a `dev`.

Cómo se corre la verificación contra la app real: [docs/verificacion.md](docs/verificacion.md).

## CI/CD

```mermaid
flowchart LR
    pr["PR a dev o main"] --> gha["GitHub Actions<br/>gradlew build"]
    main["push a main"] --> cb["Cloud Build"]
    cb --> img["Imagen Docker<br/>(gradlew build dentro)"]
    img --> ar["Artifact Registry"]
    ar --> run["Cloud Run"]
    run --> neon[("Neon<br/>PostgreSQL")]
```

`dev` es la rama de trabajo y `main` es producción. Cada push a `main` dispara Cloud Build, que
construye la imagen, la publica y la despliega. Un test rojo o la cobertura bajo el umbral no
producen imagen. La imagen es multi-stage, con el JDK 25 de Microsoft, una base distroless y caché
AOT entrenada en el build. Los secretos viven en Secret Manager y el despliegue solo cambia la
imagen.

Detalle: [docs/despliegue.md](docs/despliegue.md).

## Correrlo en local

Requisitos: JDK 25 y PostgreSQL 18. Docker solo para construir la imagen.

```powershell
# 1. Base local "financeapp": esquema, semillas y datos de prueba
psql -U postgres -d financeapp -f docs/database/schema.sql
psql -U postgres -d financeapp -f docs/database/seed.sql
psql -U postgres -d financeapp -f docs/database/cargar-datos-local.sql

# 2. src/main/resources/application-local.yaml (no se versiona) con las claves de
#    docs/arquitectura.md#configuración-local

# 3. Arrancar con el perfil local
$env:SPRING_PROFILES_ACTIVE = 'local'; .\gradlew.bat bootRun

# Suite completa con el umbral de cobertura (no necesita base ni Docker)
.\gradlew.bat build

# La imagen, desde la raíz
docker build -f deployment/Dockerfile -t financeapp-bk .
```

En Linux o macOS, `./gradlew` en lugar de `.\gradlew.bat`. La API cuelga de `/api`. Los endpoints
están documentados en [docs/api/](docs/api/) y el modelo de datos en
[docs/database/modelo-datos.md](docs/database/modelo-datos.md).

## Desarrollo guiado por especificaciones con agentes de IA

El proyecto se construye con agentes de código (Claude Code y Antigravity) sobre un flujo
spec-driven con [OpenSpec](https://github.com/Fission-AI/OpenSpec):

1. Cada tarea sale de un issue de Jira.
2. Se escribe un *change* con la propuesta, el delta de la spec con sus escenarios, el diseño y las
   tareas.
3. Yo reviso y apruebo cada change: sin esa aprobación no se escribe código.
4. Un subagente implementa por tramos con TDD, y otro corre la verificación (Gradle y Bruno) y
   reporta los conteos.
5. El change se archiva en la misma rama: el PR lleva juntos el código, la spec actualizada y el
   porqué.

[`openspec/specs/`](openspec/specs/) describe lo que el sistema hace hoy, por capacidad, y
[`openspec/changes/archive/`](openspec/changes/archive/) guarda cada cambio con su diseño. Las reglas
que siguen los agentes están en [AGENTS.md](AGENTS.md) y en [`.claude/`](.claude/).

## Autor

Diseñado y desarrollado por Oscar Zambrano. Las decisiones de arquitectura, el diseño de cada cambio
y su revisión son míos; los agentes implementan bajo ese proceso.
[LinkedIn](https://www.linkedin.com/in/oscarzambrano)

## Licencia

[MIT](LICENSE)
