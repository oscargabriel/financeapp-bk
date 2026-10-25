## ADDED Requirements

### Requirement: Un usuario gratis puede desvincular Telegram
`DELETE /api/users/me/telegram` MUST NOT exigir acceso total: un usuario con el plan efectivo `FREE`
SHALL poder desvincular su chat, con o sin `removePhone`, igual que uno con acceso total, para liberar
el número aunque el bot ya no le responda.

#### Scenario: Desvincular siendo gratis
- **WHEN** Bea, gratis, con `telegramLinked` `true` y `phone` `+573009990007`, pide
  `DELETE /api/users/me/telegram`
- **THEN** la respuesta es 200 con `telegramLinked` `false`, `phone` `+573009990007` y `plan` `FREE`

#### Scenario: Desvincular y borrar el celular siendo gratis
- **WHEN** Bea, gratis, pide `DELETE /api/users/me/telegram?removePhone=true`
- **THEN** la respuesta es 200 con `telegramLinked` `false` y `phone` `null`
