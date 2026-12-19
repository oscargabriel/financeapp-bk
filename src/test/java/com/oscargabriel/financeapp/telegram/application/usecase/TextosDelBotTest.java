package com.oscargabriel.financeapp.telegram.application.usecase;

import static com.oscargabriel.financeapp.telegram.support.TelegramMother.gasto;
import static com.oscargabriel.financeapp.telegram.support.TelegramMother.gastoEnCuotas;
import static com.oscargabriel.financeapp.telegram.support.TelegramMother.transferencia;
import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.stream.IntStream;

import org.junit.jupiter.api.Test;

import com.oscargabriel.financeapp.compartido.domain.model.DateFormat;
import com.oscargabriel.financeapp.compartido.domain.model.NumberFormat;
import com.oscargabriel.financeapp.compartido.support.TextosReales;
import com.oscargabriel.financeapp.telegram.domain.model.RespuestaDelAsistente;
import com.oscargabriel.financeapp.telegram.domain.model.RespuestaDelBot;
import com.oscargabriel.financeapp.telegram.domain.model.TecladoDelBot;

class TextosDelBotTest {

    private static final ZoneId BOGOTA = ZoneId.of("America/Bogota");
    private static final UUID GRUPO = UUID.fromString("71000000-0000-7000-8000-000000000001");
    private static final LocalDate DESDE = LocalDate.of(2026, 10, 1);
    private static final LocalDate HASTA = LocalDate.of(2026, 10, 31);

    private final TextosDelBot es = new TextosDelBot(TextosReales.puerto(), Locale.of("es"));
    private final TextosDelBot en = new TextosDelBot(TextosReales.puerto(), Locale.of("en"));

    @Test
    void elAvisoDeCupoAgotadoIndicaLaEsperaEnAmbosIdiomas() {
        assertThat(es.cupoAgotado(13)).isEqualTo(new RespuestaDelBot(
                "Alcanzaste el límite de mensajes del asistente. Intenta de nuevo en 13 segundos.",
                TecladoDelBot.NINGUNO));
        assertThat(en.cupoAgotado(13)).isEqualTo(new RespuestaDelBot(
                "You reached the assistant message limit. Try again in 13 seconds.", TecladoDelBot.NINGUNO));
    }

    @Test
    void elAvisoUsaSingularParaUnSegundo() {
        assertThat(es.cupoAgotado(1).texto()).endsWith("Intenta de nuevo en 1 segundo.");
        assertThat(en.cupoAgotado(1).texto()).endsWith("Try again in 1 second.");
    }

    private static RespuestaDelAsistente.Movimientos consulta(List<RespuestaDelAsistente.Movimiento> lista) {
        return new RespuestaDelAsistente.Movimientos(DESDE, HASTA, "COP", BigDecimal.ZERO, new BigDecimal("45000"),
                new BigDecimal("-45000"), lista);
    }

    private static RespuestaDelAsistente.Saldo saldoDe(RespuestaDelAsistente.Cuenta cuenta) {
        return new RespuestaDelAsistente.Saldo(DESDE, HASTA, "COP", new BigDecimal("3000000"),
                new BigDecimal("1200000"), new BigDecimal("1800000"), new BigDecimal("1500000"), List.of(cuenta));
    }

    @Test
    void unaTarjetaConCupoMuestraElDisponible() {
        String texto = es.saldo(saldoDe(new RespuestaDelAsistente.Cuenta("Visa", "COP", new BigDecimal("-658000"),
                new BigDecimal("4342000"))));

        assertThat(texto).endsWith("Cuentas:\nVisa: 4.342.000 COP disponible");
    }

    @Test
    void unaTarjetaConCupoEnInglesMuestraAvailable() {
        String texto = en.saldo(saldoDe(new RespuestaDelAsistente.Cuenta("Visa", "COP", new BigDecimal("-658000"),
                new BigDecimal("4342000"))));

        assertThat(texto).endsWith("Accounts:\nVisa: 4,342,000 COP available");
    }

