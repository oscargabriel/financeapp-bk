# Tasks

Solo se tocan tests. Ningún grupo nombra skills de dominio.

## 1. La guardia de claves

Archivo: `src/test/java/com/oscargabriel/financeapp/compartido/infrastructure/adapter/out/TextosDeErrorTest.java`.

- [x] 1.1 `CLAVE_EN_EL_CODIGO` (`:34`) pasa a `"((?:error|asistente|telegram)\\.[a-z0-9][a-z0-9.-]*)"`.
  Correr `todaClaveDelCodigoExisteEnLosDosIdiomas` y verla fallar por los tres nombres de propiedades
  de configuración (`asistente.conversacion`, `asistente.proveedor`, `telegram.proveedor`; tabla de
  `design.md`). Después, en el bucle de líneas de ese test, saltar la línea que contenga
  `@ConfigurationProperties` o `@ConditionalOnProperty` (constante `Pattern` nueva,
  `PROPIEDAD_DE_CONFIGURACION`) y verlo en verde. Comprobar que muerde: cambiar a mano una clave
  `asistente.*` y otra `telegram.*` en `AssistantUseCase` y `TextosDelBot`, ver el fallo con la clave,
  el archivo y la línea, y revertir.
- [x] 1.2 Extraer la lectura de claves del código a un auxiliar privado `clavesDelCodigo()` que
  devuelva cada clave con su `archivo:línea` (con el filtro de 1.1), y usarlo en
  `todaClaveDelCodigoExisteEnLosDosIdiomas` y en el test nuevo
  `todaClaveQueNoEsDeErrorSeUsaEnElCodigo`: toma las claves de `messages.properties` que no empiezan
  por `error.`, quita las que aparecen en `clavesDelCodigo()` y las de
  `CLAVES_SIN_LITERAL` (`Set.of()`, con un comentario que diga que cada entrada lleva su porqué), y
  falla si queda alguna, nombrándola. Verlo fallar agregando a mano una clave `telegram.sobra` a los
  dos `.properties`, y revertir.
- [x] 1.3 Reescribir el javadoc de la clase (`:23-27`): cubre las claves `error.*`, `asistente.*` y
  `telegram.*` de `src/main/java` (sin los nombres de `@ConfigurationProperties` y
  `@ConditionalOnProperty`), las claves que no son de error y nadie usa salvo la lista blanca, las
  mismas claves y los mismos `{n}` en los dos idiomas, ningún texto vacío y ningún literal en las
  constraints ni en los validadores. Mencionar FIN-189 y FIN-215.
- [x] 1.4 `.\gradlew.bat test --tests "*TextosDeErrorTest"` en verde.

## 2. Los textos ingleses de las aclaraciones

Archivo: `src/test/java/com/oscargabriel/financeapp/ia/application/usecase/AssistantUseCaseTest.java`,
`@Nested class EnIngles` (`:1070-1221`), con su auxiliar `respuesta(canal, intent, message)`, la
constante `CUENTAS` y los auxiliares `gasto` y `gastoDicho` de la clase. Los datos salen de
`AsistenteMother` (cuentas Efectivo, Ahorros, Ahorros USD; categorías Mercado y Otros gastos de
gasto, Salario y Otros ingresos de ingreso, Reintegros de los dos). `MAX_DECIMALES` vale 4 y
`MAX_DESCRIPCION` 255 (`AssistantUseCase:72-73`).

Son tests de caracterización: el texto ya existe. Antes de fijar cada uno, verlo fallar con el
mensaje esperado alterado en una palabra y comprobar que el `message` real que muestra AssertJ es el
de abajo. Si el real no coincide con el texto de `messages_en.properties` resuelto (un apóstrofo, un
`{n}` corrido), es el bug que busca la tarea: se corrige en `messages_en.properties` dentro de este
change y se dice en el reporte.

- [x] 2.1 Agregar a `EnIngles`, todos con `WEB_CHAT` y `NEEDS_CLARIFICATION`. El texto esperado es
  la referencia; si difiere, aplica el párrafo anterior.

  | Test | Decisión del modelo | `message` |
  |---|---|---|
  | `ambasFechasEnIngles` | `ConsultarMovimientos("2026-10-01", null, null, null, null)` | `Give both dates of the range, or neither for the current month.` |
  | `diaInvalidoEnIngles` | `gasto("20000", "Efectivo", "Mercado", "Almuerzo", "ayer")` | `The date "ayer" is not a valid day: use YYYY-MM-DD.` |
  | `faltaElTipoEnIngles` | `CrearMovimiento(null, "20000", "Efectivo", null, "Mercado", "Almuerzo", null)` | `The transaction type is missing: an expense, an income or a transfer.` |
  | `tipoDesconocidoEnIngles` | `CrearMovimiento("PRESTAMO", "20000", "Efectivo", null, "Mercado", "Almuerzo", null)` | `I did not understand the transaction type: it can be an expense, an income or a transfer.` |
  | `montoInvalidoEnIngles` | `gasto("0", "Efectivo", "Mercado", "Almuerzo", null)` | `The amount must be a number greater than zero, with up to 4 decimals.` |
  | `descripcionInvalidaEnIngles` | `gasto("20000", "Efectivo", "Mercado", "x".repeat(256), null)` | `The description is required and can have up to 255 characters.` |
  | `variasCuentasEnIngles` | `gastoDicho("Ahorros USD", "usd ahorros")` | `There are several options for the account "usd ahorros"; use the full name. ` + `CUENTAS` |
  | `cuentaDestinoEnIngles` | `CrearMovimiento("TRANSFER", "100000", "Efectivo", "Ahorros", null, "Ahorro", null, null, null, null, "efectivo", "nequi")` | `I could not find the destination account "nequi". ` + `CUENTAS` |
  | `categoriaDelFiltroEnIngles` | `ConsultarMovimientos(null, null, null, "Viajes", null)` | `I could not find the category "Viajes". Your categories: Mercado, Salario, Reintegros, Otros gastos, Otros ingresos.` |
  | `categoriaDeGastoEnIngles` | `gasto("20000", "Efectivo", "Salario", "Almuerzo", null)` | `I could not find the category "Salario". Your expense categories: Mercado, Reintegros, Otros gastos.` |
  | `categoriaDeIngresoEnIngles` | `CrearMovimiento("INCOME", "50000", "Ahorros", null, "Mercado", "Bono", null)` | `I could not find the category "Mercado". Your income categories: Salario, Reintegros, Otros ingresos.` |

  `categoriaDelFiltroEnIngles` cubre `asistente.sujeto.categoria` y `asistente.titulo.categorias`;
  las otras diez claves, una por fila.
- [x] 2.2 `.\gradlew.bat test --tests "*AssistantUseCaseTest"` en verde.

## 3. Verificación

- [x] 3.1 `.\gradlew.bat build` en verde, con el conteo de tests y la cobertura.
- [x] 3.2 `pwsh -NoProfile -File .claude/scripts/verificar-bruno.ps1 -RecargarDatos` en verde, con
  los conteos de `bru`.
