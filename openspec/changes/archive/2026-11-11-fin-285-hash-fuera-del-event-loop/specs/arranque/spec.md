# Spec Delta

## ADDED Requirements

### Requirement: La credencial Basic vacía impide el arranque
La aplicación SHALL negarse a arrancar si el usuario o la clave de la credencial Basic compartida
quedan vacíos o en blanco. El error SHALL nombrar la propiedad (`spring.security.basic.username` o
`spring.security.basic.password`) y SHALL NOT incluir el valor de ninguna de las dos.

#### Scenario: Clave vacía
- **WHEN** la app arranca con `BASIC_USERNAME` definida y `BASIC_PASSWORD` vacía
- **THEN** el arranque aborta y el error nombra `spring.security.basic.password` sin mostrar el usuario

#### Scenario: Usuario en blanco
- **WHEN** la app arranca con `BASIC_USERNAME` hecha solo de espacios y `BASIC_PASSWORD` definida
- **THEN** el arranque aborta y el error nombra `spring.security.basic.username` sin mostrar la clave

#### Scenario: Las dos definidas
- **WHEN** la app arranca con `BASIC_USERNAME` y `BASIC_PASSWORD` con valor
- **THEN** el arranque no aborta por la credencial Basic
