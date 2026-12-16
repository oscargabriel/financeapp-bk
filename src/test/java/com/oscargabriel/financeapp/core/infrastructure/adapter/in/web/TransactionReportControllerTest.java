package com.oscargabriel.financeapp.core.infrastructure.adapter.in.web;

import static com.oscargabriel.financeapp.core.support.ReportMother.AHORA;
import static com.oscargabriel.financeapp.core.support.ReportMother.CUENTA_ID;
import static com.oscargabriel.financeapp.core.support.ReportMother.DESDE;
import static com.oscargabriel.financeapp.core.support.ReportMother.DESTINO_ID;
import static com.oscargabriel.financeapp.core.support.ReportMother.HASTA;
import static com.oscargabriel.financeapp.core.support.ReportMother.MERCADO_ID;
import static com.oscargabriel.financeapp.core.support.ReportMother.RESTAURANTES_ID;
import static com.oscargabriel.financeapp.core.support.ReportMother.SALARIO_ID;
import static com.oscargabriel.financeapp.core.support.ReportMother.USER_ID;
import static com.oscargabriel.financeapp.core.support.ReportMother.cuota;
import static com.oscargabriel.financeapp.core.support.ReportMother.deLaSerie;
import static com.oscargabriel.financeapp.core.support.ReportMother.sinFiltros;
import static com.oscargabriel.financeapp.core.support.ReportMother.unGasto;
import static com.oscargabriel.financeapp.core.support.ReportMother.unGastoConvertido;
import static com.oscargabriel.financeapp.core.support.ReportMother.unaTransferenciaEnDolares;
import static com.oscargabriel.financeapp.core.support.AccountMother.efectivo;
import static com.oscargabriel.financeapp.core.support.AccountMother.visa;
import static com.oscargabriel.financeapp.core.support.BalanceMother.sumasDelEscenario;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.reactive.server.SecurityMockServerConfigurers.mockJwt;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import java.util.stream.Stream;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webflux.test.autoconfigure.WebFluxTest;
import org.springframework.context.annotation.Import;
import org.springframework.security.test.web.reactive.server.SecurityMockServerConfigurers.JwtMutator;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.reactive.server.WebTestClient;

import com.oscargabriel.financeapp.core.domain.model.Balance;
import com.oscargabriel.financeapp.core.domain.model.ReportedTransaction;
import com.oscargabriel.financeapp.core.domain.model.ShareStatus;
import com.oscargabriel.financeapp.core.domain.model.Sharing;
import com.oscargabriel.financeapp.core.domain.model.TransactionReport;
import com.oscargabriel.financeapp.core.domain.model.TransactionType;
import com.oscargabriel.financeapp.core.domain.port.in.DescribeSharingPort;
import com.oscargabriel.financeapp.core.domain.port.in.TransactionReportPort;
import com.oscargabriel.financeapp.compartido.infrastructure.config.JwtConfig;
import com.oscargabriel.financeapp.compartido.support.SesionSiempreAbierta;
import com.oscargabriel.financeapp.compartido.infrastructure.config.SecurityConfig;

import reactor.core.publisher.Mono;

/** Sin el base-path /api, como los demas slices: la ruta completa la verifica TransactionReportIT. */
@WebFluxTest(TransactionReportController.class)
@Import({SecurityConfig.class, JwtConfig.class, SesionSiempreAbierta.class})
class TransactionReportControllerTest {

    private static final String RUTA = "/reports/transactions";
    private static final String RANGO = RUTA + "?from=2026-09-01&to=2026-09-30";

    @Autowired
    private WebTestClient webTestClient;

    @MockitoBean
    private TransactionReportPort reportes;

    @MockitoBean
    private DescribeSharingPort describeSharing;

    @BeforeEach
    void sinCompartir() {
        when(describeSharing.describe(any(), anyList())).thenReturn(Mono.just(Map.of()));
    }