    @Test
    void unCupoEnCeroTambienSeMuestra() {
        String texto = es.saldo(saldoDe(new RespuestaDelAsistente.Cuenta("Visa", "COP", new BigDecimal("-3000000"),
                BigDecimal.ZERO)));

        assertThat(texto).endsWith("Cuentas:\nVisa: 0 COP disponible");
    }

    @Test
    void unGastoRegistradoMuestraCadaCampoConLaFechaEnLaZonaDelUsuario() {
        String texto = es.registro(new RespuestaDelAsistente.Registro(GRUPO, List.of(gasto("Almuerzo"))),
                BOGOTA);

        assertThat(texto).isEqualTo("""
                Registré 1 movimiento sin confirmar:

                1. Gasto
                Cuenta: Billetera
                Categoría: Mercado
                Monto: 45.000 COP
                Descripción: Almuerzo
                Fecha: 17/10/2026

                Si no los confirmas aquí, quedan en Pendientes de la web.""");
    }

    @Test
    void dosMovimientosVanNumeradosYLaTransferenciaLlevaOrigenYDestinoSinCategoria() {
        String texto = es.registro(new RespuestaDelAsistente.Registro(GRUPO,
                List.of(gasto("Almuerzo"), transferencia())), BOGOTA);

        assertThat(texto).startsWith("Registré 2 movimientos sin confirmar:\n\n1. Gasto\n")
                .contains("""
                        2. Transferencia
                        Cuenta: Billetera → Ahorros
                        Monto: 100.000,5 COP
                        Descripción: Al ahorro
                        Fecha: 17/10/2026""")
                .endsWith("Si no los confirmas aquí, quedan en Pendientes de la web.");
        assertThat(texto.split("Categoría", -1)).hasSize(2);
    }

    @Test
    void unIngresoSinDescripcionNoLlevaEsaLinea() {
        RespuestaDelAsistente.Movimiento ingreso = new RespuestaDelAsistente.Movimiento(1, "INCOME", "Billetera",
                null, "Salario", new BigDecimal("1000000"), "COP", null, gasto("x").fecha(), null);

        String texto = es.registro(new RespuestaDelAsistente.Registro(GRUPO, List.of(ingreso)), BOGOTA);

        assertThat(texto).contains("1. Ingreso\nCuenta: Billetera\nCategoría: Salario\nMonto: 1.000.000 COP\nFecha: ")
                .doesNotContain("Descripción");
    }

    @Test
    void cadaMovimientoLlevaElNumeroQueLeDioElAsistente() {
        RespuestaDelAsistente.Movimiento tercero = new RespuestaDelAsistente.Movimiento(3, "EXPENSE", "Billetera",
                null, "Mercado", new BigDecimal("45000"), "COP", "Pan", gasto("x").fecha(), null);
        RespuestaDelAsistente.Movimiento quinto = new RespuestaDelAsistente.Movimiento(5, "EXPENSE", "Billetera",
                null, "Mercado", new BigDecimal("45000"), "COP", "Leche", gasto("x").fecha(), null);

        String texto = es.registro(new RespuestaDelAsistente.Registro(GRUPO, List.of(tercero, quinto)), BOGOTA);

        assertThat(texto).contains("3. Gasto\n", "5. Gasto\n").doesNotContain("1. Gasto", "2. Gasto");
    }

    @Test
    void unaCorreccionAbreConElMensajeSigueConLosBloquesNumeradosYCierraConElAvisoDeLaWeb() {
        RespuestaDelAsistente.Movimiento segundo = new RespuestaDelAsistente.Movimiento(2, "EXPENSE", "Billetera",
                null, "Mercado", new BigDecimal("45000"), "COP", "Pan", gasto("x").fecha(), null);
        RespuestaDelAsistente.Movimiento tercero = new RespuestaDelAsistente.Movimiento(3, "EXPENSE", "Billetera",
                null, "Mercado", new BigDecimal("45000"), "COP", "Leche", gasto("x").fecha(), null);

        String texto = es.correccion(new RespuestaDelAsistente.Correccion("Corregí los movimientos 2, 3.", GRUPO,
                List.of(segundo, tercero)), BOGOTA);

        assertThat(texto).startsWith("Corregí los movimientos 2, 3.\n\n2. Gasto\n")
                .contains("\n\n3. Gasto\n")
                .endsWith("\n\nSi no los confirmas aquí, quedan en Pendientes de la web.");
    }

