---
trigger: model_decision
description: "Errores. Leer antes de leer o editar: src/main/java/**/domain/exceptions/**, src/main/java/**/adapter/in/web/**, src/main/resources/messages*.properties."
---
<!-- Espejo de .claude/rules/errores.md: al editar la regla en el repo, actualiza también esta copia en el mismo commit (sync.ps1 estado marca si difieren). -->

# Errores

Todos salen como `{"errors":[{code, description, field}]}`, producido por `WebExceptionHandler`
(`@ControllerAdvice` es servlet-only y aquí no aplica). Un tipo de excepción nuevo es un `case` en su
switch de patrones, **siempre antes del `default` y de su supertipo**: el switch no admite un subtipo
dominado. Los códigos viven en `ErrorCodes`, en SCREAMING_SNAKE_CASE por categoría.
Un texto de error es una clave `error.…` con su línea en `messages.properties` y
`messages_en.properties`; el dominio no arma frases, las resuelve `WebExceptionHandler` en el idioma de
la petición ([Idioma](../../docs/arquitectura.md#idioma)).

**El 401 de las cadenas de seguridad** lo escribe `UnauthenticatedEntryPoint`: si cambias el formato
de error, toca los dos. Nunca dice por qué falló la autenticación (el motivo va al log) y
`WWW-Authenticate` sale como el esquema pelado, sin `realm`; hay una instancia por cadena, por eso no
es un `@Component` ([El 401](../../docs/arquitectura.md#el-401)).

- **Los controladores parsean a mano** los path y query params (UUID, `YearMonth`): la conversión
  fallida de Spring sale como `JSON_PARSING_ERROR` sobre el body, engañoso para un parámetro de ruta.
- **La validación se lanza dentro de un `Flux.defer`**, para que un rango inválido sea una señal de
  error del Flux y no una excepción al ensamblar la cadena.
- **Validación de un cuerpo.** Lo que se decide mirando solo el cuerpo (formato y reglas cruzadas) va
  como anotaciones en el record de request de `adapter/in/web/dto/`: Bean Validation, o una
  constraint de clase si cruza campos (`@CamposDeCredito`), con cada error sobre su campo. Las propias
  viven en `dto/validation/` y las de formato aceptan vacío. El controlador recibe
  `@Valid @RequestBody`. Lo que necesita la base y la normalización (`trim`, `toLowerCase`) van en el
  caso de uso; los Command no se validan. Una lista como cuerpo lleva las constraints en el parámetro
  (`List<@NotNull @Valid …>`) y sus errores llegan con el índice (`[3].amount`). El orden de los
  errores no está garantizado: los tests comparan por contenido.
- Un cuerpo `multipart/form-data` se recibe como `Flux<PartEvent>`, sin `@Valid`: lo valida un lector
  propio en `adapter/in/web` ([Multipart](../../docs/arquitectura.md#multipart)).
