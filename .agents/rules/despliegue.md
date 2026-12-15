---
trigger: model_decision
description: "Despliegue. Leer antes de leer o editar: deployment/**, .dockerignore, .github/workflows/**, docs/despliegue.md."
---
<!-- Espejo de .claude/rules/despliegue.md: al editar la regla en el repo, actualiza también esta copia en el mismo commit (sync.ps1 estado marca si difieren). -->

# Despliegue

Rama de trabajo `dev`; **`main` es producción**: cada push a `main` dispara Cloud Build, que construye
con `deployment/Dockerfile` y despliega ([docs/despliegue.md](../../docs/despliegue.md)). **El despliegue
solo cambia la imagen**: variables, secretos y escalado viven en el servicio, y un cambio de
configuración se hace allí y se anota en `docs/despliegue.md`. Revertir es revertir el commit en
`main`. Cada PR a `dev` y `main` corre `./gradlew build` en GitHub Actions, sin secretos ni base;
Bruno sigue corriéndose en local.

- El contexto del build es la **raíz**. El `.dockerignore` es una lista de lo permitido: un archivo
  nuevo que el build necesite fuera de ella se agrega ahí, o el `COPY` falla
  ([La imagen](../../docs/despliegue.md#la-imagen)).
- La compilación corre `./gradlew build`: un test rojo o la cobertura bajo el umbral no producen
  imagen.
- La imagen usa el Java de Microsoft, por decisión: no la cambies por tamaño. La distroless **no
  tiene shell**; se inspecciona con `docker export`.
- El caché AOT se entrena arrancando la app sin base: un bean que se conecte durante el refresh rompe
  o cuelga el build.