    @Test
    void unaCorreccionSinMovimientosEsSoloElMensaje() {
        String texto = es.correccion(new RespuestaDelAsistente.Correccion("Corregí el movimiento 1.", GRUPO, List.of()),
                BOGOTA);

        assertThat(texto).isEqualTo("Corregí el movimiento 1.");
    }

    @Test
    void unGastoEnCuotasLlevaLaLineaDeCuotasDespuesDelMontoYElOtroNo() {
        String texto = es.registro(new RespuestaDelAsistente.Registro(GRUPO,
                List.of(gastoEnCuotas("Zapatos", 3), gasto("Almuerzo"))), BOGOTA);

        assertThat(texto).contains("Monto: 45.000 COP\nCuotas: 3\nDescripción: Zapatos");
        assertThat(texto.split("Cuotas:", -1)).hasSize(2);
    }

    @Test
    void unGastoEnCuotasEnInglesDiceInstallments() {
        String texto = en.registro(new RespuestaDelAsistente.Registro(GRUPO,
                List.of(gastoEnCuotas("Shoes", 3))), BOGOTA);

        assertThat(texto).contains("Amount: 45,000 COP\nInstallments: 3\nDescription: Shoes");
    }

    @Test
    void unaSolaCuotaNoLlevaLaLinea() {
        String texto = es.registro(new RespuestaDelAsistente.Registro(GRUPO,
                List.of(gastoEnCuotas("Zapatos", 1))), BOGOTA);

        assertThat(texto).doesNotContain("Cuotas");
    }

    @Test
    void unRegistroLargoNoPasaDelLimiteYDiceCuantosFaltan() {
        String larga = "x".repeat(255);
        String texto = es.registro(new RespuestaDelAsistente.Registro(GRUPO,
                Collections.nCopies(40, gasto(larga))), BOGOTA);

        int mostrados = texto.split("Descripción: ", -1).length - 1;
        assertThat(texto.length()).isLessThanOrEqualTo(TextosDelBot.MAX_CARACTERES);
        assertThat(mostrados).isBetween(1, 39);
        assertThat(texto).startsWith("Registré 40 movimientos sin confirmar:")
                .endsWith("y " + (40 - mostrados) + " más.\n\nSi no los confirmas aquí, quedan en Pendientes de la web.");
    }

    @Test
    void elSaldoMuestraLosTotalesYCadaCuenta() {
        String texto = es.saldo(new RespuestaDelAsistente.Saldo(DESDE, HASTA, "COP",
                new BigDecimal("3000000"), new BigDecimal("1200000"), new BigDecimal("1800000"),
                new BigDecimal("1500000"), List.of(new RespuestaDelAsistente.Cuenta("Billetera", "COP",
                                new BigDecimal("120000"), null),
                        new RespuestaDelAsistente.Cuenta("Ahorros USD", "USD", new BigDecimal("250.75"), null))));

        assertThat(texto).isEqualTo("""
                Del 01/10/2026 al 31/10/2026:
                Ingresos: 3.000.000 COP
                Gastos: 1.200.000 COP
                Neto: 1.800.000 COP
                Neto desde siempre: 1.500.000 COP

                Cuentas:
                Billetera: 120.000 COP
                Ahorros USD: 250,75 USD""");
    }

