# Tasks

## 1. Identificador de categoría en el resumen de Inicio

Skills: `java-architect`, `bruno-cli`.

Las clases Java están bajo `com/oscargabriel/financeapp/core` en `src/main/java` o `src/test/java`, según corresponda.

- [x] 1.1 Ampliar `infrastructure/adapter/in/web/HomeSummaryControllerTest.java` en `resumen()` y `devuelveElResumenDelUsuarioDelToken()`. Usar `ReportMother.unGasto(...)` para incluir un gasto con categoría y otro sin ella en las dos listas. Afirmar el UUID esperado en ambos arreglos y comprobar que `categoryId` y `categoryName` estén presentes con valor JSON `null` para el segundo. Conservar las aserciones existentes de nombre, monto y proporción. Correr el método y observar el RED por la ausencia de `categoryId`.
- [x] 1.2 Ampliar `bruno/home/resumen-escenario.yml` para exigir `categoryId` entre las claves de cada tipo de gasto y comprobar el formato UUID de los gastos categorizados en ambas listas. Verificar que «Mensualidad» traiga `idGimnasioEscenario` en las dos listas. Ese valor ya lo guarda `bruno/categories/listar-categorias.yml` antes de `bruno/home/`. Correr Bruno con ese orden y observar el RED por el campo ausente. PostgreSQL exige categoría en gastos confirmados, por lo que el escenario con `null` se cubre en la prueba web del punto 1.1.
- [x] 1.3 Agregar `categoryId` a `ExpenseItem` y `TopExpenseItem` en `infrastructure/adapter/in/web/dto/HomeSummaryResponse.java`. En `ExpenseItem.from(ReportedTransaction)` y `TopExpenseItem.from(HomeSummary.TopExpense)`, serializar `ReportedTransaction.categoryId()` como texto UUID o `null`, igual que `TransactionReportResponse.Item.from(...)`. Correr el test de 1.1 y el request de 1.2 en verde.
- [x] 1.4 En `docs/api/reportes.md`, sección `GET /api/reports/home`, incluir `categoryId` en cada gasto del ejemplo y explicar su valor y nulabilidad en la tabla. Actualizar la fila del endpoint en `docs/api/contrato-api.md`. Revisar ambos contra el JSON cubierto por `HomeSummaryControllerTest` y `bruno/home/resumen-escenario.yml`.
- [x] 1.5 Actualizar la descripción del request existente `bruno-personal/reportes/inicio.yml` con el nuevo campo en ambas listas. Inspeccionar que conserva método `GET`, ruta y autenticación. Comparar con `docs/api/reportes.md` sin ejecutar el request contra Neon.

## 2. Verificación completa

Skills: `verificar`.

- [x] 2.1 Correr `gradlew build` y la colección completa con `bru run . -r --env local` mediante `verificar`. Registrar los conteos reales. La colección verifica también el reporte con listas vacías, el parámetro desconocido y los 401 de `bruno/home/resumen-sin-credenciales.yml` y `bruno/home/resumen-con-basic.yml` con `UNAUTHENTICATED` en `authorization`.
