# Design

## Context

Las sesiones son familias de filas en `finance.refresh_tokens` (FIN-47, decisión 4 de su
`design.md`). Todas las filas de una familia tienen el mismo `expires_at`, porque el refresco lo
copia y no lo extiende (decisión 5). La rotación solo acepta filas con `expires_at > ahora`, y un
refresh que no sirve revoca su familia y da 401.

Las tres entradas que abren sesión (login con contraseña, registro y login con Google) pasan por
`AperturaDeSesion.abrir`. El servicio corre en Cloud Run y escala de 0 a 1 instancia (FA-48).

## Goals / Non-Goals

**Goals:**
- Que la tabla tenga un techo sin que nadie corra nada a mano.
- No cambiar ninguna respuesta del API.

**Non-Goals:**
- Recortar las filas de una sesión vigente: una sesión larga deja sus ~24 filas hasta que vence.

## Decisions

### 1. Se limpia al abrir una sesión

`AperturaDeSesion.abrir` borra las filas vencidas antes de guardar la sesión nueva. Abrir sesión pasa
al menos una vez cada 24 horas por usuario activo, porque el refresh no extiende la sesión, así que la
limpieza corre con la misma frecuencia con la que aparecen filas nuevas.

Descartadas:
- **Una tarea `@Scheduled` en la app.** Con el servicio en 0 instancias no corre, y con una
  instancia levantada Cloud Run le quita la CPU fuera de los requests: correría cuando quisiera.
- **Cloud Scheduler contra un endpoint.** Una ruta nueva, su credencial y una pieza de
  infraestructura fuera del repo para una sentencia.
- **`pg_cron` en la base.** Neon lo corre solo mientras el cómputo está despierto, la base local
  necesita la extensión, el esquema se crea a mano desde `docs/database/` y Bruno no lo vería.
- **Al refrescar.** Corre hasta 24 veces al día por sesión para borrar lo mismo.

### 2. Se borran las de todos los usuarios, no solo las del que entra

El `DELETE` filtra solo por `expires_at`. Si borrara solo las del usuario que abre sesión, las de un
usuario que no vuelve quedarían para siempre, y el issue pide que se borren sin intervención.

Sin índice sobre `expires_at`: con la limpieza, la tabla guarda las filas de unos 8 días, unos
cientos con los usuarios de hoy, y el recorrido completo cuesta menos que mantener el índice.

### 3. Por `expires_at`, con 7 días de margen

Se borra `WHERE expires_at < ahora - 7 días`. Como toda la familia vence a la vez, el filtro nunca
parte una sesión vigente: sus filas usadas, que la detección de reuso necesita, y las revocadas
siguen ahí.

El margen no lo necesita la autenticación: un refresh vencido da 401 exista su fila o no, y revocar
una familia vencida no cambia nada. Sirve de rastro: `used_at` y `revoked_at` dicen si una sesión se
cerró por reuso, por logout o por vencimiento, y 7 días cubren un «me sacó de la app» que se reporte
unos días después.

El margen es una constante de `AperturaDeSesion` (`RETENCION_TRAS_VENCER`), no una propiedad: ningún
entorno necesita otro valor, y una clave nueva obligaría a tocar los dos `application.yaml`.

Descartado: borrar también las filas usadas o revocadas de una sesión vigente. Sin la fila usada,
presentar un refresh ya rotado daría 401 sin revocar el que lo reemplazó.

### 4. Antes de abrir, en la misma cadena, y su error tumba el login

`sesiones.borrarVencidas(ahora.minus(RETENCION_TRAS_VENCER)).then(sesiones.abrir(fila))`, con una
operación nueva en `SesionRepositoryPort`. Si el `DELETE` falla, la base está fallando y el `INSERT`
de la sesión también lo haría.

Descartadas:
- **Ignorar su error (`onErrorResume`).** Un `DELETE` roto pasaría sin que nada lo notara: la suite
  no tiene base y Bruno solo lo ve si el login falla o si su comprobación lo detecta.
- **Lanzarla sin esperarla (`subscribe()` suelto).** Corre fuera del request, sin el `requestId` del
  log, y Cloud Run puede quitarle la CPU en cuanto sale la respuesta.
- **Meterla en la sentencia de `abrir` con un CTE.** Ahorra un viaje a la base, pero la operación
  del puerto haría dos cosas y su nombre mentiría.

### 5. Se verifica con SQL después de la colección

Desde el API no se ve si la fila se borró: un refresh vencido da 401 en los dos casos.
`test-data.sql` siembra, para `inactivo@` —que no puede hacer login, así que lo que se le borre lo
borró el login de otro—, una sesión vencida hace 8 días y una vigente con una fila usada y otra
revocada. `docs/database/check-refresh-tokens.sql` comprueba al final que no quede ninguna fila
vencida hace más de 7 días y que sigan la vigente sembrada y la del refresh vencido de FIN-47, que
venció hace 1 hora. Igual que `check-saldos.sql`: solo lee y termina con error si algo falla.

`verificar-bruno.ps1` lo corre solo con la colección entera (`-Objetivo .`): una carpeta sin login no
limpia nada y daría un falso rojo. Sale con el código 6 si falla con `bru` en verde.

Descartado: dejarlo como verificación manual en `docs/verificaciones-manuales.md`. Es una sentencia
de un adapter R2DBC, que fuera de Bruno no verifica nada, y el procedimiento manual se olvida.

## Risks / Trade-offs

- [El login hace una sentencia más] → Un `DELETE` sobre una tabla de cientos de filas.
- [Un `DELETE` y una revocación sobre la misma familia vencida a la vez] → La segunda espera el
  bloqueo de la fila y no encuentra nada que tocar; ninguna respuesta cambia.
- [El primer login después del despliegue borra todo lo acumulado desde FIN-47] → En Neon son las
  filas de una semana; cabe en un login.

## Migration Plan

Sin cambios de esquema ni `update/`. Se despliega la app y el primer login limpia. Revertir es
revertir el commit en `main`: las filas vuelven a acumularse.