    @Test
    void pocosMovimientosVanTodosConSuResumen() {
        String texto = es.movimientos(consulta(List.of(gasto("Almuerzo"), transferencia())), BOGOTA);

        assertThat(texto).isEqualTo("""
                Del 01/10/2026 al 31/10/2026: 2 movimientos.
                Ingresos: 0 COP
                Gastos: 45.000 COP
                Neto: -45.000 COP

                17/10/2026 · Gasto · 45.000 COP · Almuerzo · Billetera · Mercado
                17/10/2026 · Transferencia · 100.000,5 COP · Al ahorro · Billetera → Ahorros""");
    }

    @Test
    void unSoloMovimientoSeDiceEnSingular() {
        assertThat(es.movimientos(consulta(List.of(gasto("Almuerzo"))), BOGOTA))
                .startsWith("Del 01/10/2026 al 31/10/2026: 1 movimiento.\n");
    }

    @Test
    void masDeVeinteMovimientosMuestraVeinteYCuantosFaltan() {
        List<RespuestaDelAsistente.Movimiento> lista = IntStream.rangeClosed(1, 25)
                .mapToObj(i -> gasto("Gasto " + i)).toList();

        String texto = es.movimientos(consulta(lista), BOGOTA);

        assertThat(texto).contains("· Gasto 20 ·").doesNotContain("· Gasto 21 ·")
                .endsWith("\ny 5 más. La lista completa está en la web.");
    }

    @Test
    void unaConsultaLargaNoPasaDelLimite() {
        String texto = es.movimientos(consulta(Collections.nCopies(20, gasto("x".repeat(255)))), BOGOTA);

        assertThat(texto.length()).isLessThanOrEqualTo(TextosDelBot.MAX_CARACTERES);
        assertThat(texto).endsWith(" más. La lista completa está en la web.");
    }

    @Test
    void confirmadosDiceCuantosQuedaronGuardados() {
        assertThat(es.confirmados(1)).isEqualTo("Listo, guardé 1 movimiento.");
        assertThat(es.confirmados(3)).isEqualTo("Listo, guardé 3 movimientos.");
    }

    @Test
    void confirmadosEnInglesDiceCuantosQuedaronGuardados() {
        assertThat(en.confirmados(1)).isEqualTo("Done, I saved 1 transaction.");
        assertThat(en.confirmados(3)).isEqualTo("Done, I saved 3 transactions.");
    }

    @Test
    void unGastoRegistradoEnInglesMuestraSusRotulosYElMontoEnFormatoUs() {
        RespuestaDelAsistente.Movimiento gasto = new RespuestaDelAsistente.Movimiento(1, "EXPENSE", "Billetera",
                null, "Mercado", new BigDecimal("45000.5"), "COP", "Almuerzo", gasto("x").fecha(), null);
        RespuestaDelAsistente.Registro registro = new RespuestaDelAsistente.Registro(GRUPO, List.of(gasto));

        assertThat(en.registro(registro, BOGOTA)).isEqualTo("""
                I registered 1 unconfirmed transaction:

                1. Expense
                Account: Billetera
                Category: Mercado
                Amount: 45,000.5 COP
                Description: Almuerzo
                Date: 17/10/2026

                If you do not confirm them here, they stay in Pending on the web.""");
        assertThat(es.registro(registro, BOGOTA)).contains("Monto: 45.000,5 COP");
    }

    @Test
    void dosMovimientosRegistradosEnInglesVanEnPlural() {
        String texto = en.registro(new RespuestaDelAsistente.Registro(GRUPO,
                List.of(gasto("Almuerzo"), transferencia())), BOGOTA);

        assertThat(texto).startsWith("I registered 2 unconfirmed transactions:\n\n1. Expense\n")
                .contains("2. Transfer\nAccount: Billetera → Ahorros\nAmount: 100,000.5 COP");
    }

    @Test
    void unIngresoEnInglesSeLlamaIncome() {
        RespuestaDelAsistente.Movimiento ingreso = new RespuestaDelAsistente.Movimiento(1, "INCOME", "Billetera",
                null, "Salario", new BigDecimal("1000000"), "COP", null, gasto("x").fecha(), null);

        assertThat(en.registro(new RespuestaDelAsistente.Registro(GRUPO, List.of(ingreso)), BOGOTA))
                .contains("1. Income\nAccount: Billetera\nCategory: Salario\nAmount: 1,000,000 COP\nDate: ")
                .doesNotContain("Description");
    }