    /** Lo compartido de cada fila sale igual que en la respuesta de un movimiento (FIN-66). */
    @Test
    void cadaMovimientoTraeLoCompartido() {
        TransactionReport reporte = TransactionReport.of("COP", sinFiltros(), List.of(
                unGasto(MERCADO_ID, "Mercado", "90000.0000", "2026-09-02T15:00:00Z"),
                unGasto(MERCADO_ID, "Mercado", "15000.0000", "2026-09-03T15:00:00Z")), AHORA);
        UUID compartido = reporte.transactions().getLast().id();
        UUID parte = UUID.fromString("72000000-0000-7000-8000-000000000001");
        when(reportes.transactions(eq(USER_ID), any(), any(), any(), any(), any())).thenReturn(Mono.just(reporte));
        when(describeSharing.describe(eq(USER_ID), anyList())).thenReturn(Mono.just(Map.of(compartido, new Sharing(
                null, null, List.of(new Sharing.Share(parte, new Sharing.Person("beto@correo.com", "Beto", null),
                        new BigDecimal("30000"), "COP", ShareStatus.REJECTED))))));

        webTestClient.mutateWith(tokenDelUsuario()).get().uri(RANGO)
                .exchange()
                .expectStatus().isOk()
                .expectBody()
                .jsonPath("$.transactions[0].sharedBy").isEqualTo(null)
                .jsonPath("$.transactions[0].sharedFrom").isEqualTo(null)
                .jsonPath("$.transactions[0].shares").isEqualTo(null)
                .jsonPath("$.transactions[1].shares[0].id").isEqualTo(parte.toString())
                .jsonPath("$.transactions[1].shares[0].person.email").isEqualTo("beto@correo.com")
                .jsonPath("$.transactions[1].shares[0].status").isEqualTo("REJECTED");
        verify(describeSharing).describe(USER_ID, reporte.transactions().stream().map(ReportedTransaction::id).toList());
    }

    private static JwtMutator tokenDelUsuario() {
        return mockJwt().jwt(jwt -> jwt.subject(USER_ID.toString()));
    }

    private static JwtMutator tokenDelUsuario(String idioma) {
        return mockJwt().jwt(jwt -> jwt.subject(USER_ID.toString()).claim(JwtConfig.CLAIM_IDIOMA, idioma));
    }

    private void respondeVacio() {
        when(reportes.transactions(eq(USER_ID), any(), any(), any(), any(), any()))
                .thenReturn(Mono.just(TransactionReport.of("COP", sinFiltros(), List.of(), AHORA)));
    }

    @Test
    void sinFiltrosPasaElRangoYTresConjuntosVacios() {
        respondeVacio();

        webTestClient.mutateWith(tokenDelUsuario()).get().uri(RANGO)
                .exchange()
                .expectStatus().isOk();

        verify(reportes).transactions(USER_ID, DESDE, HASTA, Set.of(), Set.of(), Set.of());
    }

    @Test
    void aceptaLosFiltrosRepetidosOSeparadosPorComaYIgnoraLosBlancosYLasMayusculas() {
        respondeVacio();

        webTestClient.mutateWith(tokenDelUsuario()).get().uri(RANGO
                        + "&categoryId=" + MERCADO_ID + "," + SALARIO_ID
                        + "&categoryId=" + RESTAURANTES_ID + "&categoryId="
                        + "&type=expense, Income&type=EXPENSE")
                .exchange()
                .expectStatus().isOk();

        verify(reportes).transactions(USER_ID, DESDE, HASTA, Set.of(MERCADO_ID, SALARIO_ID, RESTAURANTES_ID),
                Set.of(), Set.of(TransactionType.EXPENSE, TransactionType.INCOME));
    }

    @Test
    void aceptaLasCuentasRepetidasOSeparadasPorComaYIgnoraLosBlancos() {
        respondeVacio();

        webTestClient.mutateWith(tokenDelUsuario()).get().uri(RANGO
                        + "&accountId=" + CUENTA_ID + ", " + DESTINO_ID
                        + "&accountId=" + CUENTA_ID + "&accountId=")
                .exchange()
                .expectStatus().isOk();

        verify(reportes).transactions(USER_ID, DESDE, HASTA, Set.of(), Set.of(CUENTA_ID, DESTINO_ID), Set.of());
    }

