## Context

`CatalogController` arma `account-types` y `transaction-types` del enum con
`CatalogItemResponse.from(...)`, un `switch` sin `default` que da la etiqueta en español: un valor
nuevo del enum no compila sin etiqueta. `currencies` mapea `Currency` (de `finance.currencies`) con
`CurrencyResponse.from(...)`.

FIN-189 dejó el idioma de cada petición resuelto en un solo sitio: `IdiomaDeLaPeticion` es el
`LocaleContextResolver` de la app y devuelve siempre `es` o `en` (el guardado del usuario, que
`IdiomaDelToken` deja en el exchange, o `Accept-Language`). Los textos de error salen de
`messages*.properties` por `TextoDeErrorPort`.

## Goals / Non-Goals

**Goals:** los tres catálogos en el idioma de la petición sin repetir la regla de FIN-189 y sin
perder la garantía de compilación del `switch`.

**Non-Goals:** traducir categorías; tocar el esquema.

## Decisions

### El controlador recibe el `Locale` de la petición

Los tres métodos reciben un parámetro `java.util.Locale`, que WebFlux resuelve con
`exchange.getLocaleContext()`, es decir, con `IdiomaDeLaPeticion`. Se convierte a `Language` con
`Language.of(locale.getLanguage())`: el resolver solo devuelve `es` o `en`, así que no puede fallar.

Descartado: pedir `ServerWebExchange` y llamar a `getLocaleContext()` a mano (mismo resultado, más
ruido), o leer el claim `idioma` del `Jwt` (repetiría la regla y se saltaría `Accept-Language`).

### Los textos en los DTOs, con `switch` por idioma

`CatalogItemResponse.from(AccountType, Language)` y `from(TransactionType, Language)` hacen un
`switch` sobre el idioma y dentro otro sobre el tipo, los dos sin `default`: un tipo o un idioma
nuevo no compilan hasta tener su texto. `CurrencyResponse.from(Currency, Language)` en `ES` usa el
`name` guardado; en `EN` busca el código en un `Map` constante de nombres en inglés y, si no está,
usa el `name` guardado.

Descartado: claves `catalogo.*` en `messages.properties`, como los errores. Se pierde la garantía
de compilación (un tipo nuevo sin clave saldría como la clave misma) y haría falta un test que
recorra los enums contra los dos archivos; para nueve monedas y nueve tipos, el `switch` es más
corto y no deja huecos. Tampoco una columna `name_en` en `currencies`: lo descarta el contrato de la
tarea.

### Sin puerto ni caso de uso nuevos

Traducir una etiqueta de presentación es de la capa web; `CatalogPort.listCurrencies()` no cambia.
Los tipos siguen saliendo del enum sin puerto (regla de `AGENTS.md`).

## Risks / Trade-offs

- [Una moneda nueva en la semilla sale en español para usuarios `en`] → es el comportamiento
  pedido (moneda sin traducción con su `name`); agregarla al `Map` es una línea.
- [`@WebFluxTest` no carga `IdiomaConfig`] → sin él, el `Locale` saldría del resolver de Boot y
  el test en inglés pasaría o fallaría por la cabecera, no por el token. `CatalogControllerTest`
  importa `IdiomaConfig` y fija el idioma con el claim `idioma` del `mockJwt`.
