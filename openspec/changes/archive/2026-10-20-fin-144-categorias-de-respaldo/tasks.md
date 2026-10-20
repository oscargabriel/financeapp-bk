# Tasks

Rutas abreviadas: `core/` es `src/main/java/com/oscargabriel/financeapp/core/`, `test/core/` es
`src/test/java/com/oscargabriel/financeapp/core/`.

## 1. Base de datos: la marca, la semilla y el update

Skills: ninguna.

- [x] 1.1 `docs/database/schema.sql`: `is_fallback BOOLEAN NOT NULL DEFAULT FALSE` en
  `finance.default_categories` (l. ~369) y en `finance.categories` (l. ~395), el
  `CHECK ck_categories_fallback_viva (NOT is_fallback OR deleted_at IS NULL)`, el índice
  `ux_categories_user_fallback ON finance.categories (user_id, applies_to) WHERE is_fallback AND deleted_at IS NULL`,
  un `COMMENT ON COLUMN` para cada `is_fallback`, y el comentario de `categories.is_system` (l. 412)
  y el de la tabla (l. 411) sin «solo informativo / las edita libremente» para las de respaldo.
  Verifica: la comparación de esquemas de la tarea 1.4.
- [x] 1.2 `docs/database/seed.sql`: columna `is_fallback` en el `INSERT` de la semilla (l. 36-58), `TRUE`
  solo en `Otros gastos` y `Otros ingresos`; la consulta de referencia de la copia (l. 69-76) copia
  `d.is_fallback`. Las copias de `docs/database/test-data.sql` (l. 148, 393, 458, 542, 626, 659) y de
  `docs/database/demo-data.sql` (l. 205, 612) agregan `is_fallback` a la lista de columnas y
  `d.is_fallback` al `SELECT`; el `INSERT` explícito de `test-data.sql` l. 476 no cambia. Verifica:
  `cargar-datos-local.sql` corre sin error y
  `SELECT count(*) FROM finance.categories WHERE is_fallback GROUP BY user_id` da 2 por usuario.
- [x] 1.3 `docs/database/update/20261020_01_categorias_de_respaldo.sql`, con el encabezado de los demás:
  modifica tablas, así que **reinicia los datos de la base local**, y va **antes** del despliegue. En
  una transacción: agrega las columnas, marca la semilla, marca la viva de cada usuario
  (`lower(c.name) = lower(d.name)`, también usuarios borrados) dejándole `name` y `applies_to` de la
  semilla, inserta con `uuidv7()` la que falte (`is_system` e `is_fallback` en `TRUE`, icono, color y
  `sort_order` de la semilla), y crea el `CHECK` y el índice al final. Verifica: sobre la base local
  antes de recargar, con un usuario al que se le borró `Otros gastos` y se le renombró
  `Otros ingresos` a mano, el update deja los tres escenarios de *Los usuarios existentes reciben sus
  categorías de respaldo*; después, `cargar-datos-local.sql`.
- [x] 1.4 `docs/database/modelo-datos.md`: la columna en el diagrama (l. ~85, y en `default_categories`)
  y el párrafo de la semilla (l. 532-534) dicen qué es una de respaldo y que no se borra ni cambia de
  nombre o tipo. Correr la comparación de esquemas de ese documento entre `schema.sql` y la base con
  el update aplicado: sin diferencias.

## 2. `isFallback` en el listado, el alta, el parche y el catálogo

Skills: `java-architect`, `bruno-cli`.

- [x] 2.1 Bruno primero, fallando: `bruno/categories/usuario-nuevo-categorias.yml` comprueba que solo
  `Otros gastos` y `Otros ingresos` traen `isFallback` `true` y guarda `idOtrosGastosUsuarioNuevo` e
  `idOtrosIngresosUsuarioNuevo`; `listar-categorias.yml` comprueba la marca del usuario del escenario
  y guarda `idOtrosGastosEscenario` e `idOtrosIngresosEscenario`; `crear-categoria.yml` y
  `modificar-categoria-semilla.yml` esperan `isFallback` `false`; `bruno/catalogs/categorias.yml`
  espera exactamente `id`, `name` e `isFallback`, con las dos marcadas.
- [x] 2.2 `core/domain/model/Category.java`: componente `boolean isFallback` tras `isSystem`. Ajustar
  cada `new Category(`: `CategoryUseCase.aplicar` (conserva `guardada.isFallback()`),
  `CategoryR2dbcAdapter` (método que mapea la fila, l. ~168), `test/core/support/CategoryMother.java`
  (`mercado`, `salario`, `ajustes`, `plantasCreada` en `false`; nuevos `otrosGastos()` y
  `otrosIngresos()` en `true`, con sus `OTROS_GASTOS_ID` y `OTROS_INGRESOS_ID`) y los que marque el
  compilador.
- [x] 2.3 `core/infrastructure/adapter/out/persistence/CategoryR2dbcAdapter.java`: `is_fallback` en
  `SQL`, `POR_ID` y en el `RETURNING` de `INSERTAR` y `ACTUALIZAR`. `UserR2dbcAdapter.COPIAR_CATEGORIAS`
  copia `d.is_fallback`. Los dos se verifican con los requests de 2.1 (fuera de JaCoCo por ser
  `*R2dbcAdapter`).
