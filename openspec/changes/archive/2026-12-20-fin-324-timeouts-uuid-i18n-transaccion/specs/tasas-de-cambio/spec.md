# Spec Delta

## MODIFIED Requirements

### Requirement: Validación de la consulta
`from`, `to` y `date` SHALL ser obligatorios. `from` y `to` SHALL ser códigos de monedas activas del
catálogo, y `date` una fecha `AAAA-MM-DD`. Cada error SHALL salir como 400 `VALIDATION_ERROR` en el
campo del parámetro, con `description` resuelta en el idioma de la petición (`es` o `en`) sin
literales fijos.

#### Scenario: Falta un parámetro
- **WHEN** se pide `GET /api/exchange-rates?to=COP&date=2026-10-10`
- **THEN** la respuesta es 400 con un error `VALIDATION_ERROR` en el campo `from` y `description`
  traducida al idioma de la petición (`es` por defecto, `en` con `Accept-Language: en`)

#### Scenario: Falta to
- **WHEN** se pide `GET /api/exchange-rates?from=USD&date=2026-10-10`
- **THEN** la respuesta es 400 con un error `VALIDATION_ERROR` en el campo `to` y `description`
  traducida al idioma de la petición (`es` por defecto, `en` con `Accept-Language: en`)

#### Scenario: Falta date
- **WHEN** se pide `GET /api/exchange-rates?from=USD&to=COP`
- **THEN** la respuesta es 400 con un error `VALIDATION_ERROR` en el campo `date` y `description`
  traducida al idioma de la petición con la misma clave que los reportes por fecha

#### Scenario: Moneda inexistente o inactiva
- **WHEN** se pide `from=USD&to=XTS&date=2026-10-10` con `XTS` inactiva
- **THEN** la respuesta es 400 con un error `VALIDATION_ERROR` en el campo `to`

#### Scenario: Fecha mal formada
- **WHEN** se pide `from=USD&to=COP&date=10-10-2026`
- **THEN** la respuesta es 400 con un error `VALIDATION_ERROR` en el campo `date`
