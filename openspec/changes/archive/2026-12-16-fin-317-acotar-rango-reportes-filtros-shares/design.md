# Design

## Context

Ver `proposal.md` para el origen y el alcance. Actualmente:
- `TransactionReportUseCase` y `GetMonthlySpendingUseCase` no consultan la zona horaria del usuario ni acotan los límites absolutos (`2000-01-01`/`2000-01` y `hoy + 1 año`). `ReportePdfUseCase` (FIN-316) ya usa `LocalDate.of(2000, 1, 1)` y `clock.instant().atZone(zona).toLocalDate().plusYears(1)` con las claves `error.reporte.fecha-inicial-minima` y `error.reporte.fecha-final-maxima`.
- `TransactionReportController.parseAll` separa por coma, hace `trim`, parsea y recolecta en un `Set` sin tope de elementos.
- `CreateTransactionRequest.shares` no tiene `@Size`.
- `ReglasDePartes` compara `affiliationId` tras `trim()` pero sin normalizar capitalización ni resolver el `UUID`, mientras `ValidacionDelLote` sí parsea con `UUID.fromString`.

## Goals / Non-Goals

**Goals:**
- Alinear la validación de rango absoluto de `GET /api/reports/transactions`, `GET /api/reports/balance` y `GET /api/monthly-spending` con `ReportePdfUseCase`, usando la zona horaria del usuario antes de `SeriesAlDia.ponerAlDia` y de las consultas.
- Acotar los parámetros de filtro de query de `/api/reports/transactions` y las `shares` de `CreateTransactionRequest` a 50 elementos.
- Impedir duplicados de `affiliationId` por capitalización o representación no canónica del `UUID` en `ReglasDePartes`.

**Non-Goals:**
- Extraer una clase compartida entre `core` y `reportes` para el rango de fechas (cada módulo mantiene sus constantes y validaciones sin acoplarse).
- Cambiar los campos del record `TransactionReportFilter` ni las firmas de los puertos de entrada/salida.

## Decisions

### 1. Zona horaria del usuario en `TransactionReportUseCase` y `GetMonthlySpendingUseCase`
Se inyecta `UserRepositoryPort` en ambos casos de uso y se resuelve la zona con `ZonaDelUsuario.de(usuarios, userId)`, que primero lee `PreferenciasDeLaPeticion` del Reactor Context (evitando consulta extra en peticiones Bearer) y recurre al perfil activo solo si no está en el contexto.
- **Orden de validación:** primero se validan las reglas locales (`from > to`, `from < 2000-01-01` / `from < 2000-01`) sin ir a base; después se resuelve la zona y se valida `to <= hoy + 1 año` (o `mes de hoy + 1 año`). Recién cuando el rango es válido se ejecuta `alDia.ponerAlDia(userId)` y las consultas, preservando la invariante de FA-107 (una petición inválida no escribe nada).
- **Descartado:** usar `clock.getZone()` (UTC del servidor), porque el criterio y la decisión del epic exigen el corte de día/mes en la zona horaria del usuario.

### 2. Rango absoluto en `TransactionReportFilter` y `MonthRange`
- `TransactionReportFilter` valida `FECHA_MINIMA = LocalDate.of(2000, 1, 1)` en su constructor compacto (lanzando `ArgumentoInvalidoException("error.reporte.fecha-inicial-minima", from, FECHA_MINIMA)`), sin cambiar los 5 campos del record. La cota superior (`to <= hoy + 1 año`) se valida en `TransactionReportUseCase` (reutilizando `error.reporte.fecha-final-maxima` sobre el campo `to`) para ambos endpoints (`transactions` y `balance`).
- `MonthRange` define `MES_MINIMO = YearMonth.of(2000, 1)` y valida `from < MES_MINIMO` en su constructor compacto (`error.rango.mes-inicial-minimo`). En `MonthRange.resolve(from, to, currentMonth)`, si el cliente omite `from` y envía un `to` cercano a `2000-01` (ej. `2000-05`), el inicio deducido (`fin.minusMonths(11)`) se acota a `MES_MINIMO` en lugar de rechazar con un error sobre un `from` que el cliente no envió. La cota superior (`to <= currentMonth.plusYears(1)`) se valida en `GetMonthlySpendingUseCase` sobre el campo `to` (`error.rango.mes-final-maximo`).
- **Descartado:** pasar `hoy` al constructor de `TransactionReportFilter`, porque acoplaría un value object de filtro al reloj y obligaría a cambiar todos sus usos y tests.

### 3. Conteo de elementos en los filtros de query de `TransactionReportController`
`parseAll` separa por coma, aplica `trim()` y descarta cadenas vacías en una lista intermedia; si su tamaño supera `MAX_ELEMENTOS_FILTRO = 50`, lanza `DomainException` (`400`, `VALIDATION_ERROR`, clave `error.validacion.filtro-max-elementos`, campo del parámetro) **antes** de parsear ni deduplicar en `Set`.
- **Motivo:** rechaza tanto 51 valores distintos como 51 repetidos (incluyendo `type=INCOME` repetido 51 veces, aunque el enum solo tenga 3 valores) y evita parsear listas abusivas.
- **Descartado:** validar el tamaño después de recolectar en `Set`, porque permitiría pasar 1000 valores repetidos y nunca dispararía el límite en `type`.

### 4. Normalización y unicidad de `affiliationId` en `ReglasDePartes`
Para cada `affiliationId` no nulo se calcula su clave canónica: `String normalizado = valor.trim().toLowerCase(Locale.ROOT)`, seguido de `UUID.fromString(normalizado).toString()` cuando es un UUID válido (o `normalizado` si `IllegalArgumentException`). La unicidad se valida sobre esas claves.
- **Motivo:** garantiza que dos representaciones del mismo `UUID` (por mayúsculas/minúsculas o formas abreviadas que `UUID.fromString` acepta) se detecten como duplicado en el DTO antes de llegar a `ValidacionDelLote`, mientras que un único `affiliationId` mal formado sigue llegando al caso de uso donde sale como `error.afiliacion.no-aceptada` (sin filtrar existencia de afiliaciones).
- **Descartado:** validar formato UUID con `@Pattern` en `ShareRequest`, porque cambiaría el contrato existente donde un id mal formado se reporta como `error.afiliacion.no-aceptada` en el caso de uso.

## Risks / Trade-offs

- **Tests unitarios existentes de `TransactionReportUseCaseTest` y `GetMonthlySpendingUseCaseTest`**: al agregar `UserRepositoryPort` a ambos constructores, esos dos archivos de test requieren mockear/configurar `UserRepositoryPort` (o `PreferenciasDeLaPeticion` en el Reactor Context). Mitigación: se actualiza el `@BeforeEach` en ambos tests y se agregan pruebas explícitas del borde de zona horaria.
- **Compatibilidad con `bruno/` y `bruno-personal/`**: los requests existentes usan fechas del mes en curso o cercanas, todas dentro de `[2000-01-01, hoy + 1 año]`, por lo que ninguno se rompe. Se añaden requests nuevos para los rechazos y se replican en `bruno-personal/`.
