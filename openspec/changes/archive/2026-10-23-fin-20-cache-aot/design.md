# Design

## Context

`deployment/Dockerfile` compila en `jdk:25-ubuntu` y corre en `jdk:25-distroless`, que no tiene
shell. Hoy extrae el jar con `--layers --launcher` y arranca con `JarLauncher`. La app aborta al
arrancar sin `SPRING_PROFILES_ACTIVE`, sin los secretos de `application.yaml` que no tienen default,
o si `DatabaseStartupCheck` (un `SmartInitializingSingleton`, corre durante el refresh) no consigue
un `SELECT 1`.

## Goals / Non-Goals

**Goals:** que el caché se genere en cada `docker build` sin red hacia Neon, y medir si acorta el
arranque sin inflar demasiado la imagen.

**Non-Goals:** entrenar con peticiones al API; cambiar el JDK o la imagen base.

## Decisions

### El entrenamiento corre en la etapa final, no en la de compilación

El caché solo sirve con la misma build del JDK y el mismo classpath con que se creó. Si no coinciden,
la JVM lo ignora sin fallar. `jdk:25-ubuntu` y `jdk:25-distroless` son etiquetas distintas que no
garantizan la misma build. Por eso el entrenamiento va en un `RUN` de la etapa distroless, sobre los
mismos archivos de `/app` que usa el `ENTRYPOINT`. El criterio pide generarlo «en la etapa de build»:
se entiende como durante `docker build`, no en la etapa de compilación del `Dockerfile`.

Se descartó entrenar en la etapa `build` y copiar el `app.aot`: arriesga un caché que se ignora en
silencio cuando una de las dos imágenes se actualiza.

### Configuración del entrenamiento por propiedades de sistema

La distroless no tiene shell, así que el `RUN` va en forma exec, sin `VAR=x` en línea. Los valores
se pasan como `-D`: Spring resuelve `${DB_USERNAME}` también desde las propiedades de sistema. Van
los secretos sin default, con valores que pasen las validaciones de arranque (`JWT_SECRET` de 32 bytes
o más, `TELEGRAM_WEBHOOK_SECRET` de 32 a 256 caracteres de `A-Za-z0-9_-`), y además
`-Dstartup.db-check.enabled=false` y `DB_HOST=127.0.0.1` con `DB_PORT=1`. Así nada intenta conectarse
y, si algo lo intentara, no habría a dónde. Cloud Build tampoco tiene credenciales de Neon. El perfil
`prod` lo da el `ENV` que la imagen ya fija, que se mueve antes del `RUN`.

Se descartó un `ENV` con los valores de mentira: quedaría en la imagen, y un secreto que faltara en
el servicio arrancaría con el valor falso en vez de fallar, que es lo que buscó FA-53.

### Salir en el refresh

`-Dspring.context.exit=onRefresh` termina la JVM al acabar el refresh del contexto, antes de arrancar
los `SmartLifecycle` (Netty no abre el puerto). Es el entrenamiento que documenta Spring Boot. Cubre
la carga de clases del arranque, que es lo que pesa en un arranque en frío.

### Jar extraído sin `--launcher`

El caché no admite directorios en el classpath. `extract --layers` sin `--launcher` deja `app.jar`
con un `Class-Path` hacia `lib/`. Las capas se conservan: `dependencies/` sigue siendo una capa que no
cambia entre commits. `app.aot` es una capa nueva que sí cambia en cada commit.

## Risks / Trade-offs

- [Un placeholder nuevo sin default rompe el build] → `AGENTS.md` lo dice junto a la lista de
  secretos sin default. El fallo es seguro: sin imagen no hay despliegue.
- [Un bean nuevo que se conecte a la red durante el refresh se cuelga o falla en el build] → se
  documenta en `AGENTS.md`. Los clientes de Gemini, Google, Telegram y las tasas de hoy son
  perezosos.
- [El caché se ignora en silencio en Cloud Run (otra cantidad de CPU o memoria, otro GC)] → la
  medición corre con `--cpus 1 --memory 512m`, como el servicio, y una corrida con
  `-XX:AOTMode=on`, que falla si el caché no se puede usar.
- [La imagen más grande tarda más en descargarse en cada arranque en frío] → se mide el tamaño
  comprimido. Si el arranque no mejora o la imagen crece más de lo que se gana, se reporta y el usuario
  decide si se queda antes de entregar.

## Migration Plan

Llega a Cloud Run con la siguiente promoción a `main`. Para revertir, se revierte el commit: el
`Dockerfile` anterior no depende de nada que cambie aquí.
