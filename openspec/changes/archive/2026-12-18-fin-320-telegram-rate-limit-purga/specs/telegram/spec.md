# Spec Delta

## ADDED Requirements

### Requirement: Límite de tasa en memoria para chats no vinculados
Un chat de Telegram no vinculado SHALL quedar limitado a 5 mensajes por minuto por `chatId` en un
mapa en memoria acotado a 1000 entradas. Al superar el límite, el webhook SHALL responder 200 sin
consultar la base de datos ni contestar por la Bot API. Un chat vinculado no SHALL verse afectado
por este límite.

#### Scenario: Sexto mensaje de un chat no vinculado dentro del mismo minuto
- **WHEN** un chat privado no vinculado envía 5 mensajes en menos de un minuto y llega un sexto
  update de ese mismo `chatId` dentro de la misma ventana
- **THEN** el webhook responde 200
- **AND** no consulta la base de datos ni envía respuesta por la Bot API

#### Scenario: Ventana de un minuto vencida
- **WHEN** un chat no vinculado alcanzó el límite de 5 mensajes y transcurre más de un minuto desde
  el primer mensaje de la ventana
- **THEN** un nuevo mensaje de ese chat vuelve a atenderse con normalidad

#### Scenario: Chat vinculado sin límite de no vinculados
- **WHEN** un chat vinculado a un usuario activo envía más de 5 mensajes en menos de un minuto
- **THEN** este límite no lo bloquea y sus mensajes continúan el flujo de chat vinculado

#### Scenario: Mapa acotado a 1000 chats no vinculados
- **WHEN** más de 1000 chats no vinculados distintos envían mensajes
- **THEN** el mapa en memoria conserva como máximo 1000 entradas desalojando primero las vencidas y,
  si siguen llenas, la entrada más antigua

### Requirement: Archivos sin file_id válido se ignoran sin fallar
Un update de Telegram cuya foto, nota de voz o audio llegue con `file_id` nulo o en blanco (o un
elemento nulo en `photo`) SHALL ignorar ese archivo en lugar de lanzar un error o intentar
descargarlo. Si `photo` contiene varios tamaños, SHALL tomar el último con `file_id` no vacío.

#### Scenario: Foto con file_id nulo
- **WHEN** llega un update con `photo` cuyos elementos tienen `file_id` nulo o en blanco y sin texto
- **THEN** el mensaje se procesa sin archivo y sin lanzar `NullPointerException`
- **AND** el webhook responde 200

#### Scenario: Foto con último tamaño sin file_id y tamaño anterior válido
- **WHEN** llega un update con `photo` donde el primer tamaño tiene `file_id` válido y el último
  tiene `file_id` nulo o en blanco
- **THEN** se selecciona la foto con `file_id` válido

#### Scenario: Nota de voz o audio con file_id nulo o en blanco
- **WHEN** llega un update con `voice` o `audio` cuyo `file_id` es nulo o en blanco
- **THEN** el mensaje se procesa sin archivo y sin lanzar `NullPointerException`
