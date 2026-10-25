# Design

## Context

El modelo recibe los nombres de las cuentas activas del usuario y devuelve en `cuenta` uno de ellos.
`AssistantUseCase.DelUsuario.cuenta` lo busca con `ResolutorDeNombres.buscar`, que compara el
nombre normalizado (sin tildes, sin mayúsculas, sin espacios en los extremos) y no admite
coincidencias parciales. Esa búsqueda protege de un nombre inventado, pero no de uno real que el
usuario no dijo. El caso de FIN-145 es justo ese: «visa gold» llegó como «Mastercard Oro», que
existe, y nada en el back podía distinguirlo de un «mastercard oro» dicho por el usuario.

## Goals / Non-Goals

**Goals:**
- Que una cuenta que el usuario nombra y no tiene termine en `NEEDS_CLARIFICATION`, aunque el
  modelo la traduzca a otra que sí existe.
- Que una cuenta que existe, dicha sin tildes, con otras mayúsculas o por una parte única de su
  nombre, siga resolviéndose.

**Non-Goals:**
- Cambiar cómo se eligen las categorías o el filtro de cuenta de `consultar_movimientos`.
- Que el back elija la cuenta por su cuenta a partir de lo dicho.

## Decisions

### Dos capas: la instrucción y un control en el back

Elegido por el usuario el 23-10-2026 entre tres opciones.

- **Descartado: solo la instrucción.** Es la regla 3 de hoy, más explícita. El modelo ya la
  incumplió una vez, y nada en el código lo detectaría si vuelve a pasar: solo la corrida manual.
- **Descartado: solo el control.** Funciona, pero sin la instrucción el modelo seguiría poniendo en
  `cuenta` el nombre traducido, y cada vez saldría una aclaración evitable.

### El modelo manda lo que dijo el usuario en un argumento propio

`cuenta_dicha` y `cuenta_destino_dicha` traen las palabras del usuario, y `cuenta` sigue trayendo el
nombre de la lista. Copiar un fragmento del mensaje es más fácil para el modelo que abstenerse de
asociarlo con un nombre parecido. Con los dos argumentos, el back tiene una señal que el modelo no
produce traduciendo.

- **Descartado: redefinir `cuenta` como lo dicho y que el back resuelva desde ahí.** Le pide al
  modelo lo mismo que hoy incumple, en el mismo argumento donde tiene la lista a la vista.
- **Descartado: comparar con el texto del mensaje.** Una nota de voz no trae texto, y en la
  respuesta a una aclaración (FIN-136) el texto es solo «de nequi».

### Cuándo lo dicho nombra una cuenta

`ResolutorDeNombres.nombrado(String dicho)` devuelve `Unico`, `Ninguno` o `Varios`:

1. Si lo dicho normalizado es igual al nombre normalizado de una cuenta, es esa (`Unico`), aunque
   sea parte del nombre de otra: «ahorros» es «Ahorros», no «Ahorros USD».
2. Si no, se parte lo dicho y cada nombre en palabras (`[^\p{L}\p{N}]+`, después de normalizar) y se
   quitan las palabras vacías. Una cuenta cumple si las palabras de lo dicho están todas en su nombre,
   o las de su nombre están todas en lo dicho. Con una sola que cumple, `Unico`; con varias,
   `Varios`; con ninguna, o si lo dicho queda sin palabras, `Ninguno`.

Las palabras vacías son una lista cerrada en la clase: `el`, `la`, `los`, `las`, `lo`, `un`, `una`,
`mi`, `mis`, `tu`, `tus`, `su`, `sus`, `de`, `del`, `con`, `en`, `por`, `desde`, `a`, `al`, `y`.
`cuenta` y `tarjeta` no van: son parte del nombre de muchas cuentas («Tarjeta Débito», «Cuenta en
dólares»).

Ejemplos con las cuentas de `dev@`: «visa gold» no nombra «Mastercard Oro» ni «Visa en dólares»;
«la mastercard» nombra «Mastercard Oro»; «bancolombia nomina» es «Bancolombia Nómina»;
«bancolombia» nombra a dos (`Varios`); «mi nequi» nombra «Nequi».