    @Test
    void unRegistroLargoEnInglesNoPasaDelLimiteYDiceCuantosFaltan() {
        String texto = en.registro(new RespuestaDelAsistente.Registro(GRUPO,
                Collections.nCopies(40, gasto("x".repeat(255)))), BOGOTA);

        int mostrados = texto.split("Description: ", -1).length - 1;
        assertThat(texto.length()).isLessThanOrEqualTo(TextosDelBot.MAX_CARACTERES);
        assertThat(texto).startsWith("I registered 40 unconfirmed transactions:")
                .endsWith("and " + (40 - mostrados)
                        + " more.\n\nIf you do not confirm them here, they stay in Pending on the web.");
    }

    @Test
    void elSaldoEnInglesMuestraLosTotalesYCadaCuentaEnFormatoUs() {
        String texto = en.saldo(new RespuestaDelAsistente.Saldo(DESDE, HASTA, "COP",
                new BigDecimal("3000000"), new BigDecimal("1200000"), new BigDecimal("1800000"),
                new BigDecimal("1500000"), List.of(new RespuestaDelAsistente.Cuenta("Billetera", "COP",
                                new BigDecimal("120000"), null),
                        new RespuestaDelAsistente.Cuenta("Ahorros USD", "USD", new BigDecimal("250.75"), null))));

        assertThat(texto).isEqualTo("""
                From 01/10/2026 to 31/10/2026:
                Income: 3,000,000 COP
                Expenses: 1,200,000 COP
                Net: 1,800,000 COP
                All-time net: 1,500,000 COP

                Accounts:
                Billetera: 120,000 COP
                Ahorros USD: 250.75 USD""");
    }

    @Test
    void unSoloMovimientoEnInglesSeDiceEnSingular() {
        assertThat(en.movimientos(consulta(List.of(gasto("Almuerzo"))), BOGOTA))
                .isEqualTo("""
                        From 01/10/2026 to 31/10/2026: 1 transaction.
                        Income: 0 COP
                        Expenses: 45,000 COP
                        Net: -45,000 COP

                        17/10/2026 · Expense · 45,000 COP · Almuerzo · Billetera · Mercado""");
    }

    @Test
    void masDeVeinteMovimientosEnInglesMuestraVeinteYCuantosFaltan() {
        List<RespuestaDelAsistente.Movimiento> lista = IntStream.rangeClosed(1, 25)
                .mapToObj(i -> gasto("Gasto " + i)).toList();

        String texto = en.movimientos(consulta(lista), BOGOTA);

        assertThat(texto).startsWith("From 01/10/2026 to 31/10/2026: 25 transactions.\n")
                .contains("· Gasto 20 ·").doesNotContain("· Gasto 21 ·")
                .endsWith("\nand 5 more. The full list is on the web.");
    }

