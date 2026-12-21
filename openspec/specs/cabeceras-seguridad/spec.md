# cabeceras-seguridad Specification

## Purpose

Cabeceras HTTP defensivas comunes a las tres cadenas de seguridad del API para endurecer las
respuestas frente a inyección de contenido, fuga de origen y degradación de transporte.

## Requirements

### Requirement: Cabeceras Content-Security-Policy y Referrer-Policy en toda respuesta
Las tres cadenas de seguridad del API (Basic, Telegram y JWT) SHALL incluir en toda respuesta HTTP
las cabeceras `Content-Security-Policy: default-src 'none'; frame-ancestors 'none'` y
`Referrer-Policy: no-referrer`.

#### Scenario: Respuesta de la cadena JWT
- **WHEN** un cliente envía una petición a una ruta protegida por JWT con token válido o sin credenciales
- **THEN** la respuesta incluye `Content-Security-Policy: default-src 'none'; frame-ancestors 'none'` y `Referrer-Policy: no-referrer`

#### Scenario: Respuesta de la cadena Basic
- **WHEN** un cliente envía `GET /api/status` con Basic válido o sin credenciales
- **THEN** la respuesta incluye `Content-Security-Policy: default-src 'none'; frame-ancestors 'none'` y `Referrer-Policy: no-referrer`

#### Scenario: Respuesta de la cadena del webhook de Telegram
- **WHEN** un cliente envía `POST /api/telegram/webhook` sin secreto válido
- **THEN** la respuesta 401 incluye `Content-Security-Policy: default-src 'none'; frame-ancestors 'none'` y `Referrer-Policy: no-referrer`

### Requirement: Cabecera HSTS en peticiones HTTPS
Las tres cadenas de seguridad del API SHALL configurar `Strict-Transport-Security` con
`max-age=31536000 ; includeSubDomains` para peticiones recibidas por HTTPS, y MUST NOT emitir la
cabecera en peticiones recibidas por HTTP plano.

#### Scenario: Petición recibida por HTTPS
- **WHEN** se procesa una petición con esquema `https` en cualquiera de las cadenas de seguridad
- **THEN** la respuesta incluye `Strict-Transport-Security: max-age=31536000 ; includeSubDomains`

#### Scenario: Petición recibida por HTTP plano
- **WHEN** se procesa una petición con esquema `http`
- **THEN** la respuesta no incluye la cabecera `Strict-Transport-Security`
