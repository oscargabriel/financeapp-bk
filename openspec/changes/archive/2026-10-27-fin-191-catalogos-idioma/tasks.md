# Tasks

Mapa (ya explorado al proponer; no volver a explorar):

- `src/main/java/com/oscargabriel/financeapp/core/infrastructure/adapter/in/web/CatalogController.java`:
  `accountTypes()`, `transactionTypes()`, `currencies()`. `categories(...)` no se toca.
- `.../core/infrastructure/adapter/in/web/dto/CatalogItemResponse.java`: `from(AccountType)`,
  `from(TransactionType)`, hoy `switch` sin `default` con la etiqueta en español.
- `.../core/infrastructure/adapter/in/web/dto/CurrencyResponse.java`: `from(Currency)`.
- `.../core/domain/model/Language.java`: `ES`/`EN`, `Language.of(String)`.
- `.../compartido/infrastructure/adapter/in/web/IdiomaDeLaPeticion.java` (resolver, devuelve solo
  `es`/`en`) y `.../compartido/infrastructure/config/IdiomaConfig.java` (lo registra). El claim del
  token es `JwtConfig.CLAIM_IDIOMA` (`"idioma"`); `IdiomaDelToken` lo copia al exchange y ya está en
  la cadena JWT de `SecurityConfig`.
- Tests: `src/test/java/.../core/infrastructure/adapter/in/web/CatalogControllerTest.java`
  (`@WebFluxTest` con `@Import({SecurityConfig, JwtConfig, SesionSiempreAbierta})`, helper
  `tokenDelUsuario()`; métodos `devuelveLosTiposDeCuentaEnElOrdenDelEnumConSuEtiqueta`,
  `devuelveLosTiposDeMovimientoEnElOrdenDelEnumConSuEtiqueta`,
  `devuelveLasMonedasActivasConCodigoNombreYSimbolo`). `CurrencyMother` en `core/support` tiene
  `cop()` y `usd()`.
- Bruno: `bruno/catalogs/` (seq 1 a 11 ocupados; `tipos-de-cuenta.yml`, `tipos-de-movimiento.yml`,
  `monedas.yml` con el usuario de la colección, en `es`). Patrón de usuario en inglés:
  `bruno/errors/alta-en.yml` y `bruno/errors/login.yml` (alta con `Accept-Language: en-US,...` en
  `@bruno.local`, login con Basic, token en una variable).
- Contrato: `docs/api/catalogos.md` (sección `### Catálogos — GET /api/catalogs/*`, tabla de
  `description` en la línea ~18 y ejemplo de monedas en la ~40).

## 1. Catálogos en el idioma de la petición

Skills: `java-architect`, `bruno-cli`.

- [x] 1.1 Bruno primero, fallando: en `bruno/catalogs/` crear `alta-en.yml` (seq 12, registra
  `catalogos-<timestamp>@bruno.local` con `Accept-Language: en-US,en;q=0.9`), `login-en.yml` (seq 13,
  guarda `tokenCatalogosEn`), y con Bearer `{{tokenCatalogosEn}}`: `tipos-de-cuenta-en.yml` (seq 14,
  `deep.equal` con Cash, Debit account, Credit card, Savings account, Investment, Other),
  `tipos-de-movimiento-en.yml` (seq 15, Expense, Income, Transfer) y `monedas-en.yml` (seq 16,
  `deep.equal` con las nueve monedas en orden de `code`, nombres en inglés y los símbolos de
  `seed.sql`). Documentar en `folder.yml` que la carpeta registra su propio usuario en inglés. Se
  verifica con `bru run catalogs --env local` contra la app de `dev`: los tres de `-en` fallan.
- [x] 1.2 `CatalogControllerTest`: agregar `IdiomaConfig.class` al `@Import` y un helper
  `tokenEnIngles()` (`mockJwt` con subject del usuario y claim `idioma` = `en`); tests nuevos
  `devuelveLosTiposDeCuentaEnInglesConUsuarioEn`, `devuelveLosTiposDeMovimientoEnInglesConUsuarioEn`,
  `devuelveLasMonedasConSuNombreEnInglesConUsuarioEn` (COP → Colombian peso, USD → US dollar) y
  `devuelveElNombreGuardadoDeUnaMonedaSinTraduccion` (`new Currency("XTS", "Moneda de prueba", "X", 2)`
  con usuario `en`). Los tres tests existentes en español siguen iguales y deben pasar (cubren
  «con un usuario en `es` responden lo mismo que hoy»). Se ven fallar antes de 1.3.
- [x] 1.3 `CatalogItemResponse`: `from(AccountType, Language)` y `from(TransactionType, Language)`
  con `switch` por idioma y por tipo, ambos sin `default`; quitar las firmas sin idioma.
  `CurrencyResponse.from(Currency, Language)`: en `ES` el `name` guardado; en `EN`
  `NOMBRES_EN.getOrDefault(code, name)` con un `Map.of` de las nueve monedas (COP Colombian peso, USD
  US dollar, EUR Euro, MXN Mexican peso, VES Venezuelan bolívar, ARS Argentine peso, CLP Chilean
  peso, PEN Peruvian sol, BRL Brazilian real). `CatalogController`: `accountTypes`,
  `transactionTypes` y `currencies` reciben `Locale idioma` y pasan `Language.of(idioma.getLanguage())`.
  Actualizar el comentario de clase de `CatalogItemResponse` (ya no es «en espanol»). Se verifica
  con `gradlew test --tests "*CatalogControllerTest*"` en verde.
- [x] 1.4 `docs/api/catalogos.md`: la tabla de `description` gana la columna en inglés, el ejemplo de
  monedas dice que `name` sigue el idioma (nombres en inglés de las nueve, una sin traducción sale con
  el guardado), y una línea con la regla de idioma enlazando a `generalidades.md` si ahí está la de
  FIN-189 (`grep -n idioma docs/api/generalidades.md`). La fila del índice `contrato-api.md` no
  cambia (misma ruta y autenticación). Se verifica leyendo el diff.
- [x] 1.5 `bruno-personal/catalogs/` (fuera de git, sin ejecutar): no cambia ninguna ruta, cuerpo ni
  autenticación; no se replican los requests de alta de usuario de prueba (son del escenario
  `@bruno.local`). Anotar en el reporte que se revisó y no hizo falta cambio.

## 2. Verificación

- [x] 2.1 `gradlew build` en verde (suite y cobertura) y `verificar-bruno.ps1 -RecargarDatos` en verde,
  con los conteos reales.
