package com.oscargabriel.financeapp.core.infrastructure.adapter.in.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.reactive.server.SecurityMockServerConfigurers.mockJwt;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webflux.test.autoconfigure.WebFluxTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.test.web.reactive.server.SecurityMockServerConfigurers.JwtMutator;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.reactive.server.WebTestClient;

import com.oscargabriel.financeapp.compartido.domain.exceptions.DomainException;
import com.oscargabriel.financeapp.compartido.domain.exceptions.ErrorCategory;
import com.oscargabriel.financeapp.compartido.domain.exceptions.ErrorCodes;
import com.oscargabriel.financeapp.compartido.domain.exceptions.DomainError;
import com.oscargabriel.financeapp.core.domain.model.ApprovalChoice;
import com.oscargabriel.financeapp.core.domain.model.CreateTransactionCommand;
import com.oscargabriel.financeapp.core.domain.model.FailedApproval;
import com.oscargabriel.financeapp.core.domain.model.OriginalAmount;
import com.oscargabriel.financeapp.core.domain.model.PendingBatchApproval;
import com.oscargabriel.financeapp.core.domain.model.ShareStatus;
import com.oscargabriel.financeapp.core.domain.model.Sharing;
import com.oscargabriel.financeapp.core.domain.model.Transaction;
import com.oscargabriel.financeapp.core.domain.model.TransactionOrigin;
import com.oscargabriel.financeapp.core.domain.model.TransactionStatus;
import com.oscargabriel.financeapp.core.domain.model.TransactionType;
import com.oscargabriel.financeapp.core.domain.model.UpdateTransactionCommand;
import com.oscargabriel.financeapp.core.domain.port.in.DescribeSharingPort;
import com.oscargabriel.financeapp.core.domain.port.in.TransactionPort;
import com.oscargabriel.financeapp.compartido.infrastructure.config.JwtConfig;
import com.oscargabriel.financeapp.compartido.support.SesionSiempreAbierta;
import com.oscargabriel.financeapp.compartido.infrastructure.config.SecurityConfig;
import com.oscargabriel.financeapp.compartido.support.RelojFijo;
import com.oscargabriel.financeapp.core.support.TransactionMother;

import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/** Sin el base-path /api, igual que el resto de slices: la ruta completa la cubre TransactionsIT. */
@WebFluxTest(TransactionController.class)
@Import({SecurityConfig.class, JwtConfig.class, SesionSiempreAbierta.class, RelojFijo.class})
class TransactionControllerTest {

    private static final String URI_BASE = "/transactions";

    private static final UUID GASTO_ID = UUID.fromString("50000000-0000-7000-8000-000000000001");
    private static final UUID TRANSFERENCIA_ID = UUID.fromString("50000000-0000-7000-8000-000000000002");

    private static final UUID GRUPO_ID = UUID.fromString("71000000-0000-7000-8000-000000000001");

    private static final UUID PARTE_ID = UUID.fromString("72000000-0000-7000-8000-000000000001");

    private static final String LOTE = """
            [{"type": "EXPENSE", "accountId": "30000000-0000-7000-8000-000000000001",
              "categoryId": "40000000-0000-7000-8000-000000000001", "amount": 50000,
              "description": "Mercado", "notes": "Pagado en efectivo", "occurredAt": "2026-09-20T10:15:00-05:00"},
             {"type": "TRANSFER", "accountId": "30000000-0000-7000-8000-000000000001",
              "destinationAccountId": "30000000-0000-7000-8000-000000000002", "amount": 100000,
              "currencyCode": "COP", "description": "Ahorro",
              "occurredAt": "2026-09-20T11:00:00-05:00"}]
            """;

    @Autowired
    private WebTestClient webTestClient;

    @MockitoBean
    private TransactionPort movimientos;

    @MockitoBean
    private DescribeSharingPort describeSharing;

    /** Sin nada compartido, salvo que el test diga otra cosa. */
    @BeforeEach
    void sinCompartir() {
        when(describeSharing.describe(any(), anyList())).thenReturn(Mono.just(Map.of()));
    }

    private static JwtMutator tokenDelUsuario() {
        return mockJwt().jwt(jwt -> jwt.subject(TransactionMother.USER_ID.toString()));
    }

    @Test
    void devuelve401CuandoNoHayCredenciales() {
        webTestClient.post().uri(URI_BASE)
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue(LOTE)
                .exchange()
                .expectStatus().isUnauthorized();

        verifyNoInteractions(movimientos);
    }

    @Test
    void respondeCreadoConLosMovimientosEnElOrdenQueLosEntregaElCasoDeUso() {
        when(movimientos.create(eq(TransactionMother.USER_ID), eq(TransactionOrigin.WEB), eq(TransactionStatus.CONFIRMED), anyList()))
                .thenReturn(Flux.just(gasto(), transferencia()));

        webTestClient.mutateWith(tokenDelUsuario()).post().uri(URI_BASE)
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue(LOTE)
                .exchange()
                .expectStatus().isCreated()
                .expectBody()
                .jsonPath("$").isArray()
                .jsonPath("$.length()").isEqualTo(2)
                .jsonPath("$[0].id").isEqualTo(GASTO_ID.toString())
                .jsonPath("$[0].type").isEqualTo("EXPENSE")
                .jsonPath("$[0].accountId").isEqualTo(TransactionMother.ORIGEN_ID.toString())
                .jsonPath("$[0].categoryId").isEqualTo(TransactionMother.MERCADO_ID.toString())
                .jsonPath("$[0].destinationAccountId").isEqualTo(null)
                .jsonPath("$[0].amount").isEqualTo(50000)
                .jsonPath("$[0].currencyCode").isEqualTo("COP")
                .jsonPath("$[0].description").isEqualTo("Mercado")
                .jsonPath("$[0].notes").isEqualTo("Pagado en efectivo")
                .jsonPath("$[0].occurredAt").isEqualTo("2026-09-20T15:15:00Z")
                .jsonPath("$[0].status").isEqualTo("CONFIRMED")
                .jsonPath("$[0].origin").isEqualTo("WEB")
                .jsonPath("$[0].userId").doesNotExist()
                .jsonPath("$[1].id").isEqualTo(TRANSFERENCIA_ID.toString())
                .jsonPath("$[1].destinationAccountId").isEqualTo(TransactionMother.DESTINO_ID.toString())
                .jsonPath("$[1].categoryId").isEqualTo(null);
    }

