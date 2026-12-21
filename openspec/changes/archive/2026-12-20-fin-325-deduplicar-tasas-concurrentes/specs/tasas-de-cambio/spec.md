# Spec Delta

## ADDED Requirements

### Requirement: Deduplicación de consultas concurrentes al proveedor
Mientras haya un refresco de tasas en curso, las peticiones concurrentes que requieran actualizar las tasas de hoy SHALL compartir esa misma consulta en vuelo y MUST NOT disparar llamadas adicionales al proveedor. Al completarse o fallar el refresco, la consulta en vuelo SHALL liberarse para que una petición posterior pueda reintentar según las reglas de límite de consultas.

#### Scenario: Peticiones concurrentes comparten una sola llamada al proveedor
- **WHEN** varias peticiones simultáneas solicitan tasas de hoy sin fila guardada para ese día
- **THEN** el proveedor se consulta una sola vez, todas las peticiones esperan ese refresco y resuelven con las tasas guardadas

#### Scenario: Fallo del proveedor libera el vuelo y permite reintento posterior
- **WHEN** varias peticiones simultáneas comparten un refresco cuyo proveedor falla
- **THEN** todas resuelven con la tasa anterior guardada, la consulta en vuelo queda liberada y una petición posterior vuelve a consultar al proveedor una vez cumplido `tasas.reintento-tras-fallo`

#### Scenario: Error al guardar libera el vuelo y permite reintento inmediato
- **WHEN** el refresco en vuelo falla al persistir las tasas en base de datos
- **THEN** la consulta en vuelo queda liberada sin activar el intervalo de reintento y una petición posterior vuelve a consultar al proveedor
