# Design

## Context

`JwtConfig.conSesionAbierta` llama a `SesionDelTokenPort.idiomaDeLaSesion(userId, version, sesion)`,
que devuelve el `language` del usuario si su sesión sigue abierta, y pone ese idioma como claim
`idioma` en el `Jwt` que entrega. El filtro `IdiomaDelToken`, después de la autenticación de la cadena
JWT, lo copia a un atributo del exchange para `WebExceptionHandler`.

Los casos de uso reciben solo el `userId`. La zona la piden con
`ZonaDelUsuario.de(usuarios, userId)`, que lee el perfil entero (`findActiveProfile`), desde ocho
sitios: `GetHomeSummaryUseCase`, `PendingApprovalUseCase`, `SeriesAlDia`, `PlanDeCompra`,
`RecurrenceUseCase` (tres), `TransactionUseCase` y `CreateTransactionsUseCase`. La moneda base la pide
`TransactionReportUseCase.transactions` con `reportes.findBaseCurrency(userId)`. Esos mismos casos de
uso los llaman también los adaptadores de `puente/` para el bot de Telegram, que no entra con Bearer.

## Goals / Non-Goals

**Goals:**

- Que una petición Bearer no vuelva a `finance.users` por la zona ni por la moneda base.
- Que el resultado sea idéntico: mismos valores, leídos en la misma petición.

**Non-Goals:**

- Cambiar las firmas de los puertos de entrada o de los controladores.
- Quitar `findActiveProfile` o `findBaseCurrency`: siguen siendo el camino sin Bearer.

## Decisions

### 1. El puerto devuelve la sesión abierta, no solo el idioma

`SesionDelTokenPort.sesionAbierta(UUID userId, long version, UUID sesion)` devuelve
`Mono<SesionAbierta>`, con `SesionAbierta(String idioma, String zona, String monedaBase)` en
`compartido/domain/model/`. La sentencia de `SesionDelTokenR2dbcAdapter` selecciona `language`,
`timezone` y `base_currency_code` con el mismo `WHERE`. Vacío sigue significando que la sesión no está
abierta.

Se descartó un segundo método en el puerto: sería una segunda consulta.

### 2. El decoder pone zona y moneda como claims, igual que el idioma

`JwtConfig.CLAIM_ZONA = "zona"` y `JwtConfig.CLAIM_MONEDA_BASE = "moneda"`. Como el idioma, salen de la
base y pisan el claim homónimo que traiga el token: un cliente no elige su zona metiéndola en un
token.

### 3. La petición lleva los dos datos en el contexto de Reactor

Un filtro nuevo, `PreferenciasDelToken`, junto a `IdiomaDelToken` y registrado igual (después de
`SecurityWebFiltersOrder.AUTHENTICATION` en la cadena JWT), lee los claims del `JwtAuthenticationToken`
y envuelve el resto de la cadena con `contextWrite`, que deja en el contexto un
`PreferenciasDeLaPeticion(UUID userId, ZoneId zona, String monedaBase)`
(`compartido/domain/model/`, sin Spring: solo Reactor). El record ofrece
`PreferenciasDeLaPeticion.de(UUID userId)`, un `Mono` que emite las preferencias si el contexto las
trae **y son de ese usuario**, y vacío si no.

El filtro llama a `chain.filter(exchange)` exactamente una vez: como devuelve `Mono<Void>`, un
`switchIfEmpty(chain.filter(exchange))` detrás de un `flatMap` que ya lo llamó correría la cadena dos
veces. Sin autenticación JWT, sigue la cadena sin tocar el contexto.

Es el mismo mecanismo con que `LoggingFilter` lleva el `requestId`.

Se descartó pasar la zona y la moneda como parámetros desde el controlador: `SeriesAlDia.ponerAlDia`
la usa por dentro de casi todos los casos de uso, así que cambiarían las firmas de la mayoría de los
puertos de entrada, sus controladores, sus tests y los adaptadores de `puente/`, que tendrían que
leerla ellos. Se descartó un bean con ámbito de petición: WebFlux no tiene ese ámbito. Se descartó
cachear por usuario: una entrada vieja rompería que el cambio valga desde la petición siguiente.

### 4. Los casos de uso leen del contexto y, si no está, como hoy

`ZonaDelUsuario.de(usuarios, userId)` pasa a ser
`PreferenciasDeLaPeticion.de(userId).map(zona)` con `switchIfEmpty` a la lectura actual
(`findActiveProfile`), diferida. Un `MonedaBaseDelUsuario.de(reportes, userId)` nuevo hace lo mismo
con `findBaseCurrency`, y `TransactionReportUseCase.transactions` lo usa. Las ocho llamadas a
`ZonaDelUsuario.de` no cambian.

La comparación del `userId` cubre el caso en que un caso de uso trabaje para otro usuario dentro de la
petición (una persona afiliada): ahí se lee la base, como hoy. Sin contexto (Telegram, un test
unitario, una cadena suscrita aparte) también: el respaldo es el comportamiento actual, así que los
tests unitarios de los casos de uso no cambian.

Dentro de la misma petición que cambia la zona o la moneda, quien las lea después del `UPDATE`
vería las de antes. Hoy ningún caso de uso lo hace: `UserUseCase` y `PreferenceUseCase` leen el perfil
entero y no pasan por `ZonaDelUsuario` ni por `findBaseCurrency`. El criterio pide que el cambio valga
desde la petición siguiente, y así queda.

## Risks / Trade-offs

- [El dato viaja implícito: un caso de uso nuevo que llame a `findActiveProfile` directo por la zona
  vuelve a consultar] → `ZonaDelUsuario` y `MonedaBaseDelUsuario` son el único punto de entrada, y
  `docs/arquitectura.md` lo dice.
- [Una cadena que se suscribe fuera de la petición pierde el contexto] → cae al respaldo y lee la
  base: más lento, nunca incorrecto.
- [Zona inválida en la base] → el filtro no la convierte: sigue la cadena sin preferencias y el caso
  de uso lee la base, así que falla solo donde fallaba antes. Si `ZoneId.of` fallara en el filtro,
  todas las rutas Bearer de ese usuario darían 500, también la que permite corregir la zona
  (hallazgo de `code-review`). El alta y el perfil validan la zona con `@ZonaIana`.
- [`SesionDelTokenR2dbcAdapter` devuelve tres textos seguidos] → se leen por nombre de columna, no
  por índice: permutados compilarían y pasarían la suite, que no ejerce los adapters.

## Migration Plan

Sin cambios de base ni de contrato. Revertir es revertir el commit.
