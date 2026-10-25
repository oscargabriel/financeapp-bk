# Stub del modelo

Un adaptador del mismo puerto que no sale a la red y decide a partir del texto del mensaje. Sirve
para ejercer **todo lo que va después del modelo** (validación, resolución, el alta contra la base,
las consultas, los rechazos) desde una colección de API o un E2E, sin clave real ni cuota.

## Imposible en producción

```java
@Component
@Profile("!prod")
@ConditionalOnProperty(name = "llm.proveedor", havingValue = "stub")
@RequiredArgsConstructor
public class StubModeloAdapter implements ModeloPort {
    ...
}
```

- El adaptador real se activa solo con `llm.proveedor=gemini` (o el proveedor que sea); el stub,
  solo con `stub` **y** fuera de `prod`.
- Con el perfil `prod` y `llm.proveedor=stub` no existe ninguno de los dos: el contexto falla al
  arrancar porque el caso de uso pide un `ModeloPort`. Un despliegue fallido es mejor que un
  asistente de mentira en producción.
- El proveedor por defecto (`${LLM_PROVEEDOR:gemini}`) es el real: el stub se pide a sabiendas.
- Un test lo fija (`configuracion.md`, *Tests de arranque*).

## El lenguaje del stub

Una llamada por línea, como las varias partes `functionCall` del proveedor:

```
crear_pedido {"producto":"Café","cantidad":2,"cliente":"Cliente Norte"}
crear_pedido {"producto":"Pan","cantidad":1,"cliente":"Cliente Norte"}
```

- `<función> <json de argumentos>`; el JSON puede seguir en las líneas siguientes.
- Un texto que no empieza por una función conocida es una respuesta sin función.
- La traducción a decisiones la hace el **mismo traductor** que el adaptador real
  (`function-calling.md`), así que la colección prueba la traducción de producción.
- Si hay aclaraciones pendientes, un comando propio (`completar {"cliente":"Cliente Sur"}`) simula
  lo que el modelo hace con ellas: repite lo pendiente con esos campos sobrescritos. No es una
  función del modelo y va sola.
- **No mira los archivos**: con un archivo y sin texto, no hay función. Lo que el modelo real hace
  con una imagen o un audio se cubre en la verificación manual (`evals.md`).

```java
@Override
public Mono<Decision> interpretar(Mensaje mensaje, Contexto contexto) {
    if (mensaje.texto() == null) {
        return Mono.just(new Decision.SinFuncion());
    }
    return Mono.fromCallable(() -> Funciones.decision(llamadas(mensaje.texto().strip())))
            .onErrorMap(e -> new ModeloException(FallaModelo.RESPUESTA_INVALIDA));
}
```

Un JSON mal escrito en la colección se comporta como una respuesta ilegible del modelo real: la misma
falla, el mismo código.

## Arrancar con el stub

El script que corre la colección de API levanta la app con `LLM_PROVEEDOR=stub` y valores ficticios
para la clave y el modelo (siguen siendo obligatorios: `configuracion.md`). El script lo dice en su
cabecera, para que nadie lo copie a un despliegue.

## Qué no cubre

- El JSON que el adaptador real envía y recibe: eso lo cubren los tests del adaptador con un servidor
  HTTP falso (`tests.md`).
- Lo que el modelo real decide con un texto ambiguo, una imagen o un audio: verificación manual.

Descartado: un servidor falso del proveedor levantado por el script de la colección. Prueba el JSON
del cliente, que ya prueban los tests del adaptador, y agrega un proceso más que levantar y apagar.
