# Design

## Context

`UserUseCase.update` lee con `findActiveProfile`, calcula con `aplicar` el perfil completo y lo pasa a
`UserR2dbcAdapter.updateProfile`, cuyo `ACTUALIZAR_PERFIL` asigna todas las columnas. Entre la lectura y
el `UPDATE` corren las validaciones, que pueden salir al proveedor de tasas. Esa ventana es la del
problema, y no se puede eliminar: el orden de las validaciones no cambia.

## Goals / Non-Goals

**Goals:** que dos parches de campos distintos conserven los dos cambios, sin error nuevo para el
cliente, sin cambio de esquema y sin cambiar las validaciones.

**Non-Goals:** resolver dos parches sobre el mismo campo (ver *Fuera de alcance* del proposal).

## Decisions

### 1. Escribir solo lo que cambia, con una sentencia estática

`ACTUALIZAR_PERFIL` asigna cada columna solo si el parche la cambia:

- `COALESCE(:email, email)` para las que no admiten `NULL`.
- `CASE WHEN :lastNameChanged THEN :lastName ELSE last_name END` para `last_name` y `phone`, donde `NULL`
  es un valor legítimo.

PostgreSQL evalúa el `SET` sobre la versión más reciente de la fila, también si el `UPDATE` esperó el
bloqueo de otro. Por eso dos sentencias solapadas no se pisan.

Descartadas:

- **Control optimista (columna de versión o `updated_at`, con 409):** el segundo parche fallaría, y el
  criterio pide guardar los dos. Reintentar repetiría las validaciones y la salida al proveedor, y una
  columna nueva es una decisión de modelo que la tarea no trae.
- **`SELECT … FOR UPDATE` en una transacción:** cubriría también el mismo campo, pero retiene una
  conexión del pool, dimensionado para Neon, mientras se llama al proveedor de tasas.
- **SQL dinámico con solo las columnas presentes:** funciona, pero arma texto de SQL para evitar algo que
  la sentencia estática ya resuelve, y `DESVINCULAR_TELEGRAM` ya usa el mismo `CASE WHEN`.

### 2. Lo que cambia es la diferencia con el perfil leído, no lo que trae el parche

Un campo del parche con el mismo valor que el perfil leído no se escribe. Hay dos razones:

- Un correo igual al leído no pasa por `autorizarCorreo`. Si se escribiera, un parche podría devolver el
  correo anterior sin contraseña, justo después de que otro lo cambiara. Con esta regla un correo solo se
  escribe si se autorizó, y una moneda solo si se validó.
- Mandar el valor que se tenía no es un cambio: no revierte a otro parche.

Se descarta escribir todo lo presente en el parche por ese hueco del correo.

### 3. `ProfileChanges`, un record de dominio con la diferencia

`ProfileChanges.between(actual, nuevo)` guarda en `null` lo que no cambia. `lastName` y `phone` llevan
además un booleano, porque en ellos `null` significa borrar. `aplicar` y las validaciones no cambian: el
caso de uso sigue calculando `nuevo` y al final pide la diferencia.

Vive en el dominio porque los `*R2dbcAdapter` no tienen test de suite: en el adapter, esta regla quedaría
sin JUnit.

`updateProfile` pasa a recibir `(UUID id, ProfileChanges changes)`. Se quita `renameFallbacks`: equivale a
`changes.language() != null`, y dejar los dos permitiría que se contradijeran.

### 4. El solape se prueba con un bloqueo de la fila

La suite no tiene base y Bruno corre en secuencia, así que ninguna de las dos produce un solape. JUnit
prueba que cada parche lleve solo sus campos partiendo de la misma lectura, y Bruno, que la sentencia
guarda bien cada campo. El solape real lo prueba una sección de `docs/verificaciones-manuales.md`:

1. Una sesión de `psql` toma `SELECT … FOR UPDATE` sobre la fila de `dev@` y espera unos segundos.
2. Durante la espera se mandan los parches en paralelo. Sus lecturas pasan y sus `UPDATE` quedan en cola.
3. Antes del `COMMIT`, la misma sesión cuenta en `pg_stat_activity` los `UPDATE` esperando un bloqueo.
   Esa cuenta prueba el solape: sin ella, una corrida en la que los parches no se cruzaran pasaría igual.

Lo corre el `probador` con el paso 6 en verde. Se descarta un test con Testcontainers: `AGENTS.md` deja
la persistencia fuera de la suite.

## Risks / Trade-offs

- [Dos parches de idioma opuestos pueden dejar las categorías de respaldo en el otro idioma, porque el
  renombre sale de la lectura] → Ya pasa hoy y es el caso del mismo campo, fuera de alcance. Lo corrige el
  siguiente cambio de idioma.
- [El `UPDATE` corre aunque no haya cambios, y `trg_users_updated_at` mueve `updated_at`] → Igual que hoy;
  se mantiene porque la respuesta sale de su `RETURNING`.
- [La respuesta del primer parche no trae el cambio del segundo] → Es correcto: cada una muestra la fila
  tal como quedó con su sentencia, y el `GET` siguiente trae los dos.
- [Un `NULL` tipado en `COALESCE` sobre `CHAR(2)` y `CHAR(3)`] → `bindOpcional` ya manda los nulos como
  `String`. Lo ejercen los requests de `bruno/users/` con cada campo por separado.
