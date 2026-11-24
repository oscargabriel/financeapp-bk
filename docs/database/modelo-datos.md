# Modelo de datos — financeapp-bk

Esquema `finance` sobre PostgreSQL 14+. La fuente de verdad es
[`schema.sql`](schema.sql); este documento explica el porqué de las decisiones y
cómo se usa el modelo.

## Diagrama

```mermaid
erDiagram
    currencies      ||--o{ exchange_rates : "from / to"
    currencies      ||--o{ users          : "moneda base"
    currencies      ||--o{ accounts       : denomina
    currencies      ||--o{ transactions   : denomina
    currencies      ||--o{ budgets        : denomina
    users           ||--o{ accounts       : posee
    users           ||--o{ categories     : personaliza
    users           ||--o{ transactions   : registra
    users           ||--o{ budgets        : define
    accounts        |o--o{ transactions   : "origen (un pendiente puede no tenerla)"
    accounts        ||--o{ transactions   : destino
    categories      ||--o{ transactions   : clasifica
    users           ||--o{ recurrences    : programa
    accounts        ||--o{ recurrences    : "carga a"
    categories      ||--o{ recurrences    : clasifica
    recurrences     |o--o{ transactions   : "ocurrencia de"
    users           ||--o{ installment_purchases : compra
    accounts        ||--o{ installment_purchases : "se difiere en"
    categories      ||--o{ installment_purchases : clasifica
    installment_purchases |o--o{ transactions : "cuota de"
    categories      ||--o{ budgets        : "tope por categoría"
    default_categories ..|| categories    : "se copia al registrarse"
    users           ||--o{ refresh_tokens : "sesiones de"
    users           ||--o{ assistant_conversations : "aclaración pendiente"
    users           ||--o{ affiliations   : solicita
    users           |o--o{ affiliations   : recibe
    users           ||--o{ expense_shares : "paga"
    users           ||--o{ expense_shares : "debe"
    currencies      ||--o{ expense_shares : denomina
    transactions    |o--o{ expense_shares : "parte de"
    expense_shares  |o--o{ transactions   : "pendiente de"
    users           |o--o{ transactions   : "compartido por"

    users {
        uuid id PK
        varchar email UK
        varchar password_hash
        varchar first_name
        varchar last_name
        varchar phone UK
        date birth_date
        bigint telegram_chat_id UK
        char base_currency_code FK
        varchar timezone
        boolean is_active
        timestamptz deleted_at
        int token_version
        varchar google_sub UK
        varchar plan
        timestamptz plan_ends_at
        char language
        varchar date_format
        varchar number_format
    }

    accounts {
        uuid id PK
        uuid user_id FK
        varchar name
        varchar type
        char currency_code FK
        numeric initial_balance
        numeric current_balance
        numeric credit_limit
        smallint statement_day
        smallint payment_due_day
        numeric monthly_interest_rate
        boolean charges_single_installment_interest
        boolean is_active
        timestamptz deleted_at
    }

    categories {
        uuid id PK
        uuid user_id FK
        varchar name
        varchar applies_to
        varchar icon
        char color
        boolean is_system
        boolean is_fallback
        timestamptz deleted_at
    }

    transactions {
        uuid id PK
        uuid user_id FK
        uuid account_id FK
        uuid destination_account_id FK
        uuid category_id FK
        varchar type
        numeric amount
        numeric destination_amount
        char currency_code FK
        numeric exchange_rate
        numeric amount_base
        varchar description
        timestamptz occurred_at
        varchar origin
        varchar status
        uuid recurrence_id FK
        uuid installment_purchase_id FK
        smallint installment_number
        numeric installment_principal
        smallint planned_installment_count
        uuid shared_by_user_id FK
        uuid share_id FK
    }

    affiliations {
        uuid id PK
        uuid requester_id FK
        varchar addressee_email
        uuid addressee_id FK
        varchar status
    }

    expense_shares {
        uuid id PK
        uuid source_transaction_id FK
        uuid payer_id FK
        uuid debtor_id FK
        numeric amount
        char currency_code FK
        varchar description
        timestamptz occurred_at
        varchar status
        timestamptz resolved_at
    }

    recurrences {
        uuid id PK
        uuid user_id FK
        uuid account_id FK
        uuid category_id FK
        varchar type
        numeric amount
        varchar description
        varchar frequency
        smallint interval_count
        smallint day_of_week
        smallint day_of_month
        date start_date
        date end_date
        smallint occurrence_limit
        integer generated_count
        integer prior_count
        varchar status
    }

    installment_purchases {
        uuid id PK
        uuid user_id FK
        uuid account_id FK
        uuid category_id FK
        numeric amount
        varchar description
        date purchase_date
        smallint installment_count
        numeric monthly_interest_rate
        varchar status
    }

    budgets {
        uuid id PK
        uuid user_id FK
        date period_month
        uuid category_id FK
        numeric amount
        char currency_code FK
    }

    currencies {
        char code PK
        varchar name
        varchar symbol
        smallint decimal_places
        boolean is_active
    }

    exchange_rates {
        uuid id PK
        char from_currency_code FK
        char to_currency_code FK
        numeric rate
        date rate_date
        varchar source
    }

    default_categories {
        uuid id PK
        varchar name UK
        varchar applies_to
        varchar icon
        char color
        smallint sort_order
        boolean is_fallback
        char language UK
    }

    registration_allowlist {
        varchar entry PK
        timestamptz created_at
    }

    telegram_updates {
        bigint update_id PK
        timestamptz received_at
    }

    assistant_conversations {
        uuid user_id PK, FK
        varchar channel PK
        jsonb movements
        text clarification
        timestamptz updated_at
    }

    refresh_tokens {
        uuid id PK
        uuid user_id FK
        uuid family_id
        char token_hash UK
        int token_version
        timestamptz expires_at
        timestamptz used_at
        timestamptz revoked_at
    }
```

## Convenciones

| Tema | Decisión |
|---|---|
| Esquema | `finance`, no `public`. Aísla el modelo de extensiones y de cualquier otra cosa instalada en la base. |
| Nombres | `snake_case`, tablas en plural, FK `<entidad>_id`, índices `ix_`, únicos `ux_`, checks `ck_`, triggers `trg_`. |
| PK | `UUID` v7 generado por la aplicación con `domain/model/UuidV7`. Ordenables por tiempo, seguros de exponer en la API. **El JDK 25 no trae v7** —`java.util.UUID` solo ofrece `randomUUID` (v4), `nameUUIDFromBytes` y `fromString`—, así que la clase implementa el RFC 9562 a mano; comprobado el 15-09-2026 al escribir el primer INSERT (FA-12). Cuando el SQL genera la PK en una sola sentencia, como la copia de la semilla al registrarse, usa `uuidv7()`, nativo desde PostgreSQL 18. Las tablas de catálogo (`currencies`, `default_categories`, `exchange_rates`) sí llevan default en la base, porque se pueblan por SQL. |
| Montos | `NUMERIC(18,4)`. Cuatro decimales para no perder precisión al convertir moneda, aunque el COP se maneje en enteros. |
| Enums | `VARCHAR` + `CHECK`, no tipos `ENUM` nativos: R2DBC los mapea sin códec extra y agregar un valor es cambiar un CHECK, no un `ALTER TYPE` irreversible. |
| Tiempo | `TIMESTAMPTZ` siempre. `created_at` / `updated_at` en toda tabla, `updated_at` mantenido por el trigger `set_updated_at()`. |
| Borrado | Lógico (`deleted_at`) en `users`, `accounts` y `categories`; físico en `transactions`. Los índices únicos son parciales con `WHERE deleted_at IS NULL`, de modo que borrar libera el nombre. |
| FK de `transactions` | `NO ACTION DEFERRABLE INITIALLY DEFERRED` hacia `accounts` y `categories`. Impide igual borrar una cuenta o categoría con movimientos, pero al verificarse al cierre de la transacción no choca con el borrado en cascada de un usuario, donde `RESTRICT` fallaría según el orden en que Postgres procesa las cascadas. |

