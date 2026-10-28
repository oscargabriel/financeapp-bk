# Design

## Context

Ver proposal.md, *Why*. Tras FIN-131, `TransactionUseCase` (`core/application/usecase/`) tiene nueve
operaciones y diez dependencias. Lo que usa cada grupo de operaciones:

| Dependencia | Edición (`create`, `update`, `delete`, `pending`) | Aprobación (las seis) |
|---|---|---|
| `repositorio` (`TransactionRepositoryPort`) | sí | sí |
| `cuentasDelUsuario`, `categoriasDelUsuario` (`*QueryPort`) | `update`, `delete` | `approve` con elección |
| `planes` (`ResolvePlanPort`) | `pending` | todas |
| `clock` | `update`, `delete` | `approve`, `approveBatch`, `approveGroup` |
| `alta` (`CreateTransactionsPort`) | `create` | no |
| `cuentas`, `categorias` (`*RepositoryPort`) | no | `AprobacionDePendientes.de(...)` |
| `monedas`, `tasas` | no | `approve` con elección (conversión y tasa de hoy) |

Los auxiliares privados de hoy y quién los usa:

| Auxiliar | Edición | Aprobación |
|---|---|---|
| `sinPartesPendientes`, `bloqueado`, `noCompartido`, `ParcheDeMovimiento` | sí | no |
| `comoEsta`, `sinEleccion`, `conLaEleccion`, `con`, `convertido`, `tasaDeHoy`, `escribir`, `vacio`, `rechazarSiHay`, `rechazadosPorPlan`, `unir`, `confirmarAprobables`, `resultadoDelLote`, `confirmado`, `erroresPorIndice`, `loteCambiado`, `pendienteDelUsuario`, `accesoSiEsCompartido`, `accesoSiHayCompartidos`, `conAccesoSiHayCompartidos`, `exigirEscritura`, `movimientoYaConfirmado`, `yaConfirmado`, `pendientesDelGrupo`, `grupoNoEncontrado`, `grupoYaConfirmado` | no | sí |
| `noEncontrado()`, `noExiste()` | `update`, `delete` | `exigirEscritura`, `resultadoDelLote` |

En `TransactionController`, `responder(Jwt, Flux<Transaction>)` y `responder(Jwt, Transaction)` arman
cada `TransactionResponse` con lo compartido (`DescribeSharingPort`) y el instante del `Clock`; los
usan `create`, `update`, `pending` y tres endpoints de la aprobación. `TextoDeErrorPort` solo lo usa
`approveBatch`. Fuera del core, `GruposDelBotAdapter` (`puente/`) llama a `approveGroup` y
`rejectGroup` de `TransactionPort`.

## Goals / Non-Goals

**Goals:**

- Separar las seis operaciones en su port, use case y controller, con las rutas de hoy.
- Dejar en `TransactionUseCase` solo las dependencias que usa la edición.

**Non-Goals:**

- Cambiar comportamiento, mensajes, códigos, campos o el orden de las validaciones.
- Tocar `AprobacionDePendientes`, `SaldoNoNegativo`, `ReferenciasDelUsuario` o los ports de salida.
- Mover `GET /transactions/pending`.

## Decisions

### Nombre: `PendingApproval`

`PendingApprovalPort`, `PendingApprovalUseCase` y `PendingApprovalController`. Es el rol técnico en
inglés con sufijo, y sigue el vocabulario que ya usa el API para esto (`ApprovePendingRequest`,
`PendingBatchApproval`, `ApprovePendingBatchResponse`). No choca con ningún bean ni con
`AprobacionDePendientes`, que es el auxiliar de dominio en español y sigue con su nombre.

- Descartado: `PendingTransaction*`. Nombra el recurso y no la acción; `GET /pending`, que lista
  pendientes, queda fuera de este controller y el nombre invitaría a moverlo.
- Descartado: un nombre en español (`AprobacionPort`). La regla del 26-10-2026 deja el español para
  el vocabulario de negocio sin sufijo, y aquí hay sufijo de rol.

### `noEncontrado()` y `noExiste()` se duplican en los dos use cases

Son dos fábricas de tres líneas con el mismo código, clave y campo (`NOT_FOUND`,
`error.movimiento.no-existe`, `id`). Cada use case queda con su copia privada, como cada controller
tiene hoy su `uuid(...)`. Es el *Riesgo* de la tarea (código compartido con la edición): si una copia
cambia y la otra no, el 404 de editar y el de aprobar se separan. Lo cubren los tests que ya comparan
el error en los dos lados —`Actualizar` y `Borrar` de `TransactionUseCaseTest`, `Aprobar` y
`AprobarLote` de `PendingApprovalUseCaseTest`— y `bruno/transactions/` y `bruno/pending/` contra la
app.

- Descartado: dejarlas de paquete en `TransactionUseCase` y llamarlas desde `PendingApprovalUseCase`.
  Ata un use case a otro por dos líneas, lo que FIN-131 deshizo al volverlas privadas.
- Descartado: una clase de paquete solo para el 404 del movimiento. Una clase más por dos fábricas,
  lo contrario de lo que busca el epic.

### El resto de los auxiliares se mueve sin cambios

Todo lo que la tabla marca solo de aprobación pasa a `PendingApprovalUseCase` con el mismo nombre,
firma y javadoc, incluido el separador de la sección de los grupos (FIN-58). Lo que es solo de la
edición se queda. `TransactionUseCase` pierde los imports que dejan de usarse.

