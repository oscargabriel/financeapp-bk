package com.oscargabriel.financeapp.core.application.usecase;

import java.text.Normalizer;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.regex.Pattern;

import com.oscargabriel.financeapp.core.domain.model.Category;

/**
 * La categoria con que llega el pendiente de quien debe (FIN-155): la suya cuyo nombre es igual al de la categoria de
 * quien pago, sin distinguir mayusculas ni tildes. Con varias, la que coincide tambien en las tildes; sin ninguna asi,
 * null. Solo decide entre las categorias que recibe: que sean vivas y de gasto lo filtra la consulta que las trae.
 */
final class CategoriaEquivalente {

    private static final Pattern MARCAS = Pattern.compile("\\p{M}+");

    private final Map<UUID, Category> deQuienPago;
    private final Map<UUID, List<Category>> deLasPersonas;

    CategoriaEquivalente(Map<UUID, Category> deQuienPago, Map<UUID, List<Category>> deLasPersonas) {
        this.deQuienPago = deQuienPago;
        this.deLasPersonas = deLasPersonas;
    }

    /** El id de la categoria de la persona, o null si no tiene una equivalente a la de quien pago. */
    UUID para(UUID persona, UUID categoriaDeQuienPago) {
        Category origen = deQuienPago.get(categoriaDeQuienPago);
        if (origen == null) {
            return null;
        }
        String sinTildes = sinTildes(origen.name());
        List<Category> candidatas = deLasPersonas.getOrDefault(persona, List.of()).stream()
                .filter(c -> sinTildes(c.name()).equals(sinTildes))
                .toList();
        if (candidatas.size() == 1) {
            return candidatas.getFirst().id();
        }
        String exacto = conTildes(origen.name());
        return candidatas.stream()
                .filter(c -> conTildes(c.name()).equals(exacto))
                .findFirst()
                .map(Category::id)
                .orElse(null);
    }

    /** En NFC: la misma tilde puede llegar compuesta (é) o como letra y marca (e + U+0301) segun el cliente. */
    private static String conTildes(String nombre) {
        return Normalizer.normalize(nombre, Normalizer.Form.NFC).toLowerCase(Locale.ROOT);
    }

    private static String sinTildes(String nombre) {
        return MARCAS.matcher(Normalizer.normalize(nombre, Normalizer.Form.NFD)).replaceAll("")
                .toLowerCase(Locale.ROOT);
    }
}
