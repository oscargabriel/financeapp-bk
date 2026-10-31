## ADDED Requirements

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
