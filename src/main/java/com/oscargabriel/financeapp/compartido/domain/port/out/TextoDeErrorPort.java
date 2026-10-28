package com.oscargabriel.financeapp.compartido.domain.port.out;

import java.util.List;
import java.util.Locale;

/**
 * Resuelve la clave de un error en su texto, en el idioma pedido. Una clave que no existe se
 * devuelve tal cual: el manejador de errores nunca debe fallar por un texto.
 */
public interface TextoDeErrorPort {

    String texto(String clave, List<Object> argumentos, Locale idioma);
}