    /** FA-51: lo que entra al destino y lo recibido antes de convertir, en null cuando no aplican. */
    @Test
    void devuelveLosCamposDeMonedaDeCadaMovimiento() {
        Transaction convertido = TransactionMother.convertidoDesde(gasto(),
                new OriginalAmount(new BigDecimal("12.5"), "USD"));
        Transaction entreMonedas = TransactionMother.haciaOtraMoneda(transferencia(), TransactionMother.USD_ID,
                new BigDecimal("24.39"));
        when(movimientos.create(eq(TransactionMother.USER_ID), eq(TransactionOrigin.WEB), eq(TransactionStatus.CONFIRMED), anyList()))
                .thenReturn(Flux.just(convertido, entreMonedas, gasto()));

        webTestClient.mutateWith(tokenDelUsuario()).post().uri(URI_BASE)
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue(LOTE)
                .exchange()
                .expectStatus().isCreated()
                .expectBody()
                .jsonPath("$[0].status").isEqualTo("PENDING")
                .jsonPath("$[0].originalAmount").isEqualTo(12.5)
                .jsonPath("$[0].originalCurrencyCode").isEqualTo("USD")
                .jsonPath("$[0].destinationAmount").isEqualTo(null)
                .jsonPath("$[1].destinationAmount").isEqualTo(24.39)
                .jsonPath("$[1].originalAmount").isEqualTo(null)
                .jsonPath("$[2].destinationAmount").isEqualTo(null)
                .jsonPath("$[2].originalAmount").isEqualTo(null)
                .jsonPath("$[2].originalCurrencyCode").isEqualTo(null);
    }

    @Test
    void marcaComoProgramadoElMovimientoConFechaPosteriorAlReloj() {
        when(movimientos.create(eq(TransactionMother.USER_ID), eq(TransactionOrigin.WEB), eq(TransactionStatus.CONFIRMED), anyList()))
                .thenReturn(Flux.just(gasto(), TransactionMother.conFecha(transferencia(), RelojFijo.DESPUES)));

        webTestClient.mutateWith(tokenDelUsuario()).post().uri(URI_BASE)
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue(LOTE)
                .exchange()
                .expectStatus().isCreated()
                .expectBody()
                .jsonPath("$[0].scheduled").isEqualTo(false)
                .jsonPath("$[1].scheduled").isEqualTo(true);
    }

    @Test
    void laMarcaDeProgramadoEnElCuerpoSeIgnora() {
        when(movimientos.create(eq(TransactionMother.USER_ID), eq(TransactionOrigin.WEB), eq(TransactionStatus.CONFIRMED), anyList()))
                .thenReturn(Flux.just(gasto()));

        webTestClient.mutateWith(tokenDelUsuario()).post().uri(URI_BASE)
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue("""
                        [{"type": "EXPENSE", "accountId": "30000000-0000-7000-8000-000000000001",
                          "categoryId": "40000000-0000-7000-8000-000000000001", "amount": 50000,
                          "description": "Mercado", "scheduled": true}]
                        """)
                .exchange()
                .expectStatus().isCreated()
                .expectBody()
                .jsonPath("$[0].scheduled").isEqualTo(false);
    }

    @Test
    void pasaAlCasoDeUsoElUsuarioDelTokenYCadaElementoTalCualLlega() {
        when(movimientos.create(eq(TransactionMother.USER_ID), eq(TransactionOrigin.WEB), eq(TransactionStatus.CONFIRMED), anyList()))
                .thenReturn(Flux.just(gasto(), transferencia()));

        webTestClient.mutateWith(tokenDelUsuario()).post().uri(URI_BASE)
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue(LOTE)
                .exchange()
                .expectStatus().isCreated();

        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<CreateTransactionCommand>> lote = ArgumentCaptor.forClass(List.class);
        verify(movimientos).create(eq(TransactionMother.USER_ID), eq(TransactionOrigin.WEB), eq(TransactionStatus.CONFIRMED), lote.capture());
        assertThat(lote.getValue()).containsExactly(
                new CreateTransactionCommand("EXPENSE", "30000000-0000-7000-8000-000000000001", null,
                        "40000000-0000-7000-8000-000000000001", new BigDecimal("50000"), null, null,
                        "Mercado", "Pagado en efectivo", "2026-09-20T10:15:00-05:00", null),
                new CreateTransactionCommand("TRANSFER", "30000000-0000-7000-8000-000000000001",
                        "30000000-0000-7000-8000-000000000002", null, new BigDecimal("100000"),
                        null, "COP", "Ahorro", null, "2026-09-20T11:00:00-05:00", null));
    }

    /** La fecha la pone el caso de uso: el controlador no la exige ni la inventa (FA-60). */
    @Test
    void unElementoSinFechaLlegaAlCasoDeUsoSinFecha() {
        when(movimientos.create(eq(TransactionMother.USER_ID), eq(TransactionOrigin.WEB), eq(TransactionStatus.CONFIRMED), anyList())).thenReturn(Flux.just(gasto()));

        webTestClient.mutateWith(tokenDelUsuario()).post().uri(URI_BASE)
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue("""
                        [{"type": "EXPENSE", "accountId": "30000000-0000-7000-8000-000000000001",
                          "categoryId": "40000000-0000-7000-8000-000000000001", "amount": 50000,
                          "description": "Mercado"}]
                        """)
                .exchange()
                .expectStatus().isCreated();

        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<CreateTransactionCommand>> lote = ArgumentCaptor.forClass(List.class);
        verify(movimientos).create(eq(TransactionMother.USER_ID), eq(TransactionOrigin.WEB), eq(TransactionStatus.CONFIRMED), lote.capture());
        assertThat(lote.getValue()).singleElement()
                .extracting(CreateTransactionCommand::occurredAt).isNull();
    }

    /** Las reglas de cada elemento viven en el record: el lote invalido no llega al caso de uso. */
    @Test
    void devuelve400ConLosErroresDeCadaElementoIndexadosSinLlamarAlCasoDeUso() {
        webTestClient.mutateWith(tokenDelUsuario()).post().uri(URI_BASE)
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue("""
                        [{"type": "EXPENSE", "accountId": "30000000-0000-7000-8000-000000000001",
                          "categoryId": "40000000-0000-7000-8000-000000000001", "amount": 50000,
                          "description": "Mercado", "occurredAt": "2026-09-20T10:15:00-05:00"},
                         {"type": "TRANSFER", "accountId": "30000000-0000-7000-8000-000000000001",
                          "amount": -5, "currencyCode": "USDX", "description": "Ahorro",
                          "occurredAt": "2026-09-20T11:00:00-05:00"}]
                        """)
                .exchange()
                .expectStatus().isBadRequest()
                .expectBody()
                .jsonPath("$.errors.length()").isEqualTo(3)
                .jsonPath("$.errors[?(@.field == '[1].amount')].description")
                .isEqualTo("El monto debe ser mayor que cero: el signo lo da el tipo")
                .jsonPath("$.errors[?(@.field == '[1].currencyCode')].description")
                .isEqualTo("La moneda debe ser un codigo ISO 4217 de 3 letras")
                .jsonPath("$.errors[?(@.field == '[1].destinationAccountId')].description")
                .isEqualTo("La cuenta destino es obligatoria")
                .jsonPath("$.errors[?(@.code != 'VALIDATION_ERROR')]").isEmpty();

        verifyNoInteractions(movimientos);
    }

