package com.oscargabriel.financeapp.ia.infrastructure.adapter.out.assistant;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import com.oscargabriel.financeapp.ia.domain.model.AssistantDecision;

import tools.jackson.databind.JsonNode;

/**
 * Traduce las llamadas de funcion de una respuesta a la decision del dominio. La comparten Gemini y el stub, para que
 * Bruno ejerza la misma traduccion que produccion. Una funcion que no sea de las cuatro no hace nada.
 */
final class FuncionesDelAsistente {

    private static final String CREAR = "crear_movimiento";
    private static final String CORREGIR = "corregir_movimiento";
    private static final String CONFIRMAR = "confirmar_movimientos";
    private static final String DESCARTAR = "descartar_movimientos";

    private FuncionesDelAsistente() {
    }

    /** Una llamada tal como la devolvio el modelo. */
    record Llamada(String nombre, JsonNode args) {
    }

    static boolean existe(String nombre) {
        return switch (nombre) {
            case CREAR, CORREGIR, CONFIRMAR, DESCARTAR, "consultar_movimientos", "consultar_saldo" -> true;
            default -> false;
        };
    }

    /**
     * Si el modelo llamo crear_movimiento, todas esas llamadas en orden y nada mas (FIN-58); si no, todas las de
     * corregir_movimiento, confirmar_movimientos y descartar_movimientos, cada familia en orden y juntas en una sola
     * decision (FIN-269, FIN-270); si no, la primera llamada. Sin llamadas, no hay funcion.
     */
    static AssistantDecision decision(List<Llamada> llamadas) {
        List<AssistantDecision.CrearMovimiento> movimientos = llamadas.stream()
                .filter(llamada -> CREAR.equals(llamada.nombre()))
                .map(llamada -> movimiento(llamada.args()))
                .toList();
        if (!movimientos.isEmpty()) {
            return new AssistantDecision.CrearMovimientos(movimientos);
        }
        List<AssistantDecision.CorregirMovimiento> correcciones = llamadas.stream()
                .filter(llamada -> CORREGIR.equals(llamada.nombre()))
                .map(llamada -> correccion(llamada.args()))
                .toList();
        List<AssistantDecision.Seleccion> confirmaciones = selecciones(llamadas, CONFIRMAR);
        List<AssistantDecision.Seleccion> descartes = selecciones(llamadas, DESCARTAR);
        if (!correcciones.isEmpty() || !confirmaciones.isEmpty() || !descartes.isEmpty()) {
            return new AssistantDecision.ActuarSobreElGrupo(correcciones, confirmaciones, descartes);
        }
        return llamadas.isEmpty()
                ? new AssistantDecision.SinFuncion()
                : decision(llamadas.getFirst().nombre(), llamadas.getFirst().args());
    }

    private static AssistantDecision decision(String nombre, JsonNode args) {
        return switch (nombre) {
            case "consultar_movimientos" -> new AssistantDecision.ConsultarMovimientos(texto(args, "desde"),
                    texto(args, "hasta"), texto(args, "tipo"), texto(args, "categoria"), texto(args, "cuenta"));
            case "consultar_saldo" -> new AssistantDecision.ConsultarSaldo(texto(args, "desde"), texto(args, "hasta"));
            default -> new AssistantDecision.SinFuncion();
        };
    }

    static AssistantDecision.CrearMovimiento movimiento(JsonNode args) {
        return new AssistantDecision.CrearMovimiento(texto(args, "tipo"), texto(args, "monto"), texto(args, "cuenta"),
                texto(args, "cuenta_destino"), texto(args, "categoria"), texto(args, "descripcion"),
                texto(args, "fecha"), texto(args, "recibo"), texto(args, "total_recibo"),
                texto(args, "categoria_recibo"), texto(args, "cuenta_dicha"), texto(args, "cuenta_destino_dicha"),
                texto(args, "cuotas"));
    }

    static AssistantDecision.CorregirMovimiento correccion(JsonNode args) {
        return new AssistantDecision.CorregirMovimiento(texto(args, "numero"), texto(args, "cuenta"),
                texto(args, "cuenta_dicha"), texto(args, "categoria"), texto(args, "monto"),
                texto(args, "descripcion"), texto(args, "fecha"), texto(args, "cuotas"));
    }

    private static List<AssistantDecision.Seleccion> selecciones(List<Llamada> llamadas, String nombre) {
        return llamadas.stream()
                .filter(llamada -> nombre.equals(llamada.nombre()))
                .map(llamada -> seleccion(llamada.args()))
                .toList();
    }

    static AssistantDecision.Seleccion seleccion(JsonNode args) {
        return new AssistantDecision.Seleccion(numeros(args, "numeros"), numeros(args, "excepto"));
    }

    /** Un arreglo de numeros como textos; un numero suelto cuenta como lista de uno, y sin el campo, lista vacia. */
    static List<String> numeros(JsonNode args, String campo) {
        JsonNode valor = args.path(campo);
        if (valor.isMissingNode() || valor.isNull()) {
            return List.of();
        }
        if (valor.isArray()) {
            return valor.valueStream().map(FuncionesDelAsistente::texto).filter(Objects::nonNull).toList();
        }
        return List.of(texto(valor));
    }

    /** El camino inverso de movimiento: los argumentos con los nombres de funciones.json, sin los null (FIN-136). */
    static Map<String, String> argumentos(AssistantDecision.CrearMovimiento movimiento) {
        Map<String, String> args = new LinkedHashMap<>();
        poner(args, "tipo", movimiento.tipo());
        poner(args, "monto", movimiento.monto());
        poner(args, "cuenta", movimiento.cuenta());
        poner(args, "cuenta_destino", movimiento.cuentaDestino());
        poner(args, "cuenta_dicha", movimiento.cuentaDicha());
        poner(args, "cuenta_destino_dicha", movimiento.cuentaDestinoDicha());
        poner(args, "categoria", movimiento.categoria());
        poner(args, "descripcion", movimiento.descripcion());
        poner(args, "fecha", movimiento.fecha());
        poner(args, "recibo", movimiento.recibo());
        poner(args, "total_recibo", movimiento.totalRecibo());
        poner(args, "categoria_recibo", movimiento.categoriaRecibo());
        poner(args, "cuotas", movimiento.cuotas());
        return args;
    }

    private static void poner(Map<String, String> args, String campo, String valor) {
        if (valor != null) {
            args.put(campo, valor);
        }
    }

    /** Un numero sale en notacion plana: el modelo manda 20000 y el caso de uso lo parsea igual que un texto. */
    private static String texto(JsonNode args, String campo) {
        return texto(args.path(campo));
    }

    private static String texto(JsonNode valor) {
        if (valor.isMissingNode() || valor.isNull()) {
            return null;
        }
        return valor.isNumber() ? valor.decimalValue().toPlainString() : valor.asString();
    }
}
