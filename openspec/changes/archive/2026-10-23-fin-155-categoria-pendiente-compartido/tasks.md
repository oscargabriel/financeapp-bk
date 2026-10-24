# Tasks

Rutas abreviadas: `usecase/` es `src/main/java/com/oscargabriel/financeapp/core/application/usecase/`,
y sus tests están en el mismo paquete bajo `src/test/java`.

## 1. El pendiente de quien debe trae la categoría equivalente

Skills: `bruno-cli`.

- [x] 1.1 Bruno, antes del código y fallando. En `bruno/shares/categorias-a.yml` agregar
  `idTecnologiaA` («Tecnología», de la semilla); en `categorias-b.yml`, `idTecnologiaB` y
  `idRestaurantesB`. `pendiente-de-b.yml` y `pendiente-de-c.yml`: `categoryId` pasa de `null` a
  `idMercadoB` / `idMercadoC` (renombrar el `test` «sin cuenta ni categoria»). Nuevos al final de la
  carpeta, cuando B sigue afiliado a A y C ya no: seq 90 `categoria-sin-tilde-b.yml` (B crea
  «Tecnologia» de gasto, con `icon` y `color` como los altas de `bruno/categories/`); seq 91
  `categoria-propia-a.yml` (A crea «Club de lectura» de gasto, guarda `idClubA`); seq 92
  `compartir-con-categorias.yml` (A, en un lote, un gasto de 2000 en «Tecnología» y otro de 2000 en
  «Club de lectura», cada uno con una parte de 1000 para B por `idAfAB`, con descripciones propias
  en variables); seq 93 `pendientes-con-categoria-b.yml` (B: el de Tecnología trae `idTecnologiaB` y
  no el de «Tecnologia»; el del club trae `categoryId` y `accountId` en `null`; guarda
  `idParteTecnoB` e `idParteClubB`). Verificación: `verificar-bruno.ps1 -RecargarDatos -Objetivo shares`
  falla en 24, 25 y 93.
- [x] 1.2 `usecase/CategoriaEquivalente.java` nuevo, `final class` de paquete: constructor con
  `Map<UUID, Category>` de quien paga y `Map<UUID, List<Category>>` por persona; método
  `UUID para(UUID persona, UUID categoriaDeQuienPago)` con la regla de design.md, decisión 1
  (NFD, sin `\p{M}`, `toLowerCase(Locale.ROOT)`; desempate por igualdad de `toLowerCase(Locale.ROOT)`;
  `null` sin candidata o con varias sin desempate). Test `CategoriaEquivalenteTest`, uno por
  escenario de «Categoría del pendiente de quien debe» que decide esta clase: mayúsculas y sin
  tildes con una candidata, dos con una igual en tildes, dos sin ninguna igual, sin candidata,
  persona sin categorías.
- [x] 1.3 `usecase/PartesDelAlta.java`: `de(...)` recibe la `CategoriaEquivalente` y pone en el
  pendiente de cada parte con deuda `categorias.para(destinatario.persona(), movimiento.categoryId())`
  en el lugar del `categoryId` (hoy el tercer `null` del constructor de `Transaction`). El ingreso de
  una transferencia compartida (`borrador.sinDeuda()`) sigue con `null`. Actualizar su javadoc.
- [x] 1.4 `usecase/CreateTransactionsUseCase.java`, `create`: después de `aBorradores`, leer las
  categorías de cada persona distinta de las partes con deuda con
  `categorias.findActiveByUser(persona, EnumSet.of(CategoryScope.EXPENSE, CategoryScope.BOTH))`
  (método privado nuevo, p. ej. `categoriasDeLasPersonas(List<Borrador>)`, `Mono.just(Map.of())` si
  no hay ninguna) y construir `CategoriaEquivalente` con el mapa de quien paga (`referencias.getT2()`).
  Actualizar el javadoc de `create`. Tests en `CreateTransactionsUseCaseTest`, junto a
  `unGastoConPartesCreaUnaParteYUnPendienteSinCuentaParaCadaPersona` (que ahora también stubbea
  las categorías de las personas): el pendiente de cada persona trae su categoría equivalente y el
  de otra sin equivalente trae `null`; se consulta una vez por persona distinta aunque el lote la
  repita, con `EXPENSE` y `BOTH`; un lote sin partes no consulta categorías de nadie más; el ingreso
  de una transferencia compartida trae `null` y no consulta (junto a
  `unaTransferenciaCompartidaQuedaComoGastoYCadaPersonaRecibeUnIngresoSinParte`).
