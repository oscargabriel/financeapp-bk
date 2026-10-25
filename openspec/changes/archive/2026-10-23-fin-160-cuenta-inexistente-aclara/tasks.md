# Tasks

Rutas de Java relativas a `src/main/java/com/oscargabriel/financeapp/ia/` y
`src/test/java/com/oscargabriel/financeapp/ia/`.

## 1. El back exige que lo dicho nombre la cuenta

Skills: `bruno-cli`. (`CrearMovimiento` gana componentes sin cambiar de forma ni de capa, y
`ResolutorDeNombres` un método: no nombra `java-architect`.)

- [x] 1.1 Bruno primero, fallando: crear `bruno/assistant/cuenta-no-nombrada.yml` (seq 108), copia
  de `cuenta-inexistente.yml` con `data`
  `crear_movimiento {"tipo": "EXPENSE", "monto": 20000, "cuenta": "Efectivo", "cuenta_dicha": "visa gold", "categoria": "Mercado", "descripcion": "Sex shop"}`.
  Asserts: 200, `intent` `NEEDS_CLARIFICATION`, `message` contiene «visa gold», «Efectivo» y
  «Ahorros», y `group`, `report` y `balance` en `null`. `docs` del request: el caso de FIN-160 (el
  modelo eligió una cuenta que el usuario no nombró). Verifica: `bru run assistant -r --env local`
  contra la app de `dev` falla en ese request con `CREATE_TRANSACTION`. Cubre el escenario *La cuenta
  elegida no es la que nombró el usuario* y el criterio 1 con el stub.
- [x] 1.2 `application/usecase/ResolutorDeNombres.java`: método `Resultado<T> nombrado(String dicho)`
  con la regla de *Cuándo lo dicho nombra una cuenta* de `design.md`. Primero la igualdad
  normalizada; si no, la contención de palabras en los dos sentidos, sin las palabras vacías (un
  `Set<String>` constante con la lista del design). Las palabras se parten con `[^\p{L}\p{N}]+`
  sobre `normalizar`. Con `null`, en blanco o sin palabras, `Ninguno`. `buscar` no cambia, y su
  comentario sobre las coincidencias parciales sigue valiendo para él. Verifica:
  `ResolutorDeNombresTest`, un test por caso, con las cuentas de `dev@` («Efectivo», «Bancolombia
  Nómina», «CDT Bancolombia», «Nequi», «Mastercard Oro», «Visa en dólares»):
  `loDichoIgualSinTildesNiMayusculasNombraLaCuenta` («bancolombia nomina»),
  `lasPalabrasDeLoDichoEnElNombreNombranLaCuenta` («la mastercard»),
  `lasPalabrasDelNombreEnLoDichoNombranLaCuenta` («mi nequi»),
  `unaCuentaTraducidaNoSeNombra` («visa gold» → `Ninguno`),
  `unaPalabraEnComunNoBasta` («visa platino» → `Ninguno`),
  `loDichoQueNombraVariasEsAmbiguo` («bancolombia» → `Varios`),
  `laIgualdadExactaGanaALaContencion` (con «Ahorros» y «Ahorros USD», «ahorros» → «Ahorros»),
  `soloPalabrasVaciasNoNombraNada` («la de», `null`, «  » → `Ninguno`). Los tests de `buscar` siguen
  verdes.
- [x] 1.3 `domain/model/AssistantDecision.java`: `CrearMovimiento` gana `cuentaDicha` y
  `cuentaDestinoDicha` al final (12 componentes). El constructor de 7 y uno nuevo de 10, el de los
  productos de un recibo sin lo dicho, ponen `cuentaDicha = cuenta` y
  `cuentaDestinoDicha = cuentaDestino`. Actualizar el javadoc del record con los dos campos y el de
  los constructores cortos: «la cuenta se nombró tal como está en la lista».
  `infrastructure/adapter/out/assistant/FuncionesDelAsistente.java`: `movimiento` lee `cuenta_dicha`
  y `cuenta_destino_dicha` con el constructor completo, y `argumentos` los escribe después de
  `cuenta_destino`. `AsistenteConversacionR2dbcAdapter` serializa el record con Jackson y no cambia:
  una conversación guardada antes del despliegue, sin los campos, se lee con `null` y vence a los 10
  minutos. Verifica: en `StubAssistantAdapterTest` y `GeminiAssistantAdapterTest`, los JSON de
  entrada cuyo esperado usa un constructor corto agregan `cuenta_dicha` (y `cuenta_destino_dicha`)
  con el mismo valor de `cuenta`. Tests nuevos en `StubAssistantAdapterTest`:
  `leeLoQueDijoElUsuarioDeLaCuentaYLaCuentaDestino` y `sinLoQueDijoElUsuarioLlegaNull`, este último
  comparando con el constructor completo. Ajustar los textos esperados de
  `GeminiAssistantAdapterTest.conUnaAclaracionPendienteLaInstruccionTraeLosMovimientosYLasDosReglas`,
  que ahora traen `cuenta_dicha`.
