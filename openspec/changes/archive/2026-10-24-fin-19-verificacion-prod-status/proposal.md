# Proposal

Origen: FIN-19, del epic FIN-13 (Despliegue y operación). Migrada de Notion (FA-50) y refinada por el
usuario el 18-10-2026 en el epic.

## Why

Cada promoción a producción escribió su propia verificación en la tarea (FIN-142 pidió además dos
GET de `demo@`), y el ambiente `prod` de Bruno trae lo necesario para hacer login con una cuenta de
Neon. Cuando se quite la demo, esas verificaciones darían falsos rojos, y cada request de más gasta
peticiones del plan gratuito de Cloud Run. Falta un paso único y estándar tras cada despliegue.

## What Changes

- `bruno/environments/prod.yml` deja solo `host`, `baseUrl`, `basicUser` y `basicPass`: salen
  `userId`, `testUserEmail` y `testUserPassword`.
- Un comando documentado corre **solo** `system/status.yml` contra el servicio desplegado: la URL
  la toma de `gcloud`, la Basic la pide con `Get-Credential` para que no quede en el historial.
- `docs/despliegue.md`: «Desplegar» gana el paso de verificación tras cada despliegue con ese
  comando, y el paso 3 de «Rotar un secreto» remite al mismo.
- La sección «Ambientes» de `bruno/opencollection.yml` dice que contra `prod` solo se corre ese
  request, sin login ni datos de `demo@`, y por qué; los secretos de `prod` que nombra se reducen a
  los cuatro que quedan.

Ningún request cambia, y `local` queda igual.

Decisión del epic que aplica: «La verificación de producción tras un despliegue del back es solo
`GET /api/status` con la Basic, desde `bruno/system/status.yml` con `--env prod`. No hay login ni
requests de `demo@`, para que no falle cuando se quite la demo y no gaste peticiones del plan
gratuito de Cloud Run» (18-10-2026).

## Capabilities

### New Capabilities

Ninguna.

### Modified Capabilities

Ninguna: el change es de documentación y de configuración de la colección, sin comportamiento del
sistema. Lleva `skip_specs: true`.

## Fuera de alcance

- Verificación automatizada de las promociones del front (fuera de alcance del epic, 18-10-2026).
- Cambiar los requests de `bruno/system/` o cualquier otro request de la colección.
- Automatizar la verificación dentro de `deployment/cloudbuild.yaml`: la decisión del epic es un
  paso manual desde Bruno.
- Los valores ya guardados en el almacén cifrado de la app de Bruno (Environments > prod) para las
  tres variables que salen: el usuario los borra a mano si quiere; quedan sin uso.

## Impact

- `bruno/environments/prod.yml`, `bruno/opencollection.yml` (docs de la colección).
- `docs/despliegue.md`, secciones «Desplegar» y «Rotar un secreto».
- Sin código Java, sin cambios en la API ni en la base. `bruno-personal/` no se toca: no cambia
  ningún request.
