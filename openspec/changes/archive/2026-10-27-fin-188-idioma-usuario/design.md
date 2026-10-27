## Context

El perfil se lee con `PERFIL_ACTIVO` y se guarda con `ACTUALIZAR_PERFIL … RETURNING` (`PERFIL_GUARDADO`)
en `UserR2dbcAdapter`; `UserUseCase.update` arma el perfil nuevo con `aplicar(actual, command)` y solo
consulta lo externo (moneda, correo, tasa) cuando el valor cambia. El alta, con contraseña y con
Google, pasa por `AuthUseCase`, que construye un `User` y llama a
`UserRepositoryPort.createWithDefaultCategories`: un `INSERT` del usuario y un
`INSERT … SELECT FROM finance.default_categories` en una transacción del adapter. Las categorías del
usuario tienen `ux_categories_user_name (user_id, lower(name)) WHERE deleted_at IS NULL` y
`ux_categories_user_fallback (user_id, applies_to) WHERE is_fallback AND deleted_at IS NULL`, así que
cada usuario tiene a lo sumo una de respaldo viva por tipo. El módulo `ia` reconoce las de respaldo
por `is_fallback`, no por nombre.

`test-data.sql` y `demo-data.sql` copian la semilla en once `INSERT … FROM finance.default_categories
WHERE d.is_active`: con la semilla en inglés, sin filtro, cada usuario sembrado recibiría las dos
copias.

## Goals / Non-Goals

**Goals:** guardar el idioma, exponerlo y cambiarlo en el perfil, elegir la semilla del alta por
idioma y renombrar las de respaldo, con el modelo y el contrato de FIN-188 tal como vienen.

**Non-Goals:** leer el idioma para traducir otra cosa (FIN-189, FIN-191); un `LocaleContextResolver`
global.

## Decisions

### 1. `Language` es un enum del dominio del core

`ES` y `EN`, con `code()` en minúsculas y `of(String)` sin distinguir mayúsculas. `User`,
`UserProfile`, `RegistrationCommand` y `GoogleRegistrationCommand` lo llevan; el adapter lo
convierte a `CHAR(2)` y de vuelta.

Descartado: un `String` suelto. La normalización a minúsculas y la comparación «es el mismo idioma»
quedarían repartidas entre el DTO, el caso de uso y el adapter, y el `CHECK` de la base sería el único
que sabe cuáles hay.

### 2. `Accept-Language` se resuelve en `adapter/in/web`, con `Locale.lookupTag`

Un helper `IdiomaPreferido.de(String cabecera)` hace `Locale.LanguageRange.parse` y
`Locale.lookupTag(rangos, List.of("es", "en"))`: el JDK ordena por peso, recorta la región
(`en-US` → `en`) e ignora `*`. Sin cabecera, sin coincidencia o con `IllegalArgumentException` por
una cabecera mal formada, devuelve `ES`. `AuthController` lee la cabecera con
`@RequestHeader(value = ACCEPT_LANGUAGE, required = false)` y se la pasa al `toCommand` de cada
request; el caso de uso recibe el idioma ya resuelto.

Descartado: `exchange.getLocaleContext()` con el `AcceptHeaderLocaleContextResolver` de WebFlux. Sin
configurar locales admitidos devuelve el primero de la cabecera aunque no sea `es` ni `en`
(`fr-FR,en;q=0.5` daría `fr`), y configurarlo es un cambio global que es de FIN-189 decidir. Una
cabecera mal formada no es un 400: el registro no puede fallar por lo que manda el navegador.

### 3. El caso de uso decide el renombre y el adapter lo hace en la transacción del perfil

`UserRepositoryPort.updateProfile(UserProfile profile, boolean renameFallbacks)`. `UserUseCase.update`
pasa `true` solo si el idioma del parche es distinto del actual, como ya hace con `otraMoneda`. Con
`true`, el adapter corre `ACTUALIZAR_PERFIL` y después `RENOMBRAR_RESPALDO` dentro de
`transaccion::transactional`; con `false`, solo `ACTUALIZAR_PERFIL`, como hoy. El renombre va después
del `UPDATE` del usuario para que un 409 de correo o celular no deje categorías renombradas.

Descartado: un puerto aparte (`renameFallbackCategories`) llamado desde el caso de uso. Las dos
escrituras quedarían en transacciones distintas, y un fallo entre ellas dejaría el idioma cambiado
con las de respaldo en el anterior.

