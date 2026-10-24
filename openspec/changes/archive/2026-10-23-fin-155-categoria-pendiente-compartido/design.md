# Design

## Context

El alta compartida pasa por `CreateTransactionsUseCase.create`: lee las cuentas y categorías de
quien paga, valida el lote con `TransactionBatchValidator` (que resuelve cada parte contra las
afiliaciones aceptadas) y `PartesDelAlta.de` arma, por cada parte, la fila de `expense_shares` y el
pendiente de la otra persona con `categoryId` en `null`. Las categorías de esa persona no se leen
en ningún momento.

La aprobación de un pendiente sin cuenta pasa por `TransactionUseCase.conLaEleccion`, que exige
`accountId` y `categoryId` en el cuerpo y valida los dos con `ReferenciasDelUsuario`. El esquema ya
admite un pendiente sin cuenta y con categoría (`ck_transactions_shape` y `ck_transactions_account`
solo piden cuenta y categoría a lo confirmado), así que no hay update de base.

`ux_categories_user_name` hace único `lower(name)` entre las vivas de cada usuario: una persona
puede tener «Café» y «Cafe», pero no «Café» y «CAFÉ».

## Goals / Non-Goals

**Goals:**
- Resolver al compartir la categoría equivalente de cada persona, con la regla de la spec.
- Que aprobar un compartido con categoría acepte solo la cuenta.

**Non-Goals:**
- Lo que `proposal.md` deja fuera de alcance.

## Decisions

### 1. La comparación de nombres se hace en Java, no en SQL

`CategoriaEquivalente` (paquete `application/usecase`) normaliza con `Normalizer.Form.NFD`, quita
las marcas (`\p{M}`) y pasa a minúsculas con `Locale.ROOT`. «Coincide también en las tildes» es
igualdad de `toLowerCase(Locale.ROOT)`, la misma que hace `lower(name)` en el índice único, así
que entre las candidatas hay a lo sumo una que cumple.

Descartado: `unaccent` de PostgreSQL. Es una extensión que no está instalada en ninguna base, habría
que crearla en local y en Neon con un update, y la regla quedaría en un adapter R2DBC que la suite no
cubre. En Java es una clase pura con test unitario de cada caso de la spec.

### 2. Las categorías de cada persona se leen con el puerto que ya existe

Después de validar el lote, `CreateTransactionsUseCase` junta las personas de las partes con deuda
(no las de una transferencia compartida) y llama a
`CategoryQueryPort.findActiveByUser(persona, EnumSet.of(EXPENSE, BOTH))` una vez por persona
distinta. Sin partes con deuda no consulta nada.

Descartado: una consulta nueva que traiga las categorías de un conjunto de usuarios en una sola
llamada. Ahorra consultas solo cuando un lote comparte con muchas personas distintas, que son a lo
sumo las afiliadas aceptadas de quien paga, y exige un método nuevo en el puerto, SQL nuevo y un
adapter que solo Bruno verifica.

Solo se leen las categorías de personas con una afiliación aceptada con quien paga, que el validador
ya comprobó. Quien paga no recibe nada de ellas: el `categoryId` solo aparece en el pendiente de la
otra persona.

### 3. La categoría se fija al compartir

Se guarda en el pendiente al insertarlo. Si después quien debe crea, renombra o borra categorías, el
pendiente no cambia. Es lo que dice el epic («le llega con la categoría»), y resolverla al leer
obligaría a repetir la regla en cada consulta de pendientes y en las del asistente.

### 4. Aprobar con la categoría que trae

En `conLaEleccion`, `categoryId` solo es obligatorio si `pendiente.categoryId()` es `null`. Si el
cuerpo no lo trae, se valida la que trae el pendiente con el mismo `ReferenciasDelUsuario.categoria`,
así que una categoría borrada desde entonces da 400 `VALIDATION_ERROR` en `categoryId`, igual que si
se hubiera elegido. Quien debe la corrige mandando otra.

Descartado: aprobar con la categoría borrada o dejarla en `null` sin avisar. El primero confirmaría
un movimiento con una categoría que el alta ya no acepta (spec `categorias`, «Movimientos de una
categoría borrada»), y el segundo no puede ser: `ck_transactions_shape` exige categoría a lo
confirmado.

## Risks / Trade-offs

- **Una consulta por persona.** Un lote de 500 gastos compartidos con 5 personas hace 5 consultas
  más, no 500: se agrupan por persona distinta.
- **El pendiente puede traer una categoría que la persona borra antes de aprobar.** Aprobar con solo
  la cuenta da 400 en `categoryId`, y el front (FIN-157) muestra el diálogo con la categoría para
  cambiarla.