    @Test
    void unElementoNuloEsUnErrorDeEseIndice() {
        webTestClient.mutateWith(tokenDelUsuario()).post().uri(URI_BASE)
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue("""
                        [{"type": "EXPENSE", "accountId": "30000000-0000-7000-8000-000000000001",
                          "categoryId": "40000000-0000-7000-8000-000000000001", "amount": 50000,
                          "description": "Mercado", "occurredAt": "2026-09-20T10:15:00-05:00"},
                         null]
                        """)
                .exchange()
                .expectStatus().isBadRequest()
                .expectBody()
                .jsonPath("$.errors.length()").isEqualTo(1)
                .jsonPath("$.errors[0].code").isEqualTo(ErrorCodes.VALIDATION_ERROR.getCode())
                .jsonPath("$.errors[0].description").isEqualTo("El elemento no puede ser nulo")
                .jsonPath("$.errors[0].field").isEqualTo("[1]");

        verifyNoInteractions(movimientos);
    }

    @Test
    void rechazaUnLoteVacio() {
        rechazaElTamano("[]");
    }

    @Test
    void rechazaUnLoteDeMasDeQuinientos() {
        String elemento = """
                {"type": "EXPENSE", "accountId": "30000000-0000-7000-8000-000000000001",
                 "categoryId": "40000000-0000-7000-8000-000000000001", "amount": 1,
                 "description": "x", "occurredAt": "2026-09-20T10:15:00-05:00"}""";
        rechazaElTamano("[" + String.join(",", java.util.Collections.nCopies(501, elemento)) + "]");
    }

    /**
     * Con el tamano fuera del tope el lote se rechaza entero: reportar ademas los errores de 501
     * elementos devolveria miles de entradas por un unico problema.
     */
    @Test
    void elTamanoInvalidoTapaLosErroresDeLosElementos() {
        rechazaElTamano("[" + String.join(",", java.util.Collections.nCopies(501, "{}")) + "]");
    }

    private void rechazaElTamano(String lote) {
        webTestClient.mutateWith(tokenDelUsuario()).post().uri(URI_BASE)
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue(lote)
                .exchange()
                .expectStatus().isBadRequest()
                .expectBody()
                .jsonPath("$.errors.length()").isEqualTo(1)
                .jsonPath("$.errors[0].code").isEqualTo(ErrorCodes.VALIDATION_ERROR.getCode())
                .jsonPath("$.errors[0].description").isEqualTo("El lote debe tener entre 1 y 500 movimientos")
                .jsonPath("$.errors[0].field").isEqualTo("body");

        verifyNoInteractions(movimientos);
    }

    /** Que las cuentas y categorias existan y sean del usuario lo sigue reportando el caso de uso. */
    @Test
    void devuelveLosErroresIndexadosDelCasoDeUso() {
        when(movimientos.create(eq(TransactionMother.USER_ID), eq(TransactionOrigin.WEB), eq(TransactionStatus.CONFIRMED), anyList()))
                .thenReturn(Flux.error(new DomainException(ErrorCategory.INVALID_INPUT,
                        ErrorCodes.VALIDATION_ERROR, "La cuenta no existe", "[1].accountId")));

        webTestClient.mutateWith(tokenDelUsuario()).post().uri(URI_BASE)
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue(LOTE)
                .exchange()
                .expectStatus().isBadRequest()
                .expectBody()
                .jsonPath("$.errors[0].code").isEqualTo(ErrorCodes.VALIDATION_ERROR.getCode())
                .jsonPath("$.errors[0].field").isEqualTo("[1].accountId");
    }

    /**
     * Si el controlador transmitiera el Flux, el 201 y los primeros elementos saldrian antes de que
     * falle un INSERT posterior: la base hace rollback, pero el cliente creeria que esos entraron.
     */
    @Test
    void noRespondeCreadoSiElLoteFallaDespuesDelPrimerMovimiento() {
        when(movimientos.create(eq(TransactionMother.USER_ID), eq(TransactionOrigin.WEB), eq(TransactionStatus.CONFIRMED), anyList()))
                .thenReturn(Flux.concat(Flux.just(gasto()), Flux.error(new IllegalStateException("fallo el INSERT 2"))));

        webTestClient.mutateWith(tokenDelUsuario()).post().uri(URI_BASE)
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue(LOTE)
                .exchange()
                .expectStatus().is5xxServerError()
                .expectBody()
                .jsonPath("$.errors[0].code").isEqualTo(ErrorCodes.INTERNAL_SERVER_ERROR.getCode())
                .jsonPath("$[0]").doesNotExist();
    }

    @Test
    void devuelve401CuandoElSubjectDelTokenNoEsUnUuid() {
        webTestClient.mutateWith(mockJwt().jwt(jwt -> jwt.subject("no-es-uuid")))
                .post().uri(URI_BASE)
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue(LOTE)
                .exchange()
                .expectStatus().isUnauthorized()
                .expectBody()
                .jsonPath("$.errors[0].code").isEqualTo(ErrorCodes.UNAUTHENTICATED.getCode());

        verifyNoInteractions(movimientos);
    }

    @Test
    void modificaElMovimientoDelUsuarioYLoDevuelveCompleto() {
        when(movimientos.update(eq(TransactionMother.USER_ID), eq(GASTO_ID), any()))
                .thenReturn(Mono.just(gasto()));

        webTestClient.mutateWith(tokenDelUsuario()).patch().uri(URI_BASE + "/" + GASTO_ID)
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue("""
                        {"amount": 50000, "description": "Mercado", "notes": "se ignora"}
                        """)
                .exchange()
                .expectStatus().isOk()
                .expectBody()
                .jsonPath("$.id").isEqualTo(GASTO_ID.toString())
                .jsonPath("$.type").isEqualTo("EXPENSE")
                .jsonPath("$.amount").isEqualTo(50000)
                .jsonPath("$.occurredAt").isEqualTo("2026-09-20T15:15:00Z")
                .jsonPath("$.recurrenceId").isEqualTo(null)
                .jsonPath("$.installment").isEqualTo(null)
                .jsonPath("$.userId").doesNotExist();

        verify(movimientos).update(TransactionMother.USER_ID, GASTO_ID,
                new UpdateTransactionCommand(null, null, null, null, new BigDecimal("50000"), "Mercado", null, null));
    }

    @Test
    void elPatchQueLlevaLaFechaAlFuturoDevuelveElMovimientoProgramado() {
        when(movimientos.update(eq(TransactionMother.USER_ID), eq(GASTO_ID), any()))
                .thenReturn(Mono.just(TransactionMother.conFecha(gasto(), RelojFijo.DESPUES)));

        webTestClient.mutateWith(tokenDelUsuario()).patch().uri(URI_BASE + "/" + GASTO_ID)
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue("""
                        {"occurredAt": "2026-11-08T12:00:00-05:00"}
                        """)
                .exchange()
                .expectStatus().isOk()
                .expectBody()
                .jsonPath("$.occurredAt").isEqualTo("2026-11-08T17:00:00Z")
                .jsonPath("$.scheduled").isEqualTo(true);
    }