- [x] 1.4 `application/usecase/AssistantUseCase.java`:
  - `DelUsuario.cuenta(String nombre, String dicho, String sujeto)` con el orden de *El orden de las
    aclaraciones* de `design.md`, sobre `resolver` y `nombrado`.
  - La sobrecarga `cuenta(nombre, sujeto)` queda para `consultarMovimientos`.
  - `resolver(CrearMovimiento, DelUsuario)` pasa `c.cuentaDicha()` y `c.cuentaDestinoDicha()`.
  - El «Otros» del recibo (hoy `new AssistantDecision.CrearMovimiento(..., primero.cuenta(), null,
    categoria, "Otros", primero.fecha())`) usa el constructor completo con `primero.cuentaDicha()`.

  Verifica: tests nuevos en `AssistantUseCaseTest`, en la clase anidada de
  `unaCuentaQueNoExistePideAclaracionConLasCuentasDelUsuario`, todos con `verifyNoInteractions(pendientes)`
  salvo los que registran:
  - `unaCuentaQueElUsuarioNoNombroPideAclaracionConLoQueDijo`: «Efectivo» con «visa gold»; el
    mensaje contiene «visa gold», «Efectivo», «Ahorros».
  - `sinLoQueDijoElUsuarioFaltaLaCuentaAunqueVengaUna`: «Efectivo» con dicho `null`; «Falta la
    cuenta».
  - `conLaCuentaVaciaLaAclaracionNombraLoQueDijo`: «» con «visa gold»; «No encontre la cuenta «visa
    gold»».
  - `loDichoQueNombraVariasPideAclaracion`: «Ahorros USD» con «usd ahorros»; «Hay varias opciones».
  - `loDichoComoParteDelNombreRegistra`: «Ahorros USD» con «la de usd»; registra en `AHORROS_USD_ID`.
  - `unaCuentaDestinoQueElUsuarioNoNombroPideAclaracion`: transferencia «Efectivo» → «Ahorros» con
    destino dicho «nequi».
  - `elOtrosDelReciboTomaLoQueDijoElUsuarioDelPrimerProducto`: productos con «Efectivo» y dicho
    «efectivo»; el «Otros» queda en `EFECTIVO_ID`.

  Los 18 movimientos existentes del test siguen verdes sin cambios, porque los constructores cortos
  copian la cuenta en lo dicho.
- [x] 1.5 Bruno: en cada JSON de `crear_movimiento` o `completar` con `cuenta` no vacía, agregar
  `cuenta_dicha` con el mismo valor, y `cuenta_destino_dicha` donde hay `cuenta_destino`. Los
  archivos se listan con `grep -rl "crear_movimiento\|completar" bruno`. Son 31 en
  `bruno/assistant/`, `bruno/telegram/` y `bruno/accounts/`, más los 9 `completar` de
  `aclaracion-*` y `webhook-aclaracion-*`. Dos excepciones:
  - `bruno/assistant/gasto-pendiente.yml` lleva `cuenta_dicha` en minúsculas y sin tildes, para
    cubrir el criterio 2 en Bruno. Agregar una línea a su `docs`.
  - En `bruno/assistant/aclaracion-sin-cuenta.yml`, `recibo-sin-cuenta.yml` y
    `bruno/telegram/webhook-aclaracion-sin-cuenta.yml`, la llamada sin cuenta sigue sin
    `cuenta_dicha`.

  `bruno-personal/` no se toca: corre con el perfil `prod`, donde el stub no existe, y sus mensajes al
  asistente son texto libre. Verifica:
  `pwsh -NoProfile -File .claude/scripts/verificar-bruno.ps1 -RecargarDatos` en verde, con
  `cuenta-no-nombrada.yml` pasando y sin requests omitidos.

## 2. La instrucción y la declaración piden lo dicho sin traducir

Sin skills de dominio.

