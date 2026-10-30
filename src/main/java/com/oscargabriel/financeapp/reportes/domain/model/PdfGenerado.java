package com.oscargabriel.financeapp.reportes.domain.model;

/** Un PDF listo para entregar: su contenido y el nombre con que se descarga. */
public record PdfGenerado(String nombreDeArchivo, byte[] contenido) {
}
