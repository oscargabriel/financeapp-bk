# cors Specification

## Purpose
La política CORS del API, común a las tres cadenas de seguridad: qué orígenes acepta y que no
permite credenciales.

## Requirements

### Requirement: La política CORS no permite credenciales
La política CORS del API SHALL aceptar los orígenes no vacíos que declare `cors.allowed-origins`,
ya sea `*` o una lista separada por comas descartando entradas vacías o en blanco, y en ningún caso
SHALL permitir credenciales: ninguna respuesta SHALL incluir `Access-Control-Allow-Credentials`.
Con `*`, el origen permitido SHALL ser el comodín literal.

#### Scenario: Preflight con el origen en `*`
- **WHEN** con `cors.allowed-origins` en `*`, un navegador envía `OPTIONS /api/transactions/{id}` con `Origin: http://localhost:5173` y `Access-Control-Request-Method: PATCH`
- **THEN** la respuesta es 200 con `Access-Control-Allow-Origin: *` y sin la cabecera `Access-Control-Allow-Credentials`

#### Scenario: Configuración con `*`
- **WHEN** `cors.allowed-origins` vale `*`
- **THEN** la política de cualquier ruta permite el origen `*` y no permite credenciales

#### Scenario: Configuración con una lista explícita de orígenes
- **WHEN** `cors.allowed-origins` vale `https://uno.example.com, https://dos.example.com`
- **THEN** la política de cualquier ruta permite exactamente `https://uno.example.com` y `https://dos.example.com`, sin los espacios, y no permite credenciales

#### Scenario: Configuración con entradas vacías o en blanco
- **WHEN** `cors.allowed-origins` vale ` , https://uno.example.com, , https://dos.example.com, `
- **THEN** la política de cualquier ruta permite exactamente `https://uno.example.com` y `https://dos.example.com`, descartando las entradas en blanco, y no permite credenciales

#### Scenario: Configuración hecha solo de comas o espacios
- **WHEN** `cors.allowed-origins` vale ` , , `
- **THEN** la política de cualquier ruta queda sin orígenes permitidos y no permite credenciales

### Requirement: La política CORS expone Retry-After
La política CORS del API SHALL exponer la cabecera `Retry-After` a los orígenes permitidos, para que un
cliente de navegador pueda leerla en un 429. MUST NOT exponer ninguna otra cabecera que no sea de las
que el navegador ya entrega por defecto.

#### Scenario: Petición desde un origen permitido
- **WHEN** un navegador envía una petición con `Origin` de un origen permitido
- **THEN** la respuesta incluye `Access-Control-Expose-Headers: Retry-After`

#### Scenario: Configuración
- **WHEN** se lee la política CORS de cualquier ruta
- **THEN** las cabeceras expuestas son exactamente `Retry-After`, y sigue sin permitir credenciales