    @Test
    void lasRespuestasFijasEnEspanolLlevanSuTextoYSuTeclado() {
        assertThat(es.soloPrivados().texto()).isEqualTo("Este bot solo atiende chats privados.");
        assertThat(es.soloPrivados().teclado()).isEqualTo(TecladoDelBot.NINGUNO);
        assertThat(es.sinVincular().texto()).isEqualTo("Este chat todavía no está vinculado a una cuenta de"
                + " FinanceApp. Para vincularlo, pide el enlace desde tu perfil en la web.");
        assertThat(es.sinVincular().teclado()).isEqualTo(TecladoDelBot.QUITAR);
        assertThat(es.enlaceAceptado().texto())
                .isEqualTo("Comparte tu número con el botón de abajo para terminar de vincular este chat.");
        assertThat(es.enlaceAceptado().teclado()).isEqualTo(new TecladoDelBot.PedirContacto("Compartir mi número"));
        assertThat(es.enlaceInvalido().texto())
                .isEqualTo("Este enlace ya no sirve. Pide uno nuevo desde tu perfil en la web.");
        assertThat(es.enlaceInvalido().teclado()).isEqualTo(TecladoDelBot.QUITAR);
        assertThat(es.numeroDistinto().texto()).isEqualTo("Ese número no es el celular de la cuenta que pidió el"
                + " enlace. Revisa el celular de tu perfil y vuelve a compartirlo.");
        assertThat(es.numeroDistinto().teclado()).isEqualTo(new TecladoDelBot.PedirContacto("Compartir mi número"));
        assertThat(es.contactoAjeno().texto()).isEqualTo(
                "Solo puedo vincular este chat con tu propio número. Compártelo con el botón de abajo.");
        assertThat(es.contactoAjeno().teclado()).isEqualTo(new TecladoDelBot.PedirContacto("Compartir mi número"));
        assertThat(es.noVinculado().texto()).isEqualTo("No pude vincular este chat con ese número.");
        assertThat(es.noVinculado().teclado()).isEqualTo(TecladoDelBot.QUITAR);
        assertThat(es.sinAccesoTotal().texto()).isEqualTo("Telegram requiere acceso total.");
        assertThat(es.sinAccesoTotal().teclado()).isEqualTo(TecladoDelBot.QUITAR);
        assertThat(es.reintentar().texto()).isEqualTo("No pude procesar tu mensaje. Intenta de nuevo en un momento.");
        assertThat(es.noAdmitido().texto()).isEqualTo("Solo entiendo texto, notas de voz, audios y fotos.");
        assertThat(es.archivoNoAdmitido().texto())
                .isEqualTo("No pude leer ese archivo. Manda una foto o una nota de voz de hasta 5 MB.");
        assertThat(es.textoDemasiadoLargo().texto())
                .isEqualTo("El mensaje es demasiado largo. Escribe hasta 1000 caracteres.");
        assertThat(es.textoDemasiadoLargo().teclado()).isEqualTo(TecladoDelBot.NINGUNO);
        assertThat(es.yaNoPendiente().texto()).isEqualTo("Esos movimientos ya no están pendientes.");
        assertThat(es.noGuardado().texto()).isEqualTo(
                "No pude guardar los movimientos ahora. Intenta de nuevo o revísalos en Pendientes de la web.");
        assertThat(es.descartados().texto()).isEqualTo("Descarté los movimientos. No se guardó nada.");
        assertThat(es.confirmarDesvincular().texto()).isEqualTo("¿Quieres desvincular este chat de tu cuenta de"
                + " FinanceApp? Para volver a vincularlo tendrás que pedir el enlace desde tu perfil.");
        assertThat(es.confirmarDesvincular().teclado())
                .isEqualTo(new TecladoDelBot.ConfirmarDesvinculacion("Desvincular", "Cancelar"));
        assertThat(es.sigueVinculado().texto()).isEqualTo("Listo, este chat sigue vinculado a tu cuenta de FinanceApp.");
        assertThat(es.desvinculado().texto()).isEqualTo("Este chat se desvinculó de tu cuenta de FinanceApp. Para"
                + " volver a vincularlo, pide el enlace desde tu perfil en la web.");
        assertThat(es.yaVinculado("Ana").texto())
                .isEqualTo("Hola, Ana. Este chat ya está vinculado a tu cuenta de FinanceApp.");
        assertThat(es.yaVinculado("Ana").teclado()).isEqualTo(TecladoDelBot.NINGUNO);
        assertThat(es.recienVinculado("Ana").texto())
                .isEqualTo("Hola, Ana. Este chat quedó vinculado a tu cuenta de FinanceApp.");
        assertThat(es.recienVinculado("Ana").teclado()).isEqualTo(TecladoDelBot.QUITAR);
        assertThat(es.confirmarODescartar(GRUPO))
                .isEqualTo(new TecladoDelBot.ConfirmarODescartar(GRUPO, "Confirmar", "Descartar"));
    }

