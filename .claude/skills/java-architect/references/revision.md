# Revisión de código

## Paso 6 — Revisión de código

**DRY** sobre bloques repetidos de 3+ líneas, pero no cuando las similitudes son superficiales y
los conceptos distintos. **KISS**: cuestionar interfaces con una sola implementación y sin plan
concreto de una segunda. **YAGNI**: borrar parámetros no usados, configuración sin consumidor y
generics excesivamente amplios; el control de versiones los devuelve si el caso aparece.

Estructurar el feedback en tres niveles: **bloqueante** (viola arquitectura o introduce un bug),
**mejora** (code smell que reduce mantenibilidad), **sugerencia** (estilo o idiom preferible).

Violaciones de arquitectura a detectar:
- Use case con `switchIfEmpty(Mono.error(...))` repetido para validar existencia → mover al adapter.
- `default` method con lógica de negocio en un port interface → pertenece a la implementación.
- Dominio que importa `org.springframework` o `jakarta.*`.
- Controller que accede al repositorio sin pasar por el use case.
- Entidad R2DBC y entidad de dominio en la misma clase.
- `record` de sub-estructura JSON en archivo suelto que solo usa un contenedor → anidarlo.
- Record/clase de datos construido con constructor posicional en vez de builder (incluidos tests).
- Controller con `Map`/constante de reglas de negocio o validación de formato.

Violaciones de seguridad en la misma revisión (OWASP):
- SQL construido por concatenación de input en un adapter R2DBC → `.bind()`/`Criteria`.
- Request DTO mapeado directo a entidad de dominio/persistencia → mapper explícito con solo los
  campos controlables por el cliente.
- `WebClient` cuya URI completa viene de input o de datos externos sin allowlist.
- VO/record de entrada sin validación en el constructor compacto.
- Chequeos de autorización con `if` dentro de controllers → `SecurityWebFilterChain` (skill
  `java-security`).