- [x] 2.1 `src/main/resources/asistente/instrucciones.txt`: al final de la regla 3 agregar, sin
  renumerar:

  ```
     En cuenta_dicha copia las palabras con que el usuario nombró la cuenta, tal como las dijo, sin
     traducirlas, completarlas ni cambiarlas por las de la lista (en una transferencia, también
     cuenta_destino_dicha). Una cuenta de la lista solo vale si es la que el usuario nombró:
     «visa gold» no es «Mastercard Oro».
  ```

  En la regla 5: «La cuenta nunca se deduce: si el usuario no la nombra, envía la cuenta y
  cuenta_dicha vacías.».
  `src/main/resources/asistente/funciones.json`, en `crear_movimiento`:
  - A la descripción de `cuenta` agregar «Si lo que dijo el usuario no está en la lista, sus palabras
    tal cual: no la cambies por una parecida.».
  - `cuenta_dicha` nueva (`string`): «Las palabras con que el usuario nombró la cuenta, copiadas tal
    cual del mensaje o del audio, sin traducirlas ni completarlas. Vacía si no la nombra.».
  - `cuenta_destino_dicha` nueva: «Solo en TRANSFER: las palabras con que el usuario nombró la cuenta
    destino, tal cual.».
  - `cuenta_dicha` va en `required`.

  Verifica: `GeminiAssistantAdapterTest.pideCopiarLaCuentaQueDijoElUsuarioSinTraducirla`, que
  comprueba en la instrucción «En cuenta_dicha copia las palabras», «sin traducirlas» y «solo vale si
  es la que el usuario nombró». En la declaración comprueba la descripción de `cuenta_dicha`,
  `cuenta_destino_dicha` y `cuenta_dicha` dentro de `required`. Ajustar el `.contains("La cuenta
  nunca se deduce", "envía la cuenta vacía")` de
  `pideDeducirLaCategoriaQueElUsuarioNoNombraPeroNoLaCuenta` al texto nuevo de la regla 5. Cubre el
  escenario *La instrucción prohíbe traducir la cuenta*.

## 3. Contrato y verificación con Gemini real

Sin skills de dominio.

- [x] 3.1 `docs/api/asistente.md`, *A tener en cuenta* (hoy «**Los nombres se buscan exactos**…»):
  agregar que la cuenta además tiene que ser la que nombró el usuario, con el ejemplo de «visa gold»
  y la aclaración que sale, y que una referencia genérica («la tarjeta») sin palabras del nombre pide
  aclarar. Revisar si `docs/api/contrato-api.md` describe el formato del stub con los argumentos y,
  si lo hace, agregar `cuenta_dicha`.
- [x] 3.2 `docs/verificaciones-manuales.md`: sección nueva *La cuenta que nombra el usuario contra
  Gemini*, después de *La categoría de respaldo contra Gemini*. Va con el mismo formato que esa:
  cuándo correrla (al tocar la regla 3 o 5 de `instrucciones.txt`, la descripción de `cuenta` o
  `cuenta_dicha` en `funciones.json`, o `GEMINI_MODEL`), la app en el 8082 con
  `ASISTENTE_PROVEEDOR=gemini`, la función `m` y el token de `dev@`. Los mensajes son tres:
  - «Gaste 20mil en la sex Shop con visa gold»: `NEEDS_CLARIFICATION` con «visa gold» y las cuentas.
  - «almuerzo 25 mil con bancolombia nomina»: `CREATE_TRANSACTION` en «Bancolombia Nómina», el
    control sin tildes.
  - «taxi 12 mil con la mastercard»: `CREATE_TRANSACTION` en «Mastercard Oro», el control parcial.

  Correrla y anotar resultado y tiempo de cada uno en la tabla. Después, descartar los grupos
  creados. En la fila de FIN-145 del primer mensaje, dejar el resultado del 20-10-2026 y agregar
  «corregido en FIN-160, ver abajo». Si el modelo vuelve a mandar la cuenta traducida, el control del
  back la tiene que convertir en aclaración igual: anotar qué mandó en `cuenta` y en `cuenta_dicha`
  (log de `org.springframework.web` en `DEBUG`). Cubre el criterio 3 y el escenario *Una cuenta que el
  usuario no tiene, con el modelo real*.

## 4. Verificación

- [x] 4.1 `.\gradlew.bat build` en verde, con el conteo de tests y la cobertura de línea y rama.
  23-10-2026: 2061 tests, 0 fallos; línea 99,09 %, rama 93,47 %.
- [x] 4.2 `pwsh -NoProfile -File .claude/scripts/verificar-bruno.ps1 -RecargarDatos` en verde, con
  el conteo de requests y asserts. 23-10-2026: 1191/1191 requests, 761/761 tests, 2367/2367
  asserts; `check-saldos` y `check-refresh-tokens` sin hallazgos.
