package com.oscargabriel.financeapp.ia.domain.model;

import java.util.List;

/**
 * Lo que el modelo decidio hacer con un mensaje. Los argumentos viajan como texto, tal como los
 * escribio el modelo: el caso de uso los valida igual que el alta valida un cuerpo, porque el modelo
 * no pasa por ningun DTO.
 */
public sealed interface AssistantDecision {

    /** Uno o varios movimientos de un mismo mensaje, en el orden de las llamadas: se registran juntos (FIN-58). */
    record CrearMovimientos(List<CrearMovimiento> movimientos) implements AssistantDecision {
    }

    /**
     * Una llamada a crear_movimiento. fecha es un dia (YYYY-MM-DD) o null para "ahora". Los tres ultimos solo vienen en
     * los productos de un recibo (FIN-137): recibo es el numero del comprobante dentro del mensaje, totalRecibo el total
     * que muestra si se ve, y categoriaRecibo la categoria del recibo entero. Con ellos el caso de uso agrega el «Otros»
     * que falta para el total. cuentaDicha y cuentaDestinoDicha son las palabras con que el usuario nombro la cuenta y la
     * cuenta destino, copiadas tal cual (FIN-160): cuenta es el nombre de la lista que eligio el modelo, y el caso de uso
     * solo la acepta si lo dicho la nombra. cuotas es el numero de cuotas de un gasto de tarjeta, como lo dijo el modelo
     * (FIN-267), o null.
     */
    record CrearMovimiento(String tipo, String monto, String cuenta, String cuentaDestino, String categoria,
            String descripcion, String fecha, String recibo, String totalRecibo, String categoriaRecibo,
            String cuentaDicha, String cuentaDestinoDicha, String cuotas) {

        /** Un movimiento sin cuotas. */
        public CrearMovimiento(String tipo, String monto, String cuenta, String cuentaDestino, String categoria,
                String descripcion, String fecha, String recibo, String totalRecibo, String categoriaRecibo,
                String cuentaDicha, String cuentaDestinoDicha) {
            this(tipo, monto, cuenta, cuentaDestino, categoria, descripcion, fecha, recibo, totalRecibo,
                    categoriaRecibo, cuentaDicha, cuentaDestinoDicha, null);
        }

        /** Un movimiento que no sale de un recibo: la cuenta se nombro tal como esta en la lista. */
        public CrearMovimiento(String tipo, String monto, String cuenta, String cuentaDestino, String categoria,
                String descripcion, String fecha) {
            this(tipo, monto, cuenta, cuentaDestino, categoria, descripcion, fecha, null, null, null);
        }

        /** Un producto de un recibo sin lo dicho: la cuenta se nombro tal como esta en la lista. */
        public CrearMovimiento(String tipo, String monto, String cuenta, String cuentaDestino, String categoria,
                String descripcion, String fecha, String recibo, String totalRecibo, String categoriaRecibo) {
            this(tipo, monto, cuenta, cuentaDestino, categoria, descripcion, fecha, recibo, totalRecibo,
                    categoriaRecibo, cuenta, cuentaDestino);
        }
    }

    /** desde y hasta, los dos o ninguno; los filtros en null no filtran. */
    record ConsultarMovimientos(String desde, String hasta, String tipo, String categoria, String cuenta)
            implements AssistantDecision {
    }

    record ConsultarSaldo(String desde, String hasta) implements AssistantDecision {
    }

    /** El modelo respondio texto o pidio una funcion que no existe: no se hace nada. */
    record SinFuncion() implements AssistantDecision {
    }
}
