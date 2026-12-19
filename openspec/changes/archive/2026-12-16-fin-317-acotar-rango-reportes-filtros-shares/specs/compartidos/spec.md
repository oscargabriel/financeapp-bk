# Spec Delta

## MODIFIED Requirements

### Requirement: Reglas de las partes
Un elemento SHALL admitir como máximo 50 partes en `shares`, cada una con `affiliationId` y `amount > 0` (hasta 4 decimales). Ninguna afiliación SHALL repetirse en un elemento, comparando el `UUID` resuelto sin distinguir capitalización. En un gasto la suma SHALL ser `<=` al total; en una transferencia, igual; en `INCOME` SHALL ser error. Cada incumplimiento SHALL responder 400 `VALIDATION_ERROR` con su índice sin guardar el lote.

#### Scenario: Monto en cero
- **WHEN** un elemento trae una parte con `"amount": 0` en la posición 1
- **THEN** la respuesta es 400 con un error `VALIDATION_ERROR` en `[0].shares[1].amount`, y no se guarda ningún movimiento ni parte

#### Scenario: Monto con más de 4 decimales
- **WHEN** una parte trae `"amount": 10.12345`
- **THEN** la respuesta es 400 con un error `VALIDATION_ERROR` en `[0].shares[0].amount`

#### Scenario: Sin afiliación
- **WHEN** una parte no trae `affiliationId`
- **THEN** la respuesta es 400 con un error `VALIDATION_ERROR` en `[0].shares[0].affiliationId`

#### Scenario: Persona repetida
- **WHEN** un elemento trae dos partes con el mismo `affiliationId`
- **THEN** la respuesta es 400 con un error `VALIDATION_ERROR` en `[0].shares`

#### Scenario: Persona repetida con distinta capitalización
- **WHEN** un elemento trae dos partes con el mismo UUID en `affiliationId`, uno en mayúsculas y otro en minúsculas
- **THEN** la respuesta es 400 con un error `VALIDATION_ERROR` en `[0].shares`, y no se guarda ningún movimiento ni parte

#### Scenario: Más de 50 partes en un movimiento
- **WHEN** un elemento trae 51 partes en `shares`
- **THEN** la respuesta es 400 con un error `VALIDATION_ERROR` en `[0].shares`, y no se guarda ningún movimiento ni parte

#### Scenario: Exactamente 50 partes en un movimiento
- **WHEN** un elemento de gasto trae 50 partes válidas con `affiliationId` distintos cuya suma no supera el total
- **THEN** pasa la validación de formato y partes del DTO

#### Scenario: Las partes superan el total de un gasto
- **WHEN** un gasto de 50000 trae partes de 30000 y 25000
- **THEN** la respuesta es 400 con un error `VALIDATION_ERROR` en `[0].shares`, y no se guarda nada

#### Scenario: Las partes suman el total de un gasto
- **WHEN** un gasto de 50000 trae partes de 30000 y 20000
- **THEN** la respuesta es 201: quien pagó no se queda con parte

#### Scenario: Un ingreso con partes
- **WHEN** un elemento de tipo `INCOME` trae `shares` con una parte
- **THEN** la respuesta es 400 con un error `VALIDATION_ERROR` en `[0].shares`

#### Scenario: El error de un elemento rechaza todo el lote
- **WHEN** un lote trae un gasto válido sin partes y, en la posición 1, un gasto con una parte en cero
- **THEN** la respuesta es 400 con un error en `[1].shares[0].amount`, y el gasto sin partes tampoco se guarda
