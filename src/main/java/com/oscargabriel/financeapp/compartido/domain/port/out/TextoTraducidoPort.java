package com.oscargabriel.financeapp.compartido.domain.port.out;

import java.util.List;
import java.util.Locale;

/**
 * Resuelve una clave de messages*.properties (errores, asistente, bot) en su texto, en el idioma
 * pedido. Una clave que no existe se devuelve tal cual: quien la pide nunca debe fallar por un texto.
 */
public interface TextoTraducidoPort {

    String texto(String clave, List<Object> argumentos, Locale idioma);
}
