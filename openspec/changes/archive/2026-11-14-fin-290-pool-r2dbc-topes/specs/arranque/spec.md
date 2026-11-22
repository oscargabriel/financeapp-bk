## ADDED Requirements

### Requirement: Los topes de la conexión a la base tienen default

Sin las variables `DB_POOL_MAX_ACQUIRE_TIME` y `DB_STATEMENT_TIMEOUT`, la configuración de Cloud Run
SHALL arrancar con 5 segundos de tope para esperar una conexión y 30 segundos de tope para cada
sentencia. Cada variable SHALL cambiar su tope sin tocar el otro.

#### Scenario: Los defaults de Cloud Run
- **WHEN** la app arranca con la configuración de Cloud Run sin ninguna de las dos variables
- **THEN** espera una conexión como mucho 5 segundos y corta una sentencia a los 30 segundos

#### Scenario: Las variables cambian los topes
- **WHEN** la app arranca con `DB_POOL_MAX_ACQUIRE_TIME=2s` y `DB_STATEMENT_TIMEOUT=10s`
- **THEN** espera una conexión como mucho 2 segundos y corta una sentencia a los 10 segundos
