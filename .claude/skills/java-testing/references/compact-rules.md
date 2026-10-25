# Compact Rules

## Compact Rules

Bloque inyectable para sub-agentes que generen tests en este stack:

- El test se escribe antes que el código de producción y se ve fallar por la razón correcta.
- Aserciones sobre `Mono`/`Flux` con `StepVerifier`, siempre con llamada terminal. Sin `.block()`,
  sin `Thread.sleep()`; tiempo virtual para delays, timeouts y retries.
- Tests de `domain/`: sin imports de `org.springframework`. Tests de `application/`: mockear los
  puertos (interfaces), con `@ExtendWith(MockitoExtension.class)`. Tests de `adapter/in/web`:
  `@WebFluxTest(XController.class)` + `WebTestClient` + `@MockitoBean`. Tests de persistencia:
  slice de datos + Testcontainers con `@Container static`, salvo que el `AGENTS.md` del proyecto
  verifique la persistencia fuera de la suite; entonces no se escriben.
- Nada de `@SpringBootTest` para unit tests de dominio o de caso de uso.
- Naming: `XxxTest` unitario, `XxxIT` integración; métodos que describen comportamiento.
- Datos de prueba vía Object Mother + Builder (o el `@Builder` de Lombok si el tipo ya lo tiene),
  nunca `new` inline.
