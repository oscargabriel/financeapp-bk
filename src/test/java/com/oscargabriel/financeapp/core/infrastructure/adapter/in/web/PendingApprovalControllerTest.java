package com.oscargabriel.financeapp.core.infrastructure.adapter.in.web;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.reactive.server.SecurityMockServerConfigurers.mockJwt;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.hamcrest.Matchers;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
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
import com.oscargabriel.financeapp.core.domain.model.FailedApproval;
import com.oscargabriel.financeapp.core.domain.model.PendingBatchApproval;
import com.oscargabriel.financeapp.core.domain.model.InstallmentRef;
import com.oscargabriel.financeapp.core.domain.model.Transaction;
import com.oscargabriel.financeapp.core.domain.model.TransactionOrigin;
import com.oscargabriel.financeapp.core.domain.model.TransactionStatus;
import com.oscargabriel.financeapp.core.domain.model.TransactionType;
import com.oscargabriel.financeapp.core.domain.port.in.DescribeSharingPort;
import com.oscargabriel.financeapp.core.domain.port.in.PendingApprovalPort;
import com.oscargabriel.financeapp.compartido.infrastructure.config.JwtConfig;
import com.oscargabriel.financeapp.compartido.support.SesionSiempreAbierta;
import com.oscargabriel.financeapp.compartido.infrastructure.config.SecurityConfig;
import com.oscargabriel.financeapp.compartido.support.RelojFijo;
import com.oscargabriel.financeapp.core.support.TransactionMother;

import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/** Sin el base-path /api, igual que el resto de slices: la ruta completa la cubre TransactionsIT. */
@WebFluxTest(PendingApprovalController.class)
@Import({SecurityConfig.class, JwtConfig.class, SesionSiempreAbierta.class, RelojFijo.class})
class PendingApprovalControllerTest {

    private static final String URI_BASE = "/transactions";

    private static final UUID GASTO_ID = UUID.fromString("50000000-0000-7000-8000-000000000001");
    private static final UUID TRANSFERENCIA_ID = UUID.fromString("50000000-0000-7000-8000-000000000002");

    private static final UUID GRUPO_ID = UUID.fromString("71000000-0000-7000-8000-000000000001");

    @Autowired
    private WebTestClient webTestClient;