    @Test
    void unaCuotaModificadaDiceDeQueCompraEsYSuNumeroSinElCapital() {
        UUID compra = UUID.fromString("90000000-0000-7000-8000-000000000001");
        when(movimientos.update(eq(TransactionMother.USER_ID), eq(GASTO_ID), any()))
                .thenReturn(Mono.just(TransactionMother.cuota(gasto(), compra)));

        webTestClient.mutateWith(tokenDelUsuario()).patch().uri(URI_BASE + "/" + GASTO_ID)
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue("{\"amount\": 400000, \"installment\": null}")
                .exchange()
                .expectStatus().isOk()
                .expectBody()
                .jsonPath("$.installment.purchaseId").isEqualTo(compra.toString())
                .jsonPath("$.installment.number").isEqualTo(2)
                .jsonPath("$.installment.count").isEqualTo(3)
                .jsonPath("$.installment.principal").doesNotExist();
    }

    @Test
    void unaOcurrenciaModificadaDevuelveSuSerie() {        UUID serie = UUID.fromString("80000000-0000-7000-8000-000000000001");
        when(movimientos.update(eq(TransactionMother.USER_ID), eq(GASTO_ID), any()))
                .thenReturn(Mono.just(TransactionMother.deLaSerie(gasto(), serie)));

        webTestClient.mutateWith(tokenDelUsuario()).patch().uri(URI_BASE + "/" + GASTO_ID)
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue("{\"description\": \"Netflix\", \"recurrenceId\": null}")
                .exchange()
                .expectStatus().isOk()
                .expectBody()
                .jsonPath("$.recurrenceId").isEqualTo(serie.toString());
    }

    @Test
    void unParcheVacioEsUn400SobreElCuerpoSinLlamarAlCasoDeUso() {
        webTestClient.mutateWith(tokenDelUsuario()).patch().uri(URI_BASE + "/" + GASTO_ID)
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue("""
                        {"description": null}
                        """)
                .exchange()
                .expectStatus().isBadRequest()
                .expectBody()
                .jsonPath("$.errors.length()").isEqualTo(1)
                .jsonPath("$.errors[0].code").isEqualTo(ErrorCodes.VALIDATION_ERROR.getCode())
                .jsonPath("$.errors[0].field").isEqualTo("body");

        verifyNoInteractions(movimientos);
    }

    @Test
    void unCampoDelParcheConFormatoInvalidoEsUn400SobreEseCampo() {
        webTestClient.mutateWith(tokenDelUsuario()).patch().uri(URI_BASE + "/" + GASTO_ID)
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue("""
                        {"amount": 0}
                        """)
                .exchange()
                .expectStatus().isBadRequest()
                .expectBody()
                .jsonPath("$.errors.length()").isEqualTo(1)
                .jsonPath("$.errors[0].field").isEqualTo("amount");

        verifyNoInteractions(movimientos);
    }

    @Test
    void unIdMalFormadoEnElPatchEsUn400SobreElId() {
        webTestClient.mutateWith(tokenDelUsuario()).patch().uri(URI_BASE + "/abc")
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue("""
                        {"description": "Mercado"}
                        """)
                .exchange()
                .expectStatus().isBadRequest()
                .expectBody()
                .jsonPath("$.errors[0].code").isEqualTo(ErrorCodes.VALIDATION_ERROR.getCode())
                .jsonPath("$.errors[0].field").isEqualTo("id");

        verifyNoInteractions(movimientos);
    }

    @Test
    void elPatchPropagaElNoEncontradoDelCasoDeUso() {
        when(movimientos.update(eq(TransactionMother.USER_ID), eq(GASTO_ID), any()))
                .thenReturn(Mono.error(noEncontrado()));

        webTestClient.mutateWith(tokenDelUsuario()).patch().uri(URI_BASE + "/" + GASTO_ID)
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue("""
                        {"description": "Mercado"}
                        """)
                .exchange()
                .expectStatus().isNotFound()
                .expectBody()
                .jsonPath("$.errors[0].code").isEqualTo(ErrorCodes.NOT_FOUND.getCode())
                .jsonPath("$.errors[0].field").isEqualTo("id");
    }

    @Test
    void elPatchSinCredencialesEsUn401() {
        webTestClient.patch().uri(URI_BASE + "/" + GASTO_ID)
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue("""
                        {"description": "Mercado"}
                        """)
                .exchange()
                .expectStatus().isUnauthorized();

        verifyNoInteractions(movimientos);
    }

    @Test
    void eliminaElMovimientoYRespondeSinContenido() {
        when(movimientos.delete(TransactionMother.USER_ID, GASTO_ID)).thenReturn(Mono.empty());

        webTestClient.mutateWith(tokenDelUsuario()).delete().uri(URI_BASE + "/" + GASTO_ID)
                .exchange()
                .expectStatus().isNoContent()
                .expectBody().isEmpty();

        verify(movimientos).delete(TransactionMother.USER_ID, GASTO_ID);
    }

    @Test
    void unIdMalFormadoEnElDeleteEsUn400SobreElId() {
        webTestClient.mutateWith(tokenDelUsuario()).delete().uri(URI_BASE + "/abc")
                .exchange()
                .expectStatus().isBadRequest()
                .expectBody()
                .jsonPath("$.errors[0].code").isEqualTo(ErrorCodes.VALIDATION_ERROR.getCode())
                .jsonPath("$.errors[0].field").isEqualTo("id");

        verifyNoInteractions(movimientos);
    }

    @Test
    void elDeletePropagaElNoEncontradoDelCasoDeUso() {
        when(movimientos.delete(TransactionMother.USER_ID, GASTO_ID)).thenReturn(Mono.error(noEncontrado()));

        webTestClient.mutateWith(tokenDelUsuario()).delete().uri(URI_BASE + "/" + GASTO_ID)
                .exchange()
                .expectStatus().isNotFound()
                .expectBody()
                .jsonPath("$.errors[0].code").isEqualTo(ErrorCodes.NOT_FOUND.getCode())
                .jsonPath("$.errors[0].field").isEqualTo("id");
    }

    @Test
    void elDeleteSinCredencialesEsUn401() {
        webTestClient.delete().uri(URI_BASE + "/" + GASTO_ID)
                .exchange()
                .expectStatus().isUnauthorized();

        verifyNoInteractions(movimientos);
    }

    @Test
    void listaLosPendientesDelUsuarioConSuEstadoYSuGrupo() {
        when(movimientos.pending(TransactionMother.USER_ID, Optional.empty())).thenReturn(Flux.just(
                TransactionMother.enGrupo(TransactionMother.conEstado(gasto(), TransactionStatus.PENDING), GRUPO_ID),
                TransactionMother.enGrupo(TransactionMother.conEstado(transferencia(), TransactionStatus.PENDING),
                        GRUPO_ID)));

        webTestClient.mutateWith(tokenDelUsuario()).get().uri(URI_BASE + "/pending")
                .exchange()
                .expectStatus().isOk()
                .expectBody()
                .jsonPath("$.length()").isEqualTo(2)
                .jsonPath("$[0].id").isEqualTo(GASTO_ID.toString())
                .jsonPath("$[0].status").isEqualTo("PENDING")
                .jsonPath("$[0].groupId").isEqualTo(GRUPO_ID.toString())
                .jsonPath("$[1].id").isEqualTo(TRANSFERENCIA_ID.toString())
                .jsonPath("$[1].status").isEqualTo("PENDING")
                .jsonPath("$[1].groupId").isEqualTo(GRUPO_ID.toString());
    }