    @Test
    void devuelveElReporteConElFormatoDelContrato() {
        TransactionReport reporte = TransactionReport.of("COP", sinFiltros(), List.of(
                unGasto(MERCADO_ID, "Mercado", "85000.0000", "2026-09-02T15:00:00Z"),
                unaTransferenciaEnDolares("2026-09-10T20:00:00Z")), AHORA);
        when(reportes.transactions(eq(USER_ID), any(), any(), any(), any(), any())).thenReturn(Mono.just(reporte));

        webTestClient.mutateWith(tokenDelUsuario()).get().uri(RANGO)
                .exchange()
                .expectStatus().isOk()
                .expectBody()
                .jsonPath("$.from").isEqualTo("2026-09-01")
                .jsonPath("$.to").isEqualTo("2026-09-30")
                .jsonPath("$.currencyCode").isEqualTo("COP")
                .jsonPath("$.transactions.length()").isEqualTo(2)
                .jsonPath("$.transactions[0].type").isEqualTo("TRANSFER")
                .jsonPath("$.transactions[0].categoryId").isEqualTo(null)
                .jsonPath("$.transactions[0].categoryName").isEqualTo(null)
                .jsonPath("$.transactions[0].amount").isEqualTo(100.0)
                .jsonPath("$.transactions[0].currencyCode").isEqualTo("USD")
                .jsonPath("$.transactions[0].amountBase").isEqualTo(410000.0)
                .jsonPath("$.transactions[0].destinationAmount").isEqualTo(410000.0)
                .jsonPath("$.transactions[0].originalAmount").hasJsonPath()
                .jsonPath("$.transactions[0].originalAmount").isEqualTo(null)
                .jsonPath("$.transactions[0].originalCurrencyCode").hasJsonPath()
                .jsonPath("$.transactions[0].originalCurrencyCode").isEqualTo(null)
                .jsonPath("$.transactions[0].occurredAt").isEqualTo("2026-09-10T20:00:00Z")
                .jsonPath("$.transactions[1].categoryId").isEqualTo(MERCADO_ID.toString())
                .jsonPath("$.transactions[1].categoryName").isEqualTo("Mercado")
                .jsonPath("$.transactions[1].destinationAccountId").isEqualTo(null)
                .jsonPath("$.transactions[1].destinationAmount").hasJsonPath()
                .jsonPath("$.transactions[1].destinationAmount").isEqualTo(null)
                .jsonPath("$.transactions[1].originalAmount").hasJsonPath()
                .jsonPath("$.transactions[1].originalAmount").isEqualTo(null)
                .jsonPath("$.transactions[1].originalCurrencyCode").hasJsonPath()
                .jsonPath("$.transactions[1].originalCurrencyCode").isEqualTo(null)
                .jsonPath("$.totalsByType[0].type").isEqualTo("EXPENSE")
                .jsonPath("$.totalsByType[0].total").isEqualTo(85000.0)
                .jsonPath("$.totalsByType[0].count").isEqualTo(1)
                .jsonPath("$.totalsByType[2].type").isEqualTo("TRANSFER")
                .jsonPath("$.totalsByCategory.length()").isEqualTo(1)
                .jsonPath("$.totalsByCategory[0].categoryName").isEqualTo("Mercado")
                .jsonPath("$.net").isEqualTo(-85000.0)
                .jsonPath("$.userId").doesNotExist();
    }

    @Test
    void devuelveLoRecibidoDeUnGastoConvertido() {
        TransactionReport reporte = TransactionReport.of("COP", sinFiltros(), List.of(
                unGastoConvertido("2026-09-10T20:00:00Z")), AHORA);
        when(reportes.transactions(eq(USER_ID), any(), any(), any(), any(), any())).thenReturn(Mono.just(reporte));

        webTestClient.mutateWith(tokenDelUsuario()).get().uri(RANGO)
                .exchange()
                .expectStatus().isOk()
                .expectBody()
                .jsonPath("$.transactions[0].amount").isEqualTo(10.0)
                .jsonPath("$.transactions[0].currencyCode").isEqualTo("USD")
                .jsonPath("$.transactions[0].originalAmount").isEqualTo(41000.0)
                .jsonPath("$.transactions[0].originalCurrencyCode").isEqualTo("COP");
    }

    @Test
    void marcaCadaMovimientoProgramadoSegunElInstanteDelReporte() {
        TransactionReport reporte = TransactionReport.of("COP", sinFiltros(), List.of(
                unGasto(MERCADO_ID, "Mercado", "85000.0000", "2026-09-02T15:00:00Z"),
                unGasto(MERCADO_ID, "Mercado", "40000.0000", "2026-10-15T15:00:00Z")), AHORA);
        when(reportes.transactions(eq(USER_ID), any(), any(), any(), any(), any())).thenReturn(Mono.just(reporte));

        webTestClient.mutateWith(tokenDelUsuario()).get().uri(RANGO)
                .exchange()
                .expectStatus().isOk()
                .expectBody()
                .jsonPath("$.transactions[0].occurredAt").isEqualTo("2026-10-15T15:00:00Z")
                .jsonPath("$.transactions[0].scheduled").isEqualTo(true)
                .jsonPath("$.transactions[1].scheduled").isEqualTo(false)
                .jsonPath("$.totalsByType[0].total").isEqualTo(85000.0)
                .jsonPath("$.net").isEqualTo(-85000.0);
    }

