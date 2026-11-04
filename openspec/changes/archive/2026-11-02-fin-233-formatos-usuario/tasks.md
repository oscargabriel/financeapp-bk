# Tasks

No hay `design.md`: el modelo y el contrato vienen decididos en FIN-233, y la implementación sigue el
patrón de `language` sin alternativas que decidir. Los nombres de abajo aplican ese patrón.

Catálogo de esta implementación:

- Enums de `core/domain/model/`, como `Language`, con `code()` y `of(String)` sin distinguir mayúsculas:
  - `DateFormat`: `DMY("dmy")`, `MDY("mdy")`, `ISO("iso")`, `DMY_TEXT("dmy-text")`.
  - `NumberFormat`: `DOT_COMMA("dot-comma")`, `COMMA_DOT("comma-dot")`, y además
    `forLanguage(Language)`: `COMMA_DOT` si es `EN`, `DOT_COMMA` si no.
- Los dos campos van justo después de `language` en todo record posicional.

## 1. Esquema

Skills: `base-de-datos`. **Riesgo ítem 1 del issue (`schema.sql` y `update/`)**: lo cubren la comparación
de 1.3 y `bruno/users/formatos-*` en los grupos 2 y 3, que escriben y leen las columnas reales.

- [x] 1.1 `docs/database/schema.sql`, tabla `finance.users`: agregar `date_format VARCHAR(10) NOT NULL DEFAULT 'dmy'` y `number_format VARCHAR(10) NOT NULL DEFAULT 'dot-comma'` tras `language`, `ck_users_date_format` (`dmy`, `mdy`, `iso`, `dmy-text`) y `ck_users_number_format` (`dot-comma`, `comma-dot`) tras `ck_users_language`, y un `COMMENT ON COLUMN` por columna. Se verifica con 1.3.
- [x] 1.2 Crear `docs/database/update/20261102_01_formatos_del_usuario.sql`, con la forma de `20261027_01_idioma_del_usuario.sql`: encabezado que diga que los usuarios existentes quedan en los valores por defecto, que modifica tablas (**REINICIA LOS DATOS DE LA BASE LOCAL**, correr `cargar-datos-local.sql`), que en producción va **antes** de desplegar la app de FIN-233 y que mientras la app siga en pruebas no se aplica en Neon, y rollback. Mismo `ALTER`, `CHECK` y `COMMENT` que 1.1. Se verifica con 1.3.
- [x] 1.3 Correr *Comprobar que `schema.sql` y `update/` no han divergido* de `docs/database/modelo-datos.md` y verificar que salga sin diferencias. Aplicar el update a la base local y correr `psql -U postgres -d financeapp -f docs/database/cargar-datos-local.sql`; verificar con `\d finance.users` que estén las dos columnas y los dos `CHECK`.
- [x] 1.4 `docs/database/modelo-datos.md`: agregar `varchar date_format` y `varchar number_format` al bloque `users` del diagrama, y una sección *Formatos del usuario* tras *Idioma del usuario* con los valores, los valores por defecto sin migrar a nadie, por qué no hay tabla de catálogo o de preferencias, de dónde salen en el alta y el enlace al update. Se verifica leyendo que el enlace resuelva a 1.2.

## 2. Leer los formatos en el perfil

Skills: `java-architect`, `bruno-cli`.

