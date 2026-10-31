## Context

El port resuelve una clave de `messages*.properties` en el idioma pedido (ver proposal.md, Why).
Lo consumen el borde web, el asistente y el bot. Los puertos del proyecto se nombran por lo que
dan o hacen (`SesionDelTokenPort`, `ResolvePlanPort`), y el campo que lo recibe ya se llama
`textos` en todas las clases.

## Goals / Non-Goals

**Goals:** un nombre que diga qué devuelve el port sin atarlo a un consumidor.

**Non-Goals:** cambiar la firma, partir el port por consumidor o mover el adaptador de `compartido/`.

## Decisions

**`TextoTraducidoPort` y `TextoTraducidoMessageSourceAdapter`.** Dicen lo que devuelve: el texto de
una clave ya traducido al idioma pedido. El adaptador conserva el sufijo `MessageSourceAdapter`,
que nombra la tecnología como los `*R2dbcAdapter`. La guardia pasa a `TextosTraducidosTest`, por el
mismo motivo.

Descartados:
- `TextoPort`: demasiado genérico; no dice que hay idioma de por medio, que es lo único que hace.
- `TextoPorIdiomaPort`: correcto, pero «por idioma» describe el parámetro, no el resultado.
- `MensajePort`: choca con `message` del asistente y con los mensajes de Telegram, que son otra cosa.
- Partir el port en uno por consumidor (errores, asistente, bot): tres interfaces con la misma
  firma y el mismo adaptador, sin una regla distinta entre ellas.

## Risks / Trade-offs

- [Spring registra los beans por nombre simple] → el nombre nuevo no existe en ningún otro módulo;
  el contexto de los `*IT` lo confirma al levantar.
- [Una referencia que el compilador no ve: un Javadoc, un comentario, `docs/`] → la
  tarea de cierre busca el nombre viejo fuera de `openspec/changes/archive/` y exige cero
  coincidencias.
