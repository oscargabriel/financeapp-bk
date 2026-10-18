# Tasks

Rutas de Java relativas a `src/main/java/com/oscargabriel/financeapp/ia/` y a su espejo en
`src/test/java`. Las decisiones citadas son las de `design.md`.

## 1. Bruno, fallando

Skills: `bruno-cli`.

Usuario y datos de `bruno/assistant/` (cuenta `Efectivo`, categoría `Mercado`, token
`{{tokenAsistente}}`), con el stub (`<funcion> <json>`, una llamada por línea, y `completar <json>`).
Van al final de la carpeta, desde `seq` 97; mirar el `seq` más alto antes de numerar. Cada uno se ve
fallar contra la app de `dev` antes del grupo 2 (sin «Otros», o con el «Otros» donde no va).

- [x] 1.1 `bruno/assistant/recibo-con-faltante.yml`: dos gastos de `recibo` 1 por 28000 y 6000, con
      `total_recibo` 38500, `categoria_recibo` `Mercado`, cuenta `Efectivo` y `fecha` 2026-10-13. Espera
      `CREATE_TRANSACTION`, montos `[28000, 6000, 4500]`, el tercero con `description` «Otros», `account`
      Efectivo, `category` Mercado y el mismo `occurredAt` que el primero, y `message` con «3 movimientos».
      Escenario: *Los productos suman menos que el total*.
- [x] 1.2 `bruno/assistant/varios-recibos.yml`: en este orden, un gasto sin `recibo` de 15000; dos de
      `recibo` 1 (10000 y 5000, `total_recibo` 16000); uno de `recibo` 2 (3000, sin total); dos de
      `recibo` 3 (7000 y 4000, `total_recibo` 10000); uno de `recibo` 4 (2000, `total_recibo` 2000).
      Espera montos `[15000, 10000, 5000, 1000, 3000, 7000, 4000, 2000]` y «Otros» solo en la
      cuarta posición. Los recibos 2 y 4 llevan un producto porque `data` admite hasta 1000 caracteres. Escenarios: *Dos recibos en un mensaje*, *Sin total*, *Los productos suman más que
      el total*, *Los productos suman el total*, *Un movimiento sin recibo junto a un recibo*.
- [x] 1.3 `bruno/assistant/recibo-categoria-inexistente.yml`: dos productos de `recibo` 1 con un total
      que pide 1000 más y `categoria_recibo` «Joyeria». Espera `NEEDS_CLARIFICATION`, `message` que empieza
      por «Movimiento 3:» y `group` en `null`. Escenario: *La categoría del recibo no existe*.
- [x] 1.4 `bruno/assistant/recibo-sin-cuenta.yml` y `bruno/assistant/recibo-completar.yml`: dos productos
      de `recibo` 1 sin cuenta (4000 y 5000, `total_recibo` 10000, `categoria_recibo` Mercado) dan
      `NEEDS_CLARIFICATION`; `completar {"cuenta":"Efectivo"}` da `CREATE_TRANSACTION` con montos
      `[4000, 5000, 1000]`, un solo «Otros», todos en Efectivo. Escenario: *Un recibo que pide aclarar la
      cuenta*.
- [x] 1.5 `bruno/assistant/folder.yml`: una línea en `docs` que diga que desde el `seq` 97 se ejerce el
      cuadre de recibos de FIN-137. `aclaracion-pendiente.yml` pasa del 96 al 102, para que su conversación
      siga guardada al llegar a `bruno/telegram/` (los requests nuevos la reemplazan y la completan).
- [x] 1.6 `bruno-personal/asistente/recibo-por-producto.yml`, sin ejecutarlo: copia de
      `mensaje-con-archivo.yml` con `file` en `archivos/recibo-productos.png` (el recibo del supermercado
      de la tarea 5.2, copiado de `build/verificacion-fin-137/`) y en `docs` qué esperar: un gasto por
      producto y «Otros» si falta para el total. La imagen se copia en la tarea 5.2, al generarla.

## 2. Los datos del recibo en la decisión

Skills: `java-architect`.

- [x] 2.1 Test primero. `infrastructure/adapter/out/assistant/GeminiAssistantAdapterTest`:
      `traduceLosDatosDelReciboACrearMovimiento` (una `functionCall` con `recibo` 1, `total_recibo` 38500
      y `categoria_recibo` llega con `"1"`, `"38500"` y el nombre); en
      `conUnaAclaracionPendienteLaInstruccionTraeLosMovimientosYLasDosReglas`, un movimiento pendiente con
      los tres datos los muestra con los nombres de `funciones.json`; y en
      `mandaLasReglasConLaFechaYLosNombresLasTresFuncionesYElModoAuto`, `crear_movimiento` declara
      `recibo` y `total_recibo` como `number` y `categoria_recibo` como `string`, fuera de `required`.
      `StubAssistantAdapterTest.completarConservaLosDatosDelRecibo`: `completar {"cuenta":"Efectivo"}`
      sobre un pendiente con `recibo`, `total_recibo` y `categoria_recibo` los conserva.
