# Tasks

## 1. Fijación de imágenes Docker y Cloud Build

Skills: ninguna.

- [x] 1.1 Crear `src/test/java/com/oscargabriel/financeapp/compartido/infrastructure/config/SupplyChainConfigTest.java` con `assumeTrue` para omitirse dentro de `docker build` y añadir los tests RED para imágenes por `@sha256:` en `deployment/Dockerfile` (`dockerfileFijaTodasLasImagenesBasePorDigest`) y `deployment/cloudbuild.yaml` (`cloudBuildFijaTodasLasImagenesPorDigest`), cubriendo el riesgo de supply chain y pipeline de despliegue. Verificar con `.\gradlew.bat test --tests "*SupplyChainConfigTest"` (en rojo antes de editar los archivos).
- [x] 1.2 Resolver los digests `@sha256:` multi-arquitectura (manifest list / OCI index) y fijar las tres instrucciones `FROM` en `deployment/Dockerfile` (`mcr.microsoft.com/openjdk/jdk:25-ubuntu`, `mcr.microsoft.com/azurelinux/base/core:3.0`, `mcr.microsoft.com/openjdk/jdk:25-distroless`) conservando el tag antes del digest, y las imágenes de los pasos `imagen`, `publicar` (`gcr.io/cloud-builders/docker`) y `desplegar` (`gcr.io/google.com/cloudsdktool/cloud-sdk:slim`) en `deployment/cloudbuild.yaml`. Verificar con `.\gradlew.bat test --tests "*SupplyChainConfigTest"` en verde (cubre `## Riesgo`: supply chain y pipeline de CI y despliegue).

## 2. Fijación de GitHub Actions, job de Trivy y Dependabot

Skills: ninguna.

- [x] 2.1 Añadir en `src/test/java/com/oscargabriel/financeapp/compartido/infrastructure/config/SupplyChainConfigTest.java` los tests RED para: todas las `uses:` de `.github/workflows/verificacion.yml` fijadas a commit SHA de 40 caracteres hexadecimales con comentario de versión (`workflowFijaTodasLasActionsPorCommitShaConComentario`), job de Trivy en `.github/workflows/verificacion.yml` con `aquasecurity/trivy-action`, `severity: CRITICAL,HIGH`, `ignore-unfixed: true`, `exit-code: '1'` y compilación previa de `bootJar` (`workflowIncluyeJobTrivyConSeveridadEIgnoreUnfixed`), y configuración de `.github/dependabot.yml` para `github-actions` en `/` y `docker` en `/deployment` apuntando a `dev` sin `gradle` (`dependabotConfiguraGithubActionsYDockerSinGradle`). Verificar con `.\gradlew.bat test --tests "*SupplyChainConfigTest"` (en rojo).
- [x] 2.2 Resolver los commit SHA reales (`<tag>^{}`) y actualizar `.github/workflows/verificacion.yml`: fijar `actions/checkout`, `actions/setup-java` y `gradle/actions/setup-gradle` por commit SHA con comentario `# v...`, y añadir el job `seguridad` con `./gradlew bootJar` (`cache-read-only: true`) y `aquasecurity/trivy-action@<sha> # <versión>` configurado con `scan-type: fs`, `scan-ref: build/libs`, `scanners: vuln`, `severity: CRITICAL,HIGH`, `ignore-unfixed: true` y `exit-code: '1'`. Verificar con `.\gradlew.bat test --tests "*SupplyChainConfigTest.workflow*"` en verde (cubre `## Riesgo`: supply chain y pipeline de CI y despliegue).
- [x] 2.3 Crear `.github/dependabot.yml` (`version: 2`) con los ecosistemas `github-actions` (`directory: "/"`) y `docker` (`directory: "/deployment"`), ambos con `target-branch: "dev"` y `schedule.interval: "weekly"`, sin Gradle Dependency Locking. Verificar con `.\gradlew.bat test --tests "*SupplyChainConfigTest.dependabot*"` en verde.
- [x] 2.4 Actualizar `docs/despliegue.md` (sección *Pipeline*, junto a la descripción de `.github/workflows/verificacion.yml`) para documentar la fijación por SHA/digest, el job de Trivy (`CRITICAL,HIGH`, `ignore-unfixed: true`) y Dependabot (`github-actions` y `docker` hacia `dev`). Verificar lectura coherente con `deployment/Dockerfile`, `deployment/cloudbuild.yaml`, `.github/workflows/verificacion.yml` y `.github/dependabot.yml`.

## 3. Verificación

Skills: ninguna.

- [x] 3.1 Correr la verificación completa (`gradlew build` y `bru run` mediante el flujo de `verificar`) y confirmar todos los tests, cobertura y requests de Bruno en verde con los conteos reales.
- [x] 3.2 Al abrir el PR a `dev`, confirmar que los jobs de `.github/workflows/verificacion.yml` (`verificacion` y `seguridad` con Trivy) terminan en verde en GitHub Actions.
