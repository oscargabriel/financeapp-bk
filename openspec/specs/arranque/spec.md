# arranque Specification

## Purpose
Cuándo la aplicación se niega a arrancar por su configuración y qué dice al hacerlo. Así, un
despliegue incompleto falla en el acto con un error que nombra lo que falta, y no más tarde ni con
un síntoma que apunte a otra parte.

## Requirements

### Requirement: Credenciales de la base obligatorias al arrancar
La aplicación SHALL negarse a arrancar si el usuario o la contraseña de la conexión a la base no se
pueden resolver: ni la variable `DB_USERNAME`/`DB_PASSWORD` ni un perfil les dan valor. El error
SHALL nombrar la variable que falta y SHALL producirse antes de abrir el puerto, aunque la
verificación de conectividad de arranque esté apagada.

#### Scenario: Falta DB_USERNAME
- **WHEN** la app arranca con la configuración de Cloud Run, `DB_PASSWORD` definida, `DB_USERNAME` sin definir y `STARTUP_DB_CHECK_ENABLED=false`
- **THEN** el arranque aborta sin abrir el puerto y el error dice `Could not resolve placeholder 'DB_USERNAME'`

#### Scenario: Falta DB_PASSWORD
- **WHEN** la app arranca con la configuración de Cloud Run, `DB_USERNAME` definida, `DB_PASSWORD` sin definir y `STARTUP_DB_CHECK_ENABLED=false`
- **THEN** el arranque aborta sin abrir el puerto y el error dice `Could not resolve placeholder 'DB_PASSWORD'`

#### Scenario: El perfil da los valores sin las variables
- **WHEN** la app arranca con un perfil que fija el usuario y la contraseña directamente, como `local`, sin `DB_USERNAME` ni `DB_PASSWORD` en el entorno
- **THEN** el arranque no aborta por las credenciales

### Requirement: El error de arranque no expone credenciales
Cuando el arranque aborta porque falta una credencial de la base, el error SHALL NOT incluir el valor
de la otra credencial ni el de ningún otro secreto.

#### Scenario: Falta el usuario y la contraseña sí está
- **WHEN** el arranque aborta porque falta `DB_USERNAME` y `DB_PASSWORD` tiene un valor
- **THEN** ni el error ni el log de arranque contienen el valor de `DB_PASSWORD`

#### Scenario: Falta la contraseña y el usuario sí está
- **WHEN** el arranque aborta porque falta `DB_PASSWORD` y `DB_USERNAME` tiene un valor
- **THEN** el error no contiene el valor de `DB_USERNAME`

### Requirement: La configuración de las reglas de negocio se valida al arrancar
La aplicación SHALL negarse a arrancar si falta, no se puede convertir o queda fuera de rango una de
estas claves: `spring.security.jwt.refresh-expiration`, `status.check-timeout` y
`asistente.conversacion.vence`, que tienen que ser mayores que cero; `tasas.reintento-tras-fallo`,
que no puede ser negativa; y `registro.admitidos.enabled`, que tiene que ser `true` o `false`. El
error SHALL nombrar la clave.

#### Scenario: Falta una clave
- **WHEN** la app arranca sin valor para `status.check-timeout`
- **THEN** el arranque aborta y el error nombra la clave

#### Scenario: Un valor que no es una duración
- **WHEN** la app arranca con `spring.security.jwt.refresh-expiration=mañana`
- **THEN** el arranque aborta y el error nombra `spring.security.jwt.refresh-expiration`

#### Scenario: Un plazo en cero
- **WHEN** la app arranca con `asistente.conversacion.vence`, `status.check-timeout` o `spring.security.jwt.refresh-expiration` en `0s` o negativa
- **THEN** el arranque aborta y el error nombra la clave

#### Scenario: Un reintento negativo
- **WHEN** la app arranca con `tasas.reintento-tras-fallo=-1h`
- **THEN** el arranque aborta y el error nombra la clave
- **AND** con `tasas.reintento-tras-fallo=0s` arranca, y tras un fallo del proveedor se le puede volver a consultar en la petición siguiente

#### Scenario: El registro sin la bandera de admitidos
- **WHEN** la app arranca sin valor para `registro.admitidos.enabled`, o con `registro.admitidos.enabled=quizas`
- **THEN** el arranque aborta y el error nombra la clave

#### Scenario: Los defaults de Cloud Run
- **WHEN** la app arranca con la configuración de Cloud Run sin ninguna de las variables `JWT_REFRESH_EXPIRATION`, `STATUS_CHECK_TIMEOUT`, `ASISTENTE_CONVERSACION_VENCE`, `TASAS_REINTENTO_TRAS_FALLO` ni `REGISTRO_ADMITIDOS_ENABLED`
- **THEN** arranca con 24 horas de sesión, 2 segundos de timeout del estado, 10 minutos de aclaración, 1 hora de reintento y el registro restringido a la lista de admitidos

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

### Requirement: La conexión a la base valida certificado y hostname por defecto
Sin la variable `DB_SSL_MODE`, la configuración de Cloud Run SHALL construir la URL R2DBC con
`sslMode=verify-full`. Si `DB_SSL_MODE` tiene valor, la URL SHALL usar ese modo.

#### Scenario: Sin variable DB_SSL_MODE
- **WHEN** se resuelve la configuración de Cloud Run sin definir `DB_SSL_MODE`
- **THEN** `spring.r2dbc.url` termina en `?sslMode=verify-full`

#### Scenario: Sobrescritura con DB_SSL_MODE
- **WHEN** se resuelve la configuración de Cloud Run con `DB_SSL_MODE=require`
- **THEN** `spring.r2dbc.url` termina en `?sslMode=require`
