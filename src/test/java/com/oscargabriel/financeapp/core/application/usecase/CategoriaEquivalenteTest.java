package com.oscargabriel.financeapp.core.application.usecase;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.Test;

import com.oscargabriel.financeapp.core.domain.model.Category;
import com.oscargabriel.financeapp.core.domain.model.CategoryScope;

class CategoriaEquivalenteTest {

    private static final UUID PERSONA = UUID.fromString("10000000-0000-7000-8000-00000000000b");

    private static final UUID OTRA = UUID.fromString("10000000-0000-7000-8000-00000000000c");

    private static int contador = 0;

    private static Category categoria(String nombre) {
        return new Category(UUID.fromString("30000000-0000-7000-8000-0000000001" + (10 + contador++)), nombre,
                CategoryScope.EXPENSE, "tag", "#000000", false, false);
    }

    private static UUID de(Category quienPago, Map<UUID, List<Category>> deLasPersonas, UUID persona) {
        return new CategoriaEquivalente(Map.of(quienPago.id(), quienPago), deLasPersonas)
                .para(persona, quienPago.id());
    }

    @Test
    void conUnaCandidataConOtrasMayusculasYSinTildesLaUsa() {
        Category cafe = categoria("Café");
        Category cafeDeLaPersona = categoria("CAFE");

        assertThat(de(cafe, Map.of(PERSONA, List.of(categoria("Mercado"), cafeDeLaPersona)), PERSONA))
                .isEqualTo(cafeDeLaPersona.id());
    }

    @Test
    void conDosCandidatasUsaLaQueCoincideTambienEnLasTildes() {
        Category tecnologia = categoria("Tecnología");
        Category sinTilde = categoria("Tecnologia");
        Category conTilde = categoria("Tecnología");

        assertThat(de(tecnologia, Map.of(PERSONA, List.of(sinTilde, conTilde)), PERSONA))
                .isEqualTo(conTilde.id());
    }

    @Test
    void laMismaTildeCompuestaODescompuestaCoincideEnLasTildes() {
        Category cafe = categoria("Café");
        Category descompuesta = categoria("Café");

        assertThat(de(cafe, Map.of(PERSONA, List.of(categoria("Cafe"), descompuesta)), PERSONA))
                .isEqualTo(descompuesta.id());
    }

    @Test
    void conDosCandidatasYNingunaIgualEnLasTildesNoUsaNinguna() {
        Category cafe = categoria("Café");

        assertThat(de(cafe, Map.of(PERSONA, List.of(categoria("Cafe"), categoria("Cafè"))), PERSONA)).isNull();
    }

    @Test
    void sinNingunaConEseNombreNoUsaNinguna() {
        Category club = categoria("Club de lectura");

        assertThat(de(club, Map.of(PERSONA, List.of(categoria("Mercado"))), PERSONA)).isNull();
    }

    @Test
    void unaPersonaSinCategoriasNoRecibeNinguna() {
        Category mercado = categoria("Mercado");

        assertThat(de(mercado, Map.of(PERSONA, List.of()), PERSONA)).isNull();
    }

    @Test
    void unaPersonaQueNoEstaEnElMapaNoRecibeNinguna() {
        Category mercado = categoria("Mercado");

        assertThat(de(mercado, Map.of(OTRA, List.of(categoria("Mercado"))), PERSONA)).isNull();
    }

    @Test
    void cadaPersonaRecibeLaSuya() {
        Category mercado = categoria("Mercado");
        Category deLaPersona = categoria("mercado");
        Category deLaOtra = categoria("MERCADO");
        CategoriaEquivalente equivalente = new CategoriaEquivalente(Map.of(mercado.id(), mercado),
                Map.of(PERSONA, List.of(deLaPersona), OTRA, List.of(deLaOtra)));

        assertThat(equivalente.para(PERSONA, mercado.id())).isEqualTo(deLaPersona.id());
        assertThat(equivalente.para(OTRA, mercado.id())).isEqualTo(deLaOtra.id());
    }
}
