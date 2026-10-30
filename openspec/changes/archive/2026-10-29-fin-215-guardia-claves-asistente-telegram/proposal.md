# Proposal

Origen: FIN-215, del epic FIN-187 (Idioma: español e inglés).

## Why

`TextosDeErrorTest` es la guardia de los textos traducidos, pero su `CLAVE_EN_EL_CODIGO` (`:34`)
solo encuentra claves `error.*`, aunque su javadoc y la task 2.1 de FIN-201 dicen que cubre toda
clave usada en el código. Una clave `asistente.*` o `telegram.*` mal escrita en una rama sin test
sale cruda al usuario: `TextoDeErrorMessageSourceAdapter` devuelve la clave cuando no la encuentra.
Tampoco hay nada que avise de una clave del asistente o del bot que quedó en los `.properties` sin
que el código la use.

Además, el texto inglés de doce claves no aparece en ningún test, aunque el design de FIN-200 diga
lo contrario: `asistente.ambas-fechas`, `asistente.dia.invalido`, `asistente.tipo.falta`,
`asistente.tipo.desconocido`, `asistente.monto`, `asistente.descripcion`,
`asistente.aclaracion.varias`, `asistente.sujeto.cuenta-destino`, `asistente.sujeto.categoria`,
`asistente.titulo.categorias`, `asistente.titulo.categorias-gasto` y
`asistente.titulo.categorias-ingreso`. Son ramas de aclaración: un apóstrofo sin escapar o un `{n}`
mal puesto en `MessageFormat` no lo detecta nadie.

Aplica las decisiones del epic del 28-10-2026: el asistente responde en el idioma guardado del
usuario, y los textos fijos del bot siguen el idioma del usuario vinculado. Este change no cambia
ninguna de las dos; prueba que se cumplen en las ramas que no tenían test.

## What Changes

- La guardia de `TextosDeErrorTest` busca en `src/main/java` las claves `error.*`, `asistente.*` y
  `telegram.*`, y falla si alguna no existe en `messages.properties` o en `messages_en.properties`.
  Los nombres de propiedades de configuración que comparten prefijo (`asistente.proveedor`,
  `asistente.conversacion`, `telegram.proveedor`) no son claves de texto y quedan fuera.
- Un test nuevo de la misma clase falla si una clave de los `.properties` que no empieza por
  `error.` no aparece en el código, salvo las de una lista blanca explícita, que hoy está vacía.
- `AssistantUseCaseTest.EnIngles` gana un test por cada una de las doce claves, que compara el
  `message` inglés completo, ya resuelto con sus argumentos.
- El javadoc de la guardia dice lo que cubre.

No cambia código de `src/main`, ni el contrato, ni `bruno/`: `skip_specs: true`.

## Capabilities

### New Capabilities

Ninguna.

### Modified Capabilities

Ninguna: el comportamiento del asistente y del bot no cambia.

## Impact

- `src/test/java/com/oscargabriel/financeapp/compartido/infrastructure/adapter/out/TextosDeErrorTest.java`
- `src/test/java/com/oscargabriel/financeapp/ia/application/usecase/AssistantUseCaseTest.java`

## Fuera de alcance

- Renombrar `TextoDeErrorPort` y lo que lleva su nombre: es FIN-218, que esta tarea bloquea. Por la
  misma razón `TextosDeErrorTest` conserva su nombre.
- La guardia inversa para las claves `error.*`: el criterio la pide solo para las que no son de
  error.
- Corregir el design archivado de FIN-200: un change archivado es historia y no se edita.
- `docs/arquitectura.md` con los dos mecanismos de traducción: es FIN-216.
