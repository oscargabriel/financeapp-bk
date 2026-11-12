# Spec Delta

## ADDED Requirements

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
