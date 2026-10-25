# Design

## Context

`ResolvePlanPort.effective(userId)` (FIN-31) es el único punto que calcula el plan: lee la cortesía
y decide en Java con el `Clock`. Hoy solo lo consume `UserUseCase`. Lo compartido pasa por tres
casos de uso del core, sin un filtro común:

- `AffiliationUseCase`: las ocho operaciones de `AffiliationPort`.
- `CreateTransactionsUseCase`: resuelve las partes contra `AffiliationRepositoryPort.findAcceptedByUser`
  (afiliación → la otra persona) y las valida en `TransactionBatchValidator.destinatarios`, que junta
  todos los errores del lote en un 400.
- `TransactionUseCase`: `pending`, `approve`, `reject`, `rejectBatch`, `approveBatch`, `approveGroup`
  y `rejectGroup`. Un pendiente compartido se reconoce con `Transaction.pendingShared()`
  (`PENDING` y `sharedByUserId` no nulo). Cada uno tiene un grupo propio, así que un grupo es todo
  compartido o todo propio.

El asistente registra por `CreateTransactionsPort` sin partes, y el bot confirma o descarta grupos
por `TransactionPort` (`GruposDelBotAdapter`); FIN-171 se ocupa del bot con un usuario gratis.

## Goals / Non-Goals

**Goals:**
- Que la regla «compartidas solo con acceso total» viva en los tres casos de uso, con un solo
  auxiliar para el rechazo, y que ningún camino de rechazo escriba.
- Consultar el plan solo cuando la operación lo necesita: sin partes o sin pendientes compartidos,
  ninguna consulta más.

**Non-Goals:**
- Un `WebFilter` o un aspecto por ruta.
- Cambiar el esquema: el plan ya se lee de `finance.courtesies`.

## Decisions

### 1. Contrato: 403 `FULL_ACCESS_REQUIRED` sobre `plan`

Código nuevo en `ErrorCodes`, `FULL_ACCESS_REQUIRED`, con `BadRequestException(HttpStatus.FORBIDDEN, …)`:
`WebExceptionHandler` ya traduce `BadRequestException` con su estado, así que no lleva `case`
nuevo. El `field` es `plan`, que no es un campo del cuerpo sino el estado que impide la acción,
como `status` en los 409 `INVALID_STATE`. En el rechazo en lote va sobre `ids[i]`, porque ese
endpoint reporta todos sus errores por índice.

403 porque el usuario está autenticado y la acción le está prohibida por lo que tiene, igual que
`REGISTRATION_NOT_ALLOWED`. Descartado: 402 (Spring y los clientes lo tratan como reservado) y 409
(el estado no es de la relación ni del movimiento, sino del usuario).

### 2. La persona gratis de una parte va dentro del 400 del lote

Una parte con una persona gratis es un error de esa parte, como una afiliación inexistente:
`TransactionBatchValidator` lo agrega a la lista con code `FULL_ACCESS_REQUIRED` sobre
`[i].shares[j].affiliationId`, y sale en el mismo 400 que los demás. El front reconoce el caso por
el code y lo marca en la fila de la parte.

Descartado: un 403 aparte. Obligaría a validar el lote en dos pasadas, y un lote con una parte para
un gratis y una cuenta ajena devolvería solo uno de los dos errores. No revela nada que el usuario
no vea: solo aplica a afiliaciones aceptadas suyas, y su listado ya trae `fullAccess`.

### 3. Orden de los rechazos

- Afiliaciones: el plan va primero en cada operación del caso de uso, antes de leer la relación. Un
  usuario gratis recibe 403 aunque la relación no exista o sea ajena; no revela nada, porque no
  llega a leerla. El formato del id y del cuerpo los valida el controlador, antes.
- Alta: si algún elemento trae `shares`, el plan de quien registra se resuelve primero; en `FREE`,
  403 sin validar el resto. Si es `PAID`, el de cada persona distinta de las partes se resuelve
  después de leer las afiliaciones, y el validador recibe el conjunto de las que están en `FREE`.
- Pendientes: se lee primero el pendiente o el lote (404, 409 como hoy) y solo si hay un compartido
  se resuelve el plan. Así un usuario gratis que aprueba lo suyo no paga la consulta, y un id ajeno
  sigue siendo 404 sin decir si es compartido.

### 4. `AccesoTotal`, un auxiliar del paquete `usecase`

Una clase de paquete en `application/usecase`, como `ReferenciasDelUsuario` o `SaldoNoNegativo`:
`exigir(ResolvePlanPort, UUID)` devuelve `Mono<Void>` que falla con el 403, y `rechazo(String field)`
construye la excepción para quien la necesita sin `Mono` (el lote de rechazo, la aprobación en
lote). Los tres casos de uso reciben `ResolvePlanPort` por constructor (`@AllArgsConstructor`).

Descartado: un puerto `RequireFullAccessPort` con su caso de uso. La regla de qué plan da acceso ya
vive en `ResolvePlanPort`; esto solo traduce `FREE` en un error, y un puerto más no aporta un punto
de cambio. Descartado también: preguntar `effective(...) == PAID` suelto en cada método, que
repetiría el mensaje y el `field` en diez sitios.

### 5. `fullAccess` en la vista de la afiliación

`AffiliationView` gana `personId` (la otra persona, solo en una `ACCEPTED`; en las demás `null`), que
llena `VISTA` en `AffiliationR2dbcAdapter` con un `CASE` igual al del nombre. Nunca se serializa.
Un record nuevo `AffiliationWithAccess(AffiliationView affiliation, Boolean fullAccess)` es lo que
devuelven `list`, `send` y `accept`; `AffiliationUseCase` resuelve el plan de cada `personId` no
nulo con `concatMap`, en el orden del listado. `AffiliationResponse.from` recibe el record y suma
`fullAccess` a `Person`.