## Decisiones que conviene conocer antes de tocar el modelo

### El saldo lo mantiene la base, no la aplicación

`accounts.current_balance` lo escribe únicamente el trigger
`trg_transactions_sync_balance`. La aplicación **nunca** lo actualiza: si lo
hiciera, el saldo se desincronizaría al primer camino que se olvide de ajustarlo.
En `UPDATE` el trigger revierte el efecto de la fila vieja y aplica el de la
nueva, así que cambiar la cuenta, el tipo o el monto de un movimiento es seguro.

`initial_balance` es el punto de partida y lo copia a `current_balance` el
trigger `trg_accounts_seed_balance` al crear la cuenta.

### Movimientos pendientes

`transactions.status` vale `CONFIRMED` (el default) o `PENDING`. Un movimiento
queda pendiente porque necesita que el usuario lo confirme, no por su origen
(FIN-58): hoy lo ponen el asistente de IA, el alta en otra moneda (FA-51) y lo
que otra persona comparte con el usuario (FIN-66). Un
pendiente no tiene efecto hasta que el usuario lo aprueba:

- el trigger de saldos lo ignora;
- aprobarlo es un `UPDATE` a `CONFIRMED`, y ahí el trigger aplica la fila;
- rechazarlo es un `DELETE`, sin nada que revertir.

Las vistas de gasto mensual, el reporte de movimientos y la consulta de saldo
filtran `status = 'CONFIRMED'`. Un pendiente sí cuenta como referencia: la FK
impide borrar la cuenta o la categoría que usa. El porqué está en el `design.md`
de `openspec/changes/archive/2026-10-08-fa-76-movimientos-pendientes/`.

**Un pendiente que no es transferencia puede no tener cuenta ni categoría**
(FIN-16): quien lo aprueba las elige, y el `UPDATE` que lo confirma las pone.
Lo garantizan dos `CHECK`. `ck_transactions_account` exige cuenta a todo
`CONFIRMED`, y `ck_transactions_shape` exige categoría a todo gasto o ingreso
confirmado y cuenta a toda transferencia. La transferencia nombra la cuenta de
forma explícita porque, con la columna nullable, `destination_account_id <>
account_id` daría `NULL`, y un `CHECK` con `NULL` pasa. Todo código que lea
pendientes tiene que tolerar `account_id` y `category_id` nulos. Hoy así llegan
solo los compartidos (FIN-66, ver *Finanzas compartidas*), y la aprobación
uno a uno los confirma con la cuenta y la categoría del cuerpo.

**Todo pendiente tiene grupo** (FIN-58): `group_id` reúne los movimientos que una
misma petición dejó sin confirmar, que se confirman o se descartan juntos. Lo
genera la aplicación, se conserva al confirmar y es `NULL` en lo que entró
confirmado. `ck_transactions_group` lo exige a todo `PENDING`, así que quien cree
pendientes por otra vía (el correo, las partes compartidas) tiene que darles
grupo. El índice `ix_transactions_user_group` sirve la lectura del grupo entero.
El porqué está en el `design.md` del change `fin-58-pendiente-sin-confirmar`.

