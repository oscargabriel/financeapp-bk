# Tasks

## 1. Limpieza al abrir una sesión

Skills: `java-architect` (operación nueva en `SesionRepositoryPort`).

- [x] 1.1 RED en `src/test/java/com/oscargabriel/financeapp/core/application/usecase/AperturaDeSesionTest.java`:
  stub de `sesiones.borrarVencidas(any())` con `Mono.empty()` en `emisionPosible()`, y dos tests nuevos.
  `borraLasSesionesVencidasHaceMasDeSieteDiasAntesDeAbrir` comprueba con `InOrder` que se llama a
  `borrarVencidas(AHORA.minus(Duration.ofDays(7)))` antes de `abrir(...)`.
  `noAbreLaSesionSiLaLimpiezaFalla` hace que `borrarVencidas` devuelva `Mono.error(new IllegalStateException(...))`
  y comprueba con `verifyError` que no se llama a `abrir` (`verify(sesiones, never())`).
  En `AuthUseCaseTest.loginPosible()` (línea ~428), que construye la `AperturaDeSesion` real (línea ~782),
  agregar `lenient().when(sesiones.borrarVencidas(any())).thenReturn(Mono.empty())`, y lo mismo en
  cualquier otro lugar de esa clase que stubee `sesiones.abrir`. Los tests nuevos fallan por compilación
  hasta 1.2.
- [x] 1.2 `core/domain/port/out/SesionRepositoryPort.java`: operación `Mono<Void> borrarVencidas(Instant antesDe)`,
  con javadoc: borra las filas de todos los usuarios con `expires_at` anterior a `antesDe`.
  `core/application/usecase/AperturaDeSesion.java`: constante `RETENCION_TRAS_VENCER = Duration.ofDays(7)`
  (con una línea del porqué: rastro, no autenticación; design.md decisión 3), y en `abrir` la cadena
  `sesiones.borrarVencidas(ahora.minus(RETENCION_TRAS_VENCER)).then(sesiones.abrir(fila)).then(...)`.
  Actualizar el javadoc de `abrir`. Verifica: `AperturaDeSesionTest` y `AuthUseCaseTest` en verde.
- [x] 1.3 `core/infrastructure/adapter/out/persistence/SesionR2dbcAdapter.java`: sentencia `BORRAR_VENCIDAS`
  (`DELETE FROM finance.refresh_tokens WHERE expires_at < :antesDe`) y método `borrarVencidas` con
  `enUtc(antesDe)`, `.fetch().rowsUpdated().then()`, igual que `revocarSesionDe`. Sin test en la suite
  (excluido de cobertura): lo verifica el grupo 2.
- [x] 1.4 `docs/database/modelo-datos.md` (línea ~604): cambiar «Las filas vencidas no se borran
  todavía» por cuándo se borran (al abrir sesión, las vencidas hace más de 7 días, de todos los
  usuarios) y citar el `design.md` de `fin-51-limpiar-refresh-tokens`. Verifica: lectura.

## 2. Comprobación en la base después de la colección

Sin skills de dominio: no toca `bruno/` ni código Java.

- [x] 2.1 `docs/database/test-data.sql`, bloque de refresh tokens (línea ~144): agregar para
  `:'inactivo'::uuid`, cada una con su `gen_random_uuid()` como familia, tres filas con el SHA-256 de
  un valor fijo: `refresh-vencido-hace-8-dias-fin51` (`expires_at = now() - 8 days`,
  `created_at = now() - 9 days`), `refresh-usado-vigente-fin51` (`expires_at = now() + 23 hours`,
  `used_at = now() - 30 minutes`) y `refresh-revocado-vigente-fin51` (`expires_at = now() + 23 hours`,
  `revoked_at = now() - 10 minutes`). Actualizar el comentario del bloque: `inactivo@` no puede hacer
  login, así que lo que se le borre lo borró el login de otro.
- [x] 2.2 `docs/database/check-refresh-tokens.sql`, con la forma de `check-saldos.sql` (cabecera con
  FIN-51, `BEGIN READ ONLY`, bloque `DO`, `RAISE EXCEPTION` si algo falla, `RAISE NOTICE` si no):
  ninguna fila con `expires_at < now() - INTERVAL '7 days'` (el comentario dice que repite
  `RETENCION_TRAS_VENCER`), y siguen las filas de `refresh-vencido-de-pruebas-fin47`,
  `refresh-usado-vigente-fin51` y `refresh-revocado-vigente-fin51`, buscadas por su hash. RED: con
  `test-data.sql` recién cargado y sin ningún login,
  `psql -U postgres -d financeapp -v ON_ERROR_STOP=1 -f docs/database/check-refresh-tokens.sql` sale
  con error por la fila de 8 días.
- [x] 2.3 `.claude/scripts/verificar-bruno.ps1`: después de `check-saldos.sql` (línea ~223), si
  `$Objetivo -eq '.'`, `PsqlLocal 'check-refresh-tokens.sql'`; si falla, mensaje en rojo y
  `if ($codigo -eq 0) { $codigo = 6 }`. Agregar el 6 a la lista de códigos de la cabecera (línea ~17)
  y decir por qué solo corre con la colección entera.
- [x] 2.4 Documentar el código 6 y la comprobación: `AGENTS.md` (después del párrafo de
  `check-saldos.sql`, *Comandos*), `.claude/skills/verificar/SKILL.md` (líneas ~64 y ~93) y
  `.claude/rules/claude-code.md` (línea ~75, «4, 5 o 6»). Los tres tienen cambios sin commit que
  llegaron desde la raíz: ver la nota de *Workflow follow-up*.

## 3. Verificación

- [x] 3.1 `.\gradlew.bat build` en verde, con el conteo de tests y la cobertura de línea y rama.
- [x] 3.2 `pwsh -NoProfile -File .claude/scripts/verificar-bruno.ps1 -RecargarDatos` sale con 0:
  `bru run . -r --env local` en verde con sus conteos, saldos cuadrados y `check-refresh-tokens.sql`
  sin errores.

## Workflow follow-up

- `AGENTS.md`, `.claude/skills/verificar/SKILL.md` y `.claude/rules/claude-code.md` tenían cambios sin
  commit de la raíz antes de este change. `entregar.ps1` agrega archivos enteros: antes de entregar,
  decidir con el usuario si esos cambios entran en el PR o se commitean aparte primero.
- Archivar el change en la misma rama y entregar con `entregar.md`.
