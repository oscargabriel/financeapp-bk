## Origen

FIN-180, del epic FIN-74 (Calidad y mantenimiento). Aplica su decisión del 26-10-2026: los PRs a
`dev` y `main` corren la verificación en GitHub Actions, y Cloud Build sigue desplegando solo desde
`main`. Es la contraparte de FIN-179, que dejó el mismo check en el front
(`financeapp-fr/.github/workflows/verificacion.yml`).

## Why

`deployment/cloudbuild.yaml` corre la suite solo en cada push a `main`, dentro del `docker build`.
Un PR a `dev` no deja ningún check: que `gradlew build` esté en verde —tests y umbral de cobertura—
depende de que alguien lo haya corrido en local antes del merge, y un rojo se descubre recién al
promover a `main`, cuando ya no produce imagen.

## What Changes

- Un workflow nuevo, `.github/workflows/verificacion.yml`, con el mismo nombre y la misma forma que
  el del front: un job `verificacion` que hace checkout, instala el JDK 25 de Microsoft
  (`actions/setup-java`), prepara Gradle con su caché (`gradle/actions/setup-gradle`) y corre
  `./gradlew build`. Un test rojo o la cobertura bajo 85 % de línea o 90 % de rama hacen fallar el
  paso y el check.
- Corre en cada `pull_request` hacia `dev` y `main`, y también en el push a `dev`: esa corrida es la
  que guarda la caché de Gradle que leen los PRs siguientes (ver `design.md`).
- No usa secretos ni variables, y no llega a Neon: la suite no necesita base
  (`src/test/resources/application.yaml` apunta a `localhost:65535` a propósito).
- `gradlew` pasa a `100755` en el índice de git: hoy está como `100644` y en el runner de Linux
  `./gradlew` daría `Permission denied`.
- `docs/despliegue.md`, sección *Pipeline*: el check del PR junto al disparador de Cloud Build.
- `AGENTS.md`, sección *Despliegue*: una línea que dice que cada PR corre `gradlew build` en GitHub
  Actions y que Bruno sigue siendo local, igual que el `AGENTS.md` del front tras FIN-179.

El criterio «tests de la capa que toca» no aplica como test nuevo: el change no toca código de
`src/`. Lo cubre la suite existente, que es lo que el workflow corre, y el check en verde del PR que
trae el workflow.

## Capabilities

### New Capabilities

Ninguna.

### Modified Capabilities

Ninguna: es herramienta de verificación, no comportamiento del sistema (`skip_specs: true`).

## Fuera de alcance

- Cloud Build: `deployment/cloudbuild.yaml`, el `Dockerfile` y el disparador no cambian, y el
  despliegue sigue saliendo solo de `main`.
- Correr la colección Bruno en Actions: necesita Postgres con `test-data.sql` y la app levantada con
  los stubs; si se quiere, es una tarea nueva del tablero.
- Hacer el check obligatorio con protección de rama: es configuración del repo en GitHub, del
  usuario (y en un repo privado del plan gratuito, GitHub no la ofrece).
- Que el paso 8 de `tareas-jira` espere el check antes del merge: la configuración de agentes se
  mantiene desde la raíz `1-finanzas`. Este change sí espera el check de su propio PR.
- Subir los reportes de tests o de JaCoCo como artefacto del job.

## Impact

- Archivo nuevo: `.github/workflows/verificacion.yml`.
- Modo de `gradlew` en git (`100644` → `100755`), sin cambio de contenido.
- `docs/despliegue.md` (*Pipeline*) y `AGENTS.md` (*Despliegue*).
- Minutos de GitHub Actions: una corrida por push a un PR y una por merge a `dev`.
- Ningún cambio en `src/`, `build.gradle`, `bruno/` ni `deployment/`.
