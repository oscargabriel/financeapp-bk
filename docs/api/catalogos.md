# Contrato del API — catálogos

Parte del [contrato del API](contrato-api.md). Lo común a todos los endpoints —URL base, formato,
autenticación y errores— está en [generalidades.md](generalidades.md).

### Catálogos — `GET /api/catalogs/*`

Los valores que aceptan los formularios de cuenta y de movimiento, para que el cliente no los copie
de este documento. **Bearer** en las cuatro rutas. Ninguna tiene parámetros salvo `categories`.

**`GET /api/catalogs/account-types`** y **`GET /api/catalogs/transaction-types`** — 200 OK, en este
orden:

```json
[{ "code": "CASH", "description": "Efectivo" }]
```

| Catálogo | `code` | `description` en `es` | `description` en `en` |
|---|---|---|---|
| account-types | `CASH` | Efectivo | Cash |
| account-types | `DEBIT` | Cuenta débito | Debit account |
| account-types | `CREDIT` | Tarjeta de crédito | Credit card |
| account-types | `SAVINGS` | Cuenta de ahorros | Savings account |
| account-types | `INVESTMENT` | Inversión | Investment |
| account-types | `OTHER` | Otra | Other |
| transaction-types | `EXPENSE` | Gasto | Expense |
| transaction-types | `INCOME` | Ingreso | Income |
| transaction-types | `TRANSFER` | Transferencia | Transfer |

El API recibe y devuelve siempre el `code`; `description` es solo para mostrar. Sale en el idioma de
la petición, con la misma regla que la `description` de los errores: con Bearer, el `language` guardado
del usuario ([El idioma de `description`](generalidades.md#el-idioma-de-description)). `code` no
cambia con el idioma.

**`GET /api/catalogs/currencies`** — 200 OK, las monedas activas ordenadas por código. Son las que
acepta `currencyCode` en `POST /api/accounts`. El alta de movimientos admite cuentas en cualquiera
de ellas: cada movimiento va en la moneda de su cuenta, y uno que llegue en otra moneda activa se
convierte y queda pendiente (ver [`POST /api/transactions`](transacciones.md#post-apitransactions)). Las
[series recurrentes](recurrentes.md#series-recurrentes) y las [compras en cuotas](cuotas.md#compras-en-cuotas) también admiten
cuentas en cualquiera de ellas, y van en la moneda de su cuenta.

`name` también sigue el idioma de la petición: en `es`, el nombre guardado de la moneda; en `en`, el
nombre en inglés de las nueve de la semilla (`COP` Colombian peso, `USD` US dollar, `EUR` Euro, `MXN`
Mexican peso, `VES` Venezuelan bolívar, `ARS` Argentine peso, `CLP` Chilean peso, `PEN` Peruvian sol,
`BRL` Brazilian real). Una moneda activa sin nombre en inglés sale con el guardado. `code` y `symbol` no
cambian.

```json
[{ "code": "COP", "name": "Peso colombiano", "symbol": "$" }]
```

Con un usuario en `en`: `[{ "code": "COP", "name": "Colombian peso", "symbol": "$" }]`.

**`GET /api/catalogs/categories`** — 200 OK, las categorías del usuario del token como
`{ "id", "name", "isFallback" }`, con el mismo orden y el mismo filtro `appliesTo` que
[`GET /api/categories`](categorias.md#get-apicategories), y el mismo 400 si el valor no es válido. Para mostrar
ícono o color, usa ese endpoint. `isFallback` es `true` solo en las dos categorías de respaldo.

```json
[{ "id": "0199a1c0-...", "name": "Mercado", "isFallback": false }]
```
