package com.oscargabriel.financeapp.reportes.infrastructure.adapter.in.web;

import java.util.Locale;

import lombok.AllArgsConstructor;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.oscargabriel.financeapp.compartido.infrastructure.adapter.in.web.DiaDelQuery;
import com.oscargabriel.financeapp.compartido.infrastructure.adapter.in.web.UsuarioDelToken;
import com.oscargabriel.financeapp.reportes.domain.port.in.ReportePdfPort;

import reactor.core.publisher.Mono;

@RestController
@RequestMapping("/reports")
@AllArgsConstructor
public class ReportePdfController {

    private final ReportePdfPort reportes;

    /** El idioma es el del usuario, el que trae el token; las fechas son obligatorias y se parsean a mano. */
    @GetMapping("/summary/pdf")
    public Mono<ResponseEntity<byte[]>> summary(
            @AuthenticationPrincipal Jwt jwt,
            @RequestParam(required = false) String from,
            @RequestParam(required = false) String to,
            Locale idioma) {
        return Mono.defer(() -> reportes.resumen(
                        UsuarioDelToken.de(jwt), DiaDelQuery.parse(from, "from"), DiaDelQuery.parse(to, "to"), idioma))
                .map(pdf -> ResponseEntity.ok()
                        .contentType(MediaType.APPLICATION_PDF)
                        .header(HttpHeaders.CONTENT_DISPOSITION,
                                ContentDisposition.attachment().filename(pdf.nombreDeArchivo()).build().toString())
                        .body(pdf.contenido()));
    }
}
