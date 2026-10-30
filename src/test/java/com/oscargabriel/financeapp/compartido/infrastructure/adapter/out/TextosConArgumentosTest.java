package com.oscargabriel.financeapp.compartido.infrastructure.adapter.out;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Locale;

import org.junit.jupiter.api.Test;

import com.oscargabriel.financeapp.compartido.domain.port.out.TextoTraducidoPort;
import com.oscargabriel.financeapp.compartido.support.TextosReales;

/** Las frases con singular y plural de los messages*.properties reales, en los dos idiomas. */
class TextosConArgumentosTest {

    private static final Locale ES = Locale.of("es");
    private static final Locale EN = Locale.ENGLISH;

    private final TextoTraducidoPort textos = TextosReales.puerto();

    @Test
    void borrarUnaCuentaConUnaSerieYConVarias() {
        assertThat(textos.texto("error.cuenta.borrar-con-series", List.of(1L), ES))
                .isEqualTo("La cuenta tiene 1 serie activa: cancela la serie antes de borrarla");
        assertThat(textos.texto("error.cuenta.borrar-con-series", List.of(3L), ES))
                .isEqualTo("La cuenta tiene 3 series activas: cancela las series antes de borrarla");
        assertThat(textos.texto("error.cuenta.borrar-con-series", List.of(1L), EN))
                .isEqualTo("The account has 1 active series: cancel it before deleting the account");
        assertThat(textos.texto("error.cuenta.borrar-con-series", List.of(3L), EN))
                .isEqualTo("The account has 3 active series: cancel them before deleting the account");
    }

    @Test
    void borrarUnaCuentaConSeriesYProgramadosUsaLosDosConteos() {
        assertThat(textos.texto("error.cuenta.borrar-con-series-y-programados", List.of(1L, 2L), ES))
                .isEqualTo("La cuenta tiene 1 serie activa y 2 movimientos programados: cancela la serie o la compra "
                        + "en cuotas, o borra esos movimientos, antes de borrarla");
        assertThat(textos.texto("error.cuenta.borrar-con-series-y-programados", List.of(2L, 1L), EN))
                .isEqualTo("The account has 2 active series and 1 scheduled transaction: cancel the series or the "
                        + "installment purchase, or delete those transactions, before deleting the account");
    }

    @Test
    void desactivarUnaCuentaConSeries() {
        assertThat(textos.texto("error.cuenta.desactivar-con-series", List.of(1L), ES))
                .isEqualTo("La cuenta tiene 1 serie activa: cancelalas o muevelas a otra cuenta antes de desactivarla");
        assertThat(textos.texto("error.cuenta.desactivar-con-series", List.of(2L), EN))
                .isEqualTo("The account has 2 active series: cancel them or move them to another account "
                        + "before deactivating it");
    }

    @Test
    void borrarUnaCategoriaEnUsoPorSeries() {
        assertThat(textos.texto("error.categoria.en-uso-por-series", List.of(1L), ES))
                .isEqualTo("La categoria la usa 1 serie activa: cancelalas o cambiales la categoria antes de borrarla");
        assertThat(textos.texto("error.categoria.en-uso-por-series", List.of(4L), ES))
                .isEqualTo("La categoria la usan 4 series activas: cancelalas o cambiales la categoria antes de borrarla");
        assertThat(textos.texto("error.categoria.en-uso-por-series", List.of(1L), EN))
                .isEqualTo("The category is used by 1 active series: cancel it or change its category before deleting it");
        assertThat(textos.texto("error.categoria.en-uso-por-series", List.of(4L), EN))
                .isEqualTo("The category is used by 4 active series: cancel them or change their category "
                        + "before deleting it");
    }

    @Test
    void elMontoYaFormateadoNoLlevaSeparadorDeMiles() {
        assertThat(textos.texto("error.saldo.insuficiente", List.of("Ahorros", "-77500", "COP"), EN))
                .isEqualTo("Insufficient funds in Ahorros: the balance would be -77500 COP");
        assertThat(textos.texto("error.saldo.insuficiente", List.of("Ahorros", "-77500", "COP"), ES))
                .isEqualTo("Saldo insuficiente en Ahorros: quedaría en -77500 COP");
    }
}
