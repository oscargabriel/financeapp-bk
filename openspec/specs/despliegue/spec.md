# despliegue Specification

## Purpose

Define los controles de cadena de suministro del pipeline de verificación continua y despliegue de `financeapp-bk`: fijación inmutable de acciones e imágenes, escaneo automático de vulnerabilidades en CI y actualizaciones periódicas con Dependabot.

## Requirements

### Requirement: GitHub Actions fijadas por commit SHA
Every GitHub Action referenced in `.github/workflows/verificacion.yml` MUST be pinned to a full 40-character hexadecimal commit SHA followed by a version comment.

#### Scenario: Todas las acciones del workflow usan commit SHA con comentario
- **WHEN** se inspeccionan todas las declaraciones `uses:` en `.github/workflows/verificacion.yml`
- **THEN** cada referencia cumple el formato `<owner>/<repo>@<40-hex-sha> # <versión>` y ninguna referencia usa un tag mutable sin SHA

### Requirement: Imágenes Docker fijadas por digest
Every base image in `deployment/Dockerfile` and every builder image in `deployment/cloudbuild.yaml` MUST be pinned by an immutable `@sha256:` digest.

#### Scenario: Imágenes base en el Dockerfile fijadas por digest
- **WHEN** se inspeccionan todas las instrucciones `FROM` en `deployment/Dockerfile`
- **THEN** cada imagen incluye un digest `@sha256:` de 64 caracteres hexadecimales

#### Scenario: Imágenes de pasos en Cloud Build fijadas por digest
- **WHEN** se inspeccionan todos los pasos en `deployment/cloudbuild.yaml`
- **THEN** cada campo `name:` de cada paso incluye un digest `@sha256:` de 64 caracteres hexadecimales

### Requirement: Escaneo de vulnerabilidades con Trivy en CI
The CI workflow in `.github/workflows/verificacion.yml` SHALL include a Trivy vulnerability scanning job configured with `severity: CRITICAL,HIGH` and `ignore-unfixed: true` that fails the workflow when fixed vulnerabilities of those severities are found.

#### Scenario: Job de Trivy configurado en el workflow de verificación
- **WHEN** se ejecuta `.github/workflows/verificacion.yml` en un PR hacia `dev` o `main`, o en un push a `dev`
- **THEN** se ejecuta el job de escaneo con `aquasecurity/trivy-action` (fijada por commit SHA) sobre las dependencias empaquetadas del proyecto con `severity: CRITICAL,HIGH`, `ignore-unfixed: true` y `exit-code: '1'`

#### Scenario: Dependencia con vulnerabilidad crítica o alta con parche
- **WHEN** Trivy detecta al menos una vulnerabilidad de severidad `CRITICAL` o `HIGH` con versión corregida disponible
- **THEN** el job de escaneo falla con código de salida distinto de cero y bloquea el estado verde del CI

#### Scenario: Vulnerabilidad sin parche disponible
- **WHEN** Trivy detecta únicamente vulnerabilidades sin corrección publicada
- **THEN** `ignore-unfixed: true` las omite y el job de escaneo finaliza en verde

### Requirement: Configuración de Dependabot para GitHub Actions y Docker
The repository SHALL include `.github/dependabot.yml` configured for the `github-actions` and `docker` ecosystems, without enabling Gradle Dependency Locking.

#### Scenario: Ecosistemas declarados en Dependabot
- **WHEN** se inspecciona `.github/dependabot.yml`
- **THEN** declara actualizaciones para `github-actions` en `/` y para `docker` en `/deployment`, apuntando a la rama `dev`, y no declara el ecosistema `gradle` ni archivos de bloqueo de Gradle
