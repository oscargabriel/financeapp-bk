# Spec Delta — asistente

## ADDED Requirements

### Requirement: Cupo de mensajes acotado en memoria
El mapa en memoria del cupo de mensajes SHALL tener un tope máximo configurable de usuarios (10 000 por defecto) y actualizar cada usuario sin un bloqueo global sobre los hilos reactivos. Al registrar un usuario nuevo con el mapa lleno, SHALL retirar primero los historiales vencidos y, si no alcanza, desalojar el de actividad más antigua.

#### Scenario: El mapa no supera el tope configurado
- **WHEN** el tope configurado es 2 entradas, dos usuarios vigentes ya tienen mensajes admitidos y un tercer usuario envía un mensaje
- **THEN** el tercer usuario es admitido
- **AND** el mapa conserva como máximo 2 usuarios, desalojando al de actividad más antigua

#### Scenario: Primero se purgan las entradas vencidas antes de desalojar vigentes
- **WHEN** el tope configurado es 2 entradas, el primer usuario lleva más de 24 horas inactivo, el segundo sigue vigente y llega un tercer usuario
- **THEN** se retira la entrada vencida del primer usuario y se conserva el historial vigente del segundo

#### Scenario: Usuarios distintos no compiten por un candado global
- **WHEN** varios usuarios distintos admiten mensajes de forma concurrente dentro de su cupo
- **THEN** sus verificaciones progresan sin bloqueo global y cada usuario mantiene el conteo exacto de sus ventanas

### Requirement: Tope de movimientos por turno
Si el modelo devuelve más de 25 llamadas a `crear_movimiento` en un mismo turno (incluidos los movimientos «Otros» generados por diferencia de recibo), el asistente SHALL responder `"intent": "NEEDS_CLARIFICATION"` indicando el límite, sin registrar ningún movimiento ni guardar la conversación pendiente.

#### Scenario: Más de 25 movimientos en un turno
- **WHEN** el modelo devuelve 26 llamadas a `crear_movimiento` en un mismo turno
- **THEN** el asistente responde 200 con `"intent": "NEEDS_CLARIFICATION"` y un mensaje en el idioma del usuario indicando el tope de 25 movimientos
- **AND** no se registra ningún pendiente ni se guarda la conversación pendiente

#### Scenario: Exactamente 25 movimientos en un turno
- **WHEN** el modelo devuelve 25 llamadas válidas a `crear_movimiento` sin generar «Otros» adicionales
- **THEN** el asistente responde 200 con `"intent": "CREATE_TRANSACTION"` y registra los 25 movimientos en el mismo grupo

### Requirement: Límites de rango y filas al consultar movimientos
`consultar_movimientos` SHALL limitar el rango de consulta a como máximo un año y el resultado a como máximo 500 movimientos más recientes. Si el rango supera un año, SHALL responder `"intent": "NEEDS_CLARIFICATION"` sin consultar movimientos. Si el rango tiene más de 500 movimientos, SHALL devolver los 500 más recientes y avisar en `message` que el resultado se truncó.

#### Scenario: Rango mayor a un año
- **WHEN** el modelo llama `consultar_movimientos` con `desde` `2025-01-01` y `hasta` `2026-01-02`
- **THEN** el asistente responde 200 con `"intent": "NEEDS_CLARIFICATION"` en el idioma del usuario indicando que el rango máximo es de un año
- **AND** no consulta los movimientos ni ejecuta el alta de series

#### Scenario: Rango de exactamente un año
- **WHEN** el modelo llama `consultar_movimientos` con `desde` `2025-01-01` y `hasta` `2026-01-01`
- **THEN** el asistente consulta los movimientos del rango normalmente y responde `"intent": "LIST_TRANSACTIONS"`

#### Scenario: Consulta con más de 500 movimientos
- **WHEN** el usuario tiene más de 500 movimientos confirmados en el rango consultado
- **THEN** el asistente responde 200 con `"intent": "LIST_TRANSACTIONS"` y exactamente 500 elementos en `report.transactions` (los más recientes)
- **AND** `message` incluye el aviso en el idioma del usuario de que el resultado se truncó a los 500 movimientos más recientes

#### Scenario: Consulta con 500 o menos movimientos
- **WHEN** el usuario tiene 500 o menos movimientos confirmados en el rango consultado
- **THEN** `report.transactions` devuelve todos los movimientos del rango y `message` no incluye aviso de truncamiento

### Requirement: Blindaje de la instrucción y tope de salida del modelo
Al invocar Gemini, el adaptador SHALL enviar `generationConfig.maxOutputTokens` en 8192, reemplazar saltos de línea por espacios en los nombres de cuentas, tarjetas, categorías y en el texto de aclaración pendiente, y sustituir los marcadores de plantilla en una sola pasada sin re-evaluar el contenido sustituido.

#### Scenario: La petición a Gemini fija maxOutputTokens en 8192
- **WHEN** el adaptador construye el cuerpo de `generateContent` para Gemini
- **THEN** el JSON enviado incluye `generationConfig.maxOutputTokens` igual a `8192`

#### Scenario: Nombres y aclaración con saltos de línea quedan en una sola línea
- **WHEN** el contexto contiene una cuenta, tarjeta o categoría con `\n` o `\r`, o una aclaración pendiente con saltos de línea
- **THEN** la `systemInstruction` enviada a Gemini reemplaza cada `\r` y `\n` por espacio en esos valores

#### Scenario: Un nombre con formato de marcador no se re-expande
- **WHEN** una cuenta se llama `{categorias}` o `{tarjetas}`, o un movimiento pendiente contiene `{aclaracion}`
- **THEN** la `systemInstruction` conserva el literal del nombre sin sustituirlo por otra sección de la plantilla
- **AND** nombres con `$` o `\` no fallan al sustituir los marcadores
