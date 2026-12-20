# Spec Delta

## ADDED Requirements

### Requirement: La conexión a la base valida certificado y hostname por defecto
Sin la variable `DB_SSL_MODE`, la configuración de Cloud Run SHALL construir la URL R2DBC con
`sslMode=verify-full`. Si `DB_SSL_MODE` tiene valor, la URL SHALL usar ese modo.

#### Scenario: Sin variable DB_SSL_MODE
- **WHEN** se resuelve la configuración de Cloud Run sin definir `DB_SSL_MODE`
- **THEN** `spring.r2dbc.url` termina en `?sslMode=verify-full`

#### Scenario: Sobrescritura con DB_SSL_MODE
- **WHEN** se resuelve la configuración de Cloud Run con `DB_SSL_MODE=require`
- **THEN** `spring.r2dbc.url` termina en `?sslMode=require`
