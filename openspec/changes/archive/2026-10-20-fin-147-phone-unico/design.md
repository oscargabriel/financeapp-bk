# Design

## Context

El correo es único con `ux_users_email` y con una consulta previa en el caso de uso
(`ReglasDelAlta.emailDisponible`, `UserUseCase.autorizarCorreo`). La consulta da el orden de los
errores; el índice corta la carrera entre la consulta y el `INSERT` o el `UPDATE`, y
`UserR2dbcAdapter.comoConflicto` traduce **cualquier** `DataIntegrityViolationException` del alta y del
perfil al 409 de correo. Con un segundo índice único en la misma tabla, esa traducción tiene que saber
cuál saltó.

`org.postgresql:r2dbc-postgresql` está como `runtimeOnly` en `build.gradle`: el código no ve sus
tipos de error, que son los que traen el nombre de la restricción.

## Goals / Non-Goals

**Goals:** el 409 de celular en el alta y en el perfil, el mismo con o sin carrera, y el bot sin el
caso del teléfono de dos usuarios.

**Non-Goals:** limpiar duplicados en Neon (la base se recrea); cambiar el formato del celular.

## Decisions

### 1. El 409 de celular lo da el índice, sin consulta previa

El alta y el parche no preguntan antes si el celular está libre: el `INSERT` o el `UPDATE` choca con
`ux_users_phone` y el adapter lo traduce. Así el caso normal y el de dos peticiones simultáneas son el
mismo camino, y `bruno/` lo ejercita en cada corrida: el criterio de la carrera queda verificado sin
reproducir una carrera. El orden de la spec sale solo, porque la escritura es el último paso del alta
(después del correo repetido) y del parche (después de la tasa).

Descartado: copiar el patrón del correo (`existsByPhoneForOtherUser` más el índice). Agrega una
consulta por alta y por parche, y deja la traducción del índice como un camino que ni la suite ni
Bruno ejercitan, igual que hoy el del correo. La consulta previa del correo sí hace falta porque va
antes de la tasa y de la contraseña; la del celular iría al final de todo, donde el índice ya llega.

Consecuencia aceptada: un parche que cambia la moneda y trae un celular ajeno busca la tasa antes de
fallar. Buscarla puede guardar la de hoy, que no es parte del parche: el perfil no cambia.

### 2. El campo del 409 sale del nombre del índice en el mensaje

`comoConflicto` mira si el mensaje de la excepción nombra `ux_users_phone`: si sí, es el 409 en
`phone` («Ya hay una cuenta registrada con ese celular»); si no, el de `email` de hoy. Spring arma el
mensaje con el del driver, que nombra la restricción también cuando PostgreSQL responde en español
(`«ux_users_phone»`): el idioma cambia las comillas, no el nombre.

Descartado: leer `ErrorDetails.getConstraintName()` del driver. Obliga a pasar `r2dbc-postgresql` a
`implementation` y acopla el adapter a un tipo de un driver concreto por un dato que ya está en el
mensaje. La comprobación se hace sobre el texto del índice, nunca sobre el valor: el `detail` de
PostgreSQL (`Key (phone)=(...)`) lleva el celular y no se usa ni se loguea.

### 3. El bot busca un solo usuario por teléfono

`TelegramChatR2dbcAdapter.vincular` traía hasta dos usuarios y no vinculaba si había más de uno. Con
el índice no puede haber dos no borrados, y la consulta ya filtra `deleted_at IS NULL`: pasa a
`.one()` sin `LIMIT 2` ni el filtro por tamaño. Dejar la regla vieja documentaría un caso que no
existe.

### 4. El update limpia los duplicados de la base local

`CREATE UNIQUE INDEX` falla si ya hay duplicados, y la base local los tiene (los `telegram-par*` y la
demo de `demo@` y `dev@`). El update, antes de crear el índice, deja en `NULL` el `phone` de todos
los no borrados que lo comparten salvo el más antiguo por `created_at`. No borra usuarios. Como
modifica una tabla, su encabezado pide recargar con `cargar-datos-local.sql`, que ya no trae
duplicados. En Neon no se aplica (la promoción recrea el esquema), y eso respeta la decisión del epic
de no limpiar allí.

## Risks / Trade-offs

- **El alta dice si un celular ya tiene cuenta**, como ya lo dice del correo. Las dos rutas están
  detrás del Basic compartido (alta) o de un Bearer (perfil), y un correo no admitido recibe el 403
  antes. Mismo riesgo que el correo, aceptado en el epic.
- **La detección depende del nombre del índice.** Renombrarlo sin tocar el adapter manda el 409 al
  campo `email`. El nombre queda en una constante del adapter con un comentario hacia `schema.sql`, y
  `bruno/` lo detecta: sus requests del 409 esperan el campo `phone`.
