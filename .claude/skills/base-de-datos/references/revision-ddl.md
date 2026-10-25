# Revisión de un DDL

Para el script propio antes de mostrarlo y para el ajeno al revisarlo. Lo que el motor resuelve
distinto está en `<motor>/convenciones.md`. Lo que falte y no se pidió se señala en el resumen,
no se agrega.

## Nombres y documentación

- [ ] Cada nombre sigue `naming.md` (o la convención del proyecto) y cabe en el límite del motor.
- [ ] La tabla lleva comentario: qué es, su PK, sus relaciones, para qué existe.
- [ ] Las columnas llevan comentario; como mínimo las que tienen unidades, valores de catálogo o
      un origen no obvio. Si el proyecto exige comentar todas, todas, incluidas las de auditoría.
- [ ] Un constraint o índice cuyo nombre reconoce la aplicación tiene ese aviso junto al DDL.

## Tipos y restricciones

- [ ] Montos en decimal fijo con la escala que el negocio necesita; nada de coma flotante.
- [ ] Tiempo con la semántica correcta: instante (con zona) o fecha calendario. Mezclarlos corre
      los cortes de día o de mes.
- [ ] `NOT NULL` explícito en lo obligatorio; los defaults, donde el motor puede ponerlos.
- [ ] Dominios cerrados (estados, tipos) con `CHECK`; valores de negocio, no códigos mágicos.
- [ ] Un `CHECK` no depende de la hora actual ni de otras filas: el motor lo evalúa solo al
      escribir la fila, y lo que era válido al insertar puede dejar de serlo. Esa regla va en la
      aplicación o en un trigger.

## Claves y relaciones

- [ ] Toda tabla tiene PK. Si se genera en la base o en la aplicación, está decidido y escrito.
- [ ] El `ON DELETE` de cada FK es deliberado (`CASCADE`, `RESTRICT`, `SET NULL`), no el default
      por omisión.
- [ ] Las columnas FK tienen índice o se señala que falta: ningún motor de los cubiertos lo crea
      solo, y sin él borrar o actualizar la fila padre recorre la tabla hija.
- [ ] Con borrado lógico, la unicidad aplica solo a las filas vivas (índice parcial en PostgreSQL,
      índice por función en Oracle); si no, borrar no libera el valor.

## Cambios sobre una tabla con datos

- [ ] Un constraint nuevo (único, `CHECK`, `NOT NULL`) sanea antes los datos que lo violarían, en
      el mismo script, y la cabecera dice qué datos cambia y con qué criterio. Si no, el script
      pasa en local y falla en el ambiente con datos reales.
- [ ] Las operaciones que bloquean o reescriben una tabla grande (índice nuevo, cambio de tipo,
      `NOT NULL` sobre columna existente) están identificadas y tienen la variante del motor que
      bloquea menos, o se avisa del bloqueo.
- [ ] Lo destructivo (`DROP COLUMN`, estrechar un tipo, `UPDATE`/`DELETE` masivo) dice en la
      cabecera que el rollback no devuelve los datos, y hay respaldo previo.

## Consultas y rendimiento

- [ ] Una consulta o cursor nuevo sobre una tabla de más de ~1.000.000 de filas nombra el índice
      que usa. Con igualdad sobre el prefijo del índice, el `ORDER BY` sigue las columnas de ese
      mismo índice: si coincide con otro, el optimizador puede preferir recorrer ese otro entero.
- [ ] Esa consulta se mide antes de darla por buena. Si el plan no es visible, la medición es la
      única evidencia; y con binds el plan puede diferir del que sale con literales, así que se
      mide como la ejecutará la aplicación.

## Seguridad y privilegios

- [ ] SQL dinámico con binds; identificadores dinámicos saneados.
- [ ] Grants solo a los roles consumidores y solo los privilegios que usan; sin `GRANT ALL`.
      `DELETE` solo donde un proceso lo necesita (p. ej. el job que limpia un log).
- [ ] Código con privilegios del dueño revisado si recibe entrada externa.
- [ ] Sin credenciales en el script.

## Entrega

- [ ] Hay rollback, en orden inverso de dependencias.
- [ ] Hay validación (`<motor>/validacion.md`).
- [ ] El orden de ejecución respeta dependencias: secuencias y tipos antes que las tablas, las
      tablas en el orden de sus FK, especificación antes que cuerpo, triggers y jobs al final.
- [ ] La cabecera dice si va antes o después del despliegue de la aplicación que lo usa.
