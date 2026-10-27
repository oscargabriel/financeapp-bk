# Spec Delta

## MODIFIED Requirements

### Requirement: Vincular el chat con el contacto propio
Un chat privado sin vincular que comparte un contacto SHALL quedar vinculado al usuario cuando el
contacto es el propio del que escribe (su `user_id` es el `from.id` del mensaje), su teléfono, con
el `+` agregado si no lo trae, está en la lista de admitidos, es el `phone` de exactamente un
usuario activo y ese usuario tiene acceso total (plan efectivo `COURTESY` o `PAID`). El bot SHALL
responder «Hola, <nombre>. Este chat quedó vinculado a tu cuenta de FinanceApp.» y quitar el botón.

#### Scenario: Contacto propio con teléfono admitido
- **WHEN** el usuario activo Ana, en `COURTESY` y con `phone` `+573009990001` admitido, comparte su
  contacto propio desde el chat privado 777001 con `phone_number` `573009990001`
- **THEN** responde 200
- **AND** el chat 777001 queda vinculado a Ana y el bot le envía «Hola, Ana. Este chat quedó
  vinculado a tu cuenta de FinanceApp.» quitando el botón
- **AND** el perfil de Ana trae `telegramLinked` `true`

#### Scenario: El usuario ya tenía otro chat
- **WHEN** Ana, vinculada al chat 777001, comparte su contacto propio desde un chat privado nuevo
  777009
- **THEN** el chat 777009 queda vinculado a Ana y el 777001 deja de estarlo

#### Scenario: El chat estaba vinculado a un usuario que perdió el acceso
- **WHEN** el chat 777001 está guardado para un usuario cuyo `phone` ya no está admitido, y desde
  ese chat se comparte el contacto propio de otro usuario activo con acceso total y teléfono admitido
- **THEN** el chat queda vinculado al segundo usuario y el primero ya no lo tiene
