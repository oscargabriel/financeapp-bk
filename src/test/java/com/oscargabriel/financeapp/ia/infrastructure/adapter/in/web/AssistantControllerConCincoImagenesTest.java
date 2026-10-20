package com.oscargabriel.financeapp.ia.infrastructure.adapter.in.web;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.reactive.server.SecurityMockServerConfigurers.mockJwt;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webflux.test.autoconfigure.WebFluxTest;
import org.springframework.context.annotation.Import;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.http.MediaType;
import org.springframework.http.client.MultipartBodyBuilder;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.reactive.server.WebTestClient;
import org.springframework.web.reactive.function.BodyInserters;

import com.oscargabriel.financeapp.compartido.infrastructure.config.JwtConfig;
import com.oscargabriel.financeapp.compartido.infrastructure.config.SecurityConfig;
import com.oscargabriel.financeapp.compartido.support.SesionSiempreAbierta;
import com.oscargabriel.financeapp.ia.domain.model.AssistantChannel;
import com.oscargabriel.financeapp.ia.domain.model.AssistantMessage;
import com.oscargabriel.financeapp.ia.domain.model.AssistantReply;
import com.oscargabriel.financeapp.ia.domain.port.in.AssistantPort;
import com.oscargabriel.financeapp.ia.support.AsistenteMother;

import reactor.core.publisher.Mono;

/** FIN-114: con otro N, lo publicado y lo rechazado cambian juntos. */
@WebFluxTest(AssistantController.class)
@Import({SecurityConfig.class, JwtConfig.class, SesionSiempreAbierta.class})
@TestPropertySource(properties = "asistente.max-imagenes=5")
class AssistantControllerConCincoImagenesTest {

    private static final byte[] JPEG = {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xE0, 0, 0, 0, 0};

    @Autowired
    private WebTestClient webTestClient;

    @MockitoBean
    private AssistantPort assistant;

    private static MultipartBodyBuilder imagenes(int cuantas) {
        MultipartBodyBuilder cuerpo = new MultipartBodyBuilder();
        for (int i = 0; i < cuantas; i++) {
            cuerpo.part("file", new ByteArrayResource(JPEG) {
                @Override
                public String getFilename() {
                    return "recibo.jpg";
                }
            }).contentType(MediaType.IMAGE_JPEG);
        }
        return cuerpo;
    }

    private WebTestClient.ResponseSpec envia(MultipartBodyBuilder cuerpo) {
        return webTestClient.mutateWith(mockJwt().jwt(jwt -> jwt.subject(AsistenteMother.USER_ID.toString())))
                .post().uri("/assistant/messages")
                .contentType(MediaType.MULTIPART_FORM_DATA)
                .body(BodyInserters.fromMultipartData(cuerpo.build()))
                .exchange();
    }

    @Test
    void publicaCincoYRechazaSeis() {
        webTestClient.mutateWith(mockJwt()).get().uri("/assistant/limits").exchange()
                .expectStatus().isOk()
                .expectBody().jsonPath("$.maxImages").isEqualTo(5);

        envia(imagenes(6))
                .expectStatus().isBadRequest()
                .expectBody()
                .jsonPath("$.errors[0].code").isEqualTo("VALIDATION_ERROR")
                .jsonPath("$.errors[0].field").isEqualTo("file");

        verifyNoInteractions(assistant);
    }

    @Test
    void cincoImagenesPasan() {
        when(assistant.atender(eq(AsistenteMother.USER_ID), eq(AssistantChannel.WEB_CHAT), any(AssistantMessage.class)))
                .thenReturn(Mono.just(AssistantReply.noSoportado("No soportado")));

        envia(imagenes(5)).expectStatus().isOk();

        verify(assistant).atender(eq(AsistenteMother.USER_ID), eq(AssistantChannel.WEB_CHAT), any(AssistantMessage.class));
    }
}
