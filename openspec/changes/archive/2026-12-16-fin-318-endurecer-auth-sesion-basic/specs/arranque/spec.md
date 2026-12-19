# Spec Delta — arranque

## MODIFIED Requirements

### Requirement: La credencial Basic vacía impide el arranque
La aplicación SHALL negarse a arrancar si `spring.security.basic.username` o `spring.security.basic.password` quedan vacíos o en blanco, o si en el perfil `prod` `spring.security.basic.password` mide menos de 32 bytes en UTF-8. El error SHALL nombrar la propiedad y SHALL NOT incluir el valor de ninguna de las dos.

#### Scenario: Clave vacía
- **WHEN** la app arranca con `BASIC_USERNAME` definida y `BASIC_PASSWORD` vacía
- **THEN** el arranque aborta y el error nombra `spring.security.basic.password` sin mostrar el usuario

#### Scenario: Usuario en blanco
- **WHEN** la app arranca con `BASIC_USERNAME` hecha solo de espacios y `BASIC_PASSWORD` definida
- **THEN** el arranque aborta y el error nombra `spring.security.basic.username` sin mostrar la clave

#### Scenario: Las dos definidas
- **WHEN** la app arranca con `BASIC_USERNAME` y `BASIC_PASSWORD` con valor (y de al menos 32 bytes en UTF-8 si el perfil `prod` está activo)
- **THEN** el arranque no aborta por la credencial Basic

#### Scenario: Clave corta en producción
- **WHEN** la app arranca con el perfil `prod` activo y `BASIC_PASSWORD` menor a 32 bytes en UTF-8
- **THEN** el arranque aborta y el error nombra `spring.security.basic.password` sin mostrar la clave ni el usuario

#### Scenario: Clave corta fuera de producción
- **WHEN** la app arranca sin el perfil `prod` activo con `BASIC_USERNAME` y `BASIC_PASSWORD` no vacías de menos de 32 bytes
- **THEN** el arranque no aborta por la credencial Basic
