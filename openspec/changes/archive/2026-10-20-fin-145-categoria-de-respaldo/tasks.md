# Tasks

## 1. La categoría ausente cae en la de respaldo

Skills: `bruno-cli`. (`UserCategory` gana un componente sin cambiar de forma ni de capa: no nombra
`java-architect`.)

- [x] 1.1 Bruno primero, fallando: en `bruno/assistant/gasto-sin-categoria.yml` cambiar `seq` de 19
  a 106 y el `data` por un solo mensaje con cinco llamadas: un gasto sin `categoria` (8000, Efectivo,
  «Tinto»), un ingreso sin `categoria` (50000, Efectivo, «Rifa»), y dos productos de `recibo` 1 sin
  `categoria` ni `categoria_recibo` (4000 y 5000, Efectivo) con `total_recibo` 10000. Asserts: 200,
  `intent` `CREATE_TRANSACTION`, `group.transactions` de 5 con `category` «Otros gastos»,
  «Otros ingresos», «Otros gastos», «Otros gastos» y la última con `description` «Otros», 1000 y
  «Otros gastos»; `status` pendiente; guardar `bru.setVar("grupoSinCategoria", …)`. Reescribir su
  `docs` con la regla nueva. Crear `bruno/assistant/descartar-sin-categoria.yml` (seq 107), copia de
  `descartar-grupo.yml` con `{{grupoSinCategoria}}`. En `pendientes-sin-las-aclaraciones.yml`
  cambiar el `docs` («Ninguna de las tres aclaraciones anteriores…»): el conteo de 2 no cambia
  porque el gasto sin categoría ya no corre antes. Verifica: `bru run assistant -r --env local`
  contra la app de `dev` falla en `gasto-sin-categoria.yml` con `NEEDS_CLARIFICATION`.
- [x] 1.2 `ia/domain/model/UserCategory.java`: componente `boolean fallback` al final.
  `ia/infrastructure/adapter/out/persistence/AsistenteNombresR2dbcAdapter.java`: `CATEGORIAS`
  selecciona `is_fallback` y `findLiveCategories` lo pasa (`Boolean.TRUE.equals(...)`, como
  `CategoryR2dbcAdapter`). `src/test/.../ia/support/AsistenteMother.java`: las categorías existentes
  con `false` y dos nuevas, `OTROS_GASTOS_ID` («Otros gastos», `EXPENSE`, `true`) y
  `OTROS_INGRESOS_ID` («Otros ingresos», `INCOME`, `true`); ajustar `AssistantUseCaseTest:310`. Lo
  verifica la compilación y Bruno (el adapter está excluido de la cobertura).
- [x] 1.3 TDD en `AssistantUseCaseTest`, primero en rojo: reemplazar
  `unGastoSinCategoriaPideAclaracion` por `unGastoSinCategoriaQuedaEnOtrosGastos` (registra con
  `OTROS_GASTOS_ID`, el `message` dice «(Otros gastos)» y la conversación se borra);
  `unIngresoSinCategoriaQuedaEnOtrosIngresos`; `unProductoSinCategoriaTomaLaDelRecibo`;
  `unProductoSinCategoriaNiLaDelReciboQuedaEnOtrosGastos`; en el bloque del recibo,
  `sinNingunaCategoriaElOtrosQuedaEnOtrosGastos`; y `sinLaDeRespaldoPideLaCategoria` (usuario sin las
  dos de respaldo: `NEEDS_CLARIFICATION` con «Falta la categoria», sin registrar). La categoría
  nombrada que no existe ya la cubren `unaCategoriaQueNoAplicaAlTipoPideAclaracion` y
  `unaCategoriaDelReciboQueNoExistePideAclaracionConLaPosicionDelOtros`: no cambian.
- [x] 1.4 `ia/application/usecase/AssistantUseCase.java`: en `resolver`, el nombre de la categoría
  es `categoria()` o, si viene vacía, `categoriaRecibo()`; en `DelUsuario.categoriaPara`, con el
  nombre vacío, la viva con `fallback()` y `appliesTo()` igual al alcance del tipo, y si no hay, la
  `Aclaracion` «Falta la categoria» de hoy. Actualizar el javadoc de `otros(...)` (la categoría puede
  quedar nula y la resuelve la de respaldo). `otros(...)` no cambia de código. Verifica: los tests de
  1.3 en verde y `bruno/assistant/gasto-sin-categoria.yml` en verde.
- [x] 1.5 `src/main/resources/asistente/instrucciones.txt`, regla 4: «Si caben varias, elige la más
  probable. Si no encaja ninguna, no la envíes: el sistema la registra en la categoría de respaldo».
  `funciones.json`, descripción de `categoria`: «…si caben varias, elige la más probable; omítela
  solo si no encaja ninguna». `GeminiAssistantAdapterTest.pideDeducirLaCategoriaQueElUsuarioNoNombraPeroNoLaCuenta`:
  primero en rojo, exige «elige la más probable» y «Si no encaja ninguna» en la instrucción y
  «elige la más probable» y «omítela solo si no encaja ninguna» en la función, y ya no
  «Si ninguna encaja con claridad».
- [x] 1.6 `docs/api/asistente.md`: en las reglas (junto a «Los nombres se buscan exactos»), un
  punto nuevo: un gasto o un ingreso sin categoría queda en «Otros gastos» u «Otros ingresos», y un
  producto sin categoría toma la del recibo y, sin ella, «Otros gastos»; en el punto del recibo
  (línea ~71), que el «Otros» sin ninguna categoría va a «Otros gastos». Sin cambio en
  `contrato-api.md`: el endpoint no cambia.
- [x] 1.7 `bruno-personal/` no se toca: la ruta, el cuerpo y la autenticación del endpoint no
  cambian, y el request cambiado simula al modelo con el stub, que con el perfil `prod` no existe.
- [x] 1.8 Gemini real, como en *La respuesta a una aclaración contra Gemini* de
  `docs/verificaciones-manuales.md` (puerto 8082, `ASISTENTE_PROVEEDOR=gemini`, token de
  `dev@financeapp.local`): «Gaste 20mil en la sex Shop con visa gold» (esperado: aclaración de la
  cuenta, nunca de la categoría), «de nequi» (esperado: `CREATE_TRANSACTION` de 20000 en Nequi, en
  «Otros gastos» o la más probable), y «me gane 50 mil en una rifa con nequi» (esperado: ingreso
  pendiente, en «Otros ingresos» o la más probable). Descartar los grupos creados. Agregar a
  `docs/verificaciones-manuales.md` una sección *La categoría de respaldo contra Gemini* con los
  comandos, la tabla de esperado y resultado con la fecha y el modelo, y la línea de cuándo
  repetirla (al tocar la regla 4 de `instrucciones.txt` o la descripción de `categoria`).

## 2. Verificación

- [x] 2.1 `.\gradlew.bat build` en verde, con el conteo de tests y la cobertura de línea y rama.
- [x] 2.2 `pwsh -NoProfile -File .claude/scripts/verificar-bruno.ps1 -RecargarDatos` en verde (o
  `-Puerto 8081` si el 8080 está ocupado), con el conteo de requests y el chequeo de saldos.

## Workflow follow-up

- Archivar el change en la misma rama y entregar con `entregar.md` de `tareas-jira`.