- [x] 2.2 `domain/model/AssistantDecision.CrearMovimiento`: tres componentes nuevos al final, `recibo`,
      `totalRecibo` y `categoriaRecibo` (texto, como los demás), y un constructor secundario con los 7 de
      antes que los deja en `null` (decisión 6); el javadoc dice qué es cada uno. Las construcciones de
      `FuncionesDelAsistente`, `StubAssistantAdapter` y los tests siguen compilando sin tocarse.
- [x] 2.3 `infrastructure/adapter/out/assistant/FuncionesDelAsistente`: `movimiento(JsonNode)` lee
      `recibo`, `total_recibo` y `categoria_recibo` con `texto(...)`; `argumentos(...)` los pone con
      `poner(...)` y esos nombres, después de `fecha`.
- [x] 2.4 `src/main/resources/asistente/funciones.json`: en `crear_movimiento`, `recibo` (`number`: «Solo
      en los productos leídos de un recibo o factura: número del comprobante dentro del mensaje, desde 1,
      igual en todos sus productos»), `total_recibo` (`number`: «El total que muestra ese comprobante,
      igual en todos sus productos. Omitir si no se ve») y `categoria_recibo` (`string`: «Nombre exacto
      de la categoría de gasto que tendría el recibo entero»). Ninguno en `required`. La descripción de la
      función dice «Una llamada por movimiento, y por producto de un recibo».
- [x] 2.5 `AsistenteConversacionR2dbcAdapter` no cambia: lee `movements` con el `TypeReference` del record
      y una fila sin las claves nuevas las deja en `null` (decisión 7). Lo verifica la tarea 1.4.

## 3. El cuadre en el caso de uso

Skills: ninguna (métodos privados de `AssistantUseCase`, sin puertos ni errores nuevos).

- [x] 3.1 Test primero. `application/usecase/AssistantUseCaseTest`, en `@Nested class CrearMovimiento`,
      con un helper `producto(monto, recibo, total, categoriaRecibo)` sobre `gasto(...)`:
      `losProductosQueSumanMenosQueElTotalLlevanOtrosConLaCuentaLaFechaYLaCategoriaDelRecibo`,
      `losProductosQueSumanElTotalOMasNoLlevanOtros` (parametrizado: igual y más),
      `sinTotalOConUnTotalInvalidoNoLlevanOtros` (parametrizado: sin total, `0`, `-5`, `abc`, `1.00001`),
      `unMontoInvalidoDelReciboNoLlevaOtrosYPideAclararEseMonto`,
      `cadaReciboLlevaSuOtrosDespuesDeSuUltimoProducto` (dos recibos y un gasto sin recibo entre dos
      productos del primero; `pendientes.register` recibe cada «Otros» después del último producto de su
      recibo),
      `elTotalYLaCategoriaDelReciboSonLosPrimerosQueLlegan`,
      `sinCategoriaDelReciboElOtrosLlevaLaDeLaPrimeraLlamada`,
      `unaCategoriaDelReciboQueNoExistePideAclaracionConLaPosicionDelOtros` («Movimiento 3:»). En
      `@Nested class Conversacion`: `laAclaracionDeUnReciboGuardaLasLlamadasDelModeloSinElOtros` (el
      `AssistantConversation` guardado trae solo las dos llamadas del modelo, con sus datos del recibo).
- [x] 3.2 `application/usecase/AssistantUseCase`: en `crear(...)`, antes del bucle de resolución,
      `llamadas = conOtros(llamadas)` (decisión 3). `conOtros` recorre las llamadas en orden, agrupa por
      `recibo` no vacío (`strip`), y para cada grupo cuyo primer total válido existe (`montoValido`, la regla de
      `monto(...)` sin lanzar: `Optional<BigDecimal>`) y cuyos montos son todos válidos y suman menos,
      inserta después de la última llamada del grupo un `CrearMovimiento("EXPENSE", diferencia
      .toPlainString(), cuenta y fecha de la primera, categoriaRecibo del primero que lo traiga o la
      categoria de la primera, "Otros", null…)` con el constructor de 7 (decisión 4). El javadoc de
      `crear` lo dice. `recordar(...)` no cambia: guarda `c.movimientos()` del modelo.
- [x] 3.3 `monto(...)` se apoya en `montoValido(...)` para no duplicar la regla del alta: lanza la
      aclaración de hoy cuando sale vacío. `unMontoInvalidoPideAclaracion` sigue en verde.