    @Test
    void lasRespuestasFijasEnInglesLlevanSuTextoYSuTeclado() {
        assertThat(en.soloPrivados().texto()).isEqualTo("This bot only works in private chats.");
        assertThat(en.sinVincular().texto()).isEqualTo("This chat is not linked to a FinanceApp account yet. To"
                + " link it, request the link from your profile on the web.");
        assertThat(en.sinVincular().teclado()).isEqualTo(TecladoDelBot.QUITAR);
        assertThat(en.enlaceAceptado().texto())
                .isEqualTo("Share your number with the button below to finish linking this chat.");
        assertThat(en.enlaceAceptado().teclado()).isEqualTo(new TecladoDelBot.PedirContacto("Share my number"));
        assertThat(en.enlaceInvalido().texto())
                .isEqualTo("This link no longer works. Request a new one from your profile on the web.");
        assertThat(en.enlaceInvalido().teclado()).isEqualTo(TecladoDelBot.QUITAR);
        assertThat(en.numeroDistinto().texto()).isEqualTo("That number is not the phone of the account that"
                + " requested the link. Check the phone in your profile and share it again.");
        assertThat(en.numeroDistinto().teclado()).isEqualTo(new TecladoDelBot.PedirContacto("Share my number"));
        assertThat(en.contactoAjeno().texto()).isEqualTo(
                "I can only link this chat with your own number. Share it with the button below.");
        assertThat(en.contactoAjeno().teclado()).isEqualTo(new TecladoDelBot.PedirContacto("Share my number"));
        assertThat(en.noVinculado().texto()).isEqualTo("I could not link this chat with that number.");
        assertThat(en.sinAccesoTotal().texto()).isEqualTo("Telegram requires full access.");
        assertThat(en.reintentar().texto())
                .isEqualTo("I could not process your message. Try again in a moment.");
        assertThat(en.noAdmitido().texto()).isEqualTo("I only understand text, voice notes, audio and photos.");
        assertThat(en.archivoNoAdmitido().texto())
                .isEqualTo("I could not read that file. Send a photo or a voice note of up to 5 MB.");
        assertThat(en.textoDemasiadoLargo().texto())
                .isEqualTo("The message is too long. Write up to 1000 characters.");
        assertThat(en.textoDemasiadoLargo().teclado()).isEqualTo(TecladoDelBot.NINGUNO);
        assertThat(en.yaNoPendiente().texto()).isEqualTo("Those transactions are no longer pending.");
        assertThat(en.noGuardado().texto()).isEqualTo(
                "I could not save the transactions now. Try again or review them in Pending on the web.");
        assertThat(en.descartados().texto()).isEqualTo("I discarded the transactions. Nothing was saved.");
        assertThat(en.confirmarDesvincular().texto()).isEqualTo("Do you want to unlink this chat from your"
                + " FinanceApp account? To link it again you will have to request the link from your profile.");
        assertThat(en.confirmarDesvincular().teclado())
                .isEqualTo(new TecladoDelBot.ConfirmarDesvinculacion("Unlink", "Cancel"));
        assertThat(en.sigueVinculado().texto()).isEqualTo("Done, this chat is still linked to your FinanceApp account.");
        assertThat(en.desvinculado().texto()).isEqualTo("This chat was unlinked from your FinanceApp account. To"
                + " link it again, request the link from your profile on the web.");
        assertThat(en.yaVinculado("Ana").texto())
                .isEqualTo("Hi, Ana. This chat is already linked to your FinanceApp account.");
        assertThat(en.recienVinculado("Ana").texto())
                .isEqualTo("Hi, Ana. This chat is now linked to your FinanceApp account.");
        assertThat(en.confirmarODescartar(GRUPO))
                .isEqualTo(new TecladoDelBot.ConfirmarODescartar(GRUPO, "Confirm", "Discard"));
    }