- **Descartado: exigir igualdad exacta con lo dicho.** «la mastercard» o «mi nequi» pedirían
  aclaración, y eso es el uso normal.
- **Descartado: bastar con una palabra en común.** «visa gold» nombraría «Visa en dólares».

### El orden de las aclaraciones

`DelUsuario.cuenta(nombre, dicho, sujeto)`:

1. `dicho` en blanco → «Falta {sujeto}.» con la lista, aunque venga `nombre`. El usuario no la
   nombró, así que el modelo la dedujo: la regla 5 se cumple en el back.
2. Se busca con `buscar` el `nombre`, o `dicho` si `nombre` viene en blanco. `Ninguno` y `Varios`
   salen con los mensajes de hoy, con el texto buscado: así «visa gold» con `cuenta` vacía dice «No
   encontré la cuenta «visa gold»», no «Falta la cuenta».
3. `nombrado(dicho)`: si es `Unico` con la misma cuenta, se acepta. Si es `Varios`, «Hay varias
   opciones para {sujeto} «{dicho}»; usa el nombre completo.». En cualquier otro caso, incluido un
   `Unico` con otra cuenta, «No encontre {sujeto} «{dicho}».».

`consultarMovimientos` sigue con `DelUsuario.cuenta(nombre, sujeto)`, sin lo dicho.

- **Descartado: con `cuenta` vacía, resolver desde lo dicho con `nombrado`.** Sería el back
  eligiendo la cuenta por coincidencia parcial, lo que FA-77 (decisión 3) descartó: el back verifica
  lo que eligió el modelo, no elige.

### Los constructores cortos de `CrearMovimiento` copian la cuenta en lo dicho

El record gana `cuentaDicha` y `cuentaDestinoDicha` al final. Los dos constructores cortos (el de 7
argumentos y uno nuevo de 10, sin lo dicho) ponen `cuentaDicha = cuenta` y
`cuentaDestinoDicha = cuentaDestino`: un movimiento cuya cuenta se nombró tal como está en la lista.
Así, los 18 movimientos de `AssistantUseCaseTest` siguen describiendo lo mismo. El código de
producción usa el constructor completo: `FuncionesDelAsistente.movimiento` (lo que manda el modelo,
con `null` si falta) y el «Otros» del recibo (la de su primer producto).

- **Descartado: constructores cortos con lo dicho en `null`.** Con el control estricto, cada
  movimiento de los tests del caso de uso pediría aclaración, y habría que reescribir los 18.

### Bruno: cada llamada con cuenta lleva lo dicho

El stub pasa los argumentos tal como vienen, así que los 31 requests que llaman `crear_movimiento` o
`completar` con una `cuenta` agregan `cuenta_dicha` con el mismo valor (y `cuenta_destino_dicha` en
las transferencias). La coincidencia sin tildes y la parcial las prueban los tests unitarios. En
Bruno basta con que un request pruebe la cuenta no nombrada y otro lo dicho en minúsculas.

## Risks / Trade-offs

- **«la tarjeta» deja de resolverse a «Visa Bancolombia»** (FA-77, decisión 3). → Aceptado por el
  usuario: pide aclarar, y la respuesta del usuario completa el movimiento (FIN-136).
- **El modelo puede omitir `cuenta_dicha`.** → Va en `required`, y si falta sale «Falta la cuenta»,
  nunca un movimiento en una cuenta no nombrada. La corrida contra Gemini lo comprueba.
- **El modelo puede escribir en `cuenta_dicha` el nombre traducido.** → El control no lo detecta. La
  instrucción y la descripción del argumento piden copiar las palabras del usuario, y la corrida
  manual con el mensaje de FIN-145 es la que lo mide.
- **La lista de palabras vacías puede quedarse corta** («para», «pa'»). → Una palabra que falta solo
  produce una aclaración de más, nunca una cuenta equivocada.