- [x] 2.1 Escribir antes y ver fallar: en `bruno/users/ver-perfil.yml` agregar `dateFormat` y `numberFormat` a las claves exactas y un test de `dmy` y `dot-comma` sin `Accept-Language`; crear `bruno/users/formatos-alta-es.yml` (seq 65, `POST /auth/register` con `Accept-Language: es-CO,es;q=0.9`, `firstName` `Formatos`, correo `formatos-<timestamp>@bruno.local`), `formatos-login.yml` (seq 66, guarda `tokenFormatos`), `formatos-perfil-inicial.yml` (seq 67, `language` `es`, `dmy`, `dot-comma`) y `formatos-perfil-sembrado.yml` (seq 81, `GET` con `tokenCortesia` de `prueba@`: usuario sembrado sin formatos, `dmy` y `dot-comma`). Agregar el párrafo de los `formatos-*` al `docs` de `bruno/users/folder.yml`. Se verifica con `verificar-bruno.ps1 -RecargarDatos -Objetivo users`.
- [x] 2.2 Crear `DateFormat` y `NumberFormat` en `core/domain/model/`; claves `error.formato-fecha.no-admitido` y `error.formato-numero.no-admitido` en `messages.properties` y `messages_en.properties`. Se verifica con `DateFormatTest` y `NumberFormatTest`, en el mismo paquete y con la forma de `LanguageTest`, más `forLanguage` en los dos idiomas.
- [x] 2.3 Agregar los dos campos a `UserProfile` y a `UserProfileResponse` (`from`, con `code()`, y su javadoc). `UserUseCase.aplicar` los copia de `actual` por ahora. Actualizar los constructores en `UserMother` (`unPerfil`, `unPerfilEnIngles`, `unPerfilDeGoogle`, `unPerfilConTelegram`, los cuatro con `DMY` y `DOT_COMMA`), `InstallmentPurchaseUseCaseTest:561`, `RecurrenceUseCaseTest:603`, `SeriesAlDiaTest:70` y `UserUseCaseTest:142`; agregar `UserMother.unPerfilConFormatos()` (`ISO`, `COMMA_DOT`). Se verifica en `UserControllerTest`: claves de `containsOnlyKeys` extendidas, y `elPerfilTraeLosFormatos` y `desvincularTraeLosFormatos` con `unPerfilConFormatos()`.
- [x] 2.4 `UserR2dbcAdapter`: agregar `date_format, number_format` a `PERFIL_ACTIVO` y `PERFIL_GUARDADO`, y leerlos con `DateFormat.of` y `NumberFormat.of` en `perfil(Row)`. Se verifica con los requests de 2.1 en verde (los `*R2dbcAdapter` no tienen test de suite).
- [x] 2.5 `docs/api/usuarios.md`, `GET /api/users/me`: agregar los dos campos al JSON de ejemplo y un párrafo con cada valor y su patrón, que nunca vienen en `null`, que el API sigue enviando fechas y montos igual, y que también vienen en `PATCH` y `DELETE /users/me/telegram`. Se verifica contrastando contra `## Contrato` del issue.

## 3. Cambiar los formatos con el parche

Skills: `java-architect`, `bruno-cli`.

- [x] 3.1 Escribir antes y ver fallar: `bruno/users/formatos-fecha-mdy.yml` (seq 68), `formatos-fecha-dmy-text.yml` (69), `formatos-solo-fecha.yml` (70, `"ISO"` → `iso`, con `dot-comma` y `es`), `formatos-solo-numeros.yml` (71, `"Comma-Dot"` → `comma-dot`, con `iso` y `es`), `formatos-categorias-sin-renombrar.yml` (72, `GET /categories` con `Otros gastos` y `Otros ingresos`), `formatos-fecha-invalida.yml` (73, `{"firstName": "Otro", "dateFormat": "ymd"}`: un error en `dateFormat`), `formatos-numero-invalido.yml` (74, `"dot"`: un error en `numberFormat`), `formatos-en-blanco.yml` (75, `{"dateFormat": "  ", "numberFormat": " comma-dot "}`: un error en cada campo, comparando por contenido), `formatos-perfil-tras-rechazo.yml` (76, nombre `Formatos` de siempre, `iso`, `comma-dot`), `formatos-cambiar-idioma.yml` (77, `{"language": "en"}`: `en`, `iso`, `comma-dot`), `formatos-desvincular-telegram.yml` (78, `DELETE /users/me/telegram`: 200 con `iso` y `comma-dot`), `formatos-sin-credenciales.yml` (79, 401 en `authorization`) y `formatos-con-basic.yml` (80, 401 con `WWW-Authenticate: Bearer`). Se verifica con `verificar-bruno.ps1 -RecargarDatos -Objetivo users`.
- [x] 3.2 `Formatos`: agregar `FORMATO_FECHA = "^(?:(?i:dmy|mdy|iso|dmy-text)|\\s*)$"` y `FORMATO_NUMERO = "^(?:(?i:dot-comma|comma-dot)|\\s*)$"`, que aceptan el blanco como `IDIOMA`. `UpdateUserProfileRequest`: agregar `dateFormat` y `numberFormat` tras `language`, con `NO_EN_BLANCO` y su `Pattern`, e incluirlos en `sinCambios()`. Claves `error.validacion.formato-fecha`, `error.validacion.formato-fecha-en-blanco`, `error.validacion.formato-numero` y `error.validacion.formato-numero-en-blanco` en `messages.properties` y `messages_en.properties`, en el tono de las de idioma. Se verifica en `UpdateUserProfileRequestTest`: cada valor del catálogo y otra caja válidos, los no admitidos, vacío, solo espacios y con espacios con un único error en su campo, y `sinCambios()` falso con cada uno. Actualizar todos los constructores de ese test.
- [x] 3.3 `UpdateUserProfileCommand`: agregar los dos campos tras `language`, y pasarlos en `UpdateUserProfileRequest.toCommand()`: 3.2 y 3.3 compilan juntas. Actualizar `UserUseCaseTest` (`192`, `409`, `424`, `529`, `537`, `547`, `551`), `UserControllerTest` (`153`, `184`, `200`) y `UsersIT:95`. Se verifica en `UserControllerTest`: `unFormatoSoloLlegaAlCasoDeUsoYElPatchLoDevuelve`, y `unFormatoDeFechaNoAdmitidoEsUn400EnDateFormatSinLlamarAlCasoDeUso` y su par de `numberFormat`.
- [x] 3.4 `UserUseCase.aplicar`: `command.dateFormat() == null ? actual.dateFormat() : DateFormat.of(command.dateFormat())`, y lo mismo con `numberFormat`. Se verifica en `UserUseCaseTest` con el test primero: `soloElFormatoDeFechaLoGuardaYConservaElRestoDelPerfil`, `soloElFormatoDeNumerosLoGuardaYConservaElRestoDelPerfil`, `losFormatosSeGuardanEnMinusculas`, `cambiarElIdiomaNoCambiaLosFormatos`, y `cambiarUnFormatoNoRenombraLasCategorias` (`updateProfile(…, false)`).
- [x] 3.5 `UserR2dbcAdapter.ACTUALIZAR_PERFIL` y `updateProfile`: agregar `date_format = :dateFormat` y `number_format = :numberFormat`, con `bind` de `code()`. Se verifica con los requests de 3.1 en verde.
- [x] 3.6 `docs/api/usuarios.md`, `PATCH /api/users/me`: dos filas en la tabla del parche, la frase de los campos que solos son un parche válido, un apartado *Cambiar los formatos* (no renombra categorías, cambiar el idioma no los cambia) y la fila de errores de cada campo. `docs/api/contrato-api.md`: filas de `GET` y `PATCH /api/users/me` con los formatos. Se verifica contrastando contra `## Contrato` del issue.
- [x] 3.7 Replicar en `bruno-personal/perfil/` sin ejecutarlo: crear `cambiar-formatos.yml`, con la forma de `cambiar-idioma.yml` y el siguiente `seq` libre, con `{"dateFormat": "dmy", "numberFormat": "dot-comma"}`. Se verifica leyendo el archivo: está fuera de git y apunta a Neon.

