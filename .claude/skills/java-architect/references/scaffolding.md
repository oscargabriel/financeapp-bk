# Scaffolding de un proyecto o módulo nuevo

## Paso 2 — Scaffolding

Layout exacto en `references/hexagonal-structure.md`. Las tres zonas:

```
src/main/java/com/empresa/nombreapp/
├── domain/          ← núcleo puro; sin dependencias de frameworks
│   ├── model/
│   ├── port/
│   │   ├── in/
│   │   └── out/
│   ├── service/
│   └── event/
├── application/     ← orquesta el dominio; depende solo de domain/
│   ├── usecase/
│   └── dto/
└── infrastructure/  ← implementaciones concretas; el único lugar con Spring
    ├── adapter/
    │   ├── in/          ← driving: web, messaging consumers
    │   │   └── web/
    │   │       └── dto/ ← request/response DTOs (no sueltos junto a los controllers)
    │   └── out/         ← driven: persistence, clients, publishers
    │       ├── persistence/
    │       └── messaging/
    └── config/          ← wiring Spring (cablea, no adapta → fuera de adapter/)
```

Los adaptadores se agrupan por dirección: `adapter/in/` cumple los puertos de `domain/port/in`,
`adapter/out/` los de `domain/port/out`. `config/` queda fuera de `adapter/` porque cablea, no
adapta.

Orden de creación:

1. Interfaces de puertos en `domain/port/out/` — son el contrato que la infraestructura cumplirá.
2. Entidades y value objects en `domain/model/` (ver `references/domain-modeling.md`).
3. Casos de uso en `application/usecase/`, con un único método público `ejecutar(Command)` o
   `consultar(Query)`.
4. Adaptadores en `infrastructure/adapter/in|out/`, sin lógica de negocio.
5. Wiring en `infrastructure/config/` con `@Configuration` + `@Bean`.