- [x] 2.4 `core/infrastructure/adapter/in/web/dto/CategoryResponse.java` y
  `CatalogCategoryResponse.java`: campo `isFallback`. Tests: en `CategoryControllerTest`,
  `devuelveLasCategoriasConElFormatoDelContrato`, `creaLaCategoriaYRespondeConElMismoContratoQueElListado`
  y `modificaLaCategoriaYRespondeConElMismoContratoQueElListado` comprueban `isFallback`, y uno nuevo,
  `marcaLasCategoriasDeRespaldo`, con `otrosGastos()`; en `CatalogControllerTest`, el de categorías
  comprueba `isFallback` en una de respaldo y en una que no lo es.
- [x] 2.5 Docs: `docs/api/categorias.md` (ejemplo y tabla de campos de `GET`, respuesta de `POST` y
  `PATCH`) y `docs/api/catalogos.md` (forma `{id, name, isFallback}`). Verifica: `bru run categories`
  y `bru run catalogs` en verde contra la app de la rama.

## 3. Una de respaldo no cambia de nombre ni de tipo, ni se borra

Skills: `java-exceptions`, `bruno-cli`.

- [x] 3.1 Bruno primero, fallando, en `bruno/categories/` al final de la carpeta (seq libres después
  del mayor), con el usuario nuevo: `modificar-respaldo-nombre.yml` (`{"name": "Varios"}`, 409
  `INVALID_STATE` en `name`), `modificar-respaldo-mayusculas.yml` (`OTROS GASTOS`, 409 en `name`),
  `modificar-respaldo-tipo-y-color.yml` (sobre `Otros ingresos`, 409 en `appliesTo`),
  `modificar-respaldo-nombre-y-tipo.yml` (dos errores), `modificar-respaldo-mismo-nombre.yml` (200
  con `icon` `receipt`), `modificar-respaldo-icono-color.yml` (200, `color` `#607D8B`),
  `borrar-respaldo-gasto.yml` y `borrar-respaldo-ingreso.yml` (409 en `id`),
  `categorias-tras-respaldo.yml` (las dos siguen, con su nombre, su tipo y el color sin el
  `#000000`), y `modificar-respaldo-ajeno.yml` y `borrar-respaldo-ajeno.yml` sobre
  `idOtrosGastosEscenario` / `idOtrosIngresosEscenario` (404 `NOT_FOUND` en `id`).
- [x] 3.2 `core/application/usecase/CategoryUseCase.update`: tras `findActiveByIdAndUser`, si
  `guardada.isFallback()` y el parche cambia `name` o `appliesTo` (valor normalizado distinto con
  `equals`), `BadRequestException(HttpStatus.CONFLICT, List.of(ErrorDetail…))` con un
  `INVALID_STATE` por campo, antes de `alcanceCompatible` y sin llamar a `update`. Tests en
  `CategoryUseCaseTest.Actualizar`: `rechazaRenombrarUnaDeRespaldoSinGuardarNada`,
  `rechazaCambiarSoloLasMayusculasDeUnaDeRespaldo`, `rechazaCambiarElAlcanceDeUnaDeRespaldoSinConsultarMovimientos`,
  `reportaNombreYAlcanceJuntos`, `aceptaElMismoNombreYAlcanceNormalizadosEnUnaDeRespaldo`,
  `aceptaIconoYColorEnUnaDeRespaldo`.
- [x] 3.3 `CategoryUseCase.delete`: lee primero con `findActiveByIdAndUser` (vacía: `noEncontrada`; de
  respaldo: 409 `INVALID_STATE` en `id`), después el conteo de series y `softDelete` como hoy; ajustar
  su javadoc, que dice que no lee la categoría. Tests en `CategoryUseCaseTest.Borrar`:
  `rechazaBorrarUnaDeRespaldoSinContarSeriesNiBorrar`, `daNotFoundSinContarSeriesCuandoNoEstaEntreLasVivas`,
  y los tres existentes con la lectura previa en el stub (`borraLaCategoriaDelUsuarioYCompletaVacio`,
  `sinFilaBorradaRespondeNotFoundSobreElId`, `rechazaUnaCategoriaConSeriesActivasSinBorrarla`).
  En `CategoryControllerTest`: `devuelve409AlRenombrarUnaDeRespaldo` y `devuelve409AlBorrarUnaDeRespaldo`.
- [x] 3.4 Docs: `docs/api/categorias.md` (en `PATCH` y `DELETE`, qué es una de respaldo y sus filas
  409 `INVALID_STATE`; la línea «se puede borrar … una de la semilla» con la excepción),
  `docs/api/generalidades.md` (la fila de `INVALID_STATE` suma «cambiar el nombre o el tipo, o
  borrar, una categoría de respaldo (`field`: `name`, `appliesTo` o `id`)») y en
  `docs/api/contrato-api.md` las filas de `PATCH` y `DELETE /api/categories/{id}` dicen «salvo las de
  respaldo». `bruno-personal/` no cambia: no hay rutas, cuerpos ni autenticación nuevos, y ya tiene
  `PATCH` y `DELETE` de categorías (comprobarlo). Verifica: `bru run categories` en verde.

## 4. Verificación

- [x] 4.1 Skill `verificar`: `gradlew build` (suite y cobertura) y
  `verificar-bruno.ps1 -RecargarDatos`, con los conteos reales de tests y de requests.

## Workflow follow-up

- Archivar el change en la rama y entregar con `references/entregar.md` de `tareas-jira`: el PR
  destaca que el update reinicia los datos de la base local.