    /** FIN-101 y FIN-112: el origen del correo y el del chat web salen en la lista. */
    @ParameterizedTest
    @EnumSource(value = TransactionOrigin.class, names = {"EMAIL", "WEB_CHAT"})
    void unPendienteSaleConSuOrigen(TransactionOrigin origen) {
        when(movimientos.pending(TransactionMother.USER_ID, Optional.empty())).thenReturn(Flux.just(
                TransactionMother.conOrigen(TransactionMother.enGrupo(
                        TransactionMother.conEstado(gasto(), TransactionStatus.PENDING), GRUPO_ID),
                        origen)));

        webTestClient.mutateWith(tokenDelUsuario()).get().uri(URI_BASE + "/pending")
                .exchange()
                .expectStatus().isOk()
                .expectBody()
                .jsonPath("$[0].status").isEqualTo("PENDING")
                .jsonPath("$[0].origin").isEqualTo(origen.name());
    }

    @ParameterizedTest
    @EnumSource(value = TransactionOrigin.class, names = {"EMAIL", "WEB_CHAT"})
    void unLoteQueDeclaraOtroOrigenSeGuardaComoWeb(TransactionOrigin origen) {
        when(movimientos.create(eq(TransactionMother.USER_ID), eq(TransactionOrigin.WEB), eq(TransactionStatus.CONFIRMED), anyList()))
                .thenReturn(Flux.just(gasto()));

        webTestClient.mutateWith(tokenDelUsuario()).post().uri(URI_BASE)
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue("""
                        [{"type": "EXPENSE", "accountId": "30000000-0000-7000-8000-000000000001",
                          "categoryId": "40000000-0000-7000-8000-000000000001", "amount": 50000,
                          "description": "Mercado", "occurredAt": "2026-09-20T10:15:00-05:00", "origin": "%s"}]
                        """.formatted(origen))
                .exchange()
                .expectStatus().isCreated()
                .expectBody()
                .jsonPath("$[0].origin").isEqualTo("WEB");
    }

    @Test
    void unMovimientoSinCompartirTraeLosTresCamposEnNull() {
        when(movimientos.create(eq(TransactionMother.USER_ID), eq(TransactionOrigin.WEB), eq(TransactionStatus.CONFIRMED), anyList()))
                .thenReturn(Flux.just(gasto()));

        webTestClient.mutateWith(tokenDelUsuario()).post().uri(URI_BASE)
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue(LOTE)
                .exchange()
                .expectStatus().isCreated()
                .expectBody()
                .jsonPath("$[0].sharedBy").isEmpty()
                .jsonPath("$[0].sharedFrom").isEmpty()
                .jsonPath("$[0].shares").isEmpty();
        verify(describeSharing).describe(TransactionMother.USER_ID, List.of(GASTO_ID));
    }

    @Test
    void elGastoDeQuienPagoTraeSusPartesConLaPersonaYElEstado() {
        when(movimientos.create(eq(TransactionMother.USER_ID), eq(TransactionOrigin.WEB), eq(TransactionStatus.CONFIRMED), anyList()))
                .thenReturn(Flux.just(gasto()));
        when(describeSharing.describe(TransactionMother.USER_ID, List.of(GASTO_ID))).thenReturn(Mono.just(Map.of(
                GASTO_ID, new Sharing(null, null, List.of(new Sharing.Share(PARTE_ID,
                        new Sharing.Person("beto@correo.com", "Beto", "Debe"), new BigDecimal("30000"), "COP",
                        ShareStatus.PENDING))))));

        webTestClient.mutateWith(tokenDelUsuario()).post().uri(URI_BASE)
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue(LOTE)
                .exchange()
                .expectStatus().isCreated()
                .expectBody()
                .jsonPath("$[0].sharedBy").isEmpty()
                .jsonPath("$[0].shares.length()").isEqualTo(1)
                .jsonPath("$[0].shares[0].id").isEqualTo(PARTE_ID.toString())
                .jsonPath("$[0].shares[0].person.email").isEqualTo("beto@correo.com")
                .jsonPath("$[0].shares[0].person.firstName").isEqualTo("Beto")
                .jsonPath("$[0].shares[0].person.lastName").isEqualTo("Debe")
                .jsonPath("$[0].shares[0].amount").isEqualTo(30000)
                .jsonPath("$[0].shares[0].currencyCode").isEqualTo("COP")
                .jsonPath("$[0].shares[0].status").isEqualTo("PENDING");
    }

    /** Llega sin cuenta ni categoria hasta que quien la recibe la apruebe (FIN-66). */
    @Test
    void unPendienteCompartidoSaleSinCuentaYConQuienLoCompartioYDeQueGasto() {
        Transaction pendiente = new Transaction(GASTO_ID, TransactionMother.USER_ID, TransactionType.EXPENSE, null,
                null, null, new BigDecimal("30000"), "COP", "Cena", null, Instant.parse("2026-09-20T15:15:00Z"),
                TransactionStatus.PENDING, TransactionOrigin.WEB, null, null, null, null, GRUPO_ID,
                TransactionMother.USUARIO_B, PARTE_ID);
        when(movimientos.pending(TransactionMother.USER_ID, Optional.empty())).thenReturn(Flux.just(pendiente));
        when(describeSharing.describe(TransactionMother.USER_ID, List.of(GASTO_ID))).thenReturn(Mono.just(Map.of(
                GASTO_ID, new Sharing(new Sharing.Person("ana@correo.com", "Ana", null),
                        new Sharing.Source("Cena", new BigDecimal("90000"), "COP"), null))));

        webTestClient.mutateWith(tokenDelUsuario()).get().uri(URI_BASE + "/pending")
                .exchange()
                .expectStatus().isOk()
                .expectBody()
                .jsonPath("$[0].accountId").isEmpty()
                .jsonPath("$[0].categoryId").isEmpty()
                .jsonPath("$[0].sharedBy.email").isEqualTo("ana@correo.com")
                .jsonPath("$[0].sharedBy.firstName").isEqualTo("Ana")
                .jsonPath("$[0].sharedFrom.description").isEqualTo("Cena")
                .jsonPath("$[0].sharedFrom.amount").isEqualTo(90000)
                .jsonPath("$[0].sharedFrom.currencyCode").isEqualTo("COP")
                .jsonPath("$[0].shares").isEmpty();
    }

    @Test
    void elAltaDevuelveElGrupoDeLoQueQuedoPendienteYNullEnLoConfirmado() {
        when(movimientos.create(eq(TransactionMother.USER_ID), eq(TransactionOrigin.WEB), eq(TransactionStatus.CONFIRMED), anyList()))
                .thenReturn(Flux.just(TransactionMother.enGrupo(TransactionMother.conEstado(gasto(),
                        TransactionStatus.PENDING), GRUPO_ID), transferencia()));

        webTestClient.mutateWith(tokenDelUsuario()).post().uri(URI_BASE)
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue(LOTE)
                .exchange()
                .expectStatus().isCreated()
                .expectBody()
                .jsonPath("$[0].groupId").isEqualTo(GRUPO_ID.toString())
                .jsonPath("$[1].groupId").isEmpty();
    }

