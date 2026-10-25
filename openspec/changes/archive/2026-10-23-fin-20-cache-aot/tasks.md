# Tasks

Sin código Java ni requests de Bruno: los criterios se cubren con `docker build`, `docker run` y
las mediciones de 1.1 y 1.4. Las corridas usan un archivo de variables en el scratchpad de la sesión,
fuera del repo, con los placeholders sin default de `application.yaml` (`DB_USERNAME`, `DB_PASSWORD`,
`JWT_SECRET`, `BASIC_USERNAME`, `BASIC_PASSWORD`, `CORS_ALLOWED_ORIGINS`, `GEMINI_API_KEY`,
`GEMINI_MODEL`, `GOOGLE_CLIENT_ID`, `TELEGRAM_BOT_TOKEN`, `TELEGRAM_WEBHOOK_SECRET`). Para medir, la
base es la local (`DB_HOST=host.docker.internal`, `DB_SSL_MODE=disable`, credenciales de
`application-local.yaml`). Para 1.5, la conexión es la de Neon de `application-prod.yaml`. Los
valores no se imprimen en el chat.

## 1. Imagen con caché AOT

Skills: ninguna de la tabla.

- [x] 1.1 Medir la imagen actual antes de tocar el `Dockerfile`: `docker build -f deployment/Dockerfile -t financeapp-bk:antes .`.
  Después, tres `docker run --rm --cpus 1 --memory 512m --env-file <scratchpad>/local.env -p 8080:8080 financeapp-bk:antes`,
  anotando el `process running for` de la línea `Started FinanceappBkApplication` de cada uno. El
  tamaño comprimido sale de `docker save financeapp-bk:antes | gzip -c | wc -c`, y se anota el método
  porque FA-45 no dejó cómo midió sus 158,5 MB.
- [x] 1.2 `deployment/Dockerfile`:
  - extraer sin `--launcher` (`java -Djarmode=tools -jar app.jar extract --layers --destination extracted`);
  - dejar los cuatro `COPY` de capas como están;
  - mover `ENV SPRING_PROFILES_ACTIVE=prod` antes del entrenamiento;
  - `RUN` en forma exec, antes de `USER app`:
    `java -XX:AOTCacheOutput=app.aot -Dspring.context.exit=onRefresh -Dstartup.db-check.enabled=false -DDB_HOST=127.0.0.1 -DDB_PORT=1`,
    más un `-D` por cada placeholder sin default de la lista de arriba (`JWT_SECRET` de 32 bytes o
    más, `TELEGRAM_WEBHOOK_SECRET` de 32 a 256 caracteres de `A-Za-z0-9_-`), los mismos
    `-XX:MaxRAMPercentage=75 --enable-native-access=ALL-UNNAMED` del `ENTRYPOINT` y `-jar app.jar`;
  - `ENTRYPOINT ["java", "-XX:AOTCache=app.aot", "-XX:MaxRAMPercentage=75", "--enable-native-access=ALL-UNNAMED", "-jar", "app.jar"]`;
  - actualizar los comentarios de cabecera y de extracción con el porqué (classpath de jars,
    entrenamiento en la etapa final por la build del JDK, sin `ENV` de mentira por FA-53).

  Se verifica con 1.3.
- [x] 1.3 `docker build -f deployment/Dockerfile -t financeapp-bk:aot .` en verde. En el log del `RUN`
  de entrenamiento no tiene que aparecer ningún intento de conexión R2DBC ni HTTP. `app.aot` tiene que
  estar en `/app`: `docker create` y después `docker export <id> | tar -t | grep app.aot`, porque la
  distroless no tiene shell.
- [x] 1.4 Medir la imagen nueva igual que en 1.1: tres arranques y el tamaño comprimido. Una corrida
  más con `-e JAVA_TOOL_OPTIONS=-XX:AOTMode=on`, que tiene que arrancar: con `on`, la JVM aborta si
  no puede usar el caché con 1 CPU y 512 MB. **Si el arranque no mejora, o la imagen crece más de lo
  que se gana, parar y reportar al usuario antes del grupo 2.**
- [x] 1.5 `docker run` de `financeapp-bk:aot` contra Neon (`--env-file <scratchpad>/neon.env`) y
  `GET http://localhost:8080/api/status` con la Basic: 200 con `status` `UP`. Se apaga el contenedor
  al terminar.

## 2. Documentación

Skills: ninguna de la tabla.

- [x] 2.1 `docs/despliegue.md`: subsección `### La imagen` dentro de `## Pipeline`, antes de
  `### Artifact Registry`, con el caché AOT, cómo se entrena, la tabla antes y después (arranque con
  `--cpus 1 --memory 512m` y tamaño comprimido, con el método) y cómo comprobar que se usa
  (`AOTMode=on`). En `### Escalado`, una línea hacia esa subsección junto al arranque en frío. Se
  verifica releyendo el diff.
- [x] 2.2 `AGENTS.md`: en *Configuración y arranque*, tras la lista de secretos sin default, que un
  placeholder nuevo sin default se agrega también al `RUN` de entrenamiento de
  `deployment/Dockerfile`, o el build falla. En *Despliegue*, un punto sobre el caché AOT: se entrena
  en la etapa final con `spring.context.exit=onRefresh`, un bean que se conecte a algo durante el
  refresh rompe el build, y el jar se extrae sin `--launcher`. Se verifica releyendo el diff.

## 3. Verificación

- [x] 3.1 `.\gradlew.bat build` y `bru run . -r --env local` (skill `verificar`), con los conteos
  reales. Ninguno de los dos ejercita el `Dockerfile`: confirman que el resto sigue en verde.
