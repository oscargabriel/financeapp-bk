# Tasks

## 1. Línea base

- [x] 1.1 En la rama, antes del primer cambio de código, correr `.\gradlew.bat test` y anotar aquí el
  total de tests y, según `build/test-results/test/*.xml`, los de `TransactionUseCaseTest` (por
  `@Nested`: `Crear`, `Actualizar`, `Borrar`, `Pendientes`, `Aprobar`, `Rechazar`, `RechazarLote`,
  `AprobarLote`, `AprobarGrupo`, `RechazarGrupo`, `ConPlanGratis`, `ConPlanPago`),
  `TransactionControllerTest`, `TransactionsIT`, `GruposDelBotAdapterTest`,
  `AprobacionDePendientesTest`, `SaldoNoNegativoTest` y `PendienteDelAsistenteAdapterTest`;
  verificación: los números quedan escritos en esta casilla

  **Línea base (28-10-2026, `.\gradlew.bat test` BUILD SUCCESSFUL, 0 fallos, 0 omitidos):**
  total 2297 tests en 206 archivos de resultados.
  - `TransactionUseCaseTest` = 129: `Crear` 1, `Actualizar` 41, `Borrar` 7, `Pendientes` 2,
    `Aprobar` 28, `Rechazar` 4, `RechazarLote` 6, `AprobarLote` 7, `AprobarGrupo` 8,
    `RechazarGrupo` 4, `ConPlanGratis` 17, `ConPlanPago` 4 (la clase externa no tiene tests).
  - `TransactionControllerTest` = 73; `TransactionsIT` = 24; `GruposDelBotAdapterTest` = 8;
    `PendienteDelAsistenteAdapterTest` = 5.
  - `AprobacionDePendientesTest` = 18 (11 + `EnOrden` 7); `SaldoNoNegativoTest` = 25 (`Efecto` 7,
    `Exigir` 7, `Faltantes` 6, `Lote` 5).

## 2. Port y use case de la aprobación

Skills: `java-architect`.

- [x] 2.1 Crear `PendingApprovalUseCaseTest` (`src/test/.../core/application/usecase/`) moviendo de
  `TransactionUseCaseTest` los `@Nested` `Aprobar`, `Rechazar`, `RechazarLote`, `AprobarLote`,
  `AprobarGrupo` y `RechazarGrupo` enteros, y de `ConPlanGratis` las secciones *Aprobar y rechazar
  uno*, *Rechazar en lote*, *Aprobar en lote* y *Grupos* (a un `ConPlanGratis` nuevo con el mismo
  `@BeforeEach gratis`, las constantes y `compartido`/`fallidos`), y de `ConPlanPago`
  `rechazarUnCompartidoLoBorra`, `rechazarEnLoteConCompartidosLosBorra` y
  `descartarElGrupoDeUnCompartidoLoBorra` (a un `ConPlanPago` nuevo con su auxiliar). La clase externa
  copia `RELOJ`, `GRUPO_ID`, los ocho mocks que usa la aprobación (`repositorio`, `cuentas`,
  `categorias`, `cuentasDelUsuario`, `categoriasDelUsuario`, `monedas`, `tasas`, `planes`), el captor
  `guardada` si algún caso movido lo usa, `@BeforeEach conAccesoTotal`, `esError` y un `useCase()`
  que construye `PendingApprovalUseCase`; estricta, como hoy. Ver fallar por no compilar
- [x] 2.2 Crear `PendingApprovalPort` (`core/domain/port/in/`) con `approve`, `reject`,
  `rejectBatch`, `approveBatch`, `approveGroup` y `rejectGroup` cortados de `TransactionPort` con su
  javadoc, y `PendingApprovalUseCase` (`core/application/usecase/`, `@Service`,
  `@AllArgsConstructor`) con las nueve dependencias de `design.md` y, cortados de
  `TransactionUseCase` sin cambiar nombre, firma ni javadoc: `approve` (`TransactionUseCase.java`
  líneas 167-180) hasta `rechazarSiHay` (281-285), `reject` hasta `grupoYaConfirmado` (287-544, con
  los dos separadores `// ----`) salvo `noCompartido`, y copias privadas de `noEncontrado()` y
  `noExiste()`. *Riesgo* de la tarea (código compartido con la edición): `noEncontrado()` y
  `noExiste()` quedan en los dos use cases con el mismo código, clave y campo. Verificación:
  `PendingApprovalUseCaseTest` en verde con los casos que salieron de `TransactionUseCaseTest`
  (`Aprobar.*` y `AprobarLote.*` comparan el 404 de aprobar)
- [x] 2.3 `TransactionUseCase` queda con `create`, `update`, `sinPartesPendientes`, `bloqueado`,
  `delete`, `pending`, `noCompartido`, `noEncontrado`, `noExiste` y `ParcheDeMovimiento`, con las
  dependencias `repositorio`, `cuentasDelUsuario`, `categoriasDelUsuario`, `alta`, `planes` y
  `clock`, y sin los imports que dejan de usarse; `TransactionPort` con `create`, `update`, `delete`
  y `pending` y sin los imports de `ApprovalChoice` y `PendingBatchApproval`. En
  `TransactionUseCaseTest`, sacar los mocks `cuentas`, `categorias`, `monedas` y `tasas`, los
  auxiliares que solo usaban los casos movidos y ajustar `useCase()` a los seis argumentos.
  Verificación: `TransactionUseCaseTest` en verde con `Crear`, `Actualizar`, `Borrar`, `Pendientes`
  y lo de listar de `ConPlanGratis` y `ConPlanPago` (`Actualizar.*` y `Borrar.*` comparan el 404 de
  editar), y la suma con `PendingApprovalUseCaseTest` igual a la línea base de `TransactionUseCaseTest`