## 4. Formatos iniciales en las altas

Skills: `java-architect`, `bruno-cli`.

- [x] 4.1 Escribir antes y ver fallar: `bruno/users/idioma-perfil-en.yml` con `dmy` y `comma-dot`; `bruno/auth-google/registro-ingles-perfil.yml` con `dmy` y `comma-dot`; `bruno/auth-google/registro-perfil.yml` (sin cabecera) con `dmy` y `dot-comma`; `Accept-Language: es` en `bruno/auth-google/registro-sin-zona.yml`, y `es`, `dmy` y `dot-comma` en `registro-sin-zona-perfil.yml`. Mientras no exista 4.2, los dos de `comma-dot` fallan porque la base deja `dot-comma`. Se verifica con `verificar-bruno.ps1 -RecargarDatos -Objetivo users` y `-Objetivo auth-google`.
- [x] 4.2 `User`: agregar `dateFormat` y `numberFormat` tras `language`. `AuthUseCase.nuevoUsuario` y `nuevoUsuarioDeGoogle`: `DateFormat.DMY` y `NumberFormat.forLanguage(idioma)`. Actualizar `AuthControllerTest:121` y `:714`. Se verifica en `AuthUseCaseTest` con el test primero: `altaEnInglesQuedaEnDmyYCommaDot`, `altaEnEspanolQuedaEnDmyYDotComma` y los dos pares de `googleRegister`, leyendo el `User` de `usuarioGuardado`.
- [x] 4.3 `UserR2dbcAdapter.INSERTAR_USUARIO` e `insertarUsuario`: agregar `date_format` y `number_format`, con `bind` de `code()`. Se verifica con los requests de 4.1 en verde.
- [x] 4.4 `docs/api/auth.md`: en `POST /api/auth/register` y `POST /api/auth/google/register`, los formatos iniciales (`dmy`, y `comma-dot` si el idioma es `en`, `dot-comma` si no), que luego son independientes del idioma y que la respuesta no cambia. `docs/api/contrato-api.md`: filas de las dos altas con los formatos. Se verifica contrastando contra `## Contrato` del issue.

## 5. Verificación

- [x] 5.1 Correr `gradlew build`: suite y cobertura en verde, con los conteos reales.
- [x] 5.2 Correr la colección completa con `verificar-bruno.ps1 -RecargarDatos` (`bru run . -r --env local` contra la app de la rama), en verde y con los conteos reales.

## Workflow follow-up

- Archivar en la misma rama, antes del PR.
- El PR destaca que el update reinicia los datos locales, y lleva `Riesgo: ítem 1`.
