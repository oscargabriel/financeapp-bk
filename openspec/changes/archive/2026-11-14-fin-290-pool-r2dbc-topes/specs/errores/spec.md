## ADDED Requirements

### Requirement: La espera de una conexión a la base tiene tope

Una petición que no consigue conexión de la base dentro del tope de espera SHALL fallar con el 500
`INTERNAL_SERVER_ERROR` sobre `server` de cualquier otro error no manejado, sin esperar más. El log
de ese 500 MUST decir que el motivo fue la falta de una conexión libre, y la respuesta MUST NOT
decirlo.

#### Scenario: El pool lleno pasa del tope
- **WHEN** todas las conexiones están ocupadas y una petición autenticada espera una más allá del tope de espera
- **THEN** recibe 500 `INTERNAL_SERVER_ERROR` sobre `server` con el texto genérico, y el log de ese 500 nombra la falta de conexión libre como motivo

#### Scenario: La conexión llega antes del tope
- **WHEN** una conexión se libera antes de que la petición que la espera llegue al tope
- **THEN** la petición la toma y responde como siempre

### Requirement: Una sentencia que pasa del tope se corta

La base SHALL cortar toda sentencia de la aplicación que pase del tope de duración, también la que
espera un bloqueo, y la petición SHALL responder el 500 `INTERNAL_SERVER_ERROR` sobre `server`. El
log de ese 500 MUST decir que el motivo fue el corte de la sentencia. Las conexiones MUST seguir
trabajando sobre el esquema `finance`.

#### Scenario: Una sentencia que espera un bloqueo
- **WHEN** una petición actualiza una fila que otra sesión tiene bloqueada más allá del tope de duración
- **THEN** recibe 500 `INTERNAL_SERVER_ERROR` sobre `server` con el texto genérico, y el log de ese 500 nombra el corte de la sentencia como motivo

#### Scenario: El esquema sigue siendo finance
- **WHEN** una conexión nueva arranca con el tope de duración
- **THEN** sus consultas sin esquema explícito resuelven contra `finance`

#### Scenario: El alta del lote más grande cabe en el tope
- **WHEN** un usuario da de alta un lote de 500 movimientos con el tope por defecto
- **THEN** recibe 201 con los 500 movimientos, sin corte

#### Scenario: Otro 500 conserva su log
- **WHEN** una petición falla con una excepción no manejada que no viene de ninguno de los dos topes
- **THEN** recibe el mismo 500 y el log no le atribuye ninguno de los dos motivos
