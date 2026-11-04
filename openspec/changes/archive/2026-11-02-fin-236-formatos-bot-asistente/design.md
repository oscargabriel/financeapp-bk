# Design

## Context

`DateFormat` y `NumberFormat` son enums de `core/domain/model` desde FIN-233, y solo guardan el código.
`ia` y `telegram` no pueden importar `core`: solo `compartido`. Los dos arman hoy sus textos con
`java.text.NumberFormat` y un `Locale` sacado del idioma, cada uno con su copia (`dinero` en
`AssistantUseCase` y en `TextosDelBot`), y FIN-237 va a necesitar lo mismo en `reportes`.

Cada módulo ya lee el perfil en cada mensaje: `TelegramChatR2dbcAdapter` con `usuarioDelChat` y
`usuarioConElTelefono`, y `AsistenteIdiomaR2dbcAdapter` con `findLanguage`. Basta con pedir dos columnas
más; no hace falta otra consulta ni un puente al core.

## Goals / Non-Goals

**Goals:**

- Una sola definición de qué escribe cada código, que usen `ia`, `telegram` y luego `reportes`.
- Que el mes de `dmy-text` coincida con el del front: `nov` en `es` y `Nov` en `en`.

**Non-Goals:**

- Pasar por `puente/`: leer dos columnas propias no es una decisión del core.
- Cambiar el `Locale` del `MessageFormat` de `TextoTraducidoPort`: los enteros de los textos van con
  `{0,number,#}`, sin separadores, y no dependen del formato.

## Decisions

### 1. `DateFormat` y `NumberFormat` se mueven a `compartido/domain/model`

Se mueven con `git mv` y ganan el método que escribe el valor: `DateFormat.format(LocalDate, Locale)` y
`NumberFormat.format(BigDecimal)`. `core` los sigue usando con otra import, y la regla de módulos se
cumple porque todos pueden importar `compartido`.

`NumberFormat.forLanguage(Language)` no puede viajar así: `Language` es de `core` y `compartido` no
importa nada. Pasa a `forLanguage(String codigoDeIdioma)`, `comma-dot` para `en` y `dot-comma` para
cualquier otro; `AuthUseCase` le pasa `language().code()` y `telegram`, `idioma.getLanguage()`.

Descartado:

- *Copiar los enums en cada módulo*: sería la lista de códigos tres veces, con FIN-237, y un código nuevo
  podría quedar sin formato en uno de ellos sin que nada falle al compilar.
- *Un enum nuevo en `compartido` junto a los de `core`*: dos listas de códigos que mantener a la par,
  más una conversión en cada adapter.
- *Un puerto al core por `puente/`*: el formato es una función pura del código; un puerto obligaría a
  una llamada reactiva por cada monto de un texto.

### 2. `NumberFormat.format` usa símbolos fijos

`DecimalFormat("#,##0.####")` con los separadores puestos a mano en `DecimalFormatSymbols`, una instancia
por llamada porque `DecimalFormat` no es seguro entre hilos. Sale igual que el `es-CO` y el `en-US` de
hoy, con el mismo redondeo `HALF_EVEN`, y los tests actuales de `dinero` lo comprueban.

Descartado: *mapear cada código a un `Locale`* (`dot-comma` a `es-CO`). El código nombra los separadores,
no un país, y un cambio en los datos de CLDR de ese país movería el formato sin que nadie lo decidiera.

### 3. `dmy-text` quita el punto después de formatear

`DateTimeFormatter.ofPattern(patron, idioma).format(fecha).replace(".", "")`. Con el JDK 25 el mes ya
sale sin punto en `es` (comprobado con `jshell`: `02/nov/2026`, `02/sept/2026`), pero el criterio del
issue lo exige y CLDR ha cambiado esto entre versiones. Se aplica a los cuatro patrones, porque ningún
otro lleva punto.

El mes queda como lo da CLDR: `sept` en `es` y `Sep` en `en`, con la mayúscula de cada idioma, que es lo
que produce el front con `Intl` (`02/nov/2026`, `02/Nov/2026`).

Descartado: *una tabla propia de meses*. Serían 24 textos más que mantener para el mismo resultado.

### 4. El puerto del idioma de `ia` pasa a leer las preferencias

`LanguageQueryPort` se vuelve `PreferenciasQueryPort`, con
`Mono<PreferenciasDelUsuario> find(UUID userId)`, y `AsistenteIdiomaR2dbcAdapter` se mueve con `git mv` a
`AsistentePreferenciasR2dbcAdapter`, con las tres columnas en la misma consulta.
`PreferenciasDelUsuario(Locale idioma, DateFormat fechas, NumberFormat numeros)` lleva
`POR_DEFECTO` (`es`, `dmy`, `dot-comma`) para el `defaultIfEmpty` que hoy es `ESPANOL`.

Descartado: *un segundo puerto para los formatos*: dos consultas a la misma fila en cada mensaje, y
`AssistantUseCase` ya tiene once dependencias.

### 5. `TextosDelBot` conserva su constructor de dos argumentos para lo que no tiene usuario

`new TextosDelBot(textos, idioma)` significa «sin usuario»: `dmy` y `NumberFormat.forLanguage`. Un
constructor nuevo recibe además los dos formatos, y `textosDe(UsuarioDelBot)` es quien lo usa.
`ChatDesvinculadoUseCase` sigue con el de dos argumentos: el aviso no lleva fecha ni monto.

Descartado: *un `TextosDelBot` para cada caso con una fábrica*: más código para el mismo resultado.

## Risks / Trade-offs

- [El `message` cambia para todos los usuarios con `dmy`: `from` y `to` dejan de salir en ISO] → Es lo que
  pide el issue. El front solo muestra el texto; `docs/api/asistente.md` dice que `message` no se compara.
  Nada de esto vuelve al modelo: la conversación solo recuerda las aclaraciones de un alta, y esas no llevan
  fechas ni montos; la de un rango invertido es de una consulta y no se guarda.
- [Un usuario `en` que cambió de idioma después del alta conserva `dot-comma`] → Es la decisión del epic
  del 02-11-2026.
- [Una llamada bloqueante nueva en un hilo de Netty, porque `MMM` carga datos de idioma] → Un test de
  `TelegramWebhookIT` recorre `dmy-text` con servidor real y BlockHound, con `AsistenteDelBotPort` como
  mock nuevo porque el asistente real iría a la base, y el `docker build` corre la suite en Linux.
- [El texto del bot no se puede afirmar desde Bruno: el stub solo lo escribe en el log] → La lectura de
  columnas la cubren los flujos de `bruno/telegram/`, porque una consulta rota deja el update sin atender,
  y el texto con los formatos reales se revisa en `docs/verificaciones-manuales.md`, que corre el
  `probador`.
- [Mover los enums toca unos 17 archivos de `core`] → Solo cambia la import; `ArquitecturaTest` y la suite
  lo cubren.
