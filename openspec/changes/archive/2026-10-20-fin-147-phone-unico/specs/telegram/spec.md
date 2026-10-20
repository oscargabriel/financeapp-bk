# Spec Delta

## ADDED Requirements

### Requirement: Una vinculación rechazada no revela el motivo
Si el contacto es el propio pero su teléfono no tiene formato E.164 tras agregarle el `+`, no está en
la lista de admitidos o no es el `phone` de ningún usuario activo, el bot SHALL responder «No pude
vincular este chat con ese número.», el mismo texto en todos los casos, y no SHALL vincular nada.

#### Scenario: Teléfono no admitido
- **WHEN** llega el contacto propio con el teléfono de un usuario activo que no está en la lista
- **THEN** responde 200
- **AND** el bot envía el texto genérico y el chat no queda vinculado

#### Scenario: Teléfono admitido sin usuario
- **WHEN** llega el contacto propio con un teléfono admitido que no es el `phone` de ningún usuario
- **THEN** el bot envía el mismo texto genérico y el chat no queda vinculado

#### Scenario: Teléfono de un usuario inactivo
- **WHEN** llega el contacto propio con el teléfono admitido de un usuario desactivado
- **THEN** el bot envía el mismo texto genérico y el chat no queda vinculado

## REMOVED Requirements

### Requirement: Una vinculación fallida no revela el motivo
**Reason**: Incluía el teléfono que es el `phone` de dos usuarios activos, que ya no puede darse: el
celular es único entre los usuarios no borrados (FIN-147, spec `usuarios`).
**Migration**: Los demás casos siguen en «Una vinculación rechazada no revela el motivo», con el
mismo texto genérico.