- [x] 1.5 Bruno de 1.1 en verde para 24, 25 y 93.

## 2. Aprobar un compartido con la categoría que trae

Skills: `bruno-cli`.

- [x] 2.1 Bruno, antes del código y fallando. `aprobar-sin-cuerpo.yml` (seq 41): un solo error,
  `VALIDATION_ERROR` en `accountId`. `pagar-parte-b.yml` (seq 47): cuerpo solo con `accountId`;
  sigue esperando `categoryId` = `idMercadoB`. `ingreso-transferido-b.yml` (seq 77): agregar
  `expect(p.categoryId).to.equal(null)`. Nuevos: seq 94 `aprobar-sin-categoria.yml` (B aprueba
  `idParteClubB` con solo `idCuentaB`: 400 con un solo error `VALIDATION_ERROR` en `categoryId`);
  seq 95 `cambiar-categoria-al-pagar.yml` (B aprueba `idParteTecnoB` con `idCuentaB` e
  `idRestaurantesB`: 200 `CONFIRMED` con `categoryId` = `idRestaurantesB`). Verificación: falla en
  41, 47 y 94.
- [x] 2.2 `usecase/TransactionUseCase.java`, `conLaEleccion`: el error de `categoryId` vacío solo si
  `pendiente.categoryId() == null`. `con(...)`: la categoría a validar es `eleccion.categoryId()` si no
  está vacía, o `pendiente.categoryId().toString()`, siempre con `referencias.categoria(..., "categoryId", errores)`.
  Actualizar el javadoc de los dos y el de `dto/ApprovePendingRequest.java`
  (`core/infrastructure/adapter/in/web/dto/`). Tests en `TransactionUseCaseTest.Aprobar`, junto a
  `unPendienteSinCuentaExigeLaCuentaYLaCategoria` (que sigue igual, con un pendiente sin categoría):
  con categoría y sin cuerpo da 400 solo en `accountId`; sin categoría y solo con cuenta da 400 solo
  en `categoryId`; con categoría y solo con cuenta se paga con esa categoría (`payShare` recibe el
  confirmado con ella); con categoría y otro `categoryId` se paga con el elegido; con una categoría
  que ya no está entre las vivas del usuario da 400 `VALIDATION_ERROR` en `categoryId` y no escribe.
- [x] 2.3 Test en `TransactionUseCaseTest.AprobarLote`: un compartido sin cuenta y con categoría
  sigue en `failed` con su error en `accountId`, y los demás se aprueban.
- [x] 2.4 Bruno de 2.1 en verde para 41, 47, 77, 94 y 95.

## 3. Contrato

- [x] 3.1 `docs/api/compartidos.md`: el pendiente de quien debe trae la categoría equivalente (regla
  de la spec; líneas 42-48 y el ejemplo con `"categoryId": null` cerca de la 90 si es el de un gasto),
  y aprobar exige `categoryId` solo si el pendiente no la trae. `docs/api/transacciones.md`, sección de
  `POST /api/transactions/{id}/approve` (línea 296 en adelante): el cuerpo, qué es obligatorio en
  cada caso y el 400 en `categoryId` de una categoría que se borró. `docs/api/contrato-api.md`,
  línea 44: «con cuenta, y categoría si no la trae, si llegó compartido». Verificación: lectura
  contra la spec delta.
- [x] 3.2 `bruno-personal/`: si tiene un request de aprobar un compartido con cuerpo, anotar en su
  `docs` que `categoryId` es opcional cuando el pendiente ya la trae. Sin ejecutarlo. Queda a cargo
  del usuario (23-10-2026): la sesión no puede leer `bruno-personal/` por el `deny` de
  `.claude/settings.json`. Los requests que ya existan ahí siguen valiendo, porque mandar
  `categoryId` sigue siendo válido.

## 4. Verificación

- [x] 4.1 `.\gradlew.bat build` y `pwsh -NoProfile -File .claude/scripts/verificar-bruno.ps1 -RecargarDatos`
  en verde, con los conteos reales.

## Workflow follow-up

- Archivar el change en la rama `feature/fin-155-categoria-pendiente-compartido` antes del PR.
