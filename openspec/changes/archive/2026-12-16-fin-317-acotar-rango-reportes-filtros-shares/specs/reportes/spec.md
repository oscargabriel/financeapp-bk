# Spec Delta

## MODIFIED Requirements

### Requirement: Validación de los parámetros
`from` y `to` SHALL ser obligatorios con formato `YYYY-MM-DD`, con `from >= 2000-01-01`, `to <= hoy + 1 año` (en la zona horaria del usuario) y `from <= to`, sin tope de ancho. Los filtros `categoryId`, `accountId` y `type` SHALL aceptar como máximo 50 valores cada uno. Un parámetro inválido SHALL responder 400 con un error `VALIDATION_ERROR` en el campo del parámetro, sin consultar movimientos ni actualizar series.

#### Scenario: Falta from o to
- **WHEN** el usuario pide el reporte sin `from`
- **THEN** la respuesta es 400 con un error `VALIDATION_ERROR` en el campo `from`

#### Scenario: Formato inválido
- **WHEN** `to` vale `2026-10-1`, `2026/10/01` o `01-10-2026`
- **THEN** la respuesta es 400 con un error `VALIDATION_ERROR` en el campo `to`

#### Scenario: Fecha inexistente
- **WHEN** `from` vale `2026-02-30`
- **THEN** la respuesta es 400 con un error `VALIDATION_ERROR` en el campo `from`

#### Scenario: from posterior a to
- **WHEN** `from` es `2026-10-31` y `to` es `2026-10-01`
- **THEN** la respuesta es 400 con un error `VALIDATION_ERROR` en el campo `from`

#### Scenario: from anterior al mínimo
- **WHEN** `from` es `1999-12-31` y `to` es `2026-10-31`
- **THEN** la respuesta es 400 con un error `VALIDATION_ERROR` en el campo `from`, sin consultar movimientos ni actualizar series

#### Scenario: to posterior al máximo en la zona del usuario
- **WHEN** `to` es posterior a `hoy + 1 año` en la zona horaria del usuario
- **THEN** la respuesta es 400 con un error `VALIDATION_ERROR` en el campo `to`, sin consultar movimientos ni actualizar series

#### Scenario: Borde de cambio de día por zona horaria en reporte de movimientos
- **WHEN** el instante actual en UTC ya es `2026-10-16` pero en la zona horaria del usuario (`America/Bogota`) todavía es `2026-10-15`, y el usuario pide `to=2027-10-16`
- **THEN** la respuesta es 400 con un error `VALIDATION_ERROR` en el campo `to`, sin consultar movimientos ni actualizar series

#### Scenario: Extremos del rango absoluto permitidos en reporte de movimientos
- **WHEN** `from` es `2000-01-01` y `to` es igual a `hoy + 1 año` en la zona horaria del usuario
- **THEN** la respuesta es 200 sin tope de ancho

#### Scenario: categoryId mal formado
- **WHEN** `categoryId` vale `abc`
- **THEN** la respuesta es 400 con un error `VALIDATION_ERROR` en el campo `categoryId`

#### Scenario: accountId mal formado
- **WHEN** `accountId` vale `abc`, o uno de los valores separados por coma no es un UUID
- **THEN** la respuesta es 400 con un error `VALIDATION_ERROR` en el campo `accountId`

#### Scenario: type fuera del enum
- **WHEN** `type` vale `PAGO`
- **THEN** la respuesta es 400 con un error `VALIDATION_ERROR` en el campo `type`

#### Scenario: Más de 50 valores en categoryId
- **WHEN** el usuario envía 51 valores en `categoryId` (repetidos o separados por coma)
- **THEN** la respuesta es 400 con un error `VALIDATION_ERROR` en el campo `categoryId`, sin consultar movimientos

#### Scenario: Más de 50 valores en accountId
- **WHEN** el usuario envía 51 valores en `accountId` (repetidos o separados por coma)
- **THEN** la respuesta es 400 con un error `VALIDATION_ERROR` en el campo `accountId`, sin consultar movimientos

#### Scenario: Más de 50 valores en type
- **WHEN** el usuario envía 51 valores en `type` (repetidos o separados por coma)
- **THEN** la respuesta es 400 con un error `VALIDATION_ERROR` en el campo `type`, sin consultar movimientos

#### Scenario: Exactamente 50 valores en un filtro
- **WHEN** el usuario envía 50 valores válidos en `categoryId` o `accountId`
- **THEN** la petición es aceptada y responde 200