    @Test
    void cadaMovimientoTraeLaSerieDeLaQueEsOcurrencia() {
        UUID serie = UUID.fromString("80000000-0000-7000-8000-000000000001");
        TransactionReport reporte = TransactionReport.of("COP", sinFiltros(), List.of(
                unGasto(MERCADO_ID, "Mercado", "85000.0000", "2026-09-02T15:00:00Z"),
                deLaSerie(unGasto(MERCADO_ID, "Mercado", "44900.0000", "2026-09-15T05:00:00Z"), serie)),
                AHORA);
        when(reportes.transactions(eq(USER_ID), any(), any(), any(), any(), any())).thenReturn(Mono.just(reporte));

        webTestClient.mutateWith(tokenDelUsuario()).get().uri(RANGO)
                .exchange()
                .expectStatus().isOk()
                .expectBody()
                .jsonPath("$.transactions[0].recurrenceId").isEqualTo(serie.toString())
                .jsonPath("$.transactions[1].recurrenceId").isEqualTo(null);
    }

    @Test
    void cadaMovimientoTraeLaCuotaQueEs() {
        UUID compra = UUID.fromString("90000000-0000-7000-8000-000000000001");
        TransactionReport reporte = TransactionReport.of("COP", sinFiltros(), List.of(
                unGasto(MERCADO_ID, "Mercado", "85000.0000", "2026-09-02T15:00:00Z"),
                cuota(unGasto(MERCADO_ID, "Mercado", "424000.0000", "2026-09-05T05:00:00Z"), compra)),
                AHORA);
        when(reportes.transactions(eq(USER_ID), any(), any(), any(), any(), any())).thenReturn(Mono.just(reporte));

        webTestClient.mutateWith(tokenDelUsuario()).get().uri(RANGO)
                .exchange()
                .expectStatus().isOk()
                .expectBody()
                .jsonPath("$.transactions[0].installment.purchaseId").isEqualTo(compra.toString())
                .jsonPath("$.transactions[0].installment.number").isEqualTo(1)
                .jsonPath("$.transactions[0].installment.count").isEqualTo(3)
                .jsonPath("$.transactions[0].installment.principal").doesNotExist()
                .jsonPath("$.transactions[1].installment").isEqualTo(null);
    }

    static Stream<Arguments> unParametroInvalido() {        return Stream.of(
                Arguments.of(RUTA + "?to=2026-09-30", "from"),
                Arguments.of(RUTA + "?from=2026-09-01", "to"),
                Arguments.of(RUTA + "?from=&to=2026-09-30", "from"),
                Arguments.of(RUTA + "?from=2026-09-01&to=2026-10-1", "to"),
                Arguments.of(RUTA + "?from=2026/09/01&to=2026-09-30", "from"),
                Arguments.of(RUTA + "?from=01-09-2026&to=2026-09-30", "from"),
                Arguments.of(RUTA + "?from=2026-02-30&to=2026-03-31", "from"),
                Arguments.of(RANGO + "&categoryId=abc", "categoryId"),
                Arguments.of(RANGO + "&categoryId=" + MERCADO_ID + ",abc", "categoryId"),
                Arguments.of(RANGO + "&accountId=abc", "accountId"),
                Arguments.of(RANGO + "&accountId=" + CUENTA_ID + ",abc", "accountId"),
                Arguments.of(RANGO + "&type=PAGO", "type"));
    }

    @ParameterizedTest(name = "{0} -> {1}")
    @MethodSource("unParametroInvalido")
    void unParametroInvalidoEs400EnSuCampoSinConsultar(String uri, String campo) {
        webTestClient.mutateWith(tokenDelUsuario()).get().uri(uri)
                .exchange()
                .expectStatus().isBadRequest()
                .expectBody()
                .jsonPath("$.errors.length()").isEqualTo(1)
                .jsonPath("$.errors[0].code").isEqualTo("VALIDATION_ERROR")
                .jsonPath("$.errors[0].field").isEqualTo(campo);

        verifyNoInteractions(reportes);
    }

