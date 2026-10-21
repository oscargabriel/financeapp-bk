# Spec Delta

## ADDED Requirements

### Requirement: El celular es de un solo usuario en el alta
`POST /api/auth/register` con un `phone` que ya es el de otro usuario no borrado SHALL responder 409
con un error `DUPLICATE_RESOURCE` en el campo `phone`, y el usuario no SHALL crearse. El `phone` se
compara ya recortado. El de un usuario borrado lógicamente SHALL quedar libre.

#### Scenario: Celular de otro usuario
- **WHEN** el alta trae un correo admitido y libre con `"phone": " +573001234567 "`, que es el `phone` de un usuario activo
- **THEN** la respuesta es 409 con un error `DUPLICATE_RESOURCE` en el campo `phone`
- **AND** el login con ese correo responde 401, porque el usuario no se creó

#### Scenario: Celular de un usuario desactivado
- **WHEN** el alta trae el `phone` de un usuario desactivado y no borrado
- **THEN** la respuesta es 409 con un error `DUPLICATE_RESOURCE` en el campo `phone`

#### Scenario: Celular de un usuario borrado
- **WHEN** el alta trae, con un correo admitido y libre, el `phone` de un usuario borrado lógicamente
- **THEN** la respuesta es 201 con ese `phone`

#### Scenario: Dos altas simultáneas con el mismo celular
- **WHEN** llegan a la vez dos altas con correos distintos, admitidos y libres, y el mismo `phone` libre
- **THEN** una responde 201 y la otra 409 con un error `DUPLICATE_RESOURCE` en el campo `phone`, nunca 500

### Requirement: El celular es de un solo usuario en el perfil
`PATCH /api/users/me` con un `phone` que ya es el de otro usuario no borrado SHALL responder 409 con
un error `DUPLICATE_RESOURCE` en el campo `phone`, y no SHALL aplicar nada del parche. Mandar el
`phone` propio, sin cambios, MUST NOT dar 409. El de un usuario borrado lógicamente SHALL quedar libre.

#### Scenario: Celular de otro usuario
- **WHEN** el parche trae `{"firstName": "Otro", "phone": "+573001234567"}` y ese es el `phone` de otro usuario activo
- **THEN** la respuesta es 409 con un error `DUPLICATE_RESOURCE` en el campo `phone`
- **AND** `GET /api/users/me` trae el `firstName` y el `phone` de antes

#### Scenario: El propio celular
- **WHEN** el parche trae el `phone` que el usuario ya tiene
- **THEN** la respuesta es 200 con ese `phone`

#### Scenario: Celular de un usuario borrado
- **WHEN** el parche trae el `phone` de un usuario borrado lógicamente
- **THEN** la respuesta es 200 con ese `phone`

#### Scenario: Dos parches simultáneos con el mismo celular
- **WHEN** dos usuarios mandan a la vez un parche con el mismo `phone` libre
- **THEN** uno responde 200 y el otro 409 con un error `DUPLICATE_RESOURCE` en el campo `phone`, nunca 500

## MODIFIED Requirements

### Requirement: Orden de las validaciones del alta
Con la restricción encendida, `POST /api/auth/register` SHALL resolver los errores en este orden:
primero los 400 `VALIDATION_ERROR` (formato del cuerpo y moneda inexistente), después el 403
`REGISTRATION_NOT_ALLOWED`, después el 409 `DUPLICATE_RESOURCE` de correo repetido y al final el 409
`DUPLICATE_RESOURCE` de celular repetido. A un correo no admitido MUST NOT revelársele si ya existe
una cuenta con él ni si el celular es de otro usuario.

#### Scenario: Cuerpo inválido con un correo no admitido
- **WHEN** el alta trae un correo no admitido y `"password": "corta"`
- **THEN** la respuesta es 400 con un error `VALIDATION_ERROR` en el campo `password`, y ningún `REGISTRATION_NOT_ALLOWED`

#### Scenario: Moneda inexistente con un correo no admitido
- **WHEN** el alta trae un correo no admitido y `"baseCurrencyCode": "XYZ"`
- **THEN** la respuesta es 400 con un error `VALIDATION_ERROR` en el campo `baseCurrencyCode`

#### Scenario: Correo no admitido que ya tiene cuenta
- **WHEN** un usuario se registró con un correo y después ese correo sale de la lista, y otra alta trae el mismo correo
- **THEN** la respuesta es 403 `REGISTRATION_NOT_ALLOWED` en `email`, no 409

#### Scenario: Correo admitido que ya tiene cuenta
- **WHEN** el alta trae un correo admitido que ya tiene cuenta, sin distinguir mayúsculas
- **THEN** la respuesta es 409 con un error `DUPLICATE_RESOURCE` en el campo `email`

#### Scenario: Correo no admitido con el celular de otro usuario
- **WHEN** el alta trae un correo no admitido y el `phone` de otro usuario
- **THEN** la respuesta es 403 `REGISTRATION_NOT_ALLOWED` en `email`, no 409

#### Scenario: Correo y celular repetidos
- **WHEN** el alta trae un correo admitido que ya tiene cuenta y el `phone` de otro usuario
- **THEN** la respuesta es 409 con un solo error `DUPLICATE_RESOURCE`, en el campo `email`

### Requirement: Orden de las validaciones del parche del perfil
`PATCH /api/users/me` SHALL resolver los errores en este orden, y responder solo los del primer paso
que falle: formato de todos los campos, parche vacío, moneda base activa, contraseña actual y unicidad
del correo, tasa de la moneda nueva y unicidad del celular. La tasa MUST NOT buscarse si un paso
anterior falla.

#### Scenario: Moneda inactiva y contraseña equivocada
- **WHEN** el parche trae un `email` nuevo, un `currentPassword` equivocado y `"baseCurrencyCode": "XTS"`
- **THEN** la respuesta es 400 con un error `VALIDATION_ERROR` en el campo `baseCurrencyCode`, y ningún `INVALID_CREDENTIALS`

#### Scenario: Contraseña equivocada con una moneda válida
- **WHEN** el parche trae un `email` nuevo, un `currentPassword` equivocado y `"baseCurrencyCode": "MXN"`
- **THEN** la respuesta es 400 con un error `INVALID_CREDENTIALS` en el campo `currentPassword`, y no se busca la tasa de `MXN`

#### Scenario: Formato inválido con una moneda inactiva
- **WHEN** el parche trae `"firstName": "   "` y `"baseCurrencyCode": "XTS"`
- **THEN** la respuesta es 400 con un error `VALIDATION_ERROR` solo en el campo `firstName`

#### Scenario: Moneda inactiva con el celular de otro usuario
- **WHEN** el parche trae `"baseCurrencyCode": "XTS"` y el `phone` de otro usuario
- **THEN** la respuesta es 400 con un error `VALIDATION_ERROR` en el campo `baseCurrencyCode`, y ningún `DUPLICATE_RESOURCE`
