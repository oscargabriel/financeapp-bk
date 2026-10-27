# Tasks

## 1. `Plan.daAccesoTotal()`

Skills: `java-architect` (comportamiento nuevo en un record/enum de dominio).

- [x] 1.1 Crear `src/test/java/com/oscargabriel/financeapp/core/domain/model/PlanTest.java` con
  `gratisNoDaAccesoTotal` (`FREE` → `false`) y `pagoDaAccesoTotal` (`PAID` → `true`), y verlo fallar
  por no compilar. Después, en `core/domain/model/Plan.java`, constructor `Plan(boolean accesoTotal)`,
  campo `private final boolean accesoTotal`, `FREE(false)`, `PAID(true)` y `daAccesoTotal()`; el
  javadoc dice que cada valor declara si da acceso total. Verifica: `gradlew test --tests "*PlanTest"`.

## 2. Los siete puntos usan `daAccesoTotal()`

Sin skills: solo reemplaza la comparación por el método, sin cambiar la forma de ninguna clase.

Riesgo, ítem 2 (la regla que decide el 403 `FULL_ACCESS_REQUIRED` y si el bot responde): las tareas
de este grupo son las que lo tocan, y lo cubren los tests de cada una, que no cambian.

- [x] 2.1 `core/application/usecase/AccesoTotal.java`, `exigir`: `.filter(plan -> plan == Plan.FREE)`
  → `.filter(plan -> !plan.daAccesoTotal())`; el javadoc de la clase deja de decir que la regla vive
  en `ResolvePlanPort` y nombra `Plan.daAccesoTotal()`. Verifica: `AccesoTotalTest`
  (`enGratisFallaConElRechazoSobrePlan` y el de pago), sin cambios en el test.
- [x] 2.2 `core/application/usecase/AffiliationUseCase.java`, `conAcceso` (línea 127):
  `plan == Plan.PAID` → `plan.daAccesoTotal()`. Verifica: `AffiliationUseCaseTest`
  (`diceSiCadaPersonaAceptadaTieneAccesoTotalYDejaNuloLoDemas`, `aceptaYDevuelveLaRelacionComoQueda`,
  `aceptarTraeSiQuienEnvioNoTieneAccesoTotal`), que ya cubre con y sin acceso.
- [x] 2.3 `puente/PlanDelBotAdapter.java`, `accesoTotal`: `.map(plan -> plan == Plan.PAID)` →
  `.map(Plan::daAccesoTotal)`. Verifica: `PlanDelBotAdapterTest` (`elPlanPagoTieneAccesoTotal`,
  `elPlanGratisNoTieneAccesoTotal`).
- [x] 2.4 `core/application/usecase/CreateTransactionsUseCase.java`, el método que junta las personas
  sin acceso (línea 141): `plan == Plan.FREE` → `!plan.daAccesoTotal()`. Verifica:
  `CreateTransactionsUseCaseTest` (`unUsuarioGratisQueComparteRecibe403SinLeerNiGuardarNada`,
  `unaPersonaGratisEnUnaParteEsUnErrorDeEsaParteYNoSeGuardaNada`,
  `laPersonaGratisYUnaCuentaAjenaSalenJuntasEnElMismoError` y los de pago).
- [x] 2.5 `core/application/usecase/TransactionUseCase.java`, las tres comparaciones `plan == Plan.FREE`
  (líneas 163, 359 y 484) → `!plan.daAccesoTotal()`. Si el import de `Plan` queda sin uso en alguna
  de las clases del grupo, se quita. Verifica: `TransactionUseCaseTest`, clase `ConPlanGratis`, y los
  de pago del resto de la clase.
- [x] 2.6 `grep -rn "Plan\.\(FREE\|PAID\)" src/main` solo devuelve `Plan.java` y `ResolvePlanUseCase`.
  Verifica: la salida del grep.

## 3. Verificación

- [x] 3.1 `gradlew build` en verde, con el conteo de tests y la cobertura.
- [x] 3.2 `verificar-bruno.ps1 -RecargarDatos` en verde (`bruno/` no cambia; confirma que ninguna
  respuesta del API cambió), con los conteos.