`null` en una `REQUESTED`: en una enviada, `true`/`false` diría que el correo tiene cuenta, que la
regla de la solicitud esconde; en una recibida no sirve para nada, porque no se comparte sin aceptar.

Descartado: un componente `Boolean fullAccess` en `AffiliationView` que el adapter deja en `null` y
el caso de uso completa. Es el campo «nulo o inventado en la mitad de los caminos» que FIN-31
descartó para `UserProfile`. Descartado también: resolver el plan en el SQL de `VISTA` con un
`EXISTS` sobre `courtesies`, que copiaría la regla que AGENTS.md deja solo en `ResolvePlanPort`.

Cuesta una lectura por clave por afiliación aceptada; un usuario tiene pocas.

### 6. Pendientes: filtro en Java, sin tocar las consultas

`pending` resuelve el plan del usuario y, en `FREE`, filtra `!pendingShared()` sobre lo que ya
devuelven `findPendingByUser` y `findPendingSharedBy`. La regla queda en Java, con test de Gradle,
como el vencimiento de FIN-31. Las consultas no cambian, así que no hay SQL que verificar aparte.

En `approveBatch`, cada compartido de un usuario gratis va a `failed` con `FULL_ACCESS_REQUIRED`
sobre `plan`, y no entra en `AprobacionDePendientes.enOrden`: no cuenta para el saldo de los que
siguen. En `rejectBatch`, después del 404 y del 409, un 403 con un error por cada `ids[i]`
compartido, y no se borra ninguno. `approveGroup` y `rejectGroup` exigen el plan si algún pendiente
del grupo es compartido, después del 404 y del 409 del grupo.

### 7. Lo que hace quien tiene acceso total con un afiliado que bajó a gratis

Solo se mira el plan de quien hace la petición, salvo al crear partes (decisión 2). Un usuario con
acceso total sigue viendo en `balances` y en `{id}/shares` lo que tiene con un afiliado gratis, y
puede pagar o rechazar lo que ese afiliado le compartió antes de bajar: es su propio pendiente.
Pagar le deja al afiliado un ingreso pendiente que él no ve hasta volver a pago. Es lo que pide
«las partes abiertas de un usuario gratis quedan pendientes»: la pausa es del lado del gratis.

Descartado: bloquear también al que paga. Le congelaría una deuda propia por una decisión de otra
persona, y el epic no lo pide.

### 8. Bruno: usuarios sembrados con cortesía

Desde FIN-31 un usuario registrado entra en gratis, y no hay forma de darle una cortesía desde el
API. Las cinco carpetas que hoy registran usuarios para afiliar o compartir (`affiliations/`,
`shares/`, `affiliate-balances/`, `pending-batch/` y `pending-approve-batch/`) pasan a entrar con
usuarios que `test-data.sql` siembra con cortesía sin fin y con las categorías por defecto, con los
mismos nombres que hoy manda cada registro. Sus `registro-*.yml` (`alta-*.yml` en
`affiliations/`) se borran; las variables que fijaba su script pasan al `login-*.yml` que va
primero, con los correos fijos en vez de los de `Date.now()`.

El precio: esas carpetas **solo pasan con `test-data.sql` recién cargado**, como ya pasa con
`pending/`, `auth/` y `telegram/`. `verificar-bruno.ps1 -RecargarDatos` recarga antes de cada
corrida.

Descartado: un trigger de `test-data.sql` que dé cortesía a los correos `@bruno.local` que se
registren. Asignaría plan al registrarse, que el epic descarta, metería en la base local un objeto
que `schema.sql` no tiene, y rompería el escenario de FIN-31 de un alta en `FREE`.

La carpeta nueva `shared-plan/` usa dos usuarios sembrados: `pausa@financeapp.local`, sin cortesía,
y `pausa-par@financeapp.local`, con cortesía, afiliados (`ACCEPTED`), con un gasto confirmado de
`pausa-par@` con una parte `PENDING` para `pausa@` y su pendiente compartido, un pendiente propio de
`pausa@`, y una cuenta para cada uno. El ida y vuelta de la decisión «bajar a gratis no cambia
nada» no se puede hacer desde el API (no hay cómo dar una cortesía): lo cubren los tests de Gradle,
que verifican que ningún camino de rechazo escribe, y una verificación con psql en la sesión que
implementa (tarea 6.3).

## Risks / Trade-offs

- [Una consulta de plan más por petición en las rutas de afiliaciones] → lectura por clave
  primaria; ninguna de esas rutas está en un camino caliente.
- [Las cinco carpetas dejan de poder correrse dos veces sin recargar] → mismo régimen que
  `pending/`; AGENTS.md lo dice, y el script ya recarga.
- [Un compartido que el usuario gratis tenía en pantalla desaparece de la lista] → es la pausa que
  pide el epic; el front (FIN-173) deja de pedirlos.
- [El bot llama `approveGroup`/`rejectGroup` y ahora puede recibir el 403] → solo con un grupo
  compartido, que el bot no crea; FIN-171 apaga el bot para gratis.

## Migration Plan

Sin cambio de esquema ni `update/`. En Neon, la promoción recrea el esquema y la demo (FIN-31)
trae cortesía para `demo@`, Carlos y Valentina, que comparten: la demo sigue igual. Revertir es
revertir el commit.
