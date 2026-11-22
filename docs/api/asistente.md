# Contrato del API — asistente

Parte del [contrato del API](contrato-api.md). Lo común a todos los endpoints —URL base, formato,
autenticación y errores— está en [generalidades.md](generalidades.md).

### `POST /api/assistant/messages`

Recibe un mensaje en lenguaje natural ("gasté 20 mil en almuerzo con la Nequi", "¿cuánto gasté este
mes?") y lo resuelve con un modelo de IA (FA-77). **Bearer.** Registra uno o varios movimientos,
corrige por número lo que acaba de registrar, consulta los movimientos o consulta el saldo, siempre del
usuario del token. El mensaje puede ser un
texto, una nota de voz o la foto de un recibo (FIN-57).

**Cuerpo — solo texto**, en `application/json`:

| Campo | Tipo | Obligatorio | Reglas |
|---|---|---|---|
| `data` | string | sí | El mensaje. No en blanco, hasta 1000 caracteres |

```json
{ "data": "gaste 20000 en almuerzo con la Nequi" }
```

**Cuerpo — con audio o imágenes**, en `multipart/form-data`, por la misma ruta:

| Parte | Obligatoria | Reglas |
|---|---|---|
| `file` | no, si viene `data` | Una parte por archivo, en cualquier orden: hasta N imágenes y como mucho un audio (FIN-113). N vale 3 por defecto y lo fija el servicio con `ASISTENTE_MAX_IMAGENES`. Cada archivo va de 1 byte a 5 MB (5 242 880 bytes), y entre todos no pasan de 10 MB (10 485 760 bytes). El `Content-Type` de cada uno tiene que ser uno de los admitidos y coincidir con el contenido. Todos estos límites los publica [`GET /api/assistant/limits`](#get-apiassistantlimits) |
| `data` | no, si viene `file` | El texto que acompaña a los archivos, una sola vez, hasta 1000 caracteres. En blanco cuenta como ausente |

En el navegador: `formData.append("file", archivo)` una vez por archivo.

| Tipo | `Content-Type` admitidos |
|---|---|
| Imagen | `image/jpeg`, `image/png`, `image/webp`, `image/heic`, `image/heif` |
| Audio | `audio/ogg`, `audio/mpeg` (MP3), `audio/wav`, `audio/aac`, `audio/flac`, `audio/webm` (el que graba Chrome o Firefox), `audio/mp4` (el que graba Safari) |

Los parámetros del tipo no cuentan: `audio/webm;codecs=opus` vale como `audio/webm`. Un `audio/webm` o
`audio/mp4` con una pista de video es 400: el contenedor es el mismo del video.

```
POST /api/assistant/messages
Authorization: Bearer <token>
Content-Type: multipart/form-data; boundary=b

--b
Content-Disposition: form-data; name="file"; filename="recibo.jpg"
Content-Type: image/jpeg

<bytes de la imagen>
--b
Content-Disposition: form-data; name="file"; filename="factura.png"
Content-Type: image/png

<bytes de la otra imagen>
--b
Content-Disposition: form-data; name="file"; filename="nota.webm"
Content-Type: audio/webm;codecs=opus

<bytes del audio>
--b
Content-Disposition: form-data; name="data"

con la Nequi
--b--
```

Con `curl`: `curl -H "Authorization: Bearer $TOKEN" -F "file=@recibo.jpg;type=image/jpeg" -F "file=@factura.png;type=image/png" -F "data=con la Nequi" .../api/assistant/messages`.

- **La nota de voz** vale como si el usuario hubiera escrito lo que dice.
- **De la foto de un recibo o factura con productos sale un gasto por producto** (FIN-137), con su
  monto, su descripción, la fecha del recibo y su categoría, o la del recibo si para el producto no
  encaja ninguna, o "Otros gastos" si tampoco hay categoría del recibo. Las líneas repetidas van
  juntas ("Empanada ×2"), los descuentos se restan del producto, y la propina, el domicilio y los
  impuestos aparte van como gastos propios. **Si los productos suman menos que el total del recibo,
  el back agrega después del último un gasto "Otros" por la diferencia**, con la cuenta y la fecha
  del recibo y la categoría del recibo ("Otros gastos" si no la tiene), y el grupo suma el total. Sin total
  visible, o si los productos suman igual o más, van tal como se leyeron.
- De un comprobante sin productos (un voucher de datáfono, una foto de solo el total), o si el
  usuario pide "solo el total" o "sin separar", sale un solo gasto con el monto total, la fecha y
  una descripción corta.
- **La cuenta nunca sale de la imagen**: va en `data` o en el audio, y si no viene la respuesta es
  `NEEDS_CLARIFICATION` pidiéndola. Una imagen que no es un comprobante es `UNSUPPORTED`.
- Con imagen y texto se usan los dos ("con la Nequi" junto a la foto).
- **Con varios comprobantes, todos van en el mismo grupo**, cada uno separado por producto, y el
  texto y la nota de voz valen para todos: tres recibos con "con la Nequi" dan un solo grupo con
  los gastos de los tres en la Nequi.
- **Los archivos no se guardan**: ni en la base ni en disco, y no aparecen en los logs. Van al
  modelo en la misma petición que el texto, en el orden en que llegaron, y se descartan al
  responder. Lo registrado guarda los mismos campos que con un texto.
- Video, cualquier otro tipo, más de N imágenes, más de un audio o más de 10 MB entre todos son 400,
  sin llamar al modelo. El back no reduce ni convierte nada: el front reduce las imágenes antes de
  enviarlas.

**200 OK** — también cuando el asistente no pudo hacer lo pedido: `intent` dice qué pasó.

```json
{
  "intent": "CREATE_TRANSACTION",
  "message": "Registre 2 movimientos: un gasto de 20.000 COP en Nequi (Restaurantes); un gasto de 15.000 COP en Nequi (Transporte). Confirmalos o descartalos.",
  "group": {
    "id": "0199a1d1-...",
    "transactions": [
      {
        "number": 1,
        "id": "0199a1d0-...",
        "type": "EXPENSE",
        "status": "PENDING",
        "amount": 20000,
        "currencyCode": "COP",
        "description": "Almuerzo",
        "occurredAt": "2026-10-10T17:30:12.345Z",
        "plannedInstallmentCount": null,
        "account": "Nequi",
        "destinationAccount": null,
        "category": "Restaurantes"
      },
      {
        "number": 2,
        "id": "0199a1d0-...",
        "type": "EXPENSE",
        "status": "PENDING",
        "amount": 15000,
        "currencyCode": "COP",
        "description": "Taxi",
        "occurredAt": "2026-10-10T17:30:12.345Z",
        "plannedInstallmentCount": null,
        "account": "Nequi",
        "destinationAccount": null,
        "category": "Transporte"
      }
    ]
  },
  "report": null,
  "balance": null
}
```

| `intent` | Qué hizo | Objeto que trae |
|---|---|---|
| `CREATE_TRANSACTION` | Registró uno o varios gastos, ingresos o transferencias **sin confirmar**, en un grupo | `group`: el `id` del grupo y `transactions`, lo registrado en el orden del mensaje. Cada elemento trae solo `number` (su posición en el mensaje, desde 1; es el que el bot de Telegram muestra), `id`, `type`, `status`, `amount`, `currencyCode`, `description`, `occurredAt`, `plannedInstallmentCount` (las cuotas de un gasto de tarjeta, `null` si no tiene) y los nombres `account`, `destinationAccount` y `category` |
| `UPDATE_TRANSACTIONS` | Corrigió, confirmó o descartó pendientes del último grupo registrado (FIN-269, FIN-270) | `group`: su `id` y en `transactions` lo que sigue pendiente de ese grupo, en el orden del registro y con el mismo formato y el mismo `number` de `CREATE_TRANSACTION`; `[]` si ya no queda ninguno. `message` dice qué corrigió, qué descartó, qué guardó, qué no pudo guardar y por qué, y qué sigue pendiente. El chat web lo muestra desde FIN-271 |
| `LIST_TRANSACTIONS` | Consultó los movimientos | `report`: el rango, los totales en la moneda base y la lista de movimientos, cada uno con las cuentas y la categoría por nombre (ver [`report`](#report)) |
| `GET_BALANCE` | Consultó ingresos, gastos y cuentas | `balance`: los totales del rango, el neto desde siempre y las cuentas activas con su saldo y, las tarjetas con cupo, su cupo disponible (ver [`balance`](#balance)) |
| `NEEDS_CLARIFICATION` | Nada: le falta o no reconoce un dato, y `message` dice cuál | Ninguno |
| `UNSUPPORTED` | Nada: lo pedido no es ninguna de las acciones del asistente | Ninguno |

Una corrección («el 1 en Mercado» tras registrar dos gastos) responde con el mismo grupo, el
`number` de cada uno intacto y la corrección ya aplicada:

```json
{
  "intent": "UPDATE_TRANSACTIONS",
  "message": "Corregí el movimiento 1.",
  "group": {
    "id": "0199a1d1-...",
    "transactions": [
      { "number": 1, "id": "0199a1d0-...", "type": "EXPENSE", "status": "PENDING", "amount": 20000,
        "currencyCode": "COP", "description": "Almuerzo", "occurredAt": "2026-10-10T17:30:12.345Z",
        "plannedInstallmentCount": null, "account": "Nequi", "destinationAccount": null,
        "category": "Mercado" },
      { "number": 2, "id": "0199a1d0-...", "type": "EXPENSE", "status": "PENDING", "amount": 15000,
        "currencyCode": "COP", "description": "Taxi", "occurredAt": "2026-10-10T17:30:12.345Z",
        "plannedInstallmentCount": null, "account": "Nequi", "destinationAccount": null,
        "category": "Transporte" }
    ]
  },
  "report": null,
  "balance": null
}
```

Confirmar una parte («confirma el 1 y el 3» tras registrar tres gastos, donde el 3 no cabe en el saldo)
responde con lo que sigue pendiente. Confirmar no es todo o nada: guarda los que se pueden y el
`message` dice por qué no pudo guardar el resto:

```json
{
  "intent": "UPDATE_TRANSACTIONS",
  "message": "Guardé el movimiento 1. No pude guardar el movimiento 3: Saldo insuficiente en Nequi: quedaría en -885.000 COP. Siguen pendientes: 2, 3.",
  "group": {
    "id": "0199a1d1-...",
    "transactions": [
      { "number": 2, "id": "0199a1d0-...", "type": "EXPENSE", "status": "PENDING", "amount": 15000,
        "currencyCode": "COP", "description": "Taxi", "occurredAt": "2026-10-10T17:30:12.345Z",
        "plannedInstallmentCount": null, "account": "Nequi", "destinationAccount": null,
        "category": "Transporte" },
      { "number": 3, "id": "0199a1d0-...", "type": "EXPENSE", "status": "PENDING", "amount": 900000,
        "currencyCode": "COP", "description": "Nevera", "occurredAt": "2026-10-10T17:30:12.345Z",
        "plannedInstallmentCount": null, "account": "Nequi", "destinationAccount": null,
        "category": "Hogar" }
    ]
  },
  "report": null,
  "balance": null
}
```

Solo viene el objeto del `intent`; los otros dos salen en `null`. `message` es un texto para
mostrar al usuario, escrito siempre por el servidor y nunca por el modelo. Como toda `description`,
no se compara: para decidir se usa `intent`.

`message` sale en el idioma guardado del usuario (`language` de [`/api/users/me`](usuarios.md)),
no en el del mensaje que mandó ni en el `Accept-Language`. Los montos y las fechas del texto siguen,
en cambio, el `numberFormat` y el `dateFormat` guardados (FIN-236), no el idioma, y se leen en cada
petición: `20.000,5 COP` con `dot-comma` y `20,000.5 COP` con `comma-dot`, y `01/10/2026` con `dmy`,
`10/01/2026` con `mdy`, `2026-10-01` con `iso` y `01/oct/2026` con `dmy-text` (`01/Oct/2026` en `en`,
sin punto). Un usuario en `en` con `dot-comma` recibe el texto en inglés con `20.000,5 COP`. Solo cambia
el texto: `amount` y las fechas de `group`, `report` y `balance` siguen igual (`2026-10-01`). Las
descripciones y los nombres de cuentas y categorías no se traducen: salen como el usuario los dijo o
como están guardados. El «Otros» que el servidor agrega a un recibo es «Other» en inglés. Con el idioma
en `en` y `comma-dot`:

```json
{
  "intent": "CREATE_TRANSACTION",
  "message": "I registered an expense of 20,000.5 COP in Efectivo (Mercado). Confirm or discard it.",
  "group": { "id": "0199a1d1-...", "transactions": [ ... ] },
  "report": null,
  "balance": null
}
```

```json
{
  "intent": "NEEDS_CLARIFICATION",
  "message": "Missing the account. Your accounts: Efectivo, ...",
  "group": null,
  "report": null,
  "balance": null
}
```

#### `report`

Lo que trae `LIST_TRANSACTIONS`. Es más liviano que
[`GET /api/reports/transactions`](reportes.md#get-apireportstransactions) (FA-148), pero sus totales
y su lista son los mismos con los mismos parámetros:

```json
{
  "intent": "LIST_TRANSACTIONS",
  "message": "Del 01/10/2026 al 31/10/2026: 3 movimientos. Ingresos 5.300.000 COP, gastos 410.000 COP, neto 4.890.000 COP.",
  "group": null,
  "report": {
    "from": "2026-10-01",
    "to": "2026-10-31",
    "currencyCode": "COP",
    "income": 5300000.0000,
    "expense": 410000.0000,
    "net": 4890000.0000,
    "transactions": [
      {
        "id": "0192a3b4-...",
        "type": "TRANSFER",
        "amount": 1000000.0000,
        "currencyCode": "COP",
        "description": "Pago de la tarjeta",
        "occurredAt": "2026-10-15T14:00:00Z",
        "account": "Bancolombia",
        "category": null
      },
      {
        "id": "0192a3b4-...",
        "type": "EXPENSE",
        "amount": 100.0000,
        "currencyCode": "USD",
        "description": "Hotel",
        "occurredAt": "2026-10-10T20:00:00Z",
        "account": "Ahorros USD",
        "category": "Viajes"
      },
      {
        "id": "0192a3b4-...",
        "type": "INCOME",
        "amount": 5300000.0000,
        "currencyCode": "COP",
        "description": "Salario",
        "occurredAt": "2026-10-01T13:00:00Z",
        "account": "Bancolombia",
        "category": "Salario"
      }
    ]
  },
  "balance": null
}
```

| Campo | Significado |
|---|---|
| `from`, `to` | El rango consultado, `YYYY-MM-DD`. Sin rango en el mensaje, el mes en curso |
| `currencyCode` | La moneda base del usuario: la de `income`, `expense` y `net` |
| `income`, `expense` | Los totales de `INCOME` y `EXPENSE` del rango en la moneda base, cada movimiento convertido con la tasa de su fecha. `0` si no hay. Las transferencias no suman en ninguno |
| `net` | `income` menos `expense`. Puede ser negativo |
| `transactions` | Los movimientos del rango, del más reciente al más antiguo |
| `id`, `type` | Los del movimiento: `EXPENSE`, `INCOME` o `TRANSFER` |
| `amount`, `currencyCode` del movimiento | El monto en la moneda de la cuenta, sin convertir: el gasto del ejemplo suma 410.000 COP a `expense`, pero sale como 100 USD |
| `occurredAt` | El instante del movimiento, en UTC |
| `account` | El nombre de la cuenta. En una transferencia, el de la cuenta de origen |
| `category` | El nombre de la categoría. `null` en una transferencia |

Solo van los movimientos confirmados que ya ocurrieron: ni los pendientes ni los programados salen
en la lista ni suman. Del reporte de `/reports` no vienen `totalsByType` ni `totalsByCategory`, ni,
en cada movimiento, `amountBase`, `scheduled`, los ids de la cuenta y la categoría, la cuenta
destino de una transferencia, `notes`, `recurrenceId`, `installment` ni lo compartido.

#### `balance`

Lo que trae `GET_BALANCE`. Tiene los mismos valores que
[`GET /api/reports/balance`](reportes.md#get-apireportsbalance) con el mismo rango, pero plano y con
menos campos (FA-148):

```json
{
  "intent": "GET_BALANCE",
  "message": "Del 01/10/2026 al 31/10/2026: ingresos 5.300.000 COP, gastos 1.905.500 COP, neto 3.394.500 COP. Desde siempre, neto 9.129.500 COP.",
  "group": null,
  "report": null,
  "balance": {
    "from": "2026-10-01",
    "to": "2026-10-31",
    "currencyCode": "COP",
    "income": 5300000.0000,
    "expense": 1905500.0000,
    "net": 3394500.0000,
    "allTimeNet": 9129500.0000,
    "accounts": [
      {
        "name": "Bancolombia",
        "currencyCode": "COP",
        "currentBalance": 12375000.0000,
        "availableCredit": null
      },
      {
        "name": "Visa",
        "currencyCode": "COP",
        "currentBalance": -658000.0000,
        "availableCredit": 4342000.0000
      }
    ]
  }
}
```

| Campo | Significado |
|---|---|
| `from`, `to` | El rango consultado, `YYYY-MM-DD`. Sin rango en el mensaje, el mes en curso. Son `period.from` y `period.to` de `/reports/balance` |
| `currencyCode` | La moneda base del usuario: la de `income`, `expense`, `net` y `allTimeNet` |
| `income`, `expense`, `net` | Los de `period`: ingresos, gastos y su diferencia en el rango. Las transferencias no cuentan |
| `allTimeNet` | El `allTime.net`: el neto con todos los movimientos del usuario, sin importar el rango |
| `accounts` | Las cuentas activas por nombre, cada una con solo su `name`, su `currencyCode`, su `currentBalance` y su `availableCredit`, en **su** moneda, sin convertir |
| `availableCredit` | El cupo disponible de la tarjeta, el mismo `availableCredit` de `/reports/balance`: el límite más el saldo, menos el capital de las cuotas que todavía no llegan. `null` si la cuenta no es una tarjeta o no tiene cupo cargado; la clave siempre viene |

De `/reports/balance` no vienen `allTime.income`, `allTime.expense` ni `debitBalance`, y de cada
cuenta no vienen `id`, `type` ni `creditLimit`.

**A tener en cuenta**

- **Lo que registra queda sin confirmar, en un grupo** (FIN-58). Entra con `"status": "PENDING"` y
  `"origin": "WEB_CHAT"`, y no mueve saldos hasta confirmarse. Se confirma o se descarta todo junto con
  `POST /api/transactions/groups/{group.id}/approve` o `/reject`, y lo que no se confirme queda en
  `GET /api/transactions/pending`, donde se aprueba o se rechaza uno a uno (ver
  [Movimientos pendientes](transacciones.md#movimientos-pendientes)). `message` pide confirmar o descartar.
- **El origen dice el canal** (FIN-112): lo que entra por este endpoint, en JSON o en multipart, es
  `WEB_CHAT`; lo que registre el bot de Telegram (FIN-61) será `TELEGRAM`
  (ver [`origin`](transacciones.md#post-apitransactions)).
- **Varios movimientos en un mensaje** ("almuerzo 20 mil y taxi 15 mil con la Nequi") se registran
  todos o ninguno: si uno no se puede resolver, es `NEEDS_CLARIFICATION`, `message` dice cuál
  ("Movimiento 2: …") y no se crea nada. Si el mensaje pide registrar y además consultar, solo se
  registra.
- **Los nombres se buscan exactos** entre las cuentas activas y las categorías del usuario, sin
  distinguir mayúsculas ni tildes ("nequi" encuentra "Nequi", pero "tarjeta" no encuentra
  "Tarjeta Débito"). Un nombre que no está, o que coincide con dos, es `NEEDS_CLARIFICATION`, y
  `message` lista los nombres válidos. Una cuenta desactivada no se encuentra.
- **La cuenta tiene que ser la que nombró el usuario** (FIN-160). Que su nombre exista no basta: el
  modelo copia aparte las palabras con que el usuario la nombró (`cuenta_dicha`, y en una
  transferencia `cuenta_destino_dicha`), y el asistente solo acepta la cuenta si esas palabras la
  nombran. Sin tildes ni mayúsculas, valen el nombre completo o una parte única de él ("la mastercard"
  nombra "Mastercard Oro"; "la de usd", "Ahorros USD"), sin contar artículos, posesivos ni
  preposiciones. Si el usuario dice "visa gold" y el modelo elige otra cuenta suya, sale
  `NEEDS_CLARIFICATION` con «No encontre la cuenta «visa gold».» y la lista de cuentas, y no se crea
  nada. Una referencia genérica ("la tarjeta") sin palabras del nombre de la cuenta también pide
  aclarar, y la respuesta del usuario completa el movimiento. Si lo dicho nombra a varias cuentas, la
  aclaración es la de ambigüedad; si falta, "Falta la cuenta". El filtro `cuenta` de una consulta no
  pasa por este control.
- **Sin categoría, la de respaldo** (FIN-145). Si el usuario no nombra la categoría, el modelo la
  deduce y, si caben varias, elige la más probable. Un gasto o un ingreso al que no le encuentra
  ninguna queda pendiente en "Otros gastos" u "Otros ingresos" (las categorías de respaldo, ver
  `isFallback` en [categorías](categorias.md)), sin `NEEDS_CLARIFICATION`; `message` dice en qué
  categoría quedó. Una categoría nombrada que el usuario no tiene sí es `NEEDS_CLARIFICATION`.
- **Fechas.** Un movimiento sin fecha, o con la de hoy, queda en el instante de la petición; con otro
  día, a las 12:00 de ese día. Una consulta sin rango usa el mes en curso; con una sola de las dos
  fechas es `NEEDS_CLARIFICATION`.
- **Cuotas de un gasto de tarjeta** (FIN-267). `crear_movimiento` acepta el argumento opcional
  `cuotas`, un entero de 1 a 48; el modelo sabe cuáles de las cuentas del usuario son tarjetas de
  crédito (sin ids, saldos ni días) y lo pone solo en gastos de tarjeta. Con 2 o más, el gasto queda
  pendiente con `plannedInstallmentCount` y `message` dice «a N cuotas» junto a ese movimiento; con 1
  o sin `cuotas`, queda en `null` como un gasto normal. En un recibo, el «Otros» que agrega el asistente
  queda sin cuotas. Al confirmar el grupo nace la compra en cuotas, como al
  aprobar un pendiente con cuotas (ver [Cuotas de un pendiente](transacciones.md#cuotas-de-un-pendiente)).
  Si las cuotas no son un entero de 1 a 48, o con 2 o más el movimiento no es un gasto, su cuenta no es
  una tarjeta `CREDIT` con día de corte y de pago, su fecha es futura o su monto no alcanza para la
  unidad mínima de la moneda por cuota, es `NEEDS_CLARIFICATION` con el motivo en `message` (una sola
  vez aunque se repita), no se crea nada y la aclaración se recuerda como la de cualquier alta.
- Lo que el alta o los reportes rechazarían (una cuenta en otra moneda, una categoría que no aplica
  al tipo, un monto inválido) no es un 400: es `NEEDS_CLARIFICATION`, con los motivos en `message`.
- **La aclaración de un alta se recuerda** (FIN-136). Cuando un alta termina en
  `NEEDS_CLARIFICATION`, el asistente guarda, por usuario y canal (chat web o bot), los movimientos
  que entendió el modelo y el `message` de la aclaración, y el mensaje siguiente por ese canal llega
  al modelo con ellos: «de Nequi» tras «Falta la cuenta» registra el gasto del mensaje anterior. Se
  olvida al registrar, al responder una consulta, con un mensaje que no la responde (`UNSUPPORTED`,
  otro gasto completo, la aclaración de una consulta) y a los 10 minutos. Un 502 del modelo la deja
  como estaba. Registrar olvida la aclaración pero recuerda el grupo registrado (ver la viñeta
  siguiente). Nunca se guarda el texto, la foto ni el audio del usuario, y la aclaración de una
  consulta no se recuerda. El hilo del chat web sigue sin guardarse: fuera de una aclaración de alta
  pendiente y del grupo recién registrado, cada mensaje es independiente.
- **El grupo registrado se recuerda y se corrige, confirma o descarta por número** (FIN-269, FIN-270). Tras un `CREATE_TRANSACTION`
  el asistente recuerda ese grupo por usuario y canal (chat web o bot), con el id del grupo y el de
  sus movimientos en el orden de la lista; un solo grupo por usuario y canal, y nunca el texto, la foto
  ni el audio. El mensaje siguiente por ese canal llega al modelo con los pendientes numerados (tipo,
  monto, cuenta, categoría, descripción, fecha y cuotas, sin ids ni saldos) y el modelo puede llamar
  `corregir_movimiento` una vez por movimiento, con `numero` y solo lo que cambia: `cuenta` (y
  `cuenta_dicha`, con el control de la viñeta de la cuenta), `categoria`, `monto`, `descripcion`,
  `fecha` y `cuotas`. Valen las reglas de `PATCH /api/transactions/{id}`; la cuenta y la categoría se
  buscan por nombre como en el alta y la fecha como ahí (hoy, el instante de la petición; otro día, a
  las 12:00). Se olvida cuando al grupo no le queda ningún pendiente (se confirmó o se descartó, por
  botón o desde la web), con un alta nueva por ese canal (registre o pida aclaración) y a los 10
  minutos, o el plazo de `ASISTENTE_CONVERSACION_VENCE`, desde la última respuesta sobre él, que
  renueva el plazo (el registro, o una corrección aplicada o no). Una consulta, un `UNSUPPORTED` o una
  falla del modelo ni lo olvidan ni cuentan.
  - **Una foto o un audio no reciben el grupo**: un mensaje con imágenes o audio llega al modelo sin
    los pendientes y sin `corregir_movimiento`, así que siempre registra o consulta; el grupo sigue
    recordado para el siguiente mensaje de texto. Reenviar la misma foto da un registro nuevo, no una
    corrección.
  - **Un dato igual al actual no es un cambio**: el campo de una corrección que coincide con el del
    pendiente (cuenta, categoría, monto, descripción, día en la zona del usuario, y las cuotas con
    «sin cuotas» igual a 1) se quita; el movimiento que se queda sin campos no se escribe, y si no
    queda ninguno el mensaje se interpreta otra vez sin el grupo (FIN-274): si así el modelo registra,
    es un alta con un grupo nuevo y el anterior no cambia (repetir un registro con un grupo recordado);
    si no, es `NEEDS_CLARIFICATION` pidiendo qué cambiar. El `message` nombra solo los números que
    cambiaron.
  - **Un registro que el modelo lee como corrección**: si una corrección cambia algo, el asistente
    vuelve a interpretar el mensaje sin el grupo (FIN-277); solo si entonces el modelo registra gastos
    cuya descripción coincide con la de un pendiente del grupo (sin tildes, mayúsculas ni espacios de
    más), la respuesta es `NEEDS_CLARIFICATION` con la pregunta de si se registran como nuevos, sin
    `group` y sin escribir nada, tampoco las confirmaciones o descartes del mismo mensaje. Si no
    coincide, o si esa segunda lectura falla, se atiende la corrección como siempre. El grupo sigue
    recordado. «Sí» registra un grupo nuevo y el anterior no cambia; el número y el dato («el 2 por
    300.000») corrigen el grupo recordado. Si el modelo lee el «sí» como una confirmación del grupo
    (una `ActuarSobreElGrupo` con solo confirmaciones, con la pregunta pendiente), se toma igual como el
    «sí»: registra un grupo nuevo con los gastos de la pregunta y no confirma nada del anterior. Un
    descarte o una corrección siguen su camino. Cada corrección que cambia algo cuesta dos llamadas al
    modelo.
  - **Los números no cambian**: el `number` es la posición en la lista del registro, aunque otro del
    grupo se confirme o se descarte. Nombrar uno que ya no está pendiente es `NEEDS_CLARIFICATION` con
    los que siguen pendientes, y no cambia nada.
  - **Las cuotas** son un entero de 1 a 48. Con número aplican a ese pendiente; sin número y con solo
    `cuotas` («a 3 cuotas»), a todos los gastos pendientes del grupo en tarjeta de crédito, aunque
    quede uno solo. 1 devuelve el gasto a una cuota (`plannedInstallmentCount` `null`). Sin ninguna
    tarjeta pendiente es `NEEDS_CLARIFICATION`.
  - **Sin número y con otra cosa que cuotas** pide el número con los que siguen pendientes, salvo que
    el grupo tenga un solo pendiente: ese se corrige.
  - **Varias correcciones en un mensaje** se aplican juntas y `message` lista los números distintos,
    de menor a mayor.
  - **Todo o nada**: una corrección que no se puede aplicar (una categoría o cuenta que no existe, un
    monto o unas cuotas inválidas, un número que no está pendiente, sin grupo recordado) es
    `NEEDS_CLARIFICATION` con el motivo, no cambia ningún movimiento del mensaje, y el grupo sigue
    recordado. Si la corrección es de un solo movimiento, el motivo lleva «Movimiento N:» antes; las
    cuotas sin número que van a varias tarjetas no lo llevan. Sin grupo recordado, `message` dice que no
    hay movimientos recientes que corregir y que se corrigen en Pendientes de la web.
  - **Lo corregido sigue `PENDING`**, sin mover saldos, y se ve en
    [`GET /api/transactions/pending`](transacciones.md#movimientos-pendientes). Si el modelo llama
    `crear_movimiento` y `corregir_movimiento` en la misma respuesta, solo se registra.
  - **Confirmar y descartar por número** (FIN-270): el modelo puede llamar `confirmar_movimientos` y
    `descartar_movimientos`, cada una con `numeros` (los que nombra el usuario) o con `excepto` («guarda
    todos menos el 2»), y sin ninguno de los dos para todos los pendientes del grupo. Confirmar tiene el
    efecto de `POST /api/transactions/{id}/approve` (un gasto pendiente en tarjeta con cuotas nace como
    compra en cuotas) y descartar, el de `/reject`. En un mismo mensaje se aplica en orden: primero se
    corrige, después se descarta y al final se confirma, con lo corregido ya aplicado. Estas funciones
    solo se ofrecen con el grupo recordado y un mensaje de texto, igual que `corregir_movimiento`.
  - **Confirmar no es todo o nada; corregir y descartar sí.** Confirmar guarda los que se pueden y deja
    pendientes los demás (saldo insuficiente, cuenta desactivada, categoría borrada), con el saldo validado
    en el orden del registro como en `POST /api/transactions/pending/approve`; `message` nombra cada uno que
    no se guardó con su motivo, y la respuesta es `UPDATE_TRANSACTIONS` aunque no se guarde ninguno. Una
    corrección o un descarte que no se puede aplicar es `NEEDS_CLARIFICATION` y no cambia nada, tampoco
    lo que se iba a confirmar.
  - **Aclaraciones nuevas** (`NEEDS_CLARIFICATION`, nada cambia y el grupo sigue recordado): nombrar un
    número que no está pendiente (con los que siguen), el mismo número para descartar y a la vez corregir o
    confirmar, una
    elección que no deja ningún pendiente («guarda todos menos el 1» con uno solo), números que no se
    leen como enteros, o no tener grupo recordado («no tengo movimientos recientes por confirmar o
    descartar»; se encuentran en Pendientes de la web). Si otra petición confirma o descarta uno de los
    pendientes mientras responde, dice que algo cambió y no aplica nada del mensaje. Si el modelo llama
    `crear_movimiento` y `confirmar_movimientos` en la misma respuesta, solo se registra.

**Errores**

| HTTP | `code` | `field` | Cuándo |
|---|---|---|---|
| 400 | `VALIDATION_ERROR` | `data` | Falta, está en blanco o pasa de 1000 caracteres. En multipart: no vienen ni `data` ni `file`, `data` pasa de 1000 caracteres o viene dos veces |
| 400 | `VALIDATION_ERROR` | `file` | Un archivo vacío, por encima de 5 MB, de un tipo que no está en la tabla o con un contenido que no corresponde a su `Content-Type`; más de N imágenes, más de un audio, o más de 10 MB entre todos. Sale un error por vez, el primero que se encuentra. Con más de un archivo, la descripción dice cuál falló, contado desde 1 en el orden de las partes: `Archivo 2: el archivo tiene que ser…` |
| 400 | `VALIDATION_ERROR` | el nombre de la parte | Una parte que no es `data` ni `file` |
| 401 | `UNAUTHENTICATED` | `authorization` | Sin token, token inválido o la credencial Basic |
| 413 | `PAYLOAD_TOO_LARGE` | `body` | El cuerpo JSON excede el límite de lectura |
| 415 | `VALIDATION_ERROR` | `request` | El cuerpo no es `application/json` ni `multipart/form-data` |
| 429 | `TOO_MANY_REQUESTS` | `data` | El usuario agotó su cupo de mensajes válidos en la instancia. `Retry-After` indica cuántos segundos debe esperar |
| 502 | `EXTERNAL_SERVICE_ERROR` | `server` | El modelo falló o no respondió a tiempo aun después de un reintento que hace el back; la respuesta llega como mucho a los 30 s. No se registró nada: se puede reintentar |

Cada usuario comparte el cupo del chat web y de Telegram en la instancia que recibe el mensaje. Los
topes por defecto son 10 mensajes en el último minuto y 200 en las últimas 24 horas. Si se agota
alguno, se rechaza el mensaje antes de consultar al modelo. `Retry-After` indica la espera hasta que
ambas ventanas tengan cupo, redondeada hacia arriba a segundos enteros. Un mensaje inválido o
rechazado queda fuera del conteo. Un mensaje admitido consume un turno aunque el modelo falle o
necesite interpretar el mensaje varias veces.

### `GET /api/assistant/limits`

Los límites que `POST /api/assistant/messages` aplica a un mensaje en multipart (FIN-114), para que el
chat no ofrezca adjuntar lo que el API rechaza. **Bearer.** No llama al modelo y se puede consultar con
el cupo de mensajes agotado. Los valores son los mismos con los que valida el mensaje: si el servicio
cambia `ASISTENTE_MAX_IMAGENES`, cambian a la vez lo publicado y lo que se rechaza.

**Respuesta 200**

```json
{
  "maxImages": 3,
  "maxAudios": 1,
  "maxFileBytes": 5242880,
  "maxTotalBytes": 10485760,
  "maxTextLength": 1000,
  "imageTypes": ["image/jpeg", "image/png", "image/webp", "image/heic", "image/heif"],
  "audioTypes": ["audio/ogg", "audio/mpeg", "audio/wav", "audio/aac", "audio/flac", "audio/webm", "audio/mp4"]
}
```

| Campo | Tipo | Qué es |
|---|---|---|
| `maxImages` | number | Imágenes por mensaje (N). 3 por defecto; lo fija el servicio con `ASISTENTE_MAX_IMAGENES` |
| `maxAudios` | number | Audios por mensaje |
| `maxFileBytes` | number | Tamaño máximo de cada archivo, en bytes: se compara con `File.size` |
| `maxTotalBytes` | number | Tamaño máximo de todos los archivos juntos, en bytes |
| `maxTextLength` | number | Caracteres máximos de `data` |
| `imageTypes` | string[] | `Content-Type` de imagen admitidos |
| `audioTypes` | string[] | `Content-Type` de audio admitidos. Los parámetros no cuentan: `audio/webm;codecs=opus` es `audio/webm` |

**Errores**

| HTTP | `code` | `field` | Cuándo |
|---|---|---|---|
| 401 | `UNAUTHENTICATED` | `authorization` | Sin token, token inválido o la credencial Basic |
