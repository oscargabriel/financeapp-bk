# Proposal

Origen: FIN-20 (migrada de Notion, FA-54), del epic FIN-13 *Despliegue y operación*.

## Why

Cloud Run escala a 0, así que la primera petición después de un rato sin uso espera el arranque
completo de la JVM. En FA-45 la imagen tardó entre 9,9 y 12,1 s en arrancar con `--cpus 1 --memory 512m`.
Java 25 trae el caché AOT (JEP 483, 514 y 515): si se entrena durante el `docker build`, las clases
llegan cargadas y enlazadas, y la JVM no las procesa en cada arranque.

## What Changes

- `deployment/Dockerfile`:
  - extrae el jar sin `--launcher`: el caché AOT exige un classpath hecho solo de jars, y el
    `JarLauncher` carga `BOOT-INF/classes` como directorio;
  - entrena el caché en un `RUN` de la etapa final con `-XX:AOTCacheOutput` y
    `-Dspring.context.exit=onRefresh`, con secretos de mentira, sin el chequeo de la base y con un host
    al que no hay nada escuchando;
  - el `ENTRYPOINT` pasa a `java -XX:AOTCache=app.aot … -jar app.jar`.
- `docs/despliegue.md`: una sección sobre la imagen con las mediciones antes y después (arranque con
  `--cpus 1 --memory 512m` y tamaño comprimido frente a los 158,5 MB de FA-45) y lo que hay que
  mantener del entrenamiento.
- `AGENTS.md`, sección *Despliegue*: el entrenamiento arranca el contexto durante el build. Un
  placeholder nuevo sin default va también en el `RUN` de entrenamiento, y un bean que se conecte a
  algo durante el refresh rompe el build.

Sin cambio de comportamiento del API: `skip_specs: true`.

Las decisiones del epic no acotan esta tarea: tratan de cómo se recrea Neon, qué lleva una promoción
y cómo se verifica producción (`GET /api/status`, 18-10-2026). Esta tarea no despliega: el cambio
llega a Cloud Run con la siguiente promoción.

## Capabilities

### New Capabilities

Ninguna.

### Modified Capabilities

Ninguna.

## Impact

- `deployment/Dockerfile`, `docs/despliegue.md`, `AGENTS.md`.
- La imagen crece con el caché (decenas de MB sin comprimir), y esa capa cambia en cada commit.
  Artifact Registry guarda una sola versión dentro de los 0,5 GB gratuitos, y Cloud Run descarga la
  imagen en cada arranque en frío: el tamaño se mide junto con el tiempo.
- `docker build` ahora arranca la app una vez (unos segundos más de Cloud Build).

## Fuera de alcance

- Entrenar con tráfico real (peticiones durante el entrenamiento) para aprovechar más el perfilado
  de JEP 515: exige una base durante el build, y el criterio lo prohíbe.
- Imágenes nativas (GraalVM) o CRaC.
- Cambiar el mínimo de instancias de Cloud Run para evitar el arranque en frío.
- Desplegar: va con la siguiente promoción de `dev` a `main`.
