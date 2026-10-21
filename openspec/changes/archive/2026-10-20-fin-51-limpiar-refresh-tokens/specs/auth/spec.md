# Spec Delta

## ADDED Requirements

### Requirement: Las sesiones vencidas se borran de la base
Al abrir una sesión, por login con contraseña, registro con Google o login con Google, el sistema
SHALL borrar de `finance.refresh_tokens` las filas de cualquier usuario cuya sesión venció hace más
de 7 días. MUST NOT borrar las filas de una sesión vigente, aunque estén usadas o revocadas, ni las de
una sesión vencida hace 7 días o menos.

#### Scenario: Sesión vencida hace más de 7 días
- **WHEN** un usuario tiene en la base una sesión que venció hace 8 días y otro usuario hace login
- **THEN** las filas de esa sesión ya no están en `finance.refresh_tokens`

#### Scenario: Sesión vencida dentro del margen
- **WHEN** un usuario tiene una sesión que venció hace 1 hora y otro usuario hace login
- **THEN** las filas de esa sesión siguen en `finance.refresh_tokens`

#### Scenario: Sesión vigente con filas usadas y revocadas
- **WHEN** un usuario tiene una sesión vigente con una fila usada y otra revocada y otro usuario hace login
- **THEN** las dos filas siguen en `finance.refresh_tokens`