    static Stream<Arguments> filtroConMasDeCincuentaValores() {
        String cincuentaYUnTiposComa = String.join(",", Collections.nCopies(51, "EXPENSE"));
        String cincuentaYUnTiposRepetidos = String.join("&type=", Collections.nCopies(51, "EXPENSE"));
        String cincuentaYUnaCategoriasComa = String.join(",", Collections.nCopies(51, MERCADO_ID.toString()));
        String cincuentaYUnaCategoriasRepetidas = String.join("&categoryId=",
                Collections.nCopies(51, MERCADO_ID.toString()));
        String cincuentaYUnaCuentasComa = String.join(",", Collections.nCopies(51, CUENTA_ID.toString()));
        String cincuentaYUnaCuentasRepetidas = String.join("&accountId=",
                Collections.nCopies(51, CUENTA_ID.toString()));
        return Stream.of(
                Arguments.of(RANGO + "&categoryId=" + cincuentaYUnaCategoriasComa, "categoryId"),
                Arguments.of(RANGO + "&categoryId=" + cincuentaYUnaCategoriasRepetidas, "categoryId"),
                Arguments.of(RANGO + "&accountId=" + cincuentaYUnaCuentasComa, "accountId"),
                Arguments.of(RANGO + "&accountId=" + cincuentaYUnaCuentasRepetidas, "accountId"),
                Arguments.of(RANGO + "&type=" + cincuentaYUnTiposComa, "type"),
                Arguments.of(RANGO + "&type=" + cincuentaYUnTiposRepetidos, "type"));
    }

    @ParameterizedTest(name = "{1}")
    @MethodSource("filtroConMasDeCincuentaValores")
    void rechazaMasDeCincuentaValoresEnUnFiltroSinConsultar(String uri, String campo) {
        webTestClient.mutateWith(tokenDelUsuario()).get().uri(uri)
                .exchange()
                .expectStatus().isBadRequest()
                .expectBody()
                .jsonPath("$.errors.length()").isEqualTo(1)
                .jsonPath("$.errors[0].code").isEqualTo("VALIDATION_ERROR")
                .jsonPath("$.errors[0].field").isEqualTo(campo)
                .jsonPath("$.errors[0].description").isEqualTo("El filtro admite como maximo 50 valores");

        verifyNoInteractions(reportes);
    }

    @Test
    void resuelveEnInglesElMensajeDeFiltroConMasDeCincuentaValores() {
        String cincuentaYUnTipos = String.join(",", Collections.nCopies(51, "EXPENSE"));

        webTestClient.mutateWith(tokenDelUsuario("en")).get().uri(RANGO + "&type=" + cincuentaYUnTipos)
                .exchange()
                .expectStatus().isBadRequest()
                .expectBody()
                .jsonPath("$.errors[0].code").isEqualTo("VALIDATION_ERROR")
                .jsonPath("$.errors[0].field").isEqualTo("type")
                .jsonPath("$.errors[0].description").isEqualTo("A filter accepts at most 50 values");

        verifyNoInteractions(reportes);
    }

    @Test
    void aceptaCincuentaValoresValidosEnLosFiltros() {
        respondeVacio();
        List<UUID> cincuentaCategorias = IntStream.range(0, 50)
                .mapToObj(i -> UUID.fromString(String.format("11111111-0000-7000-8000-%012d", i)))
                .toList();
        List<UUID> cincuentaCuentas = IntStream.range(0, 50)
                .mapToObj(i -> UUID.fromString(String.format("22222222-0000-7000-8000-%012d", i)))
                .toList();
        String queryCategorias = cincuentaCategorias.stream().map(UUID::toString).collect(Collectors.joining(","));
        String queryCuentas = cincuentaCuentas.stream().map(UUID::toString).collect(Collectors.joining(","));
        String queryTipos = String.join(",", Collections.nCopies(50, "EXPENSE"));

        webTestClient.mutateWith(tokenDelUsuario()).get()
                .uri(RANGO + "&categoryId=" + queryCategorias + "&accountId=" + queryCuentas + "&type=" + queryTipos)
                .exchange()
                .expectStatus().isOk();

        verify(reportes).transactions(USER_ID, DESDE, HASTA, Set.copyOf(cincuentaCategorias),
                Set.copyOf(cincuentaCuentas), Set.of(TransactionType.EXPENSE));
    }

    @Test
    void devuelve401SinCredenciales() {
        webTestClient.get().uri(RANGO)
                .exchange()
                .expectStatus().isUnauthorized();

        verifyNoInteractions(reportes);
    }

    private static final String SALDO = "/reports/balance";
    private static final LocalDate PRIMERO = LocalDate.of(2026, 10, 1);
    private static final LocalDate ULTIMO = LocalDate.of(2026, 10, 31);