Verificación del grupo: `.\gradlew.bat test --tests "com.oscargabriel.financeapp.ia.*"` y los requests
del grupo 1 en verde con `verificar-bruno.ps1 -RecargarDatos -Objetivo assistant`.

## 4. La instrucción del modelo

Skills: ninguna.

- [x] 4.1 Test primero. `GeminiAssistantAdapterTest.ConArchivo`:
      `laInstruccionTrataLaVozComoTextoYNoSacaLaCuentaDeLaImagen` deja de exigir «el monto total, la
      fecha y una descripción corta» para todo comprobante y exige la regla nueva; y
      `laInstruccionPideUnMovimientoPorProductoConLosDatosDelRecibo` comprueba los textos de los
      escenarios *La instrucción pide un movimiento por producto* y *La instrucción pide los datos del
      recibo y no la diferencia* (producto, categoría del recibo, «×2», descuento negativo, descuento
      global en proporción, propina/domicilio/impuestos, `recibo`/`total_recibo`/`categoria_recibo`, «el
      sistema agrega la diferencia», «solo el total», comprobante sin productos).
- [x] 4.2 `src/main/resources/asistente/instrucciones.txt`: la regla 10 pasa a decir que de un recibo o
      factura con productos se llama `crear_movimiento` una vez por producto, con su categoría (la del
      recibo si no encaja ninguna), y con `recibo`, `total_recibo` si se ve y `categoria_recibo`; las
      líneas repetidas se juntan con la cantidad («Empanada ×2»), los descuentos se restan del producto,
      también la línea del mismo producto con valor negativo, el global se reparte en proporción, y
      propina, domicilio e impuestos que no están en el precio van aparte; el modelo no agrega la
      diferencia con el total, la agrega el sistema; un comprobante sin productos o un pedido de «solo el
      total»/«sin separar» da un gasto con el total, la fecha y una descripción corta, sin esos
      argumentos; con varias fotos, cada comprobante con su número; el texto y la nota de voz valen para
      todos; una imagen que no es comprobante no llama nada. La regla 11 (la cuenta nunca de la imagen)
      no cambia. Si la regla 10 queda larga, partirla en 10 y 11 y renumerar las siguientes, también la
      12 y 13 de `aclaracion-pendiente.txt` y lo que las cite en tests.

## 5. Documentación

Skills: ninguna.

- [x] 5.1 `docs/api/asistente.md` (~línea 70): el punto «De la foto de un recibo…» pasa a la regla por
      producto, el «Otros» que agrega el back y el gasto con el total cuando no hay productos o el
      usuario lo pide; el de varios comprobantes dice que van todos en el mismo grupo, separados por
      producto. Sin cambios en `contrato-api.md`: el endpoint no cambia.
- [x] 5.2 `docs/verificaciones-manuales.md`: una subsección *Recibos por producto* dentro de *El asistente
      con audio e imagen contra Gemini*, con los archivos en `build/verificacion-fin-137/` generados como
      los de FIN-113 (`System.Drawing`): `recibo-super.png` (Empanada 5.000 dos veces, Leche 4.200, Leche
      -800, Gaseosa 3.000, Propina 1.500, TOTAL 17.900), `recibo-parcial.png` (Bandeja paisa 28.000,
      Limonada 6.000, TOTAL 38.500) y `voucher.png` (comercio, fecha, «COMPRA» y TOTAL 23.500, sin
      productos), más `recibo-1..3.png` y `nota-dos.webm` de `build/verificacion-fin-113/`. Los `curl` y
      la tabla Esperado/Resultado/Tiempo con los escenarios «con el modelo real» de la delta. Actualizar
      la línea «Verificado por última vez» y la tabla de FIN-113 que dice «un gasto por recibo». Copiar
      `recibo-super.png` a `bruno-personal/asistente/archivos/recibo-productos.png` (tarea 1.6).

## 6. Verificación

- [x] 6.1 `.\gradlew.bat build` en verde, con el conteo real de tests y la cobertura por encima de 85 % de
      línea y 90 % de rama.
- [x] 6.2 `pwsh -NoProfile -File .claude/scripts/verificar-bruno.ps1 -RecargarDatos` en verde, con el
      conteo real de requests y tests, sin omitidos y sin cuentas descuadradas.
- [x] 6.3 Con Gemini real (`ASISTENTE_PROVEEDOR=gemini`), el procedimiento de la tarea 5.2 con los
      resultados en su tabla; si no se puede correr en la sesión, se deja dicho en la entrega.

## Workflow follow-up

- Archivar el change en la rama `feature/fin-137-recibo-por-producto` antes del PR.
- La entrega dice que el bot y el chat web cambian a la vez: no hay nada que desplegar en el front.