Descartado: un trigger sobre `finance.users.language`. Es una regla de negocio que no se vería ni en
el caso de uso ni en sus tests.

### 4. El choque de nombres se evita en el `WHERE`, no capturando la violación

```sql
UPDATE finance.categories c
   SET name = d.name
  FROM finance.default_categories d
 WHERE c.user_id = :userId AND c.is_fallback AND c.deleted_at IS NULL
   AND d.is_fallback AND d.is_active AND d.language = :language AND d.applies_to = c.applies_to
   AND NOT EXISTS (SELECT 1 FROM finance.categories o
                    WHERE o.user_id = c.user_id AND o.deleted_at IS NULL AND o.id <> c.id
                      AND lower(o.name) = lower(d.name))
```

Cada respaldo se resuelve por su cuenta: la que choca no se toca y la otra se renombra.

Descartado: dejar que `ux_categories_user_name` rechace y capturar la `DataIntegrityViolationException`.
En PostgreSQL el error aborta la transacción, y con ella el cambio de idioma que la decisión del epic
del 26-10-2026 manda conservar.

### 5. El formato de `language` en el parche es estricto

`@Pattern` con `NO_EN_BLANCO` y una constante `Formatos.IDIOMA` = `^(?:(?i:es|en)|\s*)$`. A diferencia de la
moneda, no tolera espacios en el borde: el contrato admite solo `es`/`en` en cualquier caja, y el
único cliente es el selector del front. `IDIOMA` acepta el blanco, como toda constraint de formato
(`AGENTS.md`): `""` y `"  "` los rechaza `NO_EN_BLANCO`, y así sale un solo error en `language` y no dos.

El renombre de las de respaldo evalúa el choque con `NOT EXISTS` y después actualiza: si otra petición
crea la categoría entre los dos, el `UPDATE` viola `ux_categories_user_name`, toda la transacción se
revierte y el parche responde 409 `DUPLICATE_RESOURCE` en `language`. Reintentar lo resuelve, porque
la categoría nueva ya se ve. No se bloquea para evitarlo: es una carrera de un mismo usuario contra sí
mismo.

### 6. Los nombres en inglés de la semilla

| es | en | es | en |
|---|---|---|---|
| Mercado | Groceries | Suscripciones | Subscriptions |
| Restaurantes | Restaurants | Mascotas | Pets |
| Transporte | Transportation | Viajes | Travel |
| Vivienda | Housing | Regalos | Gifts |
| Servicios | Utilities | Impuestos | Taxes |
| Salud | Health | Otros gastos | Other expenses |
| Educación | Education | Salario | Salary |
| Entretenimiento | Entertainment | Freelance | Freelance |
| Ropa | Clothing | Ventas | Sales |
| Tecnología | Technology | Intereses | Interest |
| Reembolsos | Refunds | Otros ingresos | Other income |

`Freelance` se repite: el único `(language, name)` lo admite.

## Risks / Trade-offs

- [Una copia de la semilla sin filtro duplica las categorías de un usuario sembrado] → cada
  `INSERT … FROM default_categories` de `test-data.sql`, `demo-data.sql` y el bloque de referencia de
  `seed.sql` gana `AND d.language = 'es'`; `bruno/categories/listar-categorias.yml` y
  `bruno/catalogs/categorias.yml` lo detectan si falta uno.
- [`ON CONFLICT (name)` de `seed.sql` deja de tener un único que lo respalde] → pasa a
  `ON CONFLICT (language, name)`.
- [Bruno o el navegador mandan un `Accept-Language` propio en los requests de alta que hoy esperan
  `es`] → los requests de idioma lo fijan explícito; los que ya existen se revisan en la corrida.

## Migration Plan

Update `docs/database/update/20261027_01_idioma_del_usuario.sql`: `ALTER TABLE finance.users ADD
COLUMN language` con su `CHECK`; `ALTER TABLE finance.default_categories ADD COLUMN language`, cambio
del único a `(language, name)` y las filas en inglés. Modifica tablas: reinicia los datos locales
(`cargar-datos-local.sql`). En producción va **antes** de desplegar la app, que lee la columna;
mientras la app siga en pruebas no se aplica en Neon, porque la promoción recrea el esquema. Rollback
en el encabezado: borrar las filas `en`, restaurar `ux_default_categories_name` y quitar las dos
columnas y sus `CHECK`. Después, la comparación de esquemas de `modelo-datos.md`.