    private void saldoDelEscenario() {
        when(reportes.balance(eq(USER_ID), any(), any()))
                .thenReturn(Mono.just(Balance.of(PRIMERO, ULTIMO, sumasDelEscenario(), List.of(efectivo(), visa()))));
    }

    @Test
    void elSaldoSinParametrosLlegaAlPuertoSinRango() {
        saldoDelEscenario();

        webTestClient.mutateWith(tokenDelUsuario()).get().uri(SALDO)
                .exchange()
                .expectStatus().isOk();

        verify(reportes).balance(USER_ID, null, null);
    }

    @Test
    void elSaldoConRangoLlegaAlPuertoConLasFechas() {
        saldoDelEscenario();

        webTestClient.mutateWith(tokenDelUsuario()).get().uri(SALDO + "?from=2026-10-01&to=2026-10-31")
                .exchange()
                .expectStatus().isOk();

        verify(reportes).balance(USER_ID, PRIMERO, ULTIMO);
    }

    @Test
    void elSaldoSinUnoDeLosExtremosLoPasaComoNulo() {
        saldoDelEscenario();

        webTestClient.mutateWith(tokenDelUsuario()).get().uri(SALDO + "?from=2026-10-01")
                .exchange()
                .expectStatus().isOk();

        verify(reportes).balance(USER_ID, PRIMERO, null);
    }

    @Test
    void devuelveElSaldoConElFormatoDelContrato() {
        saldoDelEscenario();

        webTestClient.mutateWith(tokenDelUsuario()).get().uri(SALDO)
                .exchange()
                .expectStatus().isOk()
                .expectBody()
                .jsonPath("$.currencyCode").isEqualTo("COP")
                .jsonPath("$.period.from").isEqualTo("2026-10-01")
                .jsonPath("$.period.to").isEqualTo("2026-10-31")
                .jsonPath("$.period.income").isEqualTo(5300000.0)
                .jsonPath("$.period.expense").isEqualTo(1905500.0)
                .jsonPath("$.period.net").isEqualTo(3394500.0)
                .jsonPath("$.allTime.income").isEqualTo(14300000.0)
                .jsonPath("$.allTime.expense").isEqualTo(5170500.0)
                .jsonPath("$.allTime.net").isEqualTo(9129500.0)
                .jsonPath("$.allTime.from").doesNotExist()
                .jsonPath("$.debitBalance").isEqualTo(12375000.0)
                .jsonPath("$.accounts.length()").isEqualTo(2)
                .jsonPath("$.accounts[0].name").isEqualTo("Efectivo")
                .jsonPath("$.accounts[0].type").isEqualTo("CASH")
                .jsonPath("$.accounts[0].creditLimit").isEqualTo(null)
                .jsonPath("$.accounts[0].availableCredit").isEqualTo(null)
                .jsonPath("$.accounts[1].id").isEqualTo(visa().id().toString())
                .jsonPath("$.accounts[1].currencyCode").isEqualTo("COP")
                .jsonPath("$.accounts[1].currentBalance").isEqualTo(-658000.0)
                .jsonPath("$.accounts[1].creditLimit").isEqualTo(5000000.0)
                .jsonPath("$.accounts[1].availableCredit").isEqualTo(4342000.0)
                .jsonPath("$.accounts[1].initialBalance").doesNotExist()
                .jsonPath("$.userId").doesNotExist();
    }

    static Stream<Arguments> unaFechaDeSaldoInvalida() {
        return Stream.of(
                Arguments.of(SALDO + "?from=2026/10/01&to=2026-10-31", "from"),
                Arguments.of(SALDO + "?from=2026-02-30&to=2026-03-31", "from"),
                Arguments.of(SALDO + "?from=2026-10-01&to=2026-10-1", "to"));
    }

    @ParameterizedTest(name = "{0} -> {1}")
    @MethodSource("unaFechaDeSaldoInvalida")
    void unaFechaDeSaldoInvalidaEs400EnSuCampoSinConsultar(String uri, String campo) {
        webTestClient.mutateWith(tokenDelUsuario()).get().uri(uri)
                .exchange()
                .expectStatus().isBadRequest()
                .expectBody()
                .jsonPath("$.errors.length()").isEqualTo(1)
                .jsonPath("$.errors[0].code").isEqualTo("VALIDATION_ERROR")
                .jsonPath("$.errors[0].field").isEqualTo(campo);

        verifyNoInteractions(reportes);
    }
}