    @MockitoBean
    private PendingApprovalPort aprobacion;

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
    void apruebaYRespondeElMovimientoConfirmadoConSuGrupo() {
        when(aprobacion.approve(TransactionMother.USER_ID, GASTO_ID, ApprovalChoice.NONE))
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
    void aprobarUnoConCuotasRespondeLaCuotaUnoConSuCompra() {
        UUID compraId = UUID.fromString("90000000-0000-7000-8000-000000000001");
        Transaction cuotaUno = gasto();
        cuotaUno = new Transaction(cuotaUno.id(), cuotaUno.userId(), cuotaUno.type(), cuotaUno.accountId(), null,
                cuotaUno.categoryId(), new BigDecimal("106000"), "COP", "Televisor", null, cuotaUno.occurredAt(),
                TransactionStatus.CONFIRMED, TransactionOrigin.WEB, null,
                new InstallmentRef(compraId, 1, 3, new BigDecimal("100000")), null, null, null, null, null, null);
        when(aprobacion.approve(TransactionMother.USER_ID, GASTO_ID, ApprovalChoice.NONE))
                .thenReturn(Mono.just(cuotaUno));

        webTestClient.mutateWith(tokenDelUsuario()).post().uri(URI_BASE + "/" + GASTO_ID + "/approve")
                .exchange()
                .expectStatus().isOk()
                .expectBody()
                .jsonPath("$.id").isEqualTo(GASTO_ID.toString())
                .jsonPath("$.amount").isEqualTo(106000)
                .jsonPath("$.installment.purchaseId").isEqualTo(compraId.toString())
                .jsonPath("$.installment.number").isEqualTo(1)
                .jsonPath("$.installment.count").isEqualTo(3)
                .jsonPath("$.plannedInstallmentCount").value(Matchers.nullValue());
    }

    @Test
    void aprobarUnoConCuotasEnUnaTarjetaSinDiasEsUn409SobreLasCuotas() {
        when(aprobacion.approve(TransactionMother.USER_ID, GASTO_ID, ApprovalChoice.NONE)).thenReturn(Mono.error(
                new DomainException(ErrorCategory.CONFLICT, ErrorCodes.INVALID_STATE,
                        "La tarjeta no tiene dia de corte", "plannedInstallmentCount")));

        webTestClient.mutateWith(tokenDelUsuario()).post().uri(URI_BASE + "/" + GASTO_ID + "/approve")
                .exchange()
                .expectStatus().isEqualTo(HttpStatus.CONFLICT)
                .expectBody()
                .jsonPath("$.errors[0].code").isEqualTo(ErrorCodes.INVALID_STATE.getCode())
                .jsonPath("$.errors[0].field").isEqualTo("plannedInstallmentCount");
    }

    @Test
    void rechazaYRespondeSinContenido() {
        when(aprobacion.reject(TransactionMother.USER_ID, GASTO_ID)).thenReturn(Mono.empty());

        webTestClient.mutateWith(tokenDelUsuario()).post().uri(URI_BASE + "/" + GASTO_ID + "/reject")
                .exchange()
                .expectStatus().isNoContent()
                .expectBody().isEmpty();

        verify(aprobacion).reject(TransactionMother.USER_ID, GASTO_ID);
    }

    @Test
    void unIdMalFormadoAlAprobarEsUn400SobreElId() {
        webTestClient.mutateWith(tokenDelUsuario()).post().uri(URI_BASE + "/abc/approve")
                .exchange()
                .expectStatus().isBadRequest()
                .expectBody()
                .jsonPath("$.errors[0].code").isEqualTo(ErrorCodes.VALIDATION_ERROR.getCode())
                .jsonPath("$.errors[0].field").isEqualTo("id");

        verifyNoInteractions(aprobacion);
    }

    @Test
    void unIdMalFormadoAlRechazarEsUn400SobreElId() {
        webTestClient.mutateWith(tokenDelUsuario()).post().uri(URI_BASE + "/abc/reject")
                .exchange()
                .expectStatus().isBadRequest()
                .expectBody()
                .jsonPath("$.errors[0].code").isEqualTo(ErrorCodes.VALIDATION_ERROR.getCode())
                .jsonPath("$.errors[0].field").isEqualTo("id");

        verifyNoInteractions(aprobacion);
    }

    @Test
    void aprobarUnConfirmadoPropagaElConflictoDelCasoDeUso() {
        when(aprobacion.approve(TransactionMother.USER_ID, GASTO_ID, ApprovalChoice.NONE)).thenReturn(Mono.error(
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
        when(aprobacion.approveGroup(TransactionMother.USER_ID, GRUPO_ID)).thenReturn(Flux.just(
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
        when(aprobacion.approve(TransactionMother.USER_ID, GASTO_ID, eleccion)).thenReturn(Mono.just(gasto()));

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
        verifyNoInteractions(aprobacion);
    }

    @Test
    void descartaElGrupoYRespondeSinContenido() {
        when(aprobacion.rejectGroup(TransactionMother.USER_ID, GRUPO_ID)).thenReturn(Mono.empty());

        webTestClient.mutateWith(tokenDelUsuario()).post().uri(URI_BASE + "/groups/" + GRUPO_ID + "/reject")
                .exchange()
                .expectStatus().isNoContent()
                .expectBody().isEmpty();

        verify(aprobacion).rejectGroup(TransactionMother.USER_ID, GRUPO_ID);
    }

    @Test
    void unGrupoMalFormadoAlConfirmarEsUn400SobreElGrupo() {
        webTestClient.mutateWith(tokenDelUsuario()).post().uri(URI_BASE + "/groups/abc/approve")
                .exchange()
                .expectStatus().isBadRequest()
                .expectBody()
                .jsonPath("$.errors[0].code").isEqualTo(ErrorCodes.VALIDATION_ERROR.getCode())
                .jsonPath("$.errors[0].field").isEqualTo("groupId");

        verifyNoInteractions(aprobacion);
    }

    @Test
    void unGrupoMalFormadoAlDescartarEsUn400SobreElGrupo() {
        webTestClient.mutateWith(tokenDelUsuario()).post().uri(URI_BASE + "/groups/abc/reject")
                .exchange()
                .expectStatus().isBadRequest()
                .expectBody()
                .jsonPath("$.errors[0].code").isEqualTo(ErrorCodes.VALIDATION_ERROR.getCode())
                .jsonPath("$.errors[0].field").isEqualTo("groupId");

        verifyNoInteractions(aprobacion);
    }

    @Test
    void confirmarUnGrupoQueNoSePuedeAprobarPropagaLosErroresIndexados() {
        when(aprobacion.approveGroup(TransactionMother.USER_ID, GRUPO_ID)).thenReturn(Flux.error(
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
        when(aprobacion.reject(TransactionMother.USER_ID, GASTO_ID)).thenReturn(Mono.error(noEncontrado()));

        webTestClient.mutateWith(tokenDelUsuario()).post().uri(URI_BASE + "/" + GASTO_ID + "/reject")
                .exchange()
                .expectStatus().isNotFound()
                .expectBody()
                .jsonPath("$.errors[0].field").isEqualTo("id");
    }

    @Test
    void rechazaElLoteYRespondeSinContenido() {
        when(aprobacion.rejectBatch(TransactionMother.USER_ID, List.of(GASTO_ID, TRANSFERENCIA_ID)))
                .thenReturn(Mono.empty());

        webTestClient.mutateWith(tokenDelUsuario()).post().uri(URI_BASE + "/pending/reject")
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue("""
                        {"ids": ["%s", "%s"]}""".formatted(GASTO_ID, TRANSFERENCIA_ID.toString().toUpperCase()))
                .exchange()
                .expectStatus().isNoContent()
                .expectBody().isEmpty();

        verify(aprobacion).rejectBatch(TransactionMother.USER_ID, List.of(GASTO_ID, TRANSFERENCIA_ID));
        verify(aprobacion, never()).reject(any(), any());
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

        verifyNoInteractions(aprobacion);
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

        verifyNoInteractions(aprobacion);
    }

    @Test
    void unLoteConUnIdAjenoPropagaElNoEncontradoIndexado() {
        when(aprobacion.rejectBatch(TransactionMother.USER_ID, List.of(GASTO_ID, TRANSFERENCIA_ID)))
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
        when(aprobacion.rejectBatch(TransactionMother.USER_ID, List.of(GASTO_ID)))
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
        when(aprobacion.approveBatch(TransactionMother.USER_ID, List.of(GASTO_ID, TRANSFERENCIA_ID)))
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

        verify(aprobacion, never()).approve(any(), any(), any());
    }

    @Test
    void unLoteSinAprobadosTambienEsUn200() {
        when(aprobacion.approveBatch(TransactionMother.USER_ID, List.of(GASTO_ID)))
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

        verifyNoInteractions(aprobacion);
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

        verifyNoInteractions(aprobacion);
    }

    private static DomainException noEncontrado() {
        return new DomainException(ErrorCategory.NOT_FOUND, ErrorCodes.NOT_FOUND, "El movimiento no existe", "id");
    }

    private static Transaction gasto() {
        return new Transaction(GASTO_ID, TransactionMother.USER_ID, TransactionType.EXPENSE,
                TransactionMother.ORIGEN_ID, null, TransactionMother.MERCADO_ID, new BigDecimal("50000"),
                "COP", "Mercado", "Pagado en efectivo", Instant.parse("2026-09-20T15:15:00Z"),
                TransactionStatus.CONFIRMED, TransactionOrigin.WEB, null, null, null, null, null, null, null, null);
    }

    private static Transaction transferencia() {
        return new Transaction(TRANSFERENCIA_ID, TransactionMother.USER_ID, TransactionType.TRANSFER,
                TransactionMother.ORIGEN_ID, TransactionMother.DESTINO_ID, null, new BigDecimal("100000"),
                "COP", "Ahorro", null, Instant.parse("2026-09-20T16:00:00Z"),
                TransactionStatus.CONFIRMED, TransactionOrigin.WEB, null, null, null, null, null, null, null, null);
    }
}
