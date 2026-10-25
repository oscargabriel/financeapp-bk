package com.oscargabriel.financeapp.ia.application.usecase;

import java.text.Normalizer;
import java.util.Arrays;
import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

/** Busca un elemento del usuario por el nombre que escribio el modelo (design.md de FA-77, decision 3). */
final class ResolutorDeNombres<T> {

    sealed interface Resultado<T> {
    }

    record Unico<T>(T valor) implements Resultado<T> {
    }

    record Ninguno<T>() implements Resultado<T> {
    }

    record Varios<T>() implements Resultado<T> {
    }

    /** `cuenta` y `tarjeta` no van: son parte del nombre de muchas cuentas. */
    private static final Set<String> PALABRAS_VACIAS = Set.of("el", "la", "los", "las", "lo", "un", "una", "mi",
            "mis", "tu", "tus", "su", "sus", "de", "del", "con", "en", "por", "desde", "a", "al", "y");

    private final List<T> elementos;
    private final Function<T, String> nombre;

    ResolutorDeNombres(Collection<T> elementos, Function<T, String> nombre) {
        this.elementos = List.copyOf(elementos);
        this.nombre = nombre;
    }

    /** Sin coincidencias parciales: elegir «Tarjeta Débito» por «tarjeta» seria adivinar. */
    Resultado<T> buscar(String buscado) {
        if (buscado == null) {
            return new Ninguno<>();
        }
        String clave = normalizar(buscado);
        List<T> coincidencias = elementos.stream().filter(e -> normalizar(nombre.apply(e)).equals(clave)).toList();
        return switch (coincidencias.size()) {
            case 0 -> new Ninguno<>();
            case 1 -> new Unico<>(coincidencias.getFirst());
            default -> new Varios<>();
        };
    }

    /**
     * Los elementos que lo dicho por el usuario nombra (design.md de FIN-160): el nombre igual, o si no
     * las palabras de uno contenidas en las del otro. Solo verifica; no elige por coincidencia parcial
     * cuando el modelo no mando nombre.
     */
    Resultado<T> nombrado(String dicho) {
        if (dicho == null) {
            return new Ninguno<>();
        }
        String clave = normalizar(dicho);
        List<T> iguales = elementos.stream().filter(e -> normalizar(nombre.apply(e)).equals(clave)).toList();
        if (iguales.size() == 1) {
            return new Unico<>(iguales.getFirst());
        }
        Set<String> palabrasDichas = palabras(clave);
        if (iguales.size() > 1 || palabrasDichas.isEmpty()) {
            return iguales.isEmpty() ? new Ninguno<>() : new Varios<>();
        }
        List<T> contenidas = elementos.stream().filter(e -> {
            Set<String> palabrasDelNombre = palabras(normalizar(nombre.apply(e)));
            return !palabrasDelNombre.isEmpty()
                    && (palabrasDelNombre.containsAll(palabrasDichas) || palabrasDichas.containsAll(palabrasDelNombre));
        }).toList();
        return switch (contenidas.size()) {
            case 0 -> new Ninguno<>();
            case 1 -> new Unico<>(contenidas.getFirst());
            default -> new Varios<>();
        };
    }

    private static Set<String> palabras(String normalizado) {
        return Arrays.stream(normalizado.split("[^\\p{L}\\p{N}]+"))
                .filter(p -> !p.isEmpty() && !PALABRAS_VACIAS.contains(p))
                .collect(Collectors.toSet());
    }

    private static String normalizar(String texto) {
        return Normalizer.normalize(texto.strip(), Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "")
                .toLowerCase(Locale.ROOT);
    }
}
