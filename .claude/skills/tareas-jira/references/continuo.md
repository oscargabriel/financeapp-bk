# Modo continuo: varias tareas seguidas en una sesión

Es la excepción del paso 4 de `proponer.md` («propón e implementa sin parar») extendida a una lista
de tareas: la propuesta de cada una se muestra y no espera aprobado. Reusa los pasos de
`proponer.md`, `aplicar.md` y `entregar.md`; aquí solo está lo que cambia. El flujo por defecto
sigue siendo una tarea a la vez, con su aprobado, su corte y su espera al final.

## Entrada

Solo con palabras del usuario que lo pidan: «implementa en continuo FIN-a, FIN-b…», «todas
seguidas», «una tras otra», «sin parar». La sesión no lo ofrece ni pregunta el ritmo, y un «sí» a
una opción que ella propuso no cuenta. «Ejecuta todos» y «aplica todo» piden el trabajo, no el
modo: van por el flujo normal (*Un encargo que llega suelto* de `proponer.md`). En el lote de
FIN-285 a FIN-306 las dos sesiones lo ofrecieron como opción recomendada y cada una lo llevó
distinto: una paró en las tareas con contrato y la otra en ninguna.

## Alcance

Las claves que nombró el usuario, o los issues en `Por hacer` del lote que nombró
(`labels = "lote-AAAA-MM-DD-bk"`), con componente `Backend` y en el orden de sus enlaces `Blocks`.
No toma issues en `pendiente` ni bloqueados por uno en `pendiente`: se nombran al decir la lista.

## Sesión propia

Empieza en una sesión nueva. Si el pedido llega en la sesión que hizo una revisión o creó el lote,
la respuesta es la línea de corte:

> Abre una sesión nueva (`/clear`) y escribe `implementa en continuo FIN-a, FIN-b…`.

Las dos sesiones de aquel lote tomaron la primera tarea con 263k y 296k de contexto heredados de la
revisión; el flujo normal arranca la implementación con 60-80k.

## Antes de la primera tarea

Se dice en chat la lista y el orden, con lo que quedó fuera y por qué, y se hace la comprobación de
`dev` de *2. Tomar* (`git rev-list --count origin/dev..dev`). Es la única pregunta previsible: se
hace aquí y no a mitad del lote. Si los commits van en el PR, `rama-tarea.ps1` va con `-ConLocales`
en la primera tarea. Si la sesión retoma tras un corte (un límite de uso, una
interrupción) sin haber dicho la lista, la dice al retomar, antes de seguir: las dos primeras
corridas arrancaron cortadas, retomaron con «continua» y ninguna la dijo.

## Por tarea

1. Pasos 1 a 3 de `proponer.md`: leer el issue y su epic, revisar dependencias y componente, tomar,
   crear la rama y proponer. Un issue que el paso 1 manda no tomar se deja como dice ese paso, se
   anota para el **Pendiente para ti** y la sesión sigue con el siguiente que no dependa de él.
2. El resumen del paso 4 va en chat con forma fija, justo antes de lanzar el primer tramo, y **no
   se espera el aprobado**:

   > **FIN-n**: qué hace, en una línea.
   > Decisiones de diseño: las que tomó el change, o «ninguna».
   > Fuera de alcance: «<lo que deja fuera>. <destino>» por cada cosa, con la clave del issue, el epic o «Descartado al proponer: <motivo>» (paso 4 de `proponer.md`); o «nada».
   > `openspec/changes/fin-<n>-<slug>/`

   Lo que el paso 4 pide decir en línea aparte (el modelo o el contrato aplicados sin cambios,
   `skip_specs` con su motivo) va en la de decisiones. Lo aclarado queda escrito en los artefactos
   (paso 3.3), y no hay corte entre proponer e implementar. En la primera corrida (FIN-286,
   FIN-292, FIN-299 y FIN-301) las cuatro tareas pasaron de escribir los artefactos a lanzar el
   aplicador sin resumen.
3. Pasos 5 a 7 de `aplicar.md`, con *Revisar antes de archivar* sin cambios, y la entrega de
   `entregar.md` (pasos 8 y 9).

## Entre tareas

Cada tarea cierra con su entrega completa y, en chat, una línea con el issue y el PR; la sesión
toma la siguiente. Los bloques **Desvíos** y **Pendiente para ti** de *En chat* (`entregar.md`) no
salen por tarea: se acumulan y salen una sola vez, al final o al parar, con lo de todas. La
*Validación del lote* se evalúa ahí.

## Paradas

- Una decisión nueva que el issue no resuelve, también un caso del mismo mecanismo (paso 10 de
  `aplicar.md`).
- Una verificación que no se puede obtener.
- Que el usuario diga que pare.

Al parar se dice qué quedó sin tomar. Una duda que tiene una salida conservadora no para: se toma
esa salida y se anota en el **Pendiente para ti**.

## Cierre

Con la última tarea, *En chat* de `entregar.md`: una línea por tarea con su issue y su PR, los
**Desvíos** y el **Pendiente para ti** acumulados, cada viñeta con su clave, y la última línea,
con las claves entregadas. Lo que venga después de la lista va en una sesión nueva.

El **Pendiente para ti**, aquí o al parar, lleva por cada tarea una viñeta «FIN-n. Decisiones
tomadas sin tu aprobado: …», o «ninguna»: las de diseño del resumen del paso 2, lo que ese resumen
dejó fuera como «Descartado al proponer» y las salidas conservadoras de *Paradas*. Es lo que el usuario lee de una propuesta que no aprobó, así que el
bloque sale siempre, sin `Sin pendientes.`.
