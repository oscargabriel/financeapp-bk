# Spec Delta

## ADDED Requirements

### Requirement: Respuesta de respaldo si falla la serialización del 401

Cuando falla la serialización del cuerpo JSON de un rechazo 401 en las cadenas de seguridad, el backend SHALL registrar el error y completar la respuesta con status 401, la cabecera `WWW-Authenticate` configurada y un cuerpo JSON estático con `code` `UNAUTHENTICATED` y `field` `authorization`.

#### Scenario: Error de serialización al emitir un 401

- **WHEN** una petición sin autenticación válida dispara el entry point 401 y el serializador JSON lanza una excepción
- **THEN** el backend registra el fallo, responde con status 401, cabecera `WWW-Authenticate` del esquema correspondiente y un cuerpo JSON válido con `code` `UNAUTHENTICATED` y `field` `authorization`
