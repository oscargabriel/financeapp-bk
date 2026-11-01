# Design

## Context

`ia` no importa `core`: `AsistenteSaldoR2dbcAdapter` lee con consultas propias que copian las reglas del
core (decisión 5 de FA-148), y `bruno/assistant/` compara el resultado con `GET /api/reports/balance`.
`Account.availableCredit()` calcula el cupo como `creditLimit + currentBalance - committedCredit`, y
devuelve `null` si no es `CREDIT` o no tiene cupo. `telegram` recibe el saldo por `puente`, con su propio
`RespuestaDelAsistente.Cuenta`.

## Goals / Non-Goals

**Goals:** el mismo valor que `GET /api/reports/balance`, cuotas incluidas, con los módulos sin
importarse entre sí.

**Non-Goals:** mover la fórmula del core ni compartirla entre módulos.

## Decisions

### 1. El cupo se calcula en la consulta `CUENTAS` del asistente

```sql
credit_limit + current_balance - finance.scheduled_balance_delta(id) - finance.committed_credit(id) AS available_credit
```

`NULL` se propaga cuando no hay `credit_limit`, y `ck_accounts_credit_fields` garantiza que una cuenta
que no es `CREDIT` no lo tenga, así que los dos casos de `null` del contrato salen sin un `CASE`.

Descartado:

- **Leer por un puerto de entrada del core, con un adaptador de `puente/`.** Evitaría copiar la regla,
  pero dejaría una sola cuenta del saldo saliendo por otro camino que el resto de las lecturas de `ia`,
  en contra de la decisión 5 de FA-148. Cambiarlo es otra tarea, para todas sus lecturas.
- **Leer `type`, `credit_limit` y `committed_credit` y calcular en Java.** Daría una prueba unitaria de
  la fórmula, pero el record del dominio dejaría de ser liviano solo para repetir en `ia` el método del
  core. El SQL ya copia la regla del saldo vigente, y a los dos los verifica Bruno.

### 2. El bot decide por `cupoDisponible != null`, no por el signo ni por el tipo

`Cuenta` no necesita el tipo: que el valor exista ya dice que es una tarjeta con cupo. Un cupo en 0 se
muestra como `0 COP disponible`, y uno negativo (por encima del límite) con su valor y la misma palabra:
es el mismo número de `GET /api/reports/balance` y la decisión del epic no hace excepciones.

Descartado: ocultar el cupo en 0 o negativo y volver al saldo. Haría que la misma tarjeta cambie de
formato justo cuando el cupo importa más.

### 3. Una clave de texto para el sufijo

`telegram.saldo.disponible` con `{0} disponible` / `{0} available`, y `{0}` es el monto ya formateado por
`dinero(...)`. La línea sigue siendo `nombre + ": " + ...` en los dos idiomas, y un idioma futuro puede
reordenar el monto y la palabra.

## Risks / Trade-offs

- [La fórmula queda copiada en `ia`] → `saldo-con-cupo-api.yml` la compara con `GET /api/reports/balance`
  en una compra en cuotas real, y `AGENTS.md` agrega el cupo a la lista de reglas copiadas.
- [Un cliente que compara las claves de la cuenta de forma exacta] → En el repo son
  `consultar-saldo.yml` y `saldo-del-mes.yml`, que se actualizan. El chat web es FIN-228.
- [La suite no verifica el SQL] → Como el resto de los `*R2dbcAdapter`: lo verifica `bruno/assistant/`.