**Un pendiente de gasto en tarjeta puede llevar su número de cuotas** (FIN-266):
`planned_installment_count`, de 2 a 48, es con cuántas cuotas se convertirá al
aprobarlo; `NULL` es una sola vez. `ck_transactions_planned_installments` lo
limita a un gasto `PENDING`, así que ningún confirmado ni ingreso lo lleva. Se
guarda en el pendiente y no se crea la compra por adelantado, porque una compra
mueve el cupo de la tarjeta (`finance.committed_credit`) y un pendiente no tiene
efecto hasta que se aprueba; una tabla aparte de «compras por confirmar» duplicaría
la compra para un dato que cabe en una columna. Aprobar lo convierte en la cuota 1
de una compra nueva, con el mismo `id` que tenía, y deja la columna en `NULL`; si
llegó en otra moneda, `original_amount` y `original_currency_code` quedan en
`NULL`, porque describían el total y la fila pasa a ser una cuota. Ver
[Compras en cuotas](#compras-en-cuotas).

### Movimientos programados

Un movimiento `CONFIRMED` con `occurred_at > now()` está programado (FA-106):
no cuenta en el saldo vigente ni en el gasto mensual hasta su fecha. No hay un
proceso que lo "active", porque el servicio puede estar apagado: todo se decide
al leer.

- El trigger de saldos no mira la fecha, así que `current_balance` incluye lo
  programado. El **saldo vigente** es
  `current_balance - finance.scheduled_balance_delta(id)`, y es el que lee la
  aplicación. Quien consulte la columna a mano con psql ve el saldo con lo
  programado incluido.
- Las vistas de gasto mensual y la consulta de saldo filtran
  `occurred_at <= now()`. El reporte de movimientos sí lista los programados, y
  la aplicación los deja fuera de sus totales.
- Cambiar la fecha con un `UPDATE` no necesita nada especial: el trigger revierte
  y reaplica lo mismo, y la resta se recalcula con la fecha nueva.

`test-data.sql` recorta a `now()` los movimientos del mes en curso para que
ninguno quede programado y los totales del escenario no dependan del día en que
se cargue. El porqué está en el `design.md` del change de FA-106.

### Series recurrentes

Una serie (`recurrences`, FA-107) es la plantilla y la regla de un gasto o
ingreso que se repite. Sus ocurrencias son movimientos normales con
`recurrence_id`, a las 00:00 de su día en la zona del usuario, y quedan
programadas hasta su fecha como cualquier otro movimiento futuro.

- `generated_count` cuenta las ocurrencias de la regla actual ya creadas. La
  siguiente se crea desde ese número, no desde las filas que existen: una
  ocurrencia borrada a mano no vuelve. `prior_count` guarda las de reglas
  anteriores para que el tope de `occurrence_limit` sobreviva a un cambio de
  periodicidad, que reinicia `start_date` en el día siguiente.
- Una serie con fin tiene todas sus ocurrencias creadas desde el alta. Una **sin
  fin** (`end_date` y `occurrence_limit` en NULL) tiene creadas las de hasta hoy
  y una más. No hay proceso que cree la siguiente cuando llega la fecha: **toda
  lectura de saldos o de movimientos pone al día las series sin fin del usuario
  antes de consultar**. Hoy lo hacen las cuentas, `reports/balance`,
  `reports/transactions`, `monthly-spending` y el listado de series. Una lectura
  nueva de saldos o movimientos tiene que hacerlo también, o mostrará el saldo
  sin las ocurrencias atrasadas.
- La puesta al día escribe las ocurrencias y el contador nuevo en una
  transacción, con el `UPDATE` condicionado al contador que leyó: dos lecturas a
  la vez no duplican nada.
- Cancelar borra las ocurrencias futuras y marca `status = 'CANCELLED'`. La fila
  se conserva por las ocurrencias pasadas que la referencian.

### Finanzas compartidas

Dos personas registradas se afilian y comparten gastos y transferencias (FIN-16,
epic FIN-9). Las decisiones de producto están en el epic, y el porqué del modelo
en el `design.md` del change `fin-16-modelo-finanzas-compartidas`.

**`affiliations`** guarda una fila por solicitud. Su `status` es `REQUESTED` o
`ACCEPTED` mientras está abierta, y `REJECTED`, `CANCELLED` o `UNLINKED` al
cerrarse. Después de cerrarse se puede enviar otra, que es otra fila.

- `addressee_email` es el correo escrito, normalizado. `addressee_id` solo se
  llena si ese correo tenía cuenta al enviarla. Una solicitud sin destinatario
  no la recibe nadie, aunque la persona se registre después, y solo puede quedar
  abierta o cancelada (`ck_affiliations_unknown`).
- `ux_affiliations_open_pair` impide dos relaciones abiertas entre los mismos
  dos usuarios, en cualquier sentido, sobre `LEAST`/`GREATEST` de los dos ids.
  Filtra `addressee_id IS NOT NULL` porque `LEAST` y `GREATEST` ignoran los
  `NULL`: sin el filtro, dos solicitudes a correos no registrados distintos
  chocarían. `ux_affiliations_open_email` impide repetir una solicitud abierta
  al mismo correo.

**`expense_shares`** guarda las partes de un gasto compartido: quién pagó
(`payer_id`), quién debe (`debtor_id`), el monto y la moneda del gasto de quien
pagó, y el estado: `PENDING` es deuda abierta, y `PAID`, `REJECTED` y `VOIDED`
la cierran, con `resolved_at`.

- La deuda entre dos personas es la suma de sus partes `PENDING`, por moneda.
  La exponen `GET /api/affiliations/balances` y, parte por parte,
  `GET /api/affiliations/{id}/shares` (FIN-67).
- La parte copia la descripción y la fecha del gasto. Borrar el gasto deja
  `source_transaction_id` en `NULL` y la parte pagada intacta. Anular las
  pendientes (`VOIDED`) lo hace la aplicación en la misma transacción.
- `amount` y `currency_code` están en la moneda en que se registró el gasto,
  que puede no ser la de su cuenta: cada persona convierte al aprobar.

Dos columnas de `transactions` conectan los movimientos de cada persona:

| Movimiento | `user_id` | `shared_by_user_id` | `share_id` |
|---|---|---|---|
| Gasto de quien pagó (el total) | quien pagó | — | — |
| Gasto pendiente de quien debe | quien debe | quien pagó | la parte |
| Ingreso pendiente de quien pagó, al aprobarse la parte | quien pagó | quien debe | la parte |
| Ingreso pendiente del destinatario de una transferencia compartida | destinatario | quien transfirió | — |

Las dos FK son `ON DELETE SET NULL`, y no `CASCADE` ni `NO ACTION`: borrar a un
usuario no se lleva los movimientos del otro, y borrar un gasto compartido está
permitido. Las afiliaciones y las partes sí se van en cascada con el usuario.

La base no hace cumplir las reglas que dependen de otras filas. Las hace cumplir
la aplicación (FIN-65 y FIN-66), igual que el saldo no negativo del alta en lote:

- que la suma de las partes no supere el total;
- que solo se comparta con un afiliado vigente;
- que un gasto con partes pendientes no cambie de monto ni de tipo (el resto
  sí: la copia en la parte no lo sigue);
- las transiciones de estado. Las de `affiliations` las hace `/api/affiliations`
  (FIN-65): cada una con un `UPDATE` condicionado al estado leído, y sin
  borrar nunca la fila. Las de `expense_shares`, el contrato de
  `/api/transactions` (FIN-66).

Qué escribe cada acción sobre una parte, siempre en una transacción de base
(FIN-66, `design.md` del change `fin-66-compartir-gasto`):

| Acción | Escrituras |
|---|---|
| Compartir (alta) | El gasto de quien paga, una parte `PENDING` por persona y el gasto pendiente de cada una, sin cuenta ni categoría |
| Pagar (aprobar el pendiente de quien debe) | El pendiente a `CONFIRMED` con cuenta, categoría y monto, la parte a `PAID`, y el ingreso pendiente de quien pagó |
| Rechazar (rechazo o descarte de grupo) | La parte a `REJECTED` y el `DELETE` del pendiente |
| Borrar el gasto (`DELETE`, rechazo o descarte de grupo) | Sus partes `PENDING` a `VOIDED`, el `DELETE` de sus pendientes y el del gasto |

Rechazar y anular viven en las escrituras de borrado del adapter de
movimientos, para que ningún camino que borre se las salte. La transferencia
compartida no escribe partes: el gasto de quien transfiere no queda unido a los
ingresos de quienes reciben.

### El signo lo da el tipo, nunca el monto

`amount` siempre es positivo (`CHECK amount > 0`). `EXPENSE` y `TRANSFER` restan
del origen, `INCOME` suma. Guardar montos negativos rompería tanto los reportes
como el trigger.

### Tarjetas de crédito

Una cuenta `CREDIT` con saldo vigente negativo está en deuda; el cupo
disponible es `credit_limit` más el saldo vigente, menos lo comprometido por
compras en cuotas (ver abajo). Los campos `credit_limit`,
`statement_day`, `payment_due_day` y `monthly_interest_rate` solo pueden tener
valor si `type = 'CREDIT'` (lo garantiza `ck_accounts_credit_fields`).

`monthly_interest_rate` es la tasa de interés mensual en **porcentaje**, no en
fracción: `2.15` es el 2,15 % mensual. Va de 0 a 10; el tope atrapa una tasa
anual escrita por error en el campo mensual (FA-105).

`charges_single_installment_interest` dice si la tarjeta cobra interés en las
compras a 1 cuota (FA-134). Es `NOT NULL DEFAULT FALSE`, y fuera de una
`CREDIT` tiene que quedar en `FALSE` (`ck_accounts_credit_fields`); el API lo
devuelve como `null` en esas cuentas. Con `NOT NULL DEFAULT` los `INSERT` de los
scripts de datos no tienen que nombrarla. La compra no la copia: el interés
queda guardado en cada cuota al registrarla.

### Compras en cuotas

Una compra en cuotas (`installment_purchases`, FA-108) es una compra con
tarjeta diferida a N cuotas. Cada cuota es un gasto normal de la tarjeta con
`installment_purchase_id`, `installment_number` e `installment_principal`, a las
00:00 de su día de pago en la zona del usuario, y queda programada hasta su
fecha. La compra copia la tasa de la tarjeta al registrarse: cambiarla después
no mueve las cuotas.

- `installment_principal` es el capital de la cuota; `amount` es capital más
  interés. Se guarda en la fila porque el reparto del capital y su redondeo los
  decide la aplicación, y lo que cuenta es lo que se creó.
- **El cupo disponible de una tarjeta es `credit_limit` más el saldo vigente
  menos `finance.committed_credit(id)`**: el capital de las cuotas que todavía
  no llegan. Al registrar la compra el cupo baja por el total; al llegar una
  cuota, su capital sale de la función y la cuota entera entra al saldo.
- Cancelar borra las cuotas futuras y marca `status = 'CANCELLED'`. La fila se
  conserva por las cuotas pasadas que la referencian.
- **Una compra también nace al aprobar un pendiente con cuotas** (FIN-266): el
  pendiente guarda `planned_installment_count` y, al aprobarlo, se inserta la
  compra y el pendiente se convierte en su cuota 1 con el mismo `id` (las demás
  cuotas son filas nuevas), todo en una transacción. Hasta entonces no hay
  compra ni cupo comprometido. Ver *Movimientos pendientes*.

### Transferencias

Una transferencia es **una** fila con `account_id` (origen) y
`destination_account_id` (destino), sin categoría. Si las dos cuentas tienen
monedas distintas, `destination_amount` guarda lo que efectivamente entra al
destino; con `NULL` el trigger asume el mismo monto. Sin esa columna, una
transferencia de USD a COP sumaría dólares a una cuenta en pesos.

Las transferencias **no** cuentan como gasto en las vistas: mueven dinero entre
cuentas propias, no lo consumen. Los pendientes tampoco cuentan, hasta aprobarse.

### Multi-moneda

Tres niveles de moneda (FA-122, decidido el 10-10-2026):

- **Servicio (USD).** `amount_base` es el equivalente en dólares de cada
  movimiento: la base común entre monedas, que no depende de quién lo mire.
- **Cuenta.** `amount` y `currency_code` están en la moneda de la cuenta: es el
  cargo real. Las series y las cuotas también van en la moneda de su cuenta (FA-123).
- **Persona.** `users.base_currency_code` es solo la moneda en que la persona ve
  sus totales. Cambiarla no reescribe nada.

`exchange_rate` es la tasa `USD→currency_code` de la fecha local del movimiento
(4100 para COP) y `amount_base = amount / exchange_rate`. Los dos los fija
`trg_transactions_usd_equivalent`, nunca la aplicación, en todo camino que
escriba movimientos. Se congelan: en un `UPDATE` solo se recalculan si cambian el
monto, la moneda o la fecha. Si la moneda no tiene ninguna tasa, el trigger falla
con `FX001`, que la aplicación devuelve como 502.

La tasa de una fecha la decide `finance.usd_rate(moneda, fecha)`: la fila
`USD→moneda` con `rate_date` más reciente menor o igual a la fecha o, si no hay
ninguna, la más antigua guardada. El proveedor no tiene histórico, así que el
pasado anterior a la primera tasa usa esa. La misma función la usan los reportes
y `GET /api/exchange-rates`. Toda conversión pasa por el dólar: las filas entre
dos monedas que no son USD no se leen.

Los totales se calculan en la moneda de la persona con
`finance.in_currency(moneda_persona, moneda, amount, amount_base, fecha)`. Si el
movimiento ya está en esa moneda, aporta su `amount` tal cual, así quien solo usa
COP no arrastra el redondeo de ida y vuelta por el dólar. Si no, aporta su
`amount_base` por la tasa `USD→moneda_persona` de su fecha: lo que valía ese día,
no lo que vale hoy.

Las metas (`budgets`) guardan su monto en su propio `currency_code`. Las vistas de
gasto mensual las llevan a la moneda de la persona con
`finance.amount_in_currency(moneda_persona, moneda, monto, fecha)`, con la fecha
del día 1 del mes de la meta (FIN-29): tal cual si ya está en esa moneda, si no
`monto / tasa(moneda) * tasa(moneda_persona)`, con un solo redondeo a 4
decimales. Así cambiar la moneda base tampoco reescribe las metas.

El saldo de una cuenta en la moneda de la persona lo da la vista
`v_account_balance_in_base` (FIN-104), que rehace el saldo vigente con esas dos
funciones y la fecha de cada aporte en vez de convertir `current_balance` con la
tasa de hoy.

Un movimiento que llega en una moneda distinta a la de su cuenta lo convierte la
aplicación, no la base (FA-51):

- `amount` es el convertido con la tasa de su fecha, redondeado a los
  `decimal_places` de la moneda de la cuenta;
- `original_amount` y `original_currency_code` guardan lo recibido;
- el movimiento entra `PENDING`, porque la tasa interna solo aproxima el cargo
  del banco.

Ajustar `amount` antes de aprobarlo no cambia el original. En una transferencia
entre cuentas de monedas distintas, `destination_amount` está en la moneda del
destino: lo da el cliente o, si no, se calcula igual y la transferencia queda
pendiente. El porqué está en el `design.md` del change de FA-51.

### Categorías

`default_categories` es el catálogo semilla, con una semilla por idioma (FIN-188):
cada categoría tiene una fila `es` y una `en`, con el mismo tipo, icono, color,
orden y marca de respaldo, y el único es `(language, name)` (`Freelance` se
repite en los dos idiomas). Al registrarse un usuario se copian las filas de **su
idioma** (`users.language`) a `categories` con `is_system = TRUE`. Desde ahí cada quien edita,
agrega o borra las suyas sin afectar a nadie más, y cambiar la semilla no toca a
los usuarios existentes.

La excepción son las dos categorías de respaldo, «Otros gastos» y «Otros
ingresos», marcadas con `is_fallback` en la semilla y en la copia (FIN-144): el
asistente registra ahí lo que no sabe clasificar, así que cada usuario tiene viva
una por tipo (`ux_categories_user_fallback`). No se borran (`ck_categories_fallback_viva`)
ni cambian de nombre o de tipo, aunque sí de icono y color. Lo segundo lo hace
cumplir el caso de uso, no la base. El nombre sí cambia en un caso: al cambiar el
idioma del usuario, el back renombra las dos de respaldo al nombre de la semilla
del idioma nuevo (salvo la que choque con otra categoría viva del usuario, que
conserva el suyo); las demás categorías no se traducen. Ver
[Idioma del usuario](#idioma-del-usuario).

`applies_to` (`EXPENSE` / `INCOME` / `BOTH`) evita ofrecer «Salario» al registrar
un gasto.

### Correos admitidos en el registro

`registration_allowlist` dice quién puede registrarse cuando la restricción del
alta está encendida (FA-103). Cada `entry`, en minúsculas, es:

- un correo exacto (`ana@correo.com`);
- o, sin nada antes de la `@`, un dominio completo (`@bruno.local`).

El dominio se compara exacto, así que no admite subdominios. La tabla no se
relaciona con `users` a propósito: guarda personas que todavía no tienen cuenta,
y el login no la consulta. Las filas se insertan y se borran, nunca se
modifican, por eso no lleva `updated_at`. Se mantiene a mano: las sentencias
están en `docs/despliegue.md`. El porqué del diseño está en el `design.md` de
`openspec/changes/archive/2026-10-09-fa-103-registro-admitidos/`.

### Plan del usuario

`users` guarda el plan en dos columnas (FIN-176): `plan` (`FREE`, `COURTESY` o
`PAID`, con `ck_users_plan`) y `plan_ends_at`, un fin opcional. Todo usuario
nace `FREE` por el `DEFAULT`; `COURTESY` es el acceso total que el dueño asigna a
mano con SQL y `PAID` el de la suscripción de la etapa 2, que escribirá el mismo
campo. Antes (FIN-31) vivía en una tabla aparte, una fila por cortesía.

Son columnas y no una tabla porque el valor de `plan` distingue «sin cortesía»
(`FREE`) de «cortesía sin fin» (`COURTESY` con `plan_ends_at` nulo), que era lo
que obligaba a la tabla aparte, y porque el pago escribe el mismo campo: no hay
dos fuentes en paralelo que sumar. Tampoco es una tabla catálogo de planes: un
plan no tiene atributos ni lo referencia otra tabla, así que un `CHECK` basta.

`plan_ends_at` es un **instante exclusivo**, no una fecha: el plan vale mientras
`plan_ends_at` sea nulo o posterior al momento de la consulta, y el dueño lo
escribe con su zona. `ck_users_plan_fin` impide un `FREE` con fecha, así que
bajar a `FREE` deja la fecha nula en la misma sentencia.

Consecuencias (spec `planes`): todo usuario nace `FREE`; un plan vencido no se
borra ni hay job que lo procese, se queda `COURTESY` con su fecha y la app lo
resuelve como `FREE`; `PAID` pisa la cortesía y, al vencer, queda `FREE`; no hay
historial de planes.

La base no calcula el plan. Lo resuelve la app en un solo lugar, `ResolvePlanPort`
del core, y es ahí donde la etapa 2 hará que el pago escriba `PAID` sin cambiar a
quienes lo consultan; copiar la regla en SQL la partiría en dos. Se mantiene a
mano: las sentencias están en `docs/despliegue.md`. El porqué está en el
`design.md` del change `fin-176-plan-en-users`.

### Idioma del usuario

`users.language` (FIN-188) guarda el idioma de la persona: `es` o `en`
(`ck_users_language`), `es` por defecto, así que los usuarios existentes quedan
en español. Es `CHAR(2)` y no una tabla de idiomas porque no tiene atributos ni
otra tabla lo referencia; el enum `Language` del core es quien conoce los valores
y el `CHECK` los respalda. Es un dato del usuario, no de la sesión: el front lo
lee y lo cambia por `/api/users/me`, y sin sesión el API cae a `Accept-Language`.

De dónde sale en el alta: `POST /api/auth/register` y `POST /api/auth/google/register`
toman el idioma de `Accept-Language` (`en` si entre `es` y `en` el preferido es
`en`; si no, `es`) y copian de `default_categories` la semilla de ese idioma. Los
datos de prueba y de demo copian solo la semilla `es`.

Por qué una fila por idioma en `default_categories` y no una columna `name_en`:
las categorías son datos del usuario (se copian y desde ahí se editan), así que
lo que se copia es un nombre ya traducido; con `name_en` habría que decidir en
cada copia qué columna leer y un tercer idioma sería otra columna y otra
migración, mientras que con una fila por idioma basta agregar filas. El único
`(language, name)` admite el mismo nombre en dos idiomas.

Lo creó el update `20261027_01_idioma_del_usuario.sql` (en el historial de git
desde FIN-312; hoy está en la línea base), que modificaba tablas (reiniciaba los
datos locales) y iba antes de desplegar la app.

### Formatos del usuario

`users.date_format` y `users.number_format` (FIN-233) guardan cómo la persona
quiere ver las fechas y los números. `date_format` es `dmy` (`dd/MM/yyyy`),
`mdy` (`MM/dd/yyyy`), `iso` (`yyyy-MM-dd`) o `dmy-text` (`dd/MMM/yyyy`), con
`ck_users_date_format`; `number_format` es `dot-comma` (`1.234.567,89`) o
`comma-dot` (`1,234,567.89`), con `ck_users_number_format`. Los valores por
defecto son `dmy` y `dot-comma`, así que los usuarios existentes quedan con
ellos y a nadie se le migra según su idioma.

Son `VARCHAR(10)` y no una tabla de catálogo o de preferencias: los valores no
tienen atributos ni los referencia otra tabla, y los enums `DateFormat` y
`NumberFormat` del core son quienes los conocen, respaldados por el `CHECK`.
Dos columnas en `users` bastan mientras sean dos preferencias; una tabla de
preferencias se justificaría cuando crezcan. Son solo de presentación: el API
sigue enviando las fechas y los montos igual, y el front los formatea.

De dónde salen en el alta: `POST /api/auth/register` y `POST /api/auth/google/register`
dejan `date_format` en `dmy` y toman `number_format` del idioma (`comma-dot` si es
`en`, `dot-comma` si no). Desde ahí son independientes del idioma: cambiarlo no los
cambia.

Los creó el update `20261102_01_formatos_del_usuario.sql` (en el historial de git
desde FIN-312; hoy está en la línea base), que modificaba tablas (reiniciaba los
datos locales) y iba antes de desplegar la app.

### Updates de Telegram atendidos

`telegram_updates` guarda el `update_id` de cada update que el webhook del bot
ya atendió (FIN-61), para que un reenvío de Telegram no registre ni conteste dos
veces. La app inserta el update al recibirlo, antes de procesarlo, con
`ON CONFLICT DO NOTHING`: si no insertó, el update ya se atendió. En la misma
llamada borra las filas de más de dos días, porque Telegram guarda los updates
no entregados hasta 24 horas y, tras una semana sin updates, elige el siguiente
`update_id` al azar: una fila vieja podría tapar uno nuevo. Va en la base y no en
memoria para sobrevivir a un reinicio y valer con más de una instancia. No se
relaciona con `users`: el update se registra antes de saber de qué chat es. El
porqué está en el `design.md` del change `fin-61-bot-telegram-asistente`.

### Conversaciones del asistente

`assistant_conversations` guarda la aclaración de alta que el asistente espera
que el usuario responda (FIN-136): los argumentos de `crear_movimiento` tal como
los escribió el modelo, sin resolver, y el `message` de la aclaración. Nunca
guarda el texto, la foto ni el audio del usuario. Hay a lo sumo una fila por
usuario y canal (`WEB_CHAT` o `TELEGRAM`), por la clave primaria: cada mensaje
atendido la reescribe con `ON CONFLICT DO UPDATE` si termina en otra aclaración
de alta, y la borra con cualquier otro resultado. Una falla del modelo no la
toca.

El vencimiento (`asistente.conversacion.vence`, 10 minutos por defecto) lo
decide la app con su `Clock` al leer la fila, no un filtro en el SQL: así lo
prueba la suite de Gradle, que no tiene base. Una vencida queda hasta el
siguiente mensaje de ese usuario por ese canal, que la reemplaza o la borra, así
que no hace falta un barrido. `ON DELETE CASCADE` hace que `test-data.sql` y
`demo-data.sql` la limpien al recrear sus usuarios. El porqué está en el
`design.md` del change `fin-136-memoria-aclaracion`.

### Grupo recordado del asistente

`assistant_pending_groups` guarda el último grupo de pendientes que el asistente
registró para el usuario (FIN-269), para que pueda corregirlos por número en el
mensaje siguiente: el `pending_group_id` y los ids de los pendientes en
`transaction_ids`, en el orden del registro, porque la posición más uno es el
número que ve el usuario. Hay a lo sumo una fila por usuario y canal (`WEB_CHAT`
o `TELEGRAM`), por la clave primaria. Nunca guarda el texto, la foto ni el audio.

No tiene FK a `transactions`: el grupo es una lista de ids que el usuario puede
dejar atrás aprobando, rechazando o borrando un pendiente por otra vía, y al leer
la app salta los que ya no están pendientes en vez de fallar. Un grupo sin
pendientes se trata como ausente.

Cada mensaje atendido la reescribe con `ON CONFLICT DO UPDATE` o la borra, según
la tabla de la decisión 5 del `design.md` del change
`fin-269-corregir-grupo-desde-el-chat`: un alta con pendientes guarda el grupo
nuevo; una corrección lo renueva (`updated_at`) o, si ya no queda ningún pendiente,
lo borra; una aclaración de alta lo borra. El vencimiento
(`asistente.conversacion.vence`, el mismo de la aclaración) lo decide la app con
su `Clock` al leer, no el SQL, y una fila vencida queda hasta el siguiente mensaje
que la toca. `ON DELETE CASCADE` hace que `test-data.sql` y `demo-data.sql` la
limpien al recrear sus usuarios. Desvincular Telegram no la borra: es del usuario.

### Sesiones y refresh tokens

`users.token_version` cuenta los cambios de contraseña: el access lleva la
versión con la que se emitió y cada request Bearer la compara con la del
usuario, así que subirla invalida en el acto todo lo emitido antes (FIN-47).
`refresh_tokens` guarda una fila por refresh, agrupadas por sesión
(`family_id`), con el SHA-256 del valor y nunca el valor. El login abre la
sesión; cada refresco marca `used_at` en su fila e inserta la siguiente en la
misma sentencia, con el mismo `expires_at`. El porqué está en el `design.md` del
change `fin-47-refresh-token`. Cada vez que se abre una sesión se borran las filas
de todos los usuarios vencidas hace más de 7 días; las de una sesión vigente no se
tocan, aunque estén usadas o revocadas (`design.md` de `fin-51-limpiar-refresh-tokens`).
`ix_refresh_tokens_expires` sirve ese borrado de vencidas e `ix_refresh_tokens_user`
el `ON DELETE CASCADE` al borrar físicamente un usuario, que solo hacen los scripts de
datos locales: la app lo borra con `deleted_at` (FIN-287).

### Cuenta Google

`users.google_sub` guarda el `sub` del ID token de Google de la cuenta vinculada
(FIN-52). El login con Google busca por él, no por el correo, así que el correo
de la cuenta y el de Google pueden diferir. Es único entre los no borrados, como
el correo. `password_hash` admite nulo para quien se registró con Google, y
`ck_users_metodo` exige al menos uno de los dos. Se descartó una tabla de
identidades aparte mientras haya un solo proveedor; el porqué está en el
`design.md` del change `fin-52-login-google`.

### Celular

`users.phone` es la llave con la que el bot vincula un chat, pero solo es único
entre los usuarios no borrados que ya tienen el chat guardado (`ux_users_phone`,
parcial desde FIN-206; antes lo era entre todos, FIN-147). El alta y el perfil
aceptan un celular repetido, porque ahí es solo un dato declarado: solo la
vinculación puede chocar con el índice, y el bot responde con un texto, no con un
409.

### Pedido de enlace de Telegram

`telegram_link_requests` guarda el pedido de enlace de cada usuario (FIN-206), a
lo sumo uno por la clave primaria `user_id`: `token_hash` (SHA-256 en hex del
token, único; el token nunca se guarda), `chat_id` (el chat que abrió el enlace
con `/start`, nulo mientras nadie lo abre) y `expires_at`. El core lo escribe al
pedir el enlace con un upsert, que reemplaza al anterior; el bot lo abre, lo lee
y lo borra al vincular, en la misma transacción que guarda el chat en `users`. El
vencimiento lo decide la app con su `Clock`, no el SQL, y una fila vencida queda
hasta el siguiente pedido del usuario. `ON DELETE CASCADE` hace que
`test-data.sql` y `demo-data.sql` la limpien al recrear sus usuarios. El porqué
está en el `design.md` del change `fin-206-vincular-telegram-con-enlace`.

### El mes se corta en la zona del usuario

Las vistas agrupan por
`date_trunc('month', occurred_at AT TIME ZONE u.timezone)`. Un gasto del 30 de
septiembre a las 21:00 en Bogotá se guarda como 1 de octubre UTC; sin la
conversión caería en el mes equivocado.

### `occurred_at` no es `created_at`

`occurred_at` es cuándo ocurrió el movimiento; `created_at`, cuándo se registró.
El bot de Telegram va a registrar gastos de días anteriores y los reportes deben
usar el primero.

## Vistas

### `v_monthly_spending`

Una fila por usuario y mes con gastos, ingresos o meta.

```
user_id | period_month | currency_code | total_spent | budget_amount | remaining | percent_used | transaction_count | total_income
```

```sql
SELECT * FROM finance.v_monthly_spending
 WHERE user_id = $1
   AND period_month = date_trunc('month', CURRENT_DATE)::date;
```

`total_spent`, `total_income`, `budget_amount` y `currency_code` están en la
moneda de la persona: la vista suma `finance.in_currency` y convierte la meta con
`finance.amount_in_currency` (ver *Multi-moneda*). `category_budget` de la vista
por categoría sigue la misma regla.

`total_income` suma los `INCOME` con el mismo `WHERE` que los gastos —confirmados,
ya ocurridos, mes en la zona del usuario— (FA-132). `transaction_count` cuenta
solo los `EXPENSE`.

`budget_amount`, `remaining` y `percent_used` son `NULL` cuando el mes no tiene
meta definida — no cero, para poder distinguir «no configuró meta» de «su meta es
cero». Un mes con meta o con ingresos y sin gastos aparece igual, con
`total_spent = 0`.

El API no lee esta vista: `MonthlySpendingR2dbcAdapter` copia sus reglas en una consulta que
filtra por usuario y rango antes de agregar, porque un `WHERE` sobre la vista no baja a sus
ramas por el `FULL OUTER JOIN` y agregaba todas las filas de todos los usuarios (FIN-289). Una
regla que cambie en la vista se cambia también en el adapter. La vista queda para consultar a
mano y para `test-checks.sql`.

### `v_monthly_spending_by_category`

El desglose del mismo mes, una fila por categoría con gasto o con tope.

```
user_id | period_month | category_id | category_name | category_icon | category_color |
currency_code | total_spent | category_budget | remaining | percent_used | share_of_month | transaction_count
```

`share_of_month` es el peso porcentual de la categoría sobre el total gastado ese
mes. `category_budget` solo tiene valor si se definió un tope para esa categoría.

Una categoría borrada sigue apareciendo, con su nombre, icono y color, en los
meses en que tuvo gasto: la vista no filtra `deleted_at`, y es a propósito
(FA-21). Ocultarla haría que el desglose dejara de sumar el `total_spent` de
`v_monthly_spending` y que `share_of_month` no llegara a 100.

### `v_account_balance_in_base`

El saldo vigente de cada cuenta no borrada en la moneda base de su dueño (FIN-104).

```
account_id | user_id | account_type | is_active | currency_code | balance
```

```sql
SELECT COALESCE(SUM(balance), 0)
  FROM finance.v_account_balance_in_base
 WHERE user_id = $1
   AND account_type = 'DEBIT'
   AND is_active;
```

La vista no filtra por tipo ni por estado: lo hace quien la lee, para que se vea
qué cuentas cuentan. `currency_code` es la moneda de la persona, no la de la cuenta.

`balance` se rehace desde sus partes, cada una con la tasa de su propia fecha
local (ver *Multi-moneda*):

- el saldo inicial, con `finance.amount_in_currency` y la fecha en que se creó la
  cuenta (`created_at`);
- cada movimiento que sale de la cuenta, o entra si es `INCOME`, con
  `finance.in_currency` y su fecha, con el signo de `finance.balance_delta`;
- lo que entra por una transferencia: sin `destination_amount` está en la moneda
  del movimiento y va por `finance.in_currency`; con él está en la moneda de la
  cuenta y va por `finance.amount_in_currency` con la fecha del movimiento.

Cuentan los mismos movimientos que el saldo vigente: confirmados y ya ocurridos.
En una cuenta que ya está en la moneda de la persona, `balance` es exactamente
`current_balance - finance.scheduled_balance_delta(id)`. Las dos copias de esa
regla, el trigger y la vista, las compara `bruno/reports/saldo-mes`.

### Metas

La meta global de un mes es la fila de `budgets` con `category_id IS NULL`:

```sql
INSERT INTO finance.budgets (id, user_id, period_month, category_id, amount, currency_code)
VALUES (:id, :user_id, DATE '2026-09-01', NULL, 1000000, 'COP');
```

Los topes por categoría son filas con `category_id` diligenciado, sobre el mismo
`period_month`. Dos índices únicos parciales impiden duplicados: uno para las
metas por categoría y otro para la global, porque en Postgres `NULL` no colisiona
con `NULL` y un único convencional dejaría crear varias metas globales del mismo
mes.

`amount` está en `currency_code`, que no tiene por qué ser la moneda de la
persona: las vistas convierten la meta con la tasa del día 1 de `period_month`
(ver *Multi-moneda*).

## Construcción y versionado

```
docs/database/
  schema.sql                      DDL completo desde cero
  seed.sql                        monedas y categorías por defecto
  reset-data.sql                  vacía los datos, conserva estructura y semilla
  drop.sql                        elimina todos los objetos del modelo
  test-data.sql                   escenario de pruebas de bruno/, re-ejecutable
  demo-data.sql                   datos de demo para demo@ y dev@, re-ejecutable
  cargar-datos-local.sql          carga los dos anteriores de una vez
  test-checks.sql                 consultas de verificación
  check-saldos.sql                todos los saldos cuadran con sus movimientos (FA-29)
  update/
    20261122_01_linea_base.sql    línea base: schema.sql y seed.sql copiados (FIN-312)
```

Base nueva:

```bash
psql -U <usuario> -d financeapp -f docs/database/schema.sql
psql -U <usuario> -d financeapp -f docs/database/seed.sql
```

Cada cambio posterior se aplica **en `schema.sql`** y además se emite como script
incremental en `update/`, con nombre `AAAAMMDD_NN_descripcion.sql` (el año
delante para que el orden alfabético sea el cronológico). No hay herramienta de
migraciones ni tabla de control: aplicar los updates a una base concreta es
responsabilidad de quien administra la base. La carpeta empieza en la línea
base: lo anterior a ella está en el historial de git.

### Por qué no hay Flyway

Decidido el **14-09-2026**, comparando esta convención contra meter Flyway sobre
JDBC solo para migrar. Gana la convención manual, y el porqué importa más que la
conclusión:

- El beneficio de Flyway —aplicar migraciones sin que nadie mire, en orden, con
  checksums, sobre entornos que no tocas a mano— **no tenía consumidor**: en esa
  fecha no había despliegue ni base de producción.
- Adoptarlo obliga a reescribir `20260905_01_baseline.sql` para que cargue las 509
  líneas de DDL, cuando hoy dice explícitamente que no las duplica, y a degradar
  `schema.sql` de fuente de verdad a archivo derivado. Es churn contra un
  beneficio que nadie cobra. Desde FIN-312 la línea base sí copia el DDL, porque
  es una copia congelada que no se mantiene.

Lo que sí cuesta esta decisión, dicho sin adornos: **el doble apunte**. Editar
`schema.sql` y emitir el update son dos actos manuales, y nada garantiza que
sigan describiendo el mismo esquema. Si divergen, la base construida desde cero
y la base migrada dejan de ser la misma y no hay forma de enterarse por casualidad.
Para eso está la comprobación de abajo.

**Cuándo volver a mirar esto:** cuando exista el primer despliegue real. Ahí la
migración desatendida empieza a valer, y el precio de cambiar será reconciliar los
updates acumulados contra lo que tenga esa base.

**La condición se cumplió el 05-10-2026**: Neon es producción desde el primer
despliegue, y FA-49 aplicó ahí dos updates a mano. La reevaluación es FA-71.
Mientras tanto, la base de producción se mantiene con el procedimiento de
[`docs/despliegue.md`](../despliegue.md#base-de-datos-neon), que incluye el registro
de los updates aplicados.

### Comprobar que `schema.sql` y `update/` no han divergido

Construye dos bases desechables por los dos caminos y compara su estructura. Se
corre **después de emitir cada update**, que es cuando puede aparecer la
divergencia.

```powershell
# Sin esto, con la consola en 437 u 850, PowerShell decodifica pg_dump con esa página y los
# COMMENT ON con tildes salen como diferencias falsas (FIN-43).
[Console]::OutputEncoding = [Text.UTF8Encoding]::new($false)
$env:PGCLIENTENCODING = 'UTF8'

# La línea base es el único archivo *_linea_base.sql de update/ (FIN-312); sin uno solo no hay
# con qué construir el camino 2.
$lb = @(Get-ChildItem docs/database/update/*_linea_base.sql)
if ($lb.Count -ne 1) { 'SIN COMPARACIÓN: no hay un único archivo de línea base' } else {

# pg_dump 18 inyecta un token \restrict distinto en CADA volcado, y el servidor suma su versión en
# "Dumped from database version": sin filtrarlos, la comparación nunca sale limpia. Las líneas en
# blanco tampoco significan nada, y si se dejan, Compare-Object inventa diferencias por su
# ventana de sincronía.
$ruido = 'restrict |Dumped from database version'
function Volcar($db) {
    pg_dump --schema-only --no-owner --no-privileges -n finance $db |
        Where-Object { $_ -notmatch $ruido -and $_.Trim() -ne '' }
}

psql -X -d postgres -q -c 'CREATE DATABASE fa_cero' -c 'CREATE DATABASE fa_mig'

# Camino 1: la base nueva, desde el schema.sql y el seed.sql de hoy
# Camino 2: la línea base, más cada update de nombre mayor que ella, en orden
# Cada psql -f falla fuerte; el que falle queda en $fallos.
$caminos = @(
    @{ db = 'fa_cero'; archivos = @('docs/database/schema.sql', 'docs/database/seed.sql') },
    @{ db = 'fa_mig'; archivos = @($lb[0].FullName) + @(Get-ChildItem docs/database/update/*.sql |
        Where-Object { $_.Name -gt $lb[0].Name } | Sort-Object Name | ForEach-Object FullName) }
)
$fallos = foreach ($c in $caminos) {
    foreach ($f in $c.archivos) {
        psql -X -q -v ON_ERROR_STOP=1 -d $c.db -f $f | Out-Null
        if ($LASTEXITCODE -ne 0) { $f }
    }
}
$cero = Volcar fa_cero
$mig = Volcar fa_mig

psql -X -d postgres -q -c 'DROP DATABASE fa_cero' -c 'DROP DATABASE fa_mig'

"cero: $(@($cero).Count) líneas · migrada: $(@($mig).Count) líneas"
if ($fallos -or -not $cero -or -not $mig) { 'SIN COMPARACIÓN: falló un script o un lado quedó vacío'; $fallos }
elseif ($dif = Compare-Object $cero $mig) { 'HAY DERIVA'; $dif }
else { 'sin diferencias' }

}
```

Verificado el 14-09-2026 contra PostgreSQL 18: 634 líneas comparadas por lado y
`sin diferencias`. Se probó además que detecta la deriva añadiendo una columna a
mano en la base migrada, y la reporta como `=> columna_intrusa text,`.

`SIN COMPARACIÓN` no dice nada del esquema: hasta FIN-312 el bloque construía la línea base con
`git show` de un commit y, sin `ON_ERROR_STOP`, un `git show` que fallaba dejaba la base migrada
vacía sin avisar. Desde FIN-312 parte del archivo de línea base de `update/` y cada fallo sale
a la vista. Corrida de FIN-312 (22-11-2026, PostgreSQL 18): 1519 líneas por lado y `sin diferencias`;
el bloque de Neon de `docs/despliegue.md`, contra una base local cargada desde `schema.sql`,
1519 líneas por lado y `sin diferencias`. Con el archivo de línea base fuera de `update/`, los
dos imprimen `SIN COMPARACIÓN`.

## Probar en local

`psql` vive en `C:\Program Files\PostgreSQL\18\bin` y ya está en el PATH de
usuario. Para no repetir credenciales en cada comando, una sola vez:

```powershell
# Evita que psql pregunte la contraseña. El archivo es de solo tu usuario.
New-Item -ItemType Directory -Force "$env:APPDATA\postgresql" | Out-Null
"localhost:5432:*:postgres:<tu-clave>" | Set-Content "$env:APPDATA\postgresql\pgpass.conf"

# Y para no repetir -U / -h / -d, en tu perfil de PowerShell:
$env:PGUSER = 'postgres'; $env:PGHOST = 'localhost'; $env:PGDATABASE = 'financeapp'
```

Con eso, `psql` entra directo y el ciclo de trabajo es:

```powershell
psql -f docs/database/test-data.sql     # borra y recrea el usuario de pruebas
psql -f docs/database/test-checks.sql   # saldos, vistas y metas
psql -v ON_ERROR_STOP=1 -f docs/database/check-saldos.sql   # todos los saldos cuadran; error si no
psql                                    # sesión interactiva para probar a mano
```

[`test-data.sql`](test-data.sql) es re-ejecutable: arranca borrando
`prueba@financeapp.local`, que arrastra en cascada sus cuentas, categorías,
movimientos y metas, y vuelve a construir el escenario. Correrlo dos veces
seguidas deja el mismo estado. Sus fechas son relativas al mes en curso, así que
siempre hay datos de «este mes» y «el mes pasado» sin tener que editarlo.

El escenario trae cuatro cuentas (efectivo, débito, tarjeta de crédito y ahorros
en dólares), las categorías de la semilla más una propia, gastos e ingresos de
dos meses, dos transferencias —una entre monedas distintas—, un gasto puesto a
propósito el último día del mes a las 21:30 en Bogotá, y metas donde
Restaurantes se pasa del tope.

[`test-checks.sql`](test-checks.sql) solo lee: saldos y cupo, la comprobación de
que el saldo del trigger coincide con el derivado de los movimientos, las dos
vistas, las categorías pasadas de tope y los últimos movimientos. Todo eso es
del usuario del escenario.

[`check-saldos.sql`](check-saldos.sql) (FA-29) hace la misma comparación del saldo
sobre todas las cuentas de la base. Cuenta solo los movimientos confirmados,
programados incluidos, y el `destination_amount` de las transferencias entre
monedas. Si alguna cuenta no cuadra, termina con error. `verificar-bruno.ps1` lo
corre después de cada corrida de la colección, así que cubre también los lotes
que dan de alta los usuarios de `bruno/transactions/`.

### Datos locales

Front, back y desarrollador comparten la base local y se separan por usuario. Cada script borra y
recrea solo lo suyo:

| Lado | Usuarios | Los recrea o limpia |
|---|---|---|
| Back (`bruno/`) | `prueba@`, `inactivo@`, `pendientes@`, `invitado@`, `borrado@`, `borrado-perfil@`, `gratis@`, `cortesia-vencida@`, `pausa@`, `pausa-par@`, `afiliados-{a,b,c}@`, `compartidos-{a,b,c}@`, `saldos-{a,b,c}@`, `lote-{a,b,c}@`, `aprobar-{a,b}@`, `pendientes-cuotas@`, `telegram@`, `telegram-gratis@`, `telegram-uno@` y `telegram-dos@` (`@financeapp.local`), `*@bruno.local` | `test-data.sql` |
| Front | `demo@financeapp.local`, sus personas afiliadas `*@demo.financeapp.local`, `*@front.local` | `demo-data.sql` |
| Desarrollador | `dev@financeapp.local`, sus personas afiliadas `*@dev.financeapp.local` | `demo-data.sql` con `email` y `u = 1` |

Nadie entra como `prueba@` para probar a mano: le cambiaría a la colección los totales que verifica.
Para eso está `dev@`.

**Carpetas de `bruno/` que solo pasan con `test-data.sql` recién cargado.** Las que modifican datos
sembrados no se pueden correr dos veces seguidas; `verificar-bruno.ps1 -RecargarDatos` recarga antes
de cada corrida.

- `pending/` (FA-76): `pendientes@financeapp.local` tiene los movimientos pendientes de aprobación, y
  la carpeta los aprueba y los rechaza. Una segunda corrida sin recargar falla.
- `auth/`: registra a `invitado@`.
- `telegram/` (FIN-60, FIN-206): vincula el chat de `telegram@` pidiendo el enlace y abriéndolo, y
  después le cambia el celular. `telegram-uno@` y `telegram-dos@` (FIN-206) tienen acceso total, un
  celular admitido y ningún chat: la carpeta abre los dos enlaces desde un mismo chat y vincula uno
  con el celular del otro. `telegram-gratis@` es gratis y llega con su chat guardado.
- Compartir exige acceso total (FIN-170) y un usuario que se registra entra en gratis, así que las
  carpetas que afilian o comparten no registran a los suyos: `affiliations/`, `shares/`,
  `affiliate-balances/`, `pending-batch/` y `pending-approve-batch/` entran con los usuarios
  sembrados de arriba, que tienen cortesía sin fin, y `shared-plan/` con `pausa@` (gratis) y
  `pausa-par@` (con cortesía).

**Quién puede registrarse.** El alta solo acepta los correos de `finance.registration_allowlist`
(FA-103). `test-data.sql` admite `@bruno.local` y el correo exacto `invitado@financeapp.local`, y
`demo-data.sql` admite `@front.local`. Un request de alta nuevo en `bruno/` usa un correo
`@bruno.local`, o recibe 403. La lista admite además los teléfonos E.164 de los `telegram*@`
(FIN-60), que solo sirven para vincular un chat del bot.

**La demo.** `docs/database/demo-data.sql` (FA-93) crea un usuario con cuentas de cada tipo y doce
meses de movimientos, unos 30 por mes (FIN-97). Se carga para dos usuarios: `demo@financeapp.local`,
que usa el front, y `dev@financeapp.local`, para las pruebas a mano del desarrollador. Los dos tienen
el mismo escenario con ids propios, y la misma contraseña que el usuario de `test-data.sql`
(`claveDePrueba123`). Los montos de la demo no los fija ninguna spec ni ningún assert: se cambian
cuando el front lo necesite. Los usuarios que el front registre desde la interfaz van con correo
`@front.local`, que la recarga de la demo borra. Las fechas se calculan al cargarla y no avanzan: al
cambiar de mes, el mes en curso queda sin movimientos hasta la siguiente recarga.

**Un fixture sin uso.** `src/test/resources/db/monthly-spending-fixture.sql` quedó sin uso al salir
Testcontainers. Se conserva porque sus fechas absolutas y su segundo usuario son la base del
escenario que falta montar en Bruno.

### Reiniciar el estado

Hay dos niveles, según qué tanto se quiera echar atrás:

```powershell
# 1. Vaciar los datos y conservar estructura, vistas y catálogo semilla.
psql -f docs/database/reset-data.sql
psql -f docs/database/cargar-datos-local.sql

# 2. Borrar todo el modelo y reconstruirlo (tras cambiar schema.sql).
psql -f docs/database/drop.sql
psql -f docs/database/schema.sql
psql -f docs/database/seed.sql
psql -f docs/database/cargar-datos-local.sql
```

[`cargar-datos-local.sql`](cargar-datos-local.sql) carga `test-data.sql` y la demo
de `demo@` y `dev@` (FA-94). Después de los dos niveles hay que correrlo, porque
los dos se llevan también los datos del front.

Para volver al escenario de pruebas sin tocar nada más, basta con volver a correr
`test-data.sql`: ya empieza borrando su propio usuario.

[`drop.sql`](drop.sql) lista los objetos uno por uno en vez de hacer
`DROP SCHEMA finance CASCADE`. Es equivalente, pero sirve de inventario y falla
de forma visible si alguien creó algo por fuera de `schema.sql`.

Cuidado con `TRUNCATE`: no dispara triggers de fila. Vaciar solo `transactions`
dejaría `accounts.current_balance` con el saldo viejo; `reset-data.sql` vacía
también las cuentas, así que no se da el caso, y el archivo trae la consulta de
recálculo por si alguna vez hace falta.

Dentro de una sesión interactiva:

```
\i docs/database/test-data.sql     -- recargar el escenario
\dt finance.*                      -- tablas
\d finance.transactions            -- estructura, checks e índices
\d+ finance.v_monthly_spending     -- definición de la vista
```

Al cambiar el modelo: se edita `schema.sql`, se emite el update en `update/`, se
reconstruye la base y se vuelve a correr `test-data.sql` y `test-checks.sql`.

## Configuración de la aplicación

El esquema no es `public`, así que cada conexión del pool abre con `search_path = finance`. Lo fija
`R2dbcSearchPathConfig`, que manda al driver la opción de arranque
`options=-c search_path=finance -c statement_timeout=<ms>`. El segundo `-c` es el tope de duración de
cada sentencia (`db.statement-timeout`, FIN-290): tampoco va como la opción `statementTimeout` del
driver, que la manda como parámetro de arranque `statement_timeout` y Neon la descarta, igual que
con `search_path`.

Hasta FA-47 (26-09-2026) lo hacía el parámetro `?schema=finance` de la URL. Contra PostgreSQL local
funcionaba, pero **Neon lo descarta**: el driver lo envía como parámetro de arranque `search_path`
y la conexión queda en `"$user", public`. Neon sí respeta `options=-c ...`, igual que `PGOPTIONS` en
`psql`. La URL no puede llevarlo porque el driver parte las opciones por `=` y el valor contiene uno.
El bean reemplaza el mapa de opciones del driver, así que un `?schema=` que quede en una URL (el
`application-local.yaml` lo conserva) no tiene efecto.

Se eligió resolverlo en código y no con `ALTER ROLE` o `ALTER DATABASE ... SET search_path` (FA-38
y FA-47) porque queda versionado con la aplicación; el cambio en la base habría que repetirlo a mano
en cada entorno. Los adapters siguen calificando `finance.` en el SQL.

## Pendiente para próximas iteraciones

- Préstamos, dinero bloqueado y dinero de terceros: no son saldo líquido y
  necesitan su propia tabla, no una cuenta más.
- Carga automática de tasas de cambio (`exchange_rates.source = 'API'`).