    @Test
    void laListaDePendientesMarcaLosProgramados() {
        when(movimientos.pending(TransactionMother.USER_ID, Optional.empty())).thenReturn(Flux.just(
                TransactionMother.conFecha(TransactionMother.conEstado(gasto(), TransactionStatus.PENDING),
                        RelojFijo.DESPUES),
                TransactionMother.conEstado(transferencia(), TransactionStatus.PENDING)));

        webTestClient.mutateWith(tokenDelUsuario()).get().uri(URI_BASE + "/pending")
                .exchange()
                .expectStatus().isOk()
                .expectBody()
                .jsonPath("$[0].scheduled").isEqualTo(true)
                .jsonPath("$[1].scheduled").isEqualTo(false);
    }

    @Test
    void sinPendientesLaListaSaleVacia() {
        when(movimientos.pending(TransactionMother.USER_ID, Optional.empty())).thenReturn(Flux.empty());

        webTestClient.mutateWith(tokenDelUsuario()).get().uri(URI_BASE + "/pending")
                .exchange()
                .expectStatus().isOk()
                .expectBody()
                .jsonPath("$").isArray()
                .jsonPath("$.length()").isEqualTo(0);
    }

    @Test
    void apruebaYRespondeElMovimientoConfirmadoConSuGrupo() {
        when(movimientos.approve(TransactionMother.USER_ID, GASTO_ID, ApprovalChoice.NONE))
                .thenReturn(Mono.just(TransactionMother.enGrupo(gasto(), GRUPO_ID)));

        webTestClient.mutateWith(tokenDelUsuario()).post().uri(URI_BASE + "/" + GASTO_ID + "/approve")
                .exchange()
                .expectStatus().isOk()
                .expectBody()
                .jsonPath("$.id").isEqualTo(GASTO_ID.toString())
                .jsonPath("$.amount").isEqualTo(50000)
                .jsonPath("$.status").isEqualTo("CONFIRMED")
                .jsonPath("$.scheduled").isEqualTo(false)
                .jsonPath("$.groupId").isEqualTo(GRUPO_ID.toString());
    }

    @Test
    void rechazaYRespondeSinContenido() {
        when(movimientos.reject(TransactionMother.USER_ID, GASTO_ID)).thenReturn(Mono.empty());

        webTestClient.mutateWith(tokenDelUsuario()).post().uri(URI_BASE + "/" + GASTO_ID + "/reject")
                .exchange()
                .expectStatus().isNoContent()
                .expectBody().isEmpty();

        verify(movimientos).reject(TransactionMother.USER_ID, GASTO_ID);
    }

    @Test
    void unIdMalFormadoAlAprobarEsUn400SobreElId() {
        webTestClient.mutateWith(tokenDelUsuario()).post().uri(URI_BASE + "/abc/approve")
                .exchange()
                .expectStatus().isBadRequest()
                .expectBody()
                .jsonPath("$.errors[0].code").isEqualTo(ErrorCodes.VALIDATION_ERROR.getCode())
                .jsonPath("$.errors[0].field").isEqualTo("id");

        verifyNoInteractions(movimientos);
    }

    @Test
    void unIdMalFormadoAlRechazarEsUn400SobreElId() {
        webTestClient.mutateWith(tokenDelUsuario()).post().uri(URI_BASE + "/abc/reject")
                .exchange()
                .expectStatus().isBadRequest()
                .expectBody()
                .jsonPath("$.errors[0].code").isEqualTo(ErrorCodes.VALIDATION_ERROR.getCode())
                .jsonPath("$.errors[0].field").isEqualTo("id");

        verifyNoInteractions(movimientos);
    }

    @Test
    void aprobarUnConfirmadoPropagaElConflictoDelCasoDeUso() {
        when(movimientos.approve(TransactionMother.USER_ID, GASTO_ID, ApprovalChoice.NONE)).thenReturn(Mono.error(
                new DomainException(ErrorCategory.CONFLICT, ErrorCodes.INVALID_STATE,
                        "El movimiento ya esta confirmado", "status")));

        webTestClient.mutateWith(tokenDelUsuario()).post().uri(URI_BASE + "/" + GASTO_ID + "/approve")
                .exchange()
                .expectStatus().isEqualTo(HttpStatus.CONFLICT)
                .expectBody()
                .jsonPath("$.errors[0].code").isEqualTo(ErrorCodes.INVALID_STATE.getCode())
                .jsonPath("$.errors[0].field").isEqualTo("status");
    }

    @Test
    void confirmaElGrupoYRespondeLosMovimientosConfirmadosEnOrden() {
        when(movimientos.approveGroup(TransactionMother.USER_ID, GRUPO_ID)).thenReturn(Flux.just(
                TransactionMother.enGrupo(gasto(), GRUPO_ID), TransactionMother.enGrupo(transferencia(), GRUPO_ID)));

        webTestClient.mutateWith(tokenDelUsuario()).post().uri(URI_BASE + "/groups/" + GRUPO_ID + "/approve")
                .exchange()
                .expectStatus().isOk()
                .expectBody()
                .jsonPath("$.length()").isEqualTo(2)
                .jsonPath("$[0].id").isEqualTo(GASTO_ID.toString())
                .jsonPath("$[0].status").isEqualTo("CONFIRMED")
                .jsonPath("$[0].groupId").isEqualTo(GRUPO_ID.toString())
                .jsonPath("$[1].id").isEqualTo(TRANSFERENCIA_ID.toString());
    }

    /** Un pendiente compartido se aprueba con la cuenta y la categoria en el cuerpo (FIN-66). */
    @Test
    void apruebaConLaCuentaYLaCategoriaDelCuerpo() {
        ApprovalChoice eleccion = new ApprovalChoice(TransactionMother.ORIGEN_ID.toString(),
                TransactionMother.MERCADO_ID.toString());
        when(movimientos.approve(TransactionMother.USER_ID, GASTO_ID, eleccion)).thenReturn(Mono.just(gasto()));

        webTestClient.mutateWith(tokenDelUsuario()).post().uri(URI_BASE + "/" + GASTO_ID + "/approve")
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue("""
                        {"accountId": "30000000-0000-7000-8000-000000000001",
                         "categoryId": "40000000-0000-7000-8000-000000000001"}
                        """)
                .exchange()
                .expectStatus().isOk()
                .expectBody()
                .jsonPath("$.accountId").isEqualTo(TransactionMother.ORIGEN_ID.toString());
    }

    @Test
    void unCuerpoQueNoEsJsonAlAprobarEsUn400() {
        webTestClient.mutateWith(tokenDelUsuario()).post().uri(URI_BASE + "/" + GASTO_ID + "/approve")
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue("{no es json")
                .exchange()
                .expectStatus().isBadRequest()
                .expectBody()
                .jsonPath("$.errors[0].code").isEqualTo("JSON_PARSING_ERROR");
        verifyNoInteractions(movimientos);
    }