- [x] 2.4 `GruposDelBotAdapter` (`puente/`): el campo `transacciones` pasa a `PendingApprovalPort`; en
  `GruposDelBotAdapterTest`, el `@Mock` también. Verificación: `GruposDelBotAdapterTest` en verde con
  los mismos casos

## 3. Controller de la aprobación

Skills: `java-architect`.

- [x] 3.1 Crear `PendingApprovalControllerTest` (`src/test/.../core/infrastructure/adapter/in/web/`)
  con `@WebFluxTest(PendingApprovalController.class)`, el `@Import` y el `@BeforeEach sinCompartir` de
  `TransactionControllerTest`, `@MockitoBean` de `PendingApprovalPort` (`aprobacion`) y
  `DescribeSharingPort`, y moviendo de `TransactionControllerTest`:
  `apruebaYRespondeElMovimientoConfirmadoConSuGrupo`, `rechazaYRespondeSinContenido`,
  `unIdMalFormadoAlAprobarEsUn400SobreElId`, `unIdMalFormadoAlRechazarEsUn400SobreElId`,
  `aprobarUnConfirmadoPropagaElConflictoDelCasoDeUso`,
  `confirmaElGrupoYRespondeLosMovimientosConfirmadosEnOrden`,
  `apruebaConLaCuentaYLaCategoriaDelCuerpo`, `unCuerpoQueNoEsJsonAlAprobarEsUn400`,
  `descartaElGrupoYRespondeSinContenido`, `unGrupoMalFormadoAlConfirmarEsUn400SobreElGrupo`,
  `unGrupoMalFormadoAlDescartarEsUn400SobreElGrupo`,
  `confirmarUnGrupoQueNoSePuedeAprobarPropagaLosErroresIndexados`,
  `rechazarUnoAjenoPropagaElNoEncontradoDelCasoDeUso`, `rechazaElLoteYRespondeSinContenido`,
  `unLoteMalFormadoEsUn400SobreSuCampo`, `unLoteQueNoEsJsonEsUn400SobreElCuerpo`,
  `unLoteConUnIdAjenoPropagaElNoEncontradoIndexado`,
  `unLoteConUnConfirmadoPropagaElConflictoIndexado`,
  `apruebaElLoteYRespondeLosAprobadosYLosFallidos`, `unLoteSinAprobadosTambienEsUn200`,
  `unLoteAAprobarMalFormadoEsUn400SobreSuCampo` y `unLoteAAprobarQueNoEsJsonEsUn400SobreElCuerpo`,
  con copia de las constantes y los auxiliares (`tokenDelUsuario`, `gasto()`…) que usen. Ver fallar
  por no compilar
- [x] 3.2 Crear `TransactionResponseAssembler` (`core/infrastructure/adapter/in/web/`, final, de
  paquete) con los dos `responder(...)` de `TransactionController` (líneas 180-197) como estáticos
  que reciben `DescribeSharingPort`, `Clock`, `Jwt` y el `Flux<Transaction>` o el `Transaction`, con
  su javadoc; `TransactionController` los llama con sus campos
- [x] 3.3 Crear `PendingApprovalController` (`@RestController`, `@RequestMapping("/transactions")`,
  `@AllArgsConstructor`) con `PendingApprovalPort`, `DescribeSharingPort`, `Clock` y
  `TextoDeErrorPort`, y cortados de `TransactionController` sin cambiar anotaciones ni javadoc:
  `approve`, `approveBatch`, `rejectBatch`, `reject`, `approveGroup` y `rejectGroup` (líneas
  123-178), que responden con `TransactionResponseAssembler`; copias de `parseId`, `parseGroupId` y
  `uuid`. `TransactionController` queda con `TransactionPort`, `DescribeSharingPort` y el `Clock`,
  sin `textos`, `parseGroupId` ni los imports que dejan de usarse. Verificación:
  `PendingApprovalControllerTest`, `TransactionControllerTest` y `TransactionsIT` en verde, con
  `PendingApprovalControllerTest` + `TransactionControllerTest` igual a la línea base de
  `TransactionControllerTest`, y `TransactionsIT` (incluidos
  `losPendientesSinCredencialesSonUn401ConElRetoDelJwt` y `losPendientesConElBasicCompartidoSonUn401`)
  con los mismos casos

## 4. Documentación

- [x] 4.1 En `docs/database/demo-data.sql`, el comentario de *Lo compartido (FIN-30)* (línea 651)
  nombra `PendingApprovalUseCase` en lugar de `TransactionUseCase`. Verificación:
  `grep -rn "TransactionUseCase" docs` sin resultados

## 5. Verificación

- [x] 5.1 `.\gradlew.bat build` en verde, con el total de tests igual al de la línea base y los
  umbrales de JaCoCo sin tocar
- [x] 5.2 `pwsh -NoProfile -File .claude/scripts/verificar-bruno.ps1 -RecargarDatos` en verde (incluye
  `bru run . -r --env local` y `check-saldos.sql`; cubre `bruno/pending/`, `bruno/pending-batch/`,
  `bruno/pending-approve-batch/` y `bruno/shares/`), con los conteos reales; `git diff --stat dev`
  sin archivos de `docs/api/` ni de `bruno/`
