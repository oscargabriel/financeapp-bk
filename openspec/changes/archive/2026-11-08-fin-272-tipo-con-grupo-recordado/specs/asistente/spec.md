## ADDED Requirements

### Requirement: Las llamadas del modelo cumplen su declaración
La petición al modelo SHALL pedir que toda llamada a función cumpla su declaración: los campos
obligatorios, los valores de un `enum` y los tipos. El modelo SHALL poder seguir respondiendo sin llamar
ninguna función, y entonces la respuesta sigue siendo la de un mensaje que el asistente no puede atender.

#### Scenario: La petición pide llamadas validadas
- **WHEN** el asistente arma la petición al modelo, con o sin grupo recordado
- **THEN** pide el modo de llamadas validadas, no el automático

#### Scenario: Un mensaje que no es de finanzas
- **WHEN** con Gemini, el usuario manda un saludo
- **THEN** la respuesta es `UNSUPPORTED` y no se registra nada

### Requirement: Registrar con un grupo recordado
Con un grupo recordado, un mensaje que describe gastos nuevos con su monto y su cuenta SHALL registrarse
igual que sin grupo: un gasto por cada uno, en un grupo nuevo, sin pedir el tipo ni cambiar el nombre de
la categoría deducida. La sección del grupo SHALL NOT traer ejemplos que nombren una categoría.

#### Scenario: Tres gastos con un grupo recordado, con el modelo real
- **WHEN** con Gemini y un grupo recordado, el usuario manda «almuerzo 20 mil, taxi 15 mil y mercado 50 mil, todos en efectivo» 20 veces seguidas, cada una con el grupo del registro anterior
- **THEN** las 20 respuestas son `CREATE_TRANSACTION` con tres gastos en Efectivo, en Restaurantes, Transporte y Mercado, y ninguna es `NEEDS_CLARIFICATION`

#### Scenario: Corregir y descartar en un mismo mensaje, con el modelo real
- **WHEN** con Gemini, tras registrar dos gastos, el usuario dice «el 2 en Mercado y descarta el 1»
- **THEN** la respuesta es `UPDATE_TRANSACTIONS`: el 2 en Mercado y pendiente, y el 1 descartado

#### Scenario: La sección del grupo sin ejemplos de categoría
- **WHEN** el asistente arma la instrucción con un grupo recordado
- **THEN** la sección del grupo dice cómo confirmar, descartar y corregir, sin el ejemplo «el 2 en Mercado y guarda todos»