    @Test
    void descartaElGrupoYRespondeSinContenido() {
        when(movimientos.rejectGroup(TransactionMother.USER_ID, GRUPO_ID)).thenReturn(Mono.empty());

        webTestClient.mutateWith(tokenDelUsuario()).post().uri(URI_BASE + "/groups/" + GRUPO_ID + "/reject")
                .exchange()
                .expectStatus().isNoContent()
                .expectBody().isEmpty();

        verify(movimientos).rejectGroup(TransactionMother.USER_ID, GRUPO_ID);
    }

    @Test
    void unGrupoMalFormadoAlConfirmarEsUn400SobreElGrupo() {
        webTestClient.mutateWith(tokenDelUsuario()).post().uri(URI_BASE + "/groups/abc/approve")
                .exchange()
                .expectStatus().isBadRequest()
                .expectBody()
                .jsonPath("$.errors[0].code").isEqualTo(ErrorCodes.VALIDATION_ERROR.getCode())
                .jsonPath("$.errors[0].field").isEqualTo("groupId");

        verifyNoInteractions(movimientos);
    }

    @Test
    void unGrupoMalFormadoAlDescartarEsUn400SobreElGrupo() {
        webTestClient.mutateWith(tokenDelUsuario()).post().uri(URI_BASE + "/groups/abc/reject")
                .exchange()
                .expectStatus().isBadRequest()
                .expectBody()
                .jsonPath("$.errors[0].code").isEqualTo(ErrorCodes.VALIDATION_ERROR.getCode())
                .jsonPath("$.errors[0].field").isEqualTo("groupId");

        verifyNoInteractions(movimientos);
    }

    @Test
    void confirmarUnGrupoQueNoSePuedeAprobarPropagaLosErroresIndexados() {
        when(movimientos.approveGroup(TransactionMother.USER_ID, GRUPO_ID)).thenReturn(Flux.error(
                new DomainException(ErrorCategory.CONFLICT, ErrorCodes.INSUFFICIENT_FUNDS,
                        "Saldo insuficiente en Efectivo", "[1].amount")));

        webTestClient.mutateWith(tokenDelUsuario()).post().uri(URI_BASE + "/groups/" + GRUPO_ID + "/approve")
                .exchange()
                .expectStatus().isEqualTo(HttpStatus.CONFLICT)
                .expectBody()
                .jsonPath("$.errors[0].code").isEqualTo(ErrorCodes.INSUFFICIENT_FUNDS.getCode())
                .jsonPath("$.errors[0].field").isEqualTo("[1].amount");
    }

    @Test
    void rechazarUnoAjenoPropagaElNoEncontradoDelCasoDeUso() {
        when(movimientos.reject(TransactionMother.USER_ID, GASTO_ID)).thenReturn(Mono.error(noEncontrado()));

        webTestClient.mutateWith(tokenDelUsuario()).post().uri(URI_BASE + "/" + GASTO_ID + "/reject")
                .exchange()
                .expectStatus().isNotFound()
                .expectBody()
                .jsonPath("$.errors[0].field").isEqualTo("id");
    }

