# Tasks

Catálogo de esta implementación:

- `core/domain/model/ProfileChanges`, record en este orden: `String email`, `String firstName`,
  `boolean lastNameChanged`, `String lastName`, `boolean phoneChanged`, `String phone`,
  `String baseCurrencyCode`, `String timezone`, `Language language`, `DateFormat dateFormat`,
  `NumberFormat numberFormat`. Un campo en `null` no cambia, salvo `lastName` y `phone`, que los deciden
  sus booleanos (`null` con el booleano en `true` es borrar).
- `static ProfileChanges between(UserProfile actual, UserProfile nuevo)`: cada campo va solo si difiere,
  comparado con `Objects.equals`.
- `UserRepositoryPort.updateProfile(UUID id, ProfileChanges changes)`, sin `renameFallbacks`.

**Bruno sin requests nuevos:** el contrato no cambia y `bruno/` corre en secuencia.
`bruno/users/formatos-solo-fecha.yml`, `formatos-solo-numeros.yml`,
`modificar-perfil-borrar-opcionales.yml` y `idioma-*`, más `bruno/telegram/`, ya ejercen la sentencia
nueva con cada campo y son los que detectan un error en ella. Sin cambios en `bruno-personal/`.

## 1. Guardar solo lo que cambia

Skills: `java-architect`.

- [x] 1.1 Crear `ProfileChangesTest` en el paquete de `core/domain/model`, con el test primero: `sinDiferenciasTodoQuedaSinCambio`; un test por cada campo que cambia solo (`email`, `firstName`, `baseCurrencyCode`, `timezone`, `language`, `dateFormat`, `numberFormat`); `borrarElApellidoLoMarcaConValorNull` y `borrarElCelularLoMarcaConValorNull`; `cambiarElCelularTraeBooleanoYValor`; `elMismoValorDelApellidoOElCelularNoLoMarca`. Crear `ProfileChanges` con `between`. Se verifica con `.\gradlew.bat test --tests "*ProfileChangesTest*"`.
- [x] 1.2 `UserUseCaseTest`, con el test primero (criterios 1 y 2). `perfilGuardado` pasa a `ArgumentCaptor<ProfileChanges>` y `guardado()` a `verify(usuarios).updateProfile(eq(UserMother.ID), perfilGuardado.capture())`. Todos los `updateProfile(any(), anyBoolean())` y `eq(...)` pasan a `updateProfile(any(), any())`. El stub de `actualizacionPosible` (`:475`) devuelve `new SavedProfile(UserMother.unPerfil(), null)`, y su `findActiveProfile` queda igual. Tests nuevos: `dosParchesDesdeLaMismaLecturaSoloLlevanSuFormato` (dos `update` con `formatos("iso", null)` y `formatos(null, "comma-dot")` sobre la misma lectura; con `times(2)` y `getAllValues()`, cada uno lleva su campo y el otro en `null`); `borrarElApellidoNoLlevaLosDemasCampos`. El correo igual al leído ya lo cubre `elMismoCorreoEnOtraCajaNoExigeLaClave`, adaptado en 1.3. Se verifica con `.\gradlew.bat test --tests "*UserUseCaseTest*"`.
- [x] 1.3 Adaptar las aserciones de `UserUseCaseTest`, que pasan a leer la diferencia. Fallan por el motivo correcto hasta 1.4. `:144`: `firstName` `Ana Maria`, `phone` `+573109876543`, `phoneChanged` y `timezone` `Europe/Madrid`; el resto, sin cambio. `:159`: se quita la línea, porque `ProfileChanges` no lleva `telegramLinked`, y se deja la aserción de `:156`, que sigue leyendo lo que devuelve la base. `:231-233`: `lastNameChanged` y `phoneChanged` en `true` con valor `null`, y `firstName` `null`. `:326`: `email` `null`. `:401`: `baseCurrencyCode` `null`. `:510` y `:522`: `language` `null`. `:533` y `:547`: solo su formato; el de `:547` pasa `unPerfilConFormatos` con `numberFormat` `COMMA_DOT` a `DOT_COMMA`. `:498-499`: `language` `EN`. `:573-576`: `language` `EN`, y `dateFormat` y `numberFormat` en `null`. `:587`: `cambiarUnFormatoNoRenombraLasCategorias` comprueba `language` `null`. `losFormatosSeGuardanEnMinusculas` (`:557-560`) lee `guardado()`. Las demás (`:255`, `:314`, `:375`, `:390`) conservan su valor. Se verifica con la misma corrida de 1.2.
- [x] 1.4 `UserRepositoryPort.updateProfile`: nueva firma y javadoc (`:54-62`), que diga que solo escribe lo que `changes` trae y que el renombre corre cuando trae `language`, en la misma transacción. `UserUseCase.update` (`:69-85`): quitar `otroIdioma` (`:75`) y llamar `usuarios.updateProfile(userId, ProfileChanges.between(actual, nuevo))` (`:81`); `aplicar`, `monedaActiva`, `autorizarCorreo` y `tasaDeHoy` y su orden no se tocan (criterio 3). Se verifica con 1.1 y 1.2 en verde, y con el resto de `UserUseCaseTest`, que prueba el orden de las validaciones y el aviso de Telegram.
- [x] 1.5 `UserR2dbcAdapter`. `ACTUALIZAR_PERFIL` (`:152-167`): `email`, `first_name`, `base_currency_code`, `timezone`, `language`, `date_format` y `number_format` con `COALESCE(:param, columna)`; `last_name = CASE WHEN :lastNameChanged THEN :lastName ELSE last_name END`, y `phone` igual con `:phoneChanged`; `telegram_chat_id = CASE WHEN :phoneChanged AND phone IS DISTINCT FROM :phone THEN NULL ELSE telegram_chat_id END`. Ajustar su comentario. `updateProfile` (`:337-357`): recibir `(UUID id, ProfileChanges changes)`, `bindOpcional` para todo lo que puede ir en `null` (con `.code()` si no es `null`), `bind` de los dos booleanos, y transacción con `renombrarRespaldo` solo si `changes.language() != null`. `renombrarRespaldo` (`:359-365`) recibe `(UUID id, Language language)`. Se verifica con `.\gradlew.bat test` y `verificar-bruno.ps1 -RecargarDatos -Objetivo users` en verde (los `*R2dbcAdapter` no tienen test de suite).
- [x] 1.6 `docs/api/usuarios.md`, `PATCH /api/users/me`, tras el punto *Ausente o `null` es "no cambia"* (`:99-100`): agregar que dos parches que se solapan guardan los dos si tocan campos distintos, que sobre un mismo campo queda el último, y que cada respuesta muestra la fila tal como quedó con ese parche. Sin cambios en `contrato-api.md`: la forma no cambia. Se verifica contrastando con la delta de `usuarios`.

