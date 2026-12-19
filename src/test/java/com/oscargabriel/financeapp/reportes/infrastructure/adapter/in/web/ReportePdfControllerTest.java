package com.oscargabriel.financeapp.reportes.infrastructure.adapter.in.web;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.reactive.server.SecurityMockServerConfigurers.mockJwt;

import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.Locale;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webflux.test.autoconfigure.WebFluxTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.security.test.web.reactive.server.SecurityMockServerConfigurers.JwtMutator;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.reactive.server.WebTestClient;

import com.oscargabriel.financeapp.compartido.domain.exceptions.DomainException;
import com.oscargabriel.financeapp.compartido.domain.exceptions.ErrorCategory;
import com.oscargabriel.financeapp.compartido.domain.exceptions.ErrorCodes;
import com.oscargabriel.financeapp.compartido.infrastructure.config.JwtConfig;
import com.oscargabriel.financeapp.compartido.infrastructure.config.SecurityConfig;
import com.oscargabriel.financeapp.compartido.support.BasicMother;
import com.oscargabriel.financeapp.compartido.support.SesionSiempreAbierta;
import com.oscargabriel.financeapp.reportes.domain.model.PdfGenerado;
import com.oscargabriel.financeapp.reportes.domain.port.in.ReportePdfPort;

import reactor.core.publisher.Mono;

/** Sin el base-path /api, como los demas slices. */
@WebFluxTest(ReportePdfController.class)
@Import({SecurityConfig.class, JwtConfig.class, SesionSiempreAbierta.class})
class ReportePdfControllerTest {

    private static final UUID USUARIO = UUID.fromString("10000000-0000-7000-8000-000000000001");
    private static final String RUTA = "/reports/summary/pdf";
    private static final String RANGO = RUTA + "?from=2026-10-01&to=2026-10-31";
    private static final byte[] CONTENIDO = "%PDF-1.7 de prueba".getBytes(StandardCharsets.US_ASCII);

    @Autowired
    private WebTestClient webTestClient;

    @MockitoBean
    private ReportePdfPort reportes;

    @Test
    void devuelveElPdfComoAdjuntoConElNombreDelPuerto() {
        when(reportes.resumen(any(), any(), any(), any()))
                .thenReturn(Mono.just(new PdfGenerado("resumen-2026-10-01-2026-10-31.pdf", CONTENIDO)));

        webTestClient.mutateWith(tokenDelUsuario("es")).get().uri(RANGO)
                .exchange()
                .expectStatus().isOk()
                .expectHeader().contentType(MediaType.APPLICATION_PDF)
                .expectHeader().valueEquals(HttpHeaders.CONTENT_DISPOSITION,
                        "attachment; filename=\"resumen-2026-10-01-2026-10-31.pdf\"")
                .expectBody(byte[].class).isEqualTo(CONTENIDO);

        verify(reportes).resumen(USUARIO, LocalDate.of(2026, 10, 1), LocalDate.of(2026, 10, 31), new Locale("es"));
    }

    @Test
    void elIdiomaDelTokenLlegaAlPuerto() {
        when(reportes.resumen(any(), any(), any(), any()))
                .thenReturn(Mono.just(new PdfGenerado("summary-2026-10-01-2026-10-31.pdf", CONTENIDO)));

        webTestClient.mutateWith(tokenDelUsuario("en")).get().uri(RANGO)
                .exchange()
                .expectStatus().isOk();

        verify(reportes).resumen(USUARIO, LocalDate.of(2026, 10, 1), LocalDate.of(2026, 10, 31), Locale.ENGLISH);
    }

    @ParameterizedTest(name = "{0}")
    @CsvSource(delimiter = '|', value = {
            "sin from        | ?to=2026-10-31                   | from",
            "sin to          | ?from=2026-10-01                 | to",
            "to mal formada  | ?from=2026-10-01&to=2026-10-1    | to",
            "from inexistente| ?from=2026-02-30&to=2026-10-31    | from"})
    void unaFechaInvalidaEsUn400SobreSuCampoSinLlamarAlPuerto(String caso, String consulta, String campo) {
        webTestClient.mutateWith(tokenDelUsuario("es")).get().uri(RUTA + consulta.strip())
                .exchange()
                .expectStatus().isBadRequest()
                .expectHeader().contentTypeCompatibleWith(MediaType.APPLICATION_JSON)
                .expectBody()
                .jsonPath("$.errors[0].code").isEqualTo("VALIDATION_ERROR")
                .jsonPath("$.errors[0].field").isEqualTo(campo);

        verifyNoInteractions(reportes);
    }

    @ParameterizedTest(name = "{0}")
    @CsvSource(delimiter = '|', value = {
            "rango invertido         | ?from=2026-10-31&to=2026-10-01 | error.reporte.fecha-inicial-posterior | from",
            "fecha inicial minima    | ?from=1999-12-31&to=2026-10-31 | error.reporte.fecha-inicial-minima    | from",
            "fecha final maxima      | ?from=2026-10-01&to=2099-12-31 | error.reporte.fecha-final-maxima      | to"})
    void elErrorDeRangoDelPuertoSale400EnSuCampoYEnJson(String caso, String consulta, String clave, String campo) {
        when(reportes.resumen(any(), any(), any(), any())).thenReturn(Mono.error(new DomainException(
                ErrorCategory.INVALID_INPUT, ErrorCodes.VALIDATION_ERROR, clave.strip(), campo.strip())));

        webTestClient.mutateWith(tokenDelUsuario("es")).get().uri(RUTA + consulta.strip())
                .exchange()
                .expectStatus().isBadRequest()
                .expectHeader().contentTypeCompatibleWith(MediaType.APPLICATION_JSON)
                .expectBody()
                .jsonPath("$.errors[0].code").isEqualTo("VALIDATION_ERROR")
                .jsonPath("$.errors[0].field").isEqualTo(campo.strip());
    }

    @Test
    void devuelve401SinCredenciales() {
        webTestClient.get().uri(RANGO)
                .exchange()
                .expectStatus().isUnauthorized();

        verifyNoInteractions(reportes);
    }

    @Test
    void devuelve401ConLaCredencialBasic() {
        webTestClient.get().uri(RANGO).headers(BasicMother.cabecera())
                .exchange()
                .expectStatus().isUnauthorized()
                .expectBody()
                .jsonPath("$.errors[0].code").isEqualTo("UNAUTHENTICATED");

        verifyNoInteractions(reportes);
    }

    private static JwtMutator tokenDelUsuario(String idioma) {
        return mockJwt().jwt(jwt -> jwt.subject(USUARIO.toString()).claim(JwtConfig.CLAIM_IDIOMA, idioma));
    }
}
