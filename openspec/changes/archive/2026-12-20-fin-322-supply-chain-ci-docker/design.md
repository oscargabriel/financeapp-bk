# Design

## Context

Ver `proposal.md` para la motivación y las decisiones de FIN-13.

Restricciones técnicas actuales del repo:
- `.github/workflows/verificacion.yml` corre `./gradlew build` en PRs a `dev`/`main` y push a `dev`, con `permissions: contents: read`.
- El proyecto no usa `gradle.lockfile` (decisión de FIN-13 del 15-12-2026: sin Gradle Dependency Locking).
- `deployment/Dockerfile` usa tres imágenes base (`mcr.microsoft.com/openjdk/jdk:25-ubuntu`, `mcr.microsoft.com/azurelinux/base/core:3.0`, `mcr.microsoft.com/openjdk/jdk:25-distroless`) y ejecuta `./gradlew build --no-daemon` en su etapa `build`.
- `.dockerignore` es una allowlist estricta que solo incluye `gradlew`, `gradle/`, `build.gradle`, `settings.gradle`, `src/` y `deployment/fontconfig.properties`.
- `deployment/cloudbuild.yaml` usa `gcr.io/cloud-builders/docker` (dos pasos) y `gcr.io/google.com/cloudsdktool/cloud-sdk:slim` (un paso).
- La rama de trabajo es `dev` y cada push a `main` dispara despliegue a producción en Cloud Build.

## Goals / Non-Goals

**Goals:**
- Garantizar inmutabilidad por digest/SHA en todas las acciones de CI y todas las imágenes Docker/Cloud Build.
- Hacer que Trivy escanee realmente las dependencias Java resueltas del proyecto pese a no tener `gradle.lockfile`.
- Configurar Dependabot para mantener actualizados los digests de `github-actions` y `docker` sin tocar `main` directamente.
- Cubrir las invariantes de configuración con un test JUnit que corra en `gradlew build` (local y CI) sin romper el `docker build`.

**Non-Goals:**
- Reemplazar o duplicar el job `verificacion` (`./gradlew build`) dentro de Docker.
- Habilitar Gradle Dependency Locking o subir resultados SARIF a GitHub Code Scanning.

## Decisions

### 1. Escaneo de Trivy sobre `build/libs` tras `./gradlew bootJar`
- **Decisión:** El job `seguridad` en `.github/workflows/verificacion.yml` compila `./gradlew bootJar` (reutilizando la caché de Gradle en modo solo lectura: `cache-read-only: true`) y ejecuta `aquasecurity/trivy-action` con `scan-type: fs`, `scan-ref: build/libs`, `scanners: vuln`, `severity: CRITICAL,HIGH`, `ignore-unfixed: true` y `exit-code: '1'`.
- **Alternativas descartadas:**
  - `trivy fs .` sin compilar ni `gradle.lockfile`: Trivy no resuelve grafos transitivos de `build.gradle` sin lockfile, por lo que reportaría cero librerías Java y daría una falsa sensación de cobertura.
  - Construir `deployment/Dockerfile` en CI y usar `scan-type: image`: `deployment/Dockerfile` ejecuta `./gradlew build --no-daemon` en su etapa `build`, duplicando el tiempo de suite y descargando las tres imágenes base en cada PR.
  - Añadir el plugin de CycloneDX a `build.gradle`: introduce una nueva dependencia de build innecesaria cuando `bootJar` ya contiene el grafo exacto de JARs empaquetados para producción.

### 2. Conservar el tag junto al `@sha256:` y usar el digest de manifest list
- **Decisión:** Fijar las imágenes en `deployment/Dockerfile` con el formato `<repo>:<tag>@sha256:<digest>` usando el digest del manifest list / OCI image index multi-arquitectura (obtenido con `docker buildx imagetools inspect` o la API del registry). En `deployment/cloudbuild.yaml`, usar `gcr.io/cloud-builders/docker@sha256:<digest>` y `gcr.io/google.com/cloudsdktool/cloud-sdk:slim@sha256:<digest>`.
- **Alternativas descartadas:**
  - Digest sin tag (`mcr.microsoft.com/openjdk/jdk@sha256:...`): Dependabot no puede inferir qué tag seguir (`25-ubuntu` vs `25-distroless`) y deja de abrir PRs de actualización.
  - Digest de una sola arquitectura (`linux/amd64`): rompe builds locales en máquinas ARM64 y diverge de cómo Dependabot actualiza las referencias multi-arch.

### 3. Commit SHA de `<tag>^{}` en GitHub Actions
- **Decisión:** Resolver el commit SHA real (dereferenciando tags anotados con `git ls-remote --tags` o la API de GitHub) para `actions/checkout`, `actions/setup-java`, `gradle/actions/setup-gradle` y `aquasecurity/trivy-action`, dejando el comentario `# vX.Y.Z` en la misma línea.
- **Alternativas descartadas:**
  - Usar el SHA del objeto tag anotado: GitHub Actions rechaza o falla al resolver un tag object SHA cuando espera un commit SHA.

### 4. Dependabot apuntando a `target-branch: "dev"` y `directory: "/deployment"`
- **Decisión:** `.github/dependabot.yml` declara `version: 2` con dos entradas (`github-actions` en `/` y `docker` en `/deployment`), ambas con `schedule.interval: "weekly"` y `target-branch: "dev"`.
- **Alternativas descartadas:**
  - `directory: "/"` para `docker`: Dependabot no encontraría `deployment/Dockerfile`.
  - Omitir `target-branch`: si la rama por defecto del repositorio en GitHub es `main`, Dependabot abriría PRs directos a producción saltándose `dev`.

### 5. Test de invariantes `SupplyChainConfigTest` compatible con `.dockerignore`
- **Decisión:** Añadir `SupplyChainConfigTest` en `src/test/java/com/oscargabriel/financeapp/compartido/infrastructure/config/` (junto a `CloudRunConfigTest`), leyendo los archivos del repo desde disco y usando `Assumptions.assumeTrue(Files.exists(Path.of(".github/workflows/verificacion.yml")))` para omitirse limpiamente cuando `./gradlew build` corre dentro de `deployment/Dockerfile` (donde `.dockerignore` excluye `.github/` y `deployment/`).
- **Alternativas descartadas:**
  - Añadir `.github/` y `deployment/Dockerfile` a `.dockerignore`: invalidaría la caché de capas de Docker cada vez que cambie CI o `cloudbuild.yaml`, sin ser necesarios para compilar el JAR.
  - No escribir test JUnit: dejaría sin protección automática contra regresiones (alguien reintroduciendo `@v7` o un `FROM` sin digest) en `gradlew build` local y en CI.

## Risks / Trade-offs

- **Vulnerabilidad `CRITICAL`/`HIGH` ya presente en dependencias actuales al activar Trivy** → Al abrir el PR, el CI ejecutará el job `seguridad` real; si detecta un CVE existente con parche, se deberá actualizar la dependencia o reportarlo antes del merge.
- **Digests de `cloudbuild.yaml` fuera de Dependabot** → Dependabot no actualiza `deployment/cloudbuild.yaml`; sus digests quedan fijados y se renuevan manualmente cuando haga falta actualizar `cloud-builders/docker` o `cloud-sdk:slim`.
- **Caché de Gradle en el job `seguridad`** → Al usar `cache-read-only: true`, la primera corrida en frío antes de un push a `dev` descarga dependencias; sigue siendo más rápida y ligera que ejecutar la suite completa dos veces.
