## Context

`build.gradle` fija el toolchain en Java 25 sin plugin de resolución (`settings.gradle` solo tiene
`rootProject.name`), así que Gradle usa el JDK que encuentra en la máquina: en el runner, el que
instale `setup-java`. El wrapper es Gradle 9.7.1. La suite no necesita Docker ni base, y
`CloudRunConfigTest` lee el `application.yaml` de `main` del disco, sin variables. `gradlew` está en
git como `100644`; el `Dockerfile` lo compensa con `chmod +x`. `.gitattributes` fija LF, así que el
runner ve el `gradlew` que corre en Linux.

El repo es privado en el plan gratuito de GitHub: los minutos de Actions cuentan contra la cuota
mensual y la protección de rama no está disponible.

## Goals / Non-Goals

**Goals:** un check por PR a `dev` y `main` que corra `./gradlew build` como Cloud Build, sin
secretos, con caché de Gradle que de verdad se reutilice.

**Non-Goals:** desplegar, correr Bruno, proteger ramas, cambiar el flujo de entrega.

## Decisions

### La forma del workflow del front

Mismo archivo (`verificacion.yml`), mismo `name: Verificación`, mismo job `verificacion`,
`permissions: contents: read` y `concurrency` con `cancel-in-progress`. Un solo job: `gradlew build`
ya encadena compilar, testear, el reporte y la verificación de cobertura, y partirlo repetiría la
compilación.

### JDK 25 de Microsoft con `actions/setup-java@v6`

`distribution: microsoft`, `java-version: 25`: el mismo Java que compila la imagen
(`mcr.microsoft.com/openjdk/jdk:25-ubuntu`), decisión de `docs/despliegue.md`. Así un rojo en el
check y uno en Cloud Build salen del mismo JDK.

Descartado: Temurin u otra distribución, que sería otra variable entre el check y el despliegue.

### Caché con `gradle/actions/setup-gradle@v6`, escrita desde `dev`

`setup-gradle` guarda la caché de dependencias, del wrapper y de la configuración, y la restaura
antes de `./gradlew build`. GitHub solo deja a un PR leer la caché de su propia ref, de su rama base
y de la rama por defecto; la que escribe un PR queda en `refs/pull/<n>/merge` y ningún otro PR la ve.
Como aquí cada PR se mergea en el acto, con un trigger solo de `pull_request` casi todas las
corridas serían en frío.

Por eso el workflow corre también en el `push` a `dev`, y esa corrida es la única que escribe:
`cache-read-only: ${{ github.ref != 'refs/heads/dev' }}`. Los PRs a `dev` leen la caché de su base.
Esa corrida, además, verifica `dev` tal como quedó después del merge.

Descartado: solo `pull_request` con `cache-read-only: false`, que escribe una caché por PR que
nadie más lee. Descartado también: `setup-java` con `cache: gradle`, que tiene la misma limitación
de refs y no cachea la configuración de Gradle.

Los PRs de `dev` a `main` leen la caché de `main`, que no existe: corren en frío. Son pocos
(promociones) y no justifican otro trigger.

### `concurrency` por PR o por rama

`group: verificacion-${{ github.event.pull_request.number || github.ref }}`: el número del PR para
`pull_request` (como el front) y la ref para el push a `dev`, que en el front no existe. Con solo el
número, todos los push a `dev` caerían en el grupo `verificacion-` y se cancelarían con cualquier
otro de ese grupo.

### `timeout-minutes: 20`

El default de GitHub es 360 minutos. Un request colgado como el de FIN-142 consumiría la cuota
entera; Cloud Build tiene su propio tope de 30 minutos (`timeout: 1800s`). La suite tarda unos pocos
minutos en local.

### El bit de ejecución de `gradlew` en git

`git update-index --chmod=+x gradlew`: queda corregido para cualquier checkout de Linux o macOS, no
solo para el workflow. El `chmod +x` del `Dockerfile` queda como está: el contexto del build no
siempre sale de git.

Descartado: un `chmod +x gradlew` en el workflow, que dejaría el defecto en el repo.

### Sin test que relea el workflow

Un test que parseara el YAML repetiría el archivo línea por línea. La prueba del workflow es su
corrida: el check en verde del PR que lo trae, igual que en FIN-179.

## Risks / Trade-offs

- [Una corrida extra por merge a `dev`] → es la que hace útil la caché, y además verifica `dev`
  después del merge. Si los minutos aprietan, se quita el `push` y se acepta la caché fría.
- [El check no es obligatorio] → queda visible en el PR; el plan gratuito no permite protección de
  rama en un repo privado.
- [Un test lento en el runner] → el diagnóstico de FIN-143 sale igual en el log de Actions
  (`[diagnostico FIN-143]`), y `docs/despliegue.md` dice cómo leerlo.
