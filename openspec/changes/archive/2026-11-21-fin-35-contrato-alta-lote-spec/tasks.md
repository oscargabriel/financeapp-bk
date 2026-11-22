# Tasks

Sin código de producción. Los requisitos describen lo que el alta ya hace; cada escenario lo cubre un
test o un request que ya existe, salvo el de no idempotencia, que cubre el grupo 1.

| Requisito | Escenario | Lo verifica |
|---|---|---|
| El alta en lote es todo o nada | Un elemento inválido entre válidos | `bruno/transactions/lote-con-elementos-invalidos.yml` + `saldos-sin-cambios.yml` |
| | Una referencia ajena | `bruno/transactions/lote-con-cuenta-ajena.yml` + `saldos-sin-cambios.yml` |
| | Lote válido | `bruno/transactions/lote-de-varios.yml`; `TransactionControllerTest.respondeCreadoConLosMovimientosEnElOrdenQueLosEntregaElCasoDeUso` |
| Tamaño del lote | Lote vacío | `bruno/transactions/lote-vacio.yml`; `TransactionControllerTest.rechazaUnLoteVacio` |
| | Lote de 501 elementos | `bruno/transactions/lote-de-501.yml`; `TransactionControllerTest.elTamanoInvalidoTapaLosErroresDeLosElementos` |
| | Cuerpo de más de 1 MB | `bruno/transactions/cuerpo-demasiado-grande.yml` |
| Todos los errores del lote en una respuesta | Errores en varios elementos | `bruno/transactions/lote-con-elementos-invalidos.yml`; `TransactionControllerTest.devuelve400ConLosErroresDeCadaElementoIndexadosSinLlamarAlCasoDeUso` |
| | Un elemento nulo | `TransactionControllerTest.unElementoNuloEsUnErrorDeEseIndice` |
| El alta en lote no es idempotente | El mismo lote dos veces | `bruno/transactions/lote-repetido-primero.yml` y `lote-repetido-segundo.yml` (grupo 1) |

## 1. Request de Bruno de la no idempotencia

Skills: `bruno-cli`.

- [x] 1.1 Crear `bruno/transactions/lote-repetido-primero.yml` (seq 75, `info.name` «Lote repetido,
      primer envío»): `POST {{baseUrl}}/transactions` con bearer `{{tokenTransacciones}}` y un lote
      de un `INCOME` de 20000 sobre `{{idOrigen}}` con categoría `{{idSalario}}`, descripción
      «Ingreso repetido» y `occurredAt` fijo en el pasado (`2026-09-22T09:00:00-05:00`). Aserta 201 y
      un elemento, y guarda su id con `bru.setVar("idLoteRepetido", …)`. Ingreso y al final de la
      carpeta: no choca con el saldo no negativo ni mueve los saldos que comprueban los requests
      anteriores (design.md, decisión 5). Verifica: `bru run transactions/lote-repetido-primero.yml -r --env local`
      desde `bruno/` dentro de la corrida del grupo 2.
- [x] 1.2 Crear `bruno/transactions/lote-repetido-segundo.yml` (seq 76, «Lote repetido, segundo
      envío») con el mismo cuerpo exacto que 1.1. Aserta 201, un elemento, y un test «crea otro
      movimiento con el mismo cuerpo» que compara su `id` con `bru.getVar("idLoteRepetido")` y exige
      que sean distintos. `docs:` explica que el alta no es idempotente y cómo se borra un duplicado.
      Verifica: la corrida del grupo 2 lo reporta en verde.
- [x] 1.3 No se replican en `bruno-personal/`: no son un endpoint nuevo ni cambian ruta, cuerpo o
      autenticación del `POST /api/transactions` que ya está ahí, y correrlos contra Neon crearía
      movimientos duplicados reales. Verifica: `git status` no muestra cambios fuera de `bruno/` y
      `openspec/` (bruno-personal está ignorado; no se toca).

## 2. Memoria y verificación

- [x] 2.1 Borrar la memoria `contrato-alta-lote.md` de Claude y quitar su línea «Contrato del alta
      en lote» de su `MEMORY.md`. Antes, comprobar que los puntos 1 a 4 están en la delta y su porqué
      en `design.md`; el punto 5 ya está en «Saldo suficiente en el alta en lote». Verifica: el
      archivo no existe y `grep -n contrato-alta-lote MEMORY.md` no devuelve nada.
- [x] 2.2 `openspec validate fin-35-contrato-alta-lote-spec` en verde y sin warnings.
- [x] 2.3 `.\gradlew.bat build` en verde, con el conteo real de tests.
- [x] 2.4 `pwsh -NoProfile -File .claude/scripts/verificar-bruno.ps1 -RecargarDatos` en verde, con
      el conteo real de requests y tests, incluidos los dos nuevos.

## Workflow follow-up

- Archivar el change en la misma rama: la delta pasa a `openspec/specs/transacciones/spec.md`.
- Entregar con `tareas-jira` (`references/entregar.md`).
