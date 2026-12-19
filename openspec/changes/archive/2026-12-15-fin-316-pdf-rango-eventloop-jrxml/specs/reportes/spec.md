# Spec Delta

## MODIFIED Requirements

### Requirement: Validación de los parámetros del resumen general
`from` y `to` SHALL ser obligatorios con formato `YYYY-MM-DD`, con `from >= 2000-01-01`, `to <= hoy + 1 año` (en la zona horaria del usuario) y `from <= to`, sin tope de ancho dentro de esos límites. Un parámetro inválido SHALL responder 400 en JSON con un error `VALIDATION_ERROR` en el campo del parámetro, sin consultar movimientos ni generar el PDF; `from` posterior a `to` SHALL responder en el campo `from`.

#### Scenario: Falta from
- **WHEN** el usuario pide el resumen sin `from`
- **THEN** la respuesta es 400 con un error `VALIDATION_ERROR` en el campo `from`

#### Scenario: Falta to
- **WHEN** el usuario pide el resumen sin `to`
- **THEN** la respuesta es 400 con un error `VALIDATION_ERROR` en el campo `to`

#### Scenario: Formato inválido
- **WHEN** `to` vale `2026-10-1` o `2026/10/01`
- **THEN** la respuesta es 400 con un error `VALIDATION_ERROR` en el campo `to`

#### Scenario: Fecha inexistente
- **WHEN** `from` vale `2026-02-30`
- **THEN** la respuesta es 400 con un error `VALIDATION_ERROR` en el campo `from`

#### Scenario: from posterior a to
- **WHEN** `from` es `2026-10-31` y `to` es `2026-10-01`
- **THEN** la respuesta es 400 con un error `VALIDATION_ERROR` en el campo `from`

#### Scenario: from anterior al mínimo
- **WHEN** `from` es `1999-12-31` y `to` es `2026-10-31`
- **THEN** la respuesta es 400 en JSON con un error `VALIDATION_ERROR` en el campo `from`, sin consultar movimientos ni generar el PDF

#### Scenario: to posterior al máximo en la zona del usuario
- **WHEN** `to` es posterior a `hoy + 1 año` en la zona horaria del usuario
- **THEN** la respuesta es 400 en JSON con un error `VALIDATION_ERROR` en el campo `to`, sin consultar movimientos ni generar el PDF

#### Scenario: Borde de cambio de día por zona horaria
- **WHEN** el instante actual en UTC ya es `2026-10-16` pero en la zona horaria del usuario (`America/Bogota`) todavía es `2026-10-15`, y el usuario pide `to=2027-10-16`
- **THEN** la respuesta es 400 en JSON con un error `VALIDATION_ERROR` en el campo `to`, sin consultar movimientos ni generar el PDF

#### Scenario: Extremos del rango absoluto permitidos
- **WHEN** `from` es `2000-01-01` y `to` es igual a `hoy + 1 año` en la zona horaria del usuario
- **THEN** la respuesta es 200 y se genera el PDF sin tope de ancho