### Requirement: Validación de los parámetros de la consulta de saldo
`from` y `to` SHALL venir los dos o ninguno, con formato `YYYY-MM-DD`, `from >= 2000-01-01`, `to <= hoy + 1 año` (en la zona horaria del usuario) y `from <= to`, sin tope de ancho. Un parámetro inválido o faltante SHALL responder 400 con un error `VALIDATION_ERROR` en el campo del parámetro, sin consultar movimientos ni actualizar series.

#### Scenario: Solo from
- **WHEN** el usuario pide la consulta de saldo con `from` y sin `to`
- **THEN** la respuesta es 400 con un error `VALIDATION_ERROR` en el campo `to`

#### Scenario: Solo to
- **WHEN** el usuario pide la consulta de saldo con `to` y sin `from`
- **THEN** la respuesta es 400 con un error `VALIDATION_ERROR` en el campo `from`

#### Scenario: Formato inválido
- **WHEN** `from` vale `2026/10/01` o `2026-02-30`
- **THEN** la respuesta es 400 con un error `VALIDATION_ERROR` en el campo `from`

#### Scenario: from posterior a to
- **WHEN** `from` es `2026-10-31` y `to` es `2026-10-01`
- **THEN** la respuesta es 400 con un error `VALIDATION_ERROR` en el campo `from`

#### Scenario: from anterior al mínimo en consulta de saldo
- **WHEN** `from` es `1999-12-31` y `to` es `2026-10-31`
- **THEN** la respuesta es 400 con un error `VALIDATION_ERROR` en el campo `from`, sin consultar movimientos ni actualizar series

#### Scenario: to posterior al máximo en consulta de saldo
- **WHEN** `to` es posterior a `hoy + 1 año` en la zona horaria del usuario
- **THEN** la respuesta es 400 con un error `VALIDATION_ERROR` en el campo `to`, sin consultar movimientos ni actualizar series

#### Scenario: Extremos del rango absoluto permitidos en consulta de saldo
- **WHEN** `from` es `2000-01-01` y `to` es igual a `hoy + 1 año` en la zona horaria del usuario
- **THEN** la respuesta es 200 sin tope de ancho

### Requirement: Validación de los parámetros del gasto mensual
`from` y `to` de `GET /api/monthly-spending` SHALL venir en formato `YYYY-MM`, con `from >= 2000-01`, `to <= mes de hoy + 1 año` (en la zona horaria del usuario) y `from <= to`, sin tope de ancho. Un parámetro inválido SHALL responder 400 con `VALIDATION_ERROR` en el campo correspondiente, sin consultar gasto mensual ni actualizar series.

#### Scenario: Mes mal escrito
- **WHEN** se pide `GET /api/monthly-spending?from=2026-13`
- **THEN** la respuesta es 400 con `VALIDATION_ERROR` en el campo `from`

#### Scenario: Mes de cierre mal escrito
- **WHEN** se pide `GET /api/monthly-spending?to=2026-9`
- **THEN** la respuesta es 400 con `VALIDATION_ERROR` en el campo `to`

#### Scenario: Rango invertido
- **WHEN** se pide `GET /api/monthly-spending` con `from` posterior a `to`
- **THEN** la respuesta es 400 con `VALIDATION_ERROR` en el campo `from`

#### Scenario: from anterior al mínimo en gasto mensual
- **WHEN** se pide `GET /api/monthly-spending?from=1999-12&to=2026-09`
- **THEN** la respuesta es 400 con `VALIDATION_ERROR` en el campo `from`, sin consultar gasto mensual ni actualizar series

#### Scenario: to posterior al máximo en gasto mensual
- **WHEN** se pide `GET /api/monthly-spending` con `to` posterior al mes de `hoy + 1 año` en la zona horaria del usuario
- **THEN** la respuesta es 400 con `VALIDATION_ERROR` en el campo `to`, sin consultar gasto mensual ni actualizar series

#### Scenario: Borde de cambio de mes por zona horaria en gasto mensual
- **WHEN** el instante actual en UTC ya es `2026-10-01` pero en la zona horaria del usuario (`America/Bogota`) todavía es `2026-09-30`, y el usuario pide `to=2027-10`
- **THEN** la respuesta es 400 con `VALIDATION_ERROR` en el campo `to`, sin consultar gasto mensual ni actualizar series

#### Scenario: Solo to cercano al mínimo en gasto mensual
- **WHEN** se pide `GET /api/monthly-spending?to=2000-05` sin `from`
- **THEN** el inicio por defecto se acota a `2000-01` y la respuesta es 200

#### Scenario: Extremos del rango absoluto permitidos en gasto mensual
- **WHEN** se pide `GET /api/monthly-spending` con `from=2000-01` y `to` igual al mes de `hoy + 1 año` en la zona horaria del usuario
- **THEN** la respuesta es 200 sin tope de ancho
