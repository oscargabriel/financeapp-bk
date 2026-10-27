# Spec Delta

## MODIFIED Requirements

### Requirement: Solo se comparte con personas con acceso total
Una parte cuya afiliación aceptada es con una persona en `FREE` SHALL dar un error con code
`FULL_ACCESS_REQUIRED` sobre `[i].shares[j].affiliationId`. Va en el mismo 400 que los demás errores
del lote, y el lote no SHALL guardarse. Vale también para una transferencia compartida. Una persona
en `COURTESY` o `PAID` SHALL poder recibir partes.

#### Scenario: Gasto con un afiliado gratis
- **WHEN** A, en `COURTESY`, registra un gasto con partes para B, en `COURTESY`, y C, en `FREE`, en ese orden
- **THEN** la respuesta es 400 con un solo error, code `FULL_ACCESS_REQUIRED` y field `[0].shares[1].affiliationId`, y no se crea nada

#### Scenario: Gasto con un afiliado con cortesía
- **WHEN** A, en `COURTESY`, registra un gasto con una parte para B, en `COURTESY`
- **THEN** la respuesta es 201 con el gasto y la parte de B `PENDING`

#### Scenario: Transferencia a un afiliado gratis
- **WHEN** A, en `COURTESY`, registra una transferencia compartida para C, en `FREE`
- **THEN** la respuesta es 400 con code `FULL_ACCESS_REQUIRED` y field `[0].shares[0].affiliationId`

#### Scenario: Junto con otros errores
- **WHEN** A, en `COURTESY`, registra un lote cuyo elemento 0 trae una parte para C, en `FREE`, y cuyo elemento 1 trae una cuenta ajena
- **THEN** la respuesta es 400 con dos errores: `FULL_ACCESS_REQUIRED` sobre `[0].shares[0].affiliationId` y `VALIDATION_ERROR` sobre `[1].accountId`

#### Scenario: Una afiliación inexistente sigue igual
- **WHEN** A, en `COURTESY`, registra un gasto con una parte para un id de afiliación que no existe
- **THEN** la respuesta es 400 con code `VALIDATION_ERROR` sobre `[0].shares[0].affiliationId`
