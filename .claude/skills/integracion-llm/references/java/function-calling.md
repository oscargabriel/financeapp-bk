# Function calling: traducir, validar y resolver

El modelo elige una función y escribe sus argumentos. Ese es todo su aporte: **nombres y valores**.
Quién es el usuario sale del token; qué existe sale de la base; si el formato es válido lo decide el
caso de uso.

## Las funciones

`src/main/resources/modelo/funciones.json`, con las declaraciones tal como las espera el proveedor
(`proveedores.md`). Reglas de redacción en `prompts.md`. Un test del adaptador fija que la petición
lleva exactamente esas funciones, en ese orden, y los campos opcionales que importan.

## El traductor compartido

Una clase del paquete del adaptador que convierte llamadas en decisiones del dominio. **La usan el
adaptador real y el stub**: así una colección de API o un E2E con el stub ejerce la misma traducción
que producción.

```java
final class Funciones {

    private static final String CREAR = "crear_pedido";

    record Llamada(String nombre, JsonNode args) {
    }

    static boolean existe(String nombre) {
        return switch (nombre) {
            case CREAR, "consultar_pedidos" -> true;
            default -> false;
        };
    }

    /** Si hubo crear_pedido, todas esas llamadas en orden y nada más; si no, la primera. */
    static Decision decision(List<Llamada> llamadas) {
        List<Decision.CrearPedido> pedidos = llamadas.stream()
                .filter(l -> CREAR.equals(l.nombre()))
                .map(l -> new Decision.CrearPedido(texto(l.args(), "producto"),
                        texto(l.args(), "cantidad"), texto(l.args(), "cliente")))
                .toList();
        if (!pedidos.isEmpty()) {
            return new Decision.CrearPedidos(pedidos);
        }
        if (llamadas.isEmpty()) {
            return new Decision.SinFuncion();
        }
        Llamada primera = llamadas.getFirst();
        return switch (primera.nombre()) {
            case "consultar_pedidos" -> new Decision.ConsultarPedidos(
                    texto(primera.args(), "desde"), texto(primera.args(), "hasta"));
            default -> new Decision.SinFuncion();
        };
    }

    /** Un número sale en notación plana: el modelo manda 20000 o "20000" y el caso de uso parsea igual. */
    private static String texto(JsonNode args, String campo) {
        JsonNode valor = args.path(campo);
        if (valor.isMissingNode() || valor.isNull()) {
            return null;
        }
        return valor.isNumber() ? valor.decimalValue().toPlainString() : valor.asString();
    }
}
```

- **Todo llega como texto** a la decisión. El modelo no pasa por ningún DTO ni por Bean Validation:
  el caso de uso parsea y valida, con los mismos límites que el endpoint normal valida en su DTO.
- **`decimalValue().toPlainString()`**: `asString()` de un número grande puede salir en notación
  científica, y `doubleValue()` pierde precisión en montos.
- Función desconocida → `SinFuncion`, igual que ninguna llamada. Con modo `AUTO`, «no soportado» es
  lo que pasa cuando no hay función válida, sin depender de que el modelo coopere.
- Respuesta bloqueada (sin candidatos) → también `SinFuncion`, salvo que la UX distinga el bloqueo
  (`errores.md`).

## Validar en el caso de uso

Lo que en el endpoint normal valida el DTO, aquí lo valida el caso de uso, antes de armar el comando:
cantidad positiva y con escala válida, texto no vacío y con longitud máxima, fecha `AAAA-MM-DD`, enum
conocido. Un error de formato **no es un 400**: el cuerpo del cliente era válido; lo que falló fue la
interpretación. Se responde 200 con un resultado `NECESITA_ACLARACION` y mensajes propios.

Fechas: la que manda el modelo es un día. Si falta o es hoy, se usa el instante de la petición; si es
otro día, una hora fija de ese día en la zona de la app, para que ningún corte de zona lo mueva.

## Resolver contra los datos del usuario

```java
/** Sin coincidencias parciales: elegir «Cliente Norte» por «norte» sería adivinar. */
static <T> Resultado<T> buscar(List<T> delUsuario, Function<T, String> nombre, String buscado) {
    if (buscado == null) {
        return new Ninguno<>();
    }
    String clave = normalizar(buscado);
    List<T> coinciden = delUsuario.stream().filter(e -> normalizar(nombre.apply(e)).equals(clave)).toList();
    return switch (coinciden.size()) {
        case 0 -> new Ninguno<>();
        case 1 -> new Unico<>(coinciden.getFirst());
        default -> new Varios<>();
    };
}

static String normalizar(String texto) {
    return Normalizer.normalize(texto.strip(), Normalizer.Form.NFD)
            .replaceAll("\\p{M}", "")
            .toLowerCase(Locale.ROOT);
}
```

- `delUsuario` sale de una consulta **filtrada por el id del token**. El modelo nunca ve ni devuelve
  ids, así que no puede apuntar a un registro ajeno.
- Ninguno o varios → no se ejecuta nada y se responde `NECESITA_ACLARACION` con la lista de nombres
  válidos.
- En una consulta, un filtro que no se resuelve también pide aclarar. **No se ignora**: un filtro
  descartado en silencio da totales que el usuario lee como suyos.
- Si la acción tiene efecto (un alta), que entre en un estado que el usuario confirma (pendiente,
  borrador) y no directamente confirmada: lo peor que puede hacer un modelo equivocado es una
  propuesta que el usuario rechaza.

## Aclaración pendiente

Si se pidió aclarar un alta, se guarda lo entendido (las decisiones, no el texto) por usuario y
canal, con vencimiento por configuración (mayor que cero, validado al arrancar). En el mensaje
siguiente va al final de la instrucción como datos (`prompts.md`), serializado con el **camino
inverso del traductor** (decisión → argumentos con los nombres de `funciones.json`, sin los nulos),
para que el modelo repita la llamada en la misma forma. Al resolverse o vencer, se borra.

## La respuesta al usuario

Plantillas fijas del caso de uso por resultado (`CREADO`, `CONSULTA`, `NECESITA_ACLARACION`,
`NO_SOPORTADO`). Los objetos del resultado son los mismos DTO que usa el resto del API, para que el
front no aprenda dos formas del mismo dato. El texto del modelo nunca llega a la respuesta.
