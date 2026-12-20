# Proposal

Origen: issue **FIN-322** (epic **FIN-13**, *Despliegue y operación*).

Aplica la decisión de `## Decisiones` de FIN-13 (15-12-2026): *Supply chain en `financeapp-bk`: GitHub Actions fijadas por commit SHA con comentario de versión, imágenes Docker por `@sha256:`, job de Trivy en CI (`CRITICAL,HIGH`, `ignore-unfixed: true`) y `dependabot.yml` para `github-actions` y `docker`. Sin Gradle Dependency Locking.*

## Why

`.github/workflows/verificacion.yml`, `deployment/Dockerfile` y `deployment/cloudbuild.yaml` referencian acciones e imágenes mediante tags mutables, no existe escaneo automático de vulnerabilidades (CVEs) en CI ni configuración de Dependabot para mantener actualizadas las referencias fijadas. Un tag comprometido o una dependencia con CVE crítico podría entrar en el build o en la imagen de producción sin detectarse.

## What Changes

- Fijar todas las GitHub Actions de `.github/workflows/verificacion.yml` por commit SHA completo de 40 caracteres con comentario de versión legible.
- Fijar todas las imágenes base de `deployment/Dockerfile` y todos los pasos de `deployment/cloudbuild.yaml` por digest `@sha256:`.
- Añadir en `.github/workflows/verificacion.yml` un job de escaneo de vulnerabilidades con Trivy (`aquasecurity/trivy-action`, también fijada por commit SHA) configurado con `severity: CRITICAL,HIGH`, `ignore-unfixed: true` y fallo del job ante hallazgos, escaneando el `bootJar` compilado.
- Crear `.github/dependabot.yml` para los ecosistemas `github-actions` (en `/`) y `docker` (en `/deployment`), apuntando a la rama `dev`.
- Añadir `SupplyChainConfigTest` para verificar en `gradlew build` (en local y CI) las invariantes de fijación, Trivy y Dependabot.
- Actualizar `docs/despliegue.md` con la referencia al job de Trivy, la fijación por digest/SHA y Dependabot.

## Capabilities

### New Capabilities

- `despliegue`: Endurecimiento de la cadena de suministro del pipeline de CI y despliegue (fijación inmutable de acciones e imágenes, escaneo de vulnerabilidades con Trivy y actualizaciones automáticas con Dependabot).

### Modified Capabilities

(ninguna)

## Fuera de alcance

- Gradle Dependency Locking y el ecosistema `gradle` en Dependabot. Descartado al proponer: la decisión del epic FIN-13 (15-12-2026) excluye explícitamente Gradle Dependency Locking de este cambio.
- Construcción y escaneo de la imagen Docker completa dentro de GitHub Actions. Descartado al proponer: `deployment/Dockerfile` ejecuta `./gradlew build` internamente, por lo que construir la imagen en CI duplicaría la suite; Trivy escanea las dependencias Java resueltas en el `bootJar`.
- Subida de reportes SARIF a GitHub Code Scanning (`security-events: write`). Descartado al proponer: mantener `permissions: contents: read` en el workflow reduce permisos y el fallo directo del job (`exit-code: '1'`) bloquea el PR con el detalle en los logs.
- Actualización automática de los digests en `deployment/cloudbuild.yaml` mediante Dependabot. Descartado al proponer: el ecosistema `docker` de Dependabot solo soporta archivos `Dockerfile`, no pipelines de Cloud Build.

## Impact

- CI: `.github/workflows/verificacion.yml`, `.github/dependabot.yml`.
- Despliegue: `deployment/Dockerfile`, `deployment/cloudbuild.yaml`, `docs/despliegue.md`.
- Tests: `src/test/java/com/oscargabriel/financeapp/compartido/infrastructure/config/SupplyChainConfigTest.java`.
- Sin cambios en el API HTTP, el esquema de base de datos ni el comportamiento en tiempo de ejecución de la aplicación.
