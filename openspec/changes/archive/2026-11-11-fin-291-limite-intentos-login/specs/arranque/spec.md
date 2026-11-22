# Spec Delta

## ADDED Requirements

### Requirement: La configuración del límite de intentos se valida al arrancar
La aplicación SHALL negarse a arrancar si `login.intentos.max-fallos` o `login.intentos.max-entradas`
no son enteros mayores que cero, o si `login.intentos.ventana` no es una duración mayor que cero. El
error SHALL nombrar la clave. Sin las variables `LOGIN_INTENTOS_MAX_FALLOS`, `LOGIN_INTENTOS_VENTANA` y
`LOGIN_INTENTOS_MAX_ENTRADAS`, SHALL arrancar con 5, 15 minutos y 10 000.

#### Scenario: Los defaults de Cloud Run
- **WHEN** la app arranca con la configuración de Cloud Run sin ninguna de las tres variables
- **THEN** arranca con cinco fallos, quince minutos de ventana y diez mil entradas

#### Scenario: Cero fallos
- **WHEN** la app arranca con `login.intentos.max-fallos=0`
- **THEN** el arranque aborta y el error nombra la clave

#### Scenario: Una ventana en cero
- **WHEN** la app arranca con `login.intentos.ventana=0s` o negativa
- **THEN** el arranque aborta y el error nombra la clave

#### Scenario: Un valor que no es una duración
- **WHEN** la app arranca con `login.intentos.ventana=pronto`
- **THEN** el arranque aborta y el error nombra `login.intentos.ventana`
