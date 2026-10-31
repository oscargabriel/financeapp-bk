# Proposal

Origen: FIN-194, del epic FIN-74 (Calidad y mantenimiento). Surgió en FIN-90, que movió el detalle
del 401 de `AGENTS.md` a `docs/arquitectura.md` sin cambiar su texto.

## Why

`docs/arquitectura.md` (*El 401*) dice que `WWW-Authenticate` sale como `Basic` o `Bearer` según la
cadena, pero `SecurityConfig` crea tres instancias de `UnauthenticatedEntryPoint`: `Basic`
(`SecurityConfig.java:134`), `Bearer` (`:139`) y `Telegram` (`:145`). `docs/api/generalidades.md`
(*El 401*) ya nombra las tres. El documento de arquitectura es el único que se quedó atrás.

## What Changes

- `docs/arquitectura.md`, sección *El 401*: el esquema pelado es `Basic`, `Bearer` o `Telegram`
  según la cadena, sin `realm`.

Ninguna decisión del epic FIN-74 acota este cambio: es una corrección de documentación. Lo que el
epic deja fuera de alcance no se toca.

## Capabilities

### New Capabilities

Ninguna.

### Modified Capabilities

Ninguna: el comportamiento no cambia, solo el documento que lo describe (`skip_specs: true`).

## Fuera de alcance

- Cambiar `SecurityConfig`, `UnauthenticatedEntryPoint` o el formato del 401.
- `docs/api/generalidades.md` y `AGENTS.md`: ya son correctos («el esquema pelado», sin enumerar).

## Impact

Solo `docs/arquitectura.md`. Sin código, contrato ni datos.