### Dependencias

- `PendingApprovalUseCase`: `repositorio`, `cuentas`, `categorias`, `cuentasDelUsuario`,
  `categoriasDelUsuario`, `monedas`, `tasas`, `planes` y `clock`, con los nombres y tipos de hoy.
- `TransactionUseCase`: `repositorio`, `cuentasDelUsuario`, `categoriasDelUsuario`, `alta`, `planes`
  y `clock`.

### Las respuestas con lo compartido: `TransactionResponseAssembler`

Los dos `responder(...)` salen de `TransactionController` a una clase final de paquete en
`core/infrastructure/adapter/in/web/`, con dos métodos estáticos que reciben lo que hoy toman del
controller: `responder(DescribeSharingPort, Clock, Jwt, Flux<Transaction>)` y
`responder(DescribeSharingPort, Clock, Jwt, Transaction)`. Cada controller los llama con sus campos.
Así un movimiento sale igual al editarlo que al aprobarlo, que es lo que pide el criterio de
"mismos cuerpos".

- Descartado: copiar los dos `responder` en `PendingApprovalController`. Son el formato de la
  respuesta, no un parseo: si una copia agrega un campo y la otra no, el mismo movimiento sale
  distinto según el endpoint, y ningún test lo cruza.
- Descartado: un `@Component` que reciba `DescribeSharingPort` y el `Clock`. Los controllers
  dependerían de él y no del port, contra la decisión de que `DescribeSharingPort` es el port
  transversal que un controller tiene junto al suyo.

`parseId`, `parseGroupId` y `uuid` se copian en `PendingApprovalController`: cada controller del core
parsea sus parámetros con su propio `uuid(...)`. `TransactionController` pierde `parseGroupId`, que
ya no usa.

### `PendingApprovalController` comparte el `@RequestMapping("/transactions")`

Spring admite el mismo prefijo en dos controllers, y ninguna ruta se repite entre ellos. Las que hoy
se distinguen por el segmento literal (`/pending/approve` frente a `/{id}/approve`) quedan juntas en
el controller nuevo, como hoy en uno solo. `GET /pending` sigue en `TransactionController` y no
choca con `POST /pending/approve`: el método y la ruta son otros.

### `GruposDelBotAdapter` usa `PendingApprovalPort`

Cambia el tipo del campo `transacciones` y nada más; sigue llamando a `approveGroup` y
`rejectGroup`. Sale ganando: el puente deja de tener acceso a editar y borrar movimientos.

### Tests

- `PendingApprovalUseCaseTest` (nuevo): los `@Nested` `Aprobar`, `Rechazar`, `RechazarLote`,
  `AprobarLote`, `AprobarGrupo` y `RechazarGrupo` salen de `TransactionUseCaseTest`, con sus
  separadores internos. `ConPlanGratis` y `ConPlanPago` se parten: lo de listar se queda y lo de
  aprobar y rechazar (secciones *Aprobar y rechazar uno*, *Rechazar en lote*, *Aprobar en lote* y
  *Grupos* de `ConPlanGratis`; `rechazarUnCompartidoLoBorra`, `rechazarEnLoteConCompartidosLosBorra` y
  `descartarElGrupoDeUnCompartidoLoBorra` de `ConPlanPago`) va a un `ConPlanGratis` y un
  `ConPlanPago` del test nuevo, con su `@BeforeEach` y sus auxiliares. La clase externa copia el
  `RELOJ`, `GRUPO_ID`, los ocho mocks de sus dependencias, el captor, el `@BeforeEach conAccesoTotal`, `esError` y un
  `useCase()` que construye `PendingApprovalUseCase`; queda estricta, como hoy.
- `TransactionUseCaseTest` se queda con `Crear`, `Actualizar`, `Borrar`, `Pendientes` y lo de listar
  de los dos `ConPlan*`, con los seis mocks que usa `TransactionUseCase`.
- `PendingApprovalControllerTest` (nuevo): `@WebFluxTest(PendingApprovalController.class)` con el
  `@Import` de `TransactionControllerTest`, `@MockitoBean` de `PendingApprovalPort` y
  `DescribeSharingPort`, y los casos de aprobar, rechazar, lotes y grupos.
  `TransactionControllerTest` se queda con los de crear, editar, borrar, listar y el filtro, y con
  `@WebFluxTest(TransactionController.class)` deja de levantar los endpoints que se fueron.
- `TransactionsIT` no cambia: levanta la app entera y prueba el 401 de las seis rutas, con JWT y con
  el Basic compartido.
- Si `TransactionResponseAssembler` queda cubierto por los dos tests de controller, no lleva test
  propio: no tiene ramas.

## Risks / Trade-offs

- [Un caso perdido al mover los tests] → la línea base anota por clase los conteos de
  `TransactionUseCaseTest` y `TransactionControllerTest`; al final, cada par viejo + nuevo suma lo
  mismo y el total de la suite no cambia.
- [Una ruta que deje de responder o cambie de controller sin querer] → `TransactionsIT` y
  `bruno/pending/`, `bruno/pending-batch/`, `bruno/pending-approve-batch/` y `bruno/shares/` contra
  la app real.
- [El 404 de editar y el de aprobar se separan por la copia de `noEncontrado()`] → ver la decisión;
  los tests de los dos lados comparan código, campo y clave.
- [Bajar la cobertura de rama] → el código y los tests son los mismos; `gradlew build` exige los
  umbrales.
