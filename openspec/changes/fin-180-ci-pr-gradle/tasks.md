## 1. Workflow de verificación

- [x] 1.1 `git update-index --chmod=+x gradlew`: el modo pasa de `100644` a `100755`, sin cambio de contenido. Se verifica con `git ls-files -s gradlew` (`100755`) y con el paso `./gradlew build` del check (3.2).
- [x] 1.2 Crear `.github/workflows/verificacion.yml` (carpeta nueva; `.github/modernize/` no se toca):
  - `name: Verificación`; `on.pull_request.branches: [dev, main]` y `on.push.branches: [dev]`.
  - `permissions: contents: read`; `concurrency` con `group: verificacion-${{ github.event.pull_request.number || github.ref }}` y `cancel-in-progress: true`.
  - Un job `verificacion` en `ubuntu-latest` con `timeout-minutes: 20`.
  - Pasos, cada uno con `name`: `actions/checkout@v7`; `actions/setup-java@v6` con `distribution: microsoft` y `java-version: 25`; `gradle/actions/setup-gradle@v6` con `cache-read-only: ${{ github.ref != 'refs/heads/dev' }}`; `./gradlew build`.
  - Ninguna referencia a `secrets.` ni `vars.`, ni variables de base o de Neon (criterio «no usa secretos ni intenta llegar a Neon»).
  - Se verifica en el grupo 3 (check del PR), no con un test que relea el YAML (`design.md`).

## 2. Documentación

- [x] 2.1 `docs/despliegue.md`, sección *Pipeline* (línea 308, el párrafo «`deployment/cloudbuild.yaml` lo ejecuta un disparador…»): agregar a continuación que cada PR a `dev` y `main`, y cada push a `dev`, corre `./gradlew build` en GitHub Actions (`.github/workflows/verificacion.yml`) con el JDK 25 de Microsoft, sin secretos ni base; que no publica ni despliega; que la caché de Gradle la escribe solo la corrida de `dev`; y que el diagnóstico de *Un test rojo en Cloud Build* se lee igual en el log del job. Se verifica leyendo el párrafo junto al del disparador.
- [x] 2.2 `AGENTS.md`, sección *Despliegue* (línea 267, «Rama de trabajo `dev`; **`main` es producción**…»): agregar que cada PR a `dev` y `main` corre `./gradlew build` en GitHub Actions, sin secretos ni base, y que Bruno sigue corriéndose en local. Sin historia ni clave de la tarea. Se verifica leyendo la sección.

## 3. Verificación

- [x] 3.1 En local: `.\gradlew.bat build` y `pwsh -NoProfile -File .claude/scripts/verificar-bruno.ps1 -RecargarDatos`, en verde, con los conteos reales (criterio «`gradlew build` y `bru run` en verde»; el change no toca `src/` ni `bruno/`).
- [ ] 3.2 Al entregar, antes del merge: `gh pr checks <n> --watch` sobre el PR a `dev` que trae el workflow, con el check `verificacion` en verde y el log mostrando `./gradlew build` con `BUILD SUCCESSFUL` (criterios del workflow, del JDK 25 con caché y de que el check corre en el PR). Si falla, se corrige en la rama y se vuelve a esperar; no se mergea en rojo.
- [ ] 3.3 Tras el merge: la corrida del push a `dev` en verde (`gh run list --workflow verificacion.yml --branch dev --limit 1`) y su log de `setup-gradle` guardando la caché. Comprobar que no se disparó un build de Cloud Build (`deployment/cloudbuild.yaml` sin cambios en el diff; criterio «Cloud Build no cambia»).