    @Test
    void elFiltroPasaElCorreoTalCualAlCasoDeUso() {
        when(movimientos.pending(TransactionMother.USER_ID, Optional.of(" Laura@correo.com ")))
                .thenReturn(Flux.just(gasto()));

        webTestClient.mutateWith(tokenDelUsuario()).get()
                .uri(b -> b.path(URI_BASE + "/pending").queryParam("sharedBy", " Laura@correo.com ").build())
                .exchange()
                .expectStatus().isOk()
                .expectBody()
                .jsonPath("$.length()").isEqualTo(1)
                .jsonPath("$[0].id").isEqualTo(GASTO_ID.toString());
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "   ", "laura", "laura@correo"})
    void unFiltroSinFormatoDeCorreoEsUn400SobreElFiltro(String filtro) {
        webTestClient.mutateWith(tokenDelUsuario()).get()
                .uri(b -> b.path(URI_BASE + "/pending").queryParam("sharedBy", filtro).build())
                .exchange()
                .expectStatus().isBadRequest()
                .expectBody()
                .jsonPath("$.errors.length()").isEqualTo(1)
                .jsonPath("$.errors[0].code").isEqualTo(ErrorCodes.VALIDATION_ERROR.getCode())
                .jsonPath("$.errors[0].field").isEqualTo("sharedBy");

        verifyNoInteractions(movimientos);
    }

    @Test
    void unFiltroDeMasDe255CaracteresEsUn400SobreElFiltro() {
        String largo = "a".repeat(245) + "@correo.com";

        webTestClient.mutateWith(tokenDelUsuario()).get()
                .uri(b -> b.path(URI_BASE + "/pending").queryParam("sharedBy", largo).build())
                .exchange()
                .expectStatus().isBadRequest()
                .expectBody()
                .jsonPath("$.errors[0].field").isEqualTo("sharedBy");

        verifyNoInteractions(movimientos);
    }

    @Test
    void rechazaElLoteYRespondeSinContenido() {
        when(movimientos.rejectBatch(TransactionMother.USER_ID, List.of(GASTO_ID, TRANSFERENCIA_ID)))
                .thenReturn(Mono.empty());

        webTestClient.mutateWith(tokenDelUsuario()).post().uri(URI_BASE + "/pending/reject")
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue("""
                        {"ids": ["%s", "%s"]}""".formatted(GASTO_ID, TRANSFERENCIA_ID.toString().toUpperCase()))
                .exchange()
                .expectStatus().isNoContent()
                .expectBody().isEmpty();

        verify(movimientos).rejectBatch(TransactionMother.USER_ID, List.of(GASTO_ID, TRANSFERENCIA_ID));
        verify(movimientos, never()).reject(any(), any());
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
            "{}                                                  | ids",
            "{\"ids\": []}                                       | ids",
            "{\"ids\": [\"50000000-0000-7000-8000-000000000001\", \"abc\"]} | ids[1]",
            "{\"ids\": [null]}                                   | ids[0]"})
    void unLoteMalFormadoEsUn400SobreSuCampo(String cuerpo, String campo) {
        webTestClient.mutateWith(tokenDelUsuario()).post().uri(URI_BASE + "/pending/reject")
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue(cuerpo)
                .exchange()
                .expectStatus().isBadRequest()
                .expectBody()
                .jsonPath("$.errors.length()").isEqualTo(1)
                .jsonPath("$.errors[0].code").isEqualTo(ErrorCodes.VALIDATION_ERROR.getCode())
                .jsonPath("$.errors[0].field").isEqualTo(campo);

        verifyNoInteractions(movimientos);
    }

    @Test
    void unLoteQueNoEsJsonEsUn400SobreElCuerpo() {
        webTestClient.mutateWith(tokenDelUsuario()).post().uri(URI_BASE + "/pending/reject")
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue("{ids:")
                .exchange()
                .expectStatus().isBadRequest()
                .expectBody()
                .jsonPath("$.errors[0].code").isEqualTo("JSON_PARSING_ERROR")
                .jsonPath("$.errors[0].field").isEqualTo("body");

        verifyNoInteractions(movimientos);
    }

    @Test
    void unLoteConUnIdAjenoPropagaElNoEncontradoIndexado() {
        when(movimientos.rejectBatch(TransactionMother.USER_ID, List.of(GASTO_ID, TRANSFERENCIA_ID)))
                .thenReturn(Mono.error(new DomainException(ErrorCategory.NOT_FOUND, ErrorCodes.NOT_FOUND,
                        "El movimiento no existe", "ids[1]")));

        webTestClient.mutateWith(tokenDelUsuario()).post().uri(URI_BASE + "/pending/reject")
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue("""
                        {"ids": ["%s", "%s"]}""".formatted(GASTO_ID, TRANSFERENCIA_ID))
                .exchange()
                .expectStatus().isNotFound()
                .expectBody()
                .jsonPath("$.errors[0].code").isEqualTo(ErrorCodes.NOT_FOUND.getCode())
                .jsonPath("$.errors[0].field").isEqualTo("ids[1]");
    }

    @Test
    void unLoteConUnConfirmadoPropagaElConflictoIndexado() {
        when(movimientos.rejectBatch(TransactionMother.USER_ID, List.of(GASTO_ID)))
                .thenReturn(Mono.error(new DomainException(ErrorCategory.CONFLICT, ErrorCodes.INVALID_STATE,
                        "El movimiento ya esta confirmado", "ids[0]")));

        webTestClient.mutateWith(tokenDelUsuario()).post().uri(URI_BASE + "/pending/reject")
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue("""
                        {"ids": ["%s"]}""".formatted(GASTO_ID))
                .exchange()
                .expectStatus().isEqualTo(HttpStatus.CONFLICT)
                .expectBody()
                .jsonPath("$.errors[0].code").isEqualTo(ErrorCodes.INVALID_STATE.getCode())
                .jsonPath("$.errors[0].field").isEqualTo("ids[0]");
    }

    /** No es todo o nada (FIN-139): los errores de cada id van dentro del 200, y la ruta no cae en /{id}/approve. */
    @Test
    void apruebaElLoteYRespondeLosAprobadosYLosFallidos() {
        when(movimientos.approveBatch(TransactionMother.USER_ID, List.of(GASTO_ID, TRANSFERENCIA_ID)))
                .thenReturn(Mono.just(new PendingBatchApproval(List.of(gasto()), List.of(new FailedApproval(
                        TRANSFERENCIA_ID, List.of(DomainError.of(ErrorCodes.INSUFFICIENT_FUNDS.getCode(),
                                "Saldo insuficiente en Efectivo", "amount")))))));

        webTestClient.mutateWith(tokenDelUsuario()).post().uri(URI_BASE + "/pending/approve")
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue("""
                        {"ids": ["%s", "%s"]}""".formatted(GASTO_ID, TRANSFERENCIA_ID.toString().toUpperCase()))
                .exchange()
                .expectStatus().isOk()
                .expectBody()
                .jsonPath("$.approved.length()").isEqualTo(1)
                .jsonPath("$.approved[0].id").isEqualTo(GASTO_ID.toString())
                .jsonPath("$.approved[0].amount").exists()
                .jsonPath("$.failed.length()").isEqualTo(1)
                .jsonPath("$.failed[0].id").isEqualTo(TRANSFERENCIA_ID.toString())
                .jsonPath("$.failed[0].errors.length()").isEqualTo(1)
                .jsonPath("$.failed[0].errors[0].code").isEqualTo(ErrorCodes.INSUFFICIENT_FUNDS.getCode())
                .jsonPath("$.failed[0].errors[0].field").isEqualTo("amount");

        verify(movimientos, never()).approve(any(), any(), any());
    }

    @Test
    void unLoteSinAprobadosTambienEsUn200() {
        when(movimientos.approveBatch(TransactionMother.USER_ID, List.of(GASTO_ID)))
                .thenReturn(Mono.just(new PendingBatchApproval(List.of(), List.of(new FailedApproval(GASTO_ID,
                        List.of(DomainError.of(ErrorCodes.NOT_FOUND.getCode(), "El movimiento no existe", "id")))))));

        webTestClient.mutateWith(tokenDelUsuario()).post().uri(URI_BASE + "/pending/approve")
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue("""
                        {"ids": ["%s"]}""".formatted(GASTO_ID))
                .exchange()
                .expectStatus().isOk()
                .expectBody()
                .jsonPath("$.approved.length()").isEqualTo(0)
                .jsonPath("$.failed[0].id").isEqualTo(GASTO_ID.toString())
                .jsonPath("$.failed[0].errors[0].field").isEqualTo("id");
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
            "{}                                                  | ids",
            "{\"ids\": []}                                       | ids",
            "{\"ids\": [\"50000000-0000-7000-8000-000000000001\", \"abc\"]} | ids[1]",
            "{\"ids\": [null]}                                   | ids[0]"})
    void unLoteAAprobarMalFormadoEsUn400SobreSuCampo(String cuerpo, String campo) {
        webTestClient.mutateWith(tokenDelUsuario()).post().uri(URI_BASE + "/pending/approve")
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue(cuerpo)
                .exchange()
                .expectStatus().isBadRequest()
                .expectBody()
                .jsonPath("$.errors.length()").isEqualTo(1)
                .jsonPath("$.errors[0].code").isEqualTo(ErrorCodes.VALIDATION_ERROR.getCode())
                .jsonPath("$.errors[0].field").isEqualTo(campo);

        verifyNoInteractions(movimientos);
    }

    @Test
    void unLoteAAprobarQueNoEsJsonEsUn400SobreElCuerpo() {
        webTestClient.mutateWith(tokenDelUsuario()).post().uri(URI_BASE + "/pending/approve")
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue("{ids:")
                .exchange()
                .expectStatus().isBadRequest()
                .expectBody()
                .jsonPath("$.errors[0].code").isEqualTo("JSON_PARSING_ERROR")
                .jsonPath("$.errors[0].field").isEqualTo("body");

        verifyNoInteractions(movimientos);
    }

    private static DomainException noEncontrado() {
        return new DomainException(ErrorCategory.NOT_FOUND, ErrorCodes.NOT_FOUND, "El movimiento no existe", "id");
    }

    private static Transaction gasto() {
        return new Transaction(GASTO_ID, TransactionMother.USER_ID, TransactionType.EXPENSE,
                TransactionMother.ORIGEN_ID, null, TransactionMother.MERCADO_ID, new BigDecimal("50000"),
                "COP", "Mercado", "Pagado en efectivo", Instant.parse("2026-09-20T15:15:00Z"),
                TransactionStatus.CONFIRMED, TransactionOrigin.WEB, null, null, null, null, null, null, null);
    }

    private static Transaction transferencia() {
        return new Transaction(TRANSFERENCIA_ID, TransactionMother.USER_ID, TransactionType.TRANSFER,
                TransactionMother.ORIGEN_ID, TransactionMother.DESTINO_ID, null, new BigDecimal("100000"),
                "COP", "Ahorro", null, Instant.parse("2026-09-20T16:00:00Z"),
                TransactionStatus.CONFIRMED, TransactionOrigin.WEB, null, null, null, null, null, null, null);
    }
}