    private static TextosDelBot de(String idioma, DateFormat fechas, NumberFormat numeros) {
        return new TextosDelBot(TextosReales.puerto(), Locale.of(idioma), fechas, numeros);
    }

    @Test
    void elSaldoEnEspanolSigueMdyYCommaDot() {
        String texto = de("es", DateFormat.MDY, NumberFormat.COMMA_DOT)
                .saldo(saldoDe(new RespuestaDelAsistente.Cuenta("Billetera", "COP", new BigDecimal("45000.5"), null)));

        assertThat(texto).startsWith("Del 10/01/2026 al 10/31/2026:\nIngresos: 3,000,000 COP\n")
                .endsWith("Billetera: 45,000.5 COP");
    }

    @Test
    void elRegistroConIsoMuestraLaFechaDelGastoEnIso() {
        String texto = de("es", DateFormat.ISO, NumberFormat.DOT_COMMA)
                .registro(new RespuestaDelAsistente.Registro(GRUPO, List.of(gasto("Almuerzo"))), BOGOTA);

        assertThat(texto).contains("Fecha: 2026-10-17\n");
    }

    @Test
    void losMovimientosConDmyTextoEnEspanolLlevanElMesEnTextoSinPunto() {
        String texto = de("es", DateFormat.DMY_TEXT, NumberFormat.DOT_COMMA)
                .movimientos(consulta(List.of(gasto("Almuerzo"))), BOGOTA);

        assertThat(texto).startsWith("Del 01/oct/2026 al 31/oct/2026: 1 movimiento.\n")
                .endsWith("\n\n17/oct/2026 · Gasto · 45.000 COP · Almuerzo · Billetera · Mercado");
    }

    @Test
    void losMovimientosConDmyTextoEnInglesLlevanElMesEnIngles() {
        String texto = de("en", DateFormat.DMY_TEXT, NumberFormat.COMMA_DOT)
                .movimientos(consulta(List.of(gasto("Almuerzo"))), BOGOTA);

        assertThat(texto).startsWith("From 01/Oct/2026 to 31/Oct/2026: 1 transaction.\n")
                .endsWith("\n\n17/Oct/2026 · Expense · 45,000 COP · Almuerzo · Billetera · Mercado");
    }

    @Test
    void unRegistroEnInglesConDotCommaUsaLosSeparadoresDelUsuario() {
        RespuestaDelAsistente.Movimiento gasto = new RespuestaDelAsistente.Movimiento(1, "EXPENSE", "Billetera",
                null, "Mercado", new BigDecimal("45000.5"), "COP", "Almuerzo", gasto("x").fecha(), null);

        String texto = de("en", DateFormat.DMY, NumberFormat.DOT_COMMA)
                .registro(new RespuestaDelAsistente.Registro(GRUPO, List.of(gasto)), BOGOTA);

        assertThat(texto).contains("Amount: 45.000,5 COP");
    }

    @Test
    void sinUsuarioEnInglesUsaDmyYCommaDot() {
        TextosDelBot sinUsuario = new TextosDelBot(TextosReales.puerto(), Locale.forLanguageTag("en-US"));

        String texto = sinUsuario.saldo(saldoDe(new RespuestaDelAsistente.Cuenta("Billetera", "COP",
                new BigDecimal("45000.5"), null)));

        assertThat(texto).startsWith("From 01/10/2026 to 31/10/2026:\n").endsWith("Billetera: 45,000.5 COP");
    }

    @Test
    void sinUsuarioEnPortuguesUsaDmyYDotComma() {
        TextosDelBot sinUsuario = new TextosDelBot(TextosReales.puerto(), Locale.forLanguageTag("pt-BR"));

        String texto = sinUsuario.saldo(saldoDe(new RespuestaDelAsistente.Cuenta("Billetera", "COP",
                new BigDecimal("45000.5"), null)));

        assertThat(texto).startsWith("Del 01/10/2026 al 31/10/2026:\n").endsWith("Billetera: 45.000,5 COP");
    }
}
