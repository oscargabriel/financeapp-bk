# Design

## Context

`UserUseCase.update` atiende hoy el perfil y las preferencias con una sola lectura, un solo orden de
validaciones y una sola escritura, `UserRepositoryPort.updateProfile(id, ProfileChanges)`. FIN-240 dejó
esa escritura segura ante parches simultáneos: `ACTUALIZAR_PERFIL` solo escribe lo que difiere del perfil
leído. `UserR2dbcAdapter.updateProfile` renombra las categorías de respaldo en la misma transacción cuando
`changes.language()` no es `null`.

El contrato y el modelo vienen decididos en FIN-255 y en su epic; este documento solo decide cómo se
implementan.

## Goals / Non-Goals

**Goals:** separar la ruta sin cambiar el comportamiento de cada campo, y conservar el renombre en la
transacción y la seguridad ante parches simultáneos sin volver a escribirlas.

**Non-Goals:** cambiar `ProfileChanges`, la sentencia o el adapter; unificar los dos flujos de parche en una
abstracción común.

## Decisions

### 1. Un caso de uso propio, `PreferenceUseCase`

`PreferenceController` depende de `PreferencePort`, con la operación `update`, y lo implementa
`PreferenceUseCase`. La moneda y la tasa (`monedaActiva`, `tasaDeHoy`, `sinTasa`) se mueven de `UserUseCase`
ahí, y `UserUseCase` pierde `CurrencyQueryPort` y `ResolveExchangeRatePort`.

Descartado: que `UserUseCase` implemente también `PreferencePort`. La regla de `AGENTS.md` da un caso de uso
por recurso, y `UserUseCase` seguiría cargando dos dependencias que el perfil ya no usa. También se descartó
agregar la operación a `UserPort` con el controller nuevo apuntando a él: rompe «se llama como el recurso más
`Port`».

### 2. Reutilizar `updateProfile` y `ProfileChanges`, sin sentencia nueva

`PreferenceUseCase` lee con `findActiveProfile`, arma el perfil nuevo y guarda con
`updateProfile(userId, ProfileChanges.between(actual, nuevo))`. Los campos del perfil salen sin cambio, así
que la sentencia no los escribe. Por eso el renombre sigue en la misma transacción y dos parches
simultáneos, en cualquier combinación de rutas, no se pisan, sin tocar `UserR2dbcAdapter`.

Descartado: un `updatePreferences` en el puerto con su propia sentencia. Duplica `PERFIL_GUARDADO` y el
renombre en la transacción, y la columna que se agregue a un solo lado separa las dos respuestas.

Mandar solo valores iguales a los guardados sigue corriendo el `UPDATE`, sin cambiar nada y moviendo
`updated_at`, como hoy: el criterio pide que se comporte igual.

### 3. `PreferenceUseCase` no avisa a Telegram

La sentencia solo desvincula el chat si `phoneChanged`, y `ProfileChanges.between` lo deja en `false` porque
una preferencia no toca el `phone`. `SavedProfile.unlinkedChatId` siempre llega en `null`, así que el caso de
uso usa `profile()` directamente, sin depender de `TelegramUnlinkPort`. Un `avisar` copiado sería una rama que
no puede ocurrir.

### 4. `usuarioNoActivo` se comparte, `conPlan` se repite

`UserUseCase.usuarioNoActivo()` pasa a ser `static` de paquete y `PreferenceUseCase` la llama: tiene que ser
el mismo 401 con el mismo texto. Descartado copiarla, porque dos copias de ese contrato se separan. `conPlan`
es una línea sobre `ResolvePlanPort`, así que se repite.

### 5. Los requests de Bruno siguen en `bruno/users/`

Se cambia la URL en cada archivo y solo se renombran los que quedarían con un nombre falso
(`modificar-perfil-solo-moneda` pasa a `preferencias-solo-moneda`). Conservan su `seq`.

Descartado: una carpeta `bruno/preferences/`. La colección corre en secuencia y estos requests encadenan estado
y tokens (`tokenPerfil`, `tokenIdioma`, `tokenFormatos`) con los que los rodean: `saldo-tras-cambiar-moneda`
depende de la moneda anterior y `idioma-tras-rechazo` del rechazo de antes. Moverlos obliga a duplicar los
registros de esos usuarios sin probar nada nuevo, y la ruta sigue siendo un subrecurso de `/users/me`.

Los parches mixtos que ya no aplican se reconvierten en vez de borrarse, para que cubran el contrato nuevo:
`modificar-perfil` manda los cuatro campos junto al perfil y comprueba que no cambian,
`modificar-perfil-moneda-y-celular-ajeno` pasa a `modificar-perfil-solo-preferencias` (400 en `body`) e
`idioma-celular-ajeno` pasa a `idioma-moneda-inactiva`, el parche rechazado que no renombra.

## Risks / Trade-offs

- **Riesgo ítem 3, el front deja de poder guardar preferencias.** Mientras FIN-256 no llegue a `dev`, el front
  recibe 400 al guardar una preferencia sola; junto a un campo del perfil se ignora sin error. → El epic lo
  aceptó: sin periodo de transición, y FIN-255 y FIN-256 se promueven juntas a `main`. Se destaca en el PR.
- **Riesgo ítem 4, el renombre y los parches simultáneos.** → Como `UserR2dbcAdapter` no cambia, el riesgo está
  en `ProfileChanges.between` y en leer antes de escribir. Lo cubren `PreferenceUseCaseTest`, los requests
  `idioma-*` y la sección *Parches simultáneos del perfil* de `docs/verificaciones-manuales.md`, con casos
  entre las dos rutas. El solape real solo lo prueba esa sección: la suite no tiene base y Bruno corre en
  secuencia.
- **Un valor inválido en el parche del perfil ya no se rechaza.** `{"firstName": "Otro", "language": "pt"}`
  responde 200 sin avisar. → Es lo que pide el contrato, y lo fija un escenario de la spec.

## Migration Plan

Sin datos ni `update/`. FIN-255 y FIN-256 se promueven juntas a `main`; revertir es revertir los commits de
las dos.
