# Contexto de build: la raiz del repo, no esta carpeta. Es lo que usa el disparador de Cloud Run
# (docker build -f deployment/Dockerfile .) y lo que filtra el .dockerignore de la raiz.
#   docker build -f deployment/Dockerfile -t financeapp-bk .
#
# Java de Microsoft (mcr.microsoft.com/openjdk) en las dos etapas, decision del usuario del
# 26-09-2026: recibe parches con frecuencia. No hay imagen solo-JRE, asi que el runtime es la
# distroless: sin shell ni gestor de paquetes, pero con el JDK completo.
#
# La etapa final entrena un cache AOT (JEP 483/514/515, FIN-20) para acortar el arranque en frio
# de Cloud Run. Ver "La imagen" en docs/despliegue.md.

FROM mcr.microsoft.com/openjdk/jdk:25-ubuntu@sha256:3cac84ec3486658eff36f023939049bd62a9baec29699623cc6560f6ceb1e297 AS build
WORKDIR /workspace

COPY gradlew build.gradle settings.gradle ./
COPY gradle gradle
RUN chmod +x gradlew && ./gradlew dependencies --no-daemon --quiet > /dev/null

# build y no solo bootJar: corre la suite y el umbral de JaCoCo, asi que un test rojo o la
# cobertura por debajo del minimo no producen imagen y el disparador no despliega.
COPY src src
RUN ./gradlew build --no-daemon

# Por capas: las dependencias no cambian entre commits, y Artifact Registry guarda cada capa una
# sola vez (el plan gratuito da 0,5 GB). Sin --launcher: el cache AOT solo admite jars en el
# classpath, y el JarLauncher carga BOOT-INF/classes como directorio. Asi queda app.jar con un
# Class-Path hacia lib/, y la capa spring-boot-loader queda vacia.
RUN cp "$(ls build/libs/*.jar | grep -v -- '-plain.jar')" app.jar \
    && java -Djarmode=tools -jar app.jar extract --layers --destination extracted

# Librerias que la distroless no trae y JasperReports necesita: AWT mide el texto con
# libfontmanager.so del JDK, que enlaza libfreetype.so.6 (FIN-209, decision 10). Azure Linux 3.0 es
# la base de la que sale la distroless, asi que la libc coincide. Esta etapa no llega a la imagen:
# la final copia solo las .so.
FROM mcr.microsoft.com/azurelinux/base/core:3.0@sha256:3d80808f5246bec33b0ba1c13c11ae5639fb322520b4781a8ca8e061e3817cf9 AS librerias-fuentes
RUN tdnf install -y freetype && tdnf clean all

FROM mcr.microsoft.com/openjdk/jdk:25-distroless@sha256:c20e7473c306368ab27d0362606594f252404a848e8d65898a00fc15faeb3c9b
WORKDIR /app

# freetype y sus dependencias que la distroless no tiene (libz y libc ya estan). Se copian con el
# nombre del soname, que es el que busca el enlazador en /usr/lib.
COPY --from=librerias-fuentes /usr/lib/libfreetype.so.6 /usr/lib/libpng16.so.16 \
     /usr/lib/libbz2.so.1.0 /usr/lib/libbrotlidec.so.1 /usr/lib/libbrotlicommon.so.1 /usr/lib/

# Sin fontconfig ni fuentes, AWT falla con "Fontconfig head is null": este archivo minimo le dice
# que no busque ninguna (-Dsun.awt.fontconfig, en el RUN de entrenamiento y en el ENTRYPOINT).
COPY deployment/fontconfig.properties ./fontconfig.properties

COPY --from=build /workspace/extracted/dependencies/ ./
COPY --from=build /workspace/extracted/snapshot-dependencies/ ./
COPY --from=build /workspace/extracted/application/ ./

# El yaml no trae default y sin perfil la app no arranca: la imagen fija prod, y el servicio lo puede sobrescribir.
ENV SPRING_PROFILES_ACTIVE=prod

# Entrenamiento del cache: arranca el contexto y sale al terminar el refresh, antes de abrir el
# puerto. Va en esta etapa y no en la de compilacion porque el cache solo vale con la misma build
# del JDK que lo usa; si no coincide, la JVM lo ignora sin avisar.
# Los secretos van como -D de mentira y no como ENV: un ENV quedaria en la imagen, y un secreto que
# faltara en el servicio arrancaria con el valor falso en vez de fallar (FA-53). Todo placeholder
# sin default de application.yaml tiene que estar aqui. Sin chequeo de base y con un host al que no
# hay nada escuchando: Cloud Build no tiene acceso a Neon.
# Los flags de la JVM son los mismos del ENTRYPOINT: si difieren, la JVM puede descartar el cache.
RUN ["java", "-XX:AOTCacheOutput=app.aot", \
     "-XX:MaxRAMPercentage=75", "--enable-native-access=ALL-UNNAMED", \
     "-Dsun.awt.fontconfig=/app/fontconfig.properties", \
     "-Dspring.context.exit=onRefresh", \
     "-Dstartup.db-check.enabled=false", \
     "-DDB_HOST=127.0.0.1", "-DDB_PORT=1", \
     "-DDB_USERNAME=entrenamiento", "-DDB_PASSWORD=entrenamiento", \
     "-DJWT_SECRET=entrenamiento-entrenamiento-entrenamiento", \
     "-DBASIC_USERNAME=entrenamiento", "-DBASIC_PASSWORD=entrenamiento-entrenamiento-entrenamiento", \
     "-DCORS_ALLOWED_ORIGINS=http://localhost", \
     "-DGEMINI_API_KEY=entrenamiento", "-DGEMINI_MODEL=entrenamiento", \
     "-DGOOGLE_CLIENT_ID=entrenamiento", \
     "-DTELEGRAM_BOT_TOKEN=entrenamiento", \
     "-DTELEGRAM_BOT_USERNAME=entrenamiento_bot", \
     "-DTELEGRAM_WEBHOOK_SECRET=entrenamiento-entrenamiento-entrenamiento", \
     "-jar", "app.jar"]

# Sin shell no se puede crear un usuario: 'app' (uid 101) ya viene en la imagen distroless.
USER app

# Cloud Run inyecta PORT y application.yaml lo lee; 8080 es el valor que usa si no llega.
EXPOSE 8080

ENTRYPOINT ["java", "-XX:AOTCache=app.aot", "-XX:MaxRAMPercentage=75", "--enable-native-access=ALL-UNNAMED", "-Dsun.awt.fontconfig=/app/fontconfig.properties", "-jar", "app.jar"]