## 2. Verificación del solape

- [x] 2.1 `docs/verificaciones-manuales.md`, al final: sección *Parches simultáneos del perfil*, con el formato de *El bot en inglés con los stubs*. **Correr al tocar `ACTUALIZAR_PERFIL` o `UserUseCase.update`.** Usa `dev@financeapp.local` (`claveDePrueba123`) y la app en el 8081 con `servidores.ps1 -Levantar TELEGRAM_PROVEEDOR=stub`. Primero guarda los valores de `dev@` (`phone`, `language`, formatos, `timezone`, `last_name`, `first_name`, `telegram_chat_id`). Cada caso: una sesión de `psql` con `BEGIN; SELECT 1 FROM finance.users WHERE email = 'dev@financeapp.local' FOR UPDATE; SELECT pg_sleep(4); SELECT count(*) FROM pg_stat_activity WHERE wait_event_type = 'Lock' AND query LIKE 'UPDATE finance.users%'; COMMIT;`, en segundo plano, y durante la espera los dos parches en paralelo; la cuenta tiene que dar 2 (o el caso no se solapó y no vale). Una tabla con caso y esperado, uno por cada escenario de la delta salvo *Dos valores para el mismo campo*, que no dice cuál gana; en el del aviso, se busca en `build/servidores/back.log`. Al final restaura los valores de `dev@` y detiene la app con `servidores.ps1 -Detener`. Se verifica con 3.3.

## 3. Verificación

- [x] 3.1 Correr `gradlew build`: suite y cobertura en verde, con los conteos reales.
- [x] 3.2 Correr la colección completa con `verificar-bruno.ps1 -RecargarDatos`, en verde y con los conteos reales.
- [x] 3.3 Con 3.1 y 3.2 en verde, correr con el `probador` la sección de 2.1 (criterios 1 y 2 con solape real, y criterio 3 en los casos de idioma y celular). Reporta la cuenta de `pg_stat_activity` y el resultado de cada caso.

## Workflow follow-up

- Archivar el change en la misma rama de la tarea y abrir el PR a `dev`.
